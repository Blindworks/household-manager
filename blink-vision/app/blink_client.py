"""Duenner Wrapper um blinkpy: Login (2FA), Kamera-Auswahl, neue Local-Storage-Clips.
Alle blinkpy-Spezifika leben HIER - verifiziert gegen blinkpy 0.25.9 (siehe BLINKPY-API.md)."""
import asyncio
import datetime
import json
import logging
from pathlib import Path

from aiohttp import ClientSession
from blinkpy.auth import Auth, BlinkTwoFARequiredError
from blinkpy.blinkpy import Blink

log = logging.getLogger(__name__)

# blink.save() wuerde das Klartext-Passwort mitschreiben (Auth.login_attributes
# liefert das komplette data-Dict inkl. username/password). Wir schreiben die
# Session deshalb selbst und filtern beide Schluessel heraus.
SECRET_KEYS = ("username", "password")

# camera_type der Blink-Tuerklingel; Innenraumkameras melden hier einen leeren Wert.
DOORBELL_TYPE = "doorbell"

# Ein Schnappschuss braucht real einige Sekunden (Aufnahme + Upload zur Cloud).
# 12 x 2 s = 24 s Zeitbudget; der Backend-Client wartet bis zu 60 s.
SNAPSHOT_POLL_SECONDS = 2
SNAPSHOT_MAX_POLLS = 12

# Waiting times between attempts to restore the stored session (about 1.8 hours in total).
RESTORE_RETRY_DELAYS_SECONDS = (60, 120, 300, 900, 1800, 3600)

# What the push registration tells Blink about this "phone" (see app/doorbell/push.py).
PUSH_CLIENT = {
    "app_version": "60.0 (29834864)",
    "os_version": "Android 14",
    "client_name": "Household Manager",
}

# Clips analysed per poll of the face recognition (see fetch_new_clips).
MAX_CLIPS_PER_POLL = 5


class BlinkLoginError(RuntimeError):
    """Login/2FA von der Blink-Cloud abgelehnt."""


class BlinkNotLoggedInError(RuntimeError):
    """Aktion verlangt eine aktive Blink-Anmeldung."""


def _is_client_number(client_id: str) -> bool:
    return client_id.isascii() and client_id.isdecimal() and int(client_id) > 0


def _camera_summary(name: str, cam, sync_name: str, sync_armed: bool) -> dict:
    """Reines Mapping BlinkCamera -> API-Dict (testbar ohne Cloud).

    ACHTUNG Blink Mini: BlinkCameraMini.arm ist ueberschrieben und liefert
    sync.arm statt der eigenen motion_enabled (camera.py:560ff), waehrend
    async_arm() sehr wohl die einzelne Kamera schaltet. Bei einer Mini zeigt
    'armed' also den Systemzustand, und ein Einzelschalt-Befehl schlaegt sich
    dort NICHT in der Anzeige nieder. Nicht wegoptimieren - das ist blinkpy-
    Verhalten, keine Nachlaessigkeit hier.
    """
    battery = getattr(cam, "battery", None)
    return {
        "cameraId": str(cam.camera_id),
        "name": name,
        "type": str(getattr(cam, "camera_type", "") or ""),
        "armed": bool(cam.arm),
        "battery": str(battery) if battery is not None else None,
        "syncName": sync_name,
        "syncArmed": bool(sync_armed),
    }


def _recorded_at(item) -> datetime.datetime:
    """Recording time of a clip, always with a zone (Blink reports UTC)."""
    created = item.created_at
    return created if created.tzinfo else created.replace(tzinfo=datetime.timezone.utc)


def _clip_summary(item) -> dict:
    return {
        "clipId": str(item.id),
        "createdAt": item.created_at.isoformat(),
        "sizeBytes": getattr(item, "size", None),
    }


async def _manifest_newest_first(sync) -> list:
    """Frisches Local-Storage-Manifest EINES Sync-Moduls, neueste zuerst.

    Das Manifest ist ein SortedSet, AUFSTEIGEND nach created_at - manifest[0]
    ist der AELTESTE Clip. Fuer eine Tueroeffnung zaehlt der neueste, also
    rueckwaerts iterieren (wie blinkpy selbst). Ohne Local Storage (kein Sync
    Module 2 bzw. kein USB-Stick) gibt es nichts zu holen.
    """
    if not sync.local_storage:
        return []
    await sync.refresh()
    return list(reversed(sync._local_storage.get("manifest") or []))


def _find_in_syncs(syncs, camera_id: str):
    """Sucht eine Kamera ueber die stabile camera_id (Namen sind umbenennbar).
    Liefert (name, camera, sync) oder None."""
    for sync in syncs.values():
        for name, cam in sync.cameras.items():
            if str(cam.camera_id) == camera_id:
                return name, cam, sync
    return None


class BlinkClient:
    def __init__(self, data_dir: str, camera_name: str):
        self._creds = Path(data_dir) / "blink-session.json"
        self._camera_name = camera_name
        self._session: ClientSession | None = None
        # (id as reported by blinkpy, number behind it)
        self._client_number: tuple[str, str] | None = None
        self._blink: Blink | None = None
        self._pending_2fa = False

    @property
    def logged_in(self) -> bool:
        return self._blink is not None and not self._pending_2fa

    @property
    def pending_2fa(self) -> bool:
        return self._pending_2fa

    async def try_restore_session(self) -> bool:
        """Logs in with the stored session, if there is one.

        Works on local objects and only publishes them once start() succeeded, so a
        manual login that begins meanwhile is never overwritten.
        """
        if self._blink is not None or not self._creds.exists():
            return False
        session = ClientSession()
        restored = False
        try:
            data = json.loads(self._creds.read_text(encoding="utf-8"))
            stored_refresh_token = data.get("refresh_token")
            blink = Blink(session=session)
            blink.auth = Auth(data, no_prompt=True, session=session, callback=self._save_session)
            try:
                started = await blink.start()
            finally:
                # start() refreshes the tokens first and may still fail afterwards. The stored
                # refresh token can already be used up by then, so keep the new one either way.
                if self._blink is None:
                    if not blink.auth.refresh_token:
                        blink.auth.refresh_token = stored_refresh_token
                    if blink.auth.refresh_token != stored_refresh_token:
                        self._write_session(blink.auth)
            if self._blink is not None:
                return False
            if not started:
                log.warning("Stored Blink session could not be restored")
                return False
            self._blink, self._session = blink, session
            self._pending_2fa = False
            self._save_session()
            restored = True
            return True
        except BlinkTwoFARequiredError:
            log.warning("Gespeicherte Blink-Session verlangt erneute 2FA-Anmeldung")
            return False
        except Exception as ex:
            log.warning("Blink-Session-Restore fehlgeschlagen: %s", ex)
            return False
        finally:
            if not restored:
                await session.close()

    async def restore_session_with_retries(self) -> None:
        """Restores the stored session and retries for a while: right after a deploy or a
        power cut the network may not be up yet, and blinkpy reports that exactly like an
        expired session. Bounded, so a dead session does not hammer Blink's login."""
        for delay in (*RESTORE_RETRY_DELAYS_SECONDS, None):
            if await self.try_restore_session():
                # Make visible WHICH camera is evaluated - a silent wrong choice looks
                # just like "nothing happens".
                log.info("Ausgewertete Tuerkamera: %r", self.camera_name())
                return
            if self._blink is not None or not self._creds.exists():
                return
            if delay is None:
                log.warning("Giving up on the stored Blink session - a new login is needed")
                return
            await asyncio.sleep(delay)

    async def login(self, username: str, password: str) -> None:
        """Start des Logins. blinkpy signalisiert 2FA per BlinkTwoFARequiredError
        (es gibt KEIN blink.key_required); der Client bleibt dann in pending_2fa."""
        await self.close()
        self._session = ClientSession()
        self._blink = Blink(session=self._session)
        self._blink.auth = Auth({"username": username, "password": password},
                                no_prompt=True, session=self._session,
                                callback=self._save_session)
        try:
            started = await self._blink.start()
        except BlinkTwoFARequiredError:
            self._pending_2fa = True
            return
        if not started:
            # start() faengt LoginError/BlinkSetupError intern ab und gibt nur False
            # zurueck - ohne diese Pruefung saehe ein falsches Passwort wie ein
            # erfolgreicher Login aus und wir wuerden eine unbrauchbare Session speichern.
            await self.close()
            raise BlinkLoginError("Blink hat den Login abgelehnt (Zugangsdaten pruefen).")
        self._pending_2fa = False
        self._save_session()

    async def verify(self, code: str) -> None:
        """Schliesst den Login ab. send_2fa_code ruft intern complete_2fa_login
        UND setup_post_verify - ein separater setup_post_verify-Aufruf waere doppelt."""
        if self._blink is None:
            raise BlinkLoginError("Kein Login-Vorgang aktiv.")
        if not await self._blink.send_2fa_code(code):
            # send_2fa_code meldet eine falsche PIN als False, nicht als Exception.
            raise BlinkLoginError("Blink hat die 2FA-PIN abgelehnt.")
        self._pending_2fa = False
        self._save_session()

    def camera_name(self) -> str | None:
        """Waehlt die Tuerkamera aus.

        Reihenfolge: konfigurierter Name, sonst eine Kamera vom Typ 'doorbell',
        sonst - nur wenn es genau eine gibt - diese eine.

        Bei mehreren Kameras ohne Tuerklingel wird bewusst KEINE geraten: einfach
        die erste zu nehmen hiesse, womoeglich eine Innenraumkamera per
        Gesichtserkennung auszuwerten und die Haustuer an deren Bilder zu haengen.
        """
        if self._blink is None or not self._blink.cameras:
            return None

        if self._camera_name:
            match = self._match_configured_name()
            if match is not None:
                return match
            log.warning("Konfigurierte Kamera %r existiert nicht. Vorhanden: %s",
                        self._camera_name, sorted(self._blink.cameras))

        doorbells = [name for name, cam in self._blink.cameras.items()
                     if str(getattr(cam, "camera_type", "")).lower() == DOORBELL_TYPE]
        if len(doorbells) == 1:
            return doorbells[0]
        if len(doorbells) > 1:
            log.warning("Mehrere Tuerklingel-Kameras gefunden (%s). Bitte BLINK_CAMERA_NAME setzen.",
                        sorted(doorbells))
            return None

        if len(self._blink.cameras) == 1:
            return next(iter(self._blink.cameras))

        log.warning("Mehrere Kameras (%s), aber keine vom Typ '%s'. Ohne BLINK_CAMERA_NAME "
                    "wird keine ausgewertet - bitte die Tuerkamera explizit konfigurieren.",
                    sorted(self._blink.cameras), DOORBELL_TYPE)
        return None

    def _match_configured_name(self) -> str | None:
        """Exakter Treffer, sonst ein Treffer ohne Ruecksicht auf Rand-Leerzeichen.
        Blink-Kameranamen enthalten in der Praxis gern ein angehaengtes Leerzeichen."""
        if self._camera_name in self._blink.cameras:
            return self._camera_name
        wanted = self._camera_name.strip()
        for name in self._blink.cameras:
            if name.strip() == wanted:
                return name
        return None

    async def fetch_new_clips(self, is_new, download_dir: str) -> list[tuple[str, str, datetime.datetime]]:
        """Returns [(clip_id, local_path, recorded_at)] for new clips of the door camera,
        newest first. is_new: Callable[[str], bool] - dedupe check of the caller.

        At most MAX_CLIPS_PER_POLL per call: a backlog is worked off in small
        batches, so a clip recorded meanwhile is still analysed right away."""
        results: list[tuple[str, str, datetime.datetime]] = []
        if self._blink is None:
            return results
        camera = self.camera_name()
        if camera is None:
            # Lieber gar nichts auswerten als die falsche Kamera: ohne eindeutige
            # Tuerkamera duerfen keine Clips (z. B. einer Innenraumkamera) durch
            # die Gesichtserkennung laufen und die Haustuer ausloesen.
            log.warning("Keine eindeutige Tuerkamera bestimmbar - es werden keine Clips ausgewertet.")
            return results
        # Bewusst ueber ALLE Sync-Module: die Tuerkamera wird hier ueber ihren
        # Namen bestimmt (camera_name()), nicht ueber eine camera_id.
        for sync in self._blink.sync.values():
            for item in await _manifest_newest_first(sync):
                clip_id = str(item.id)
                if item.name != camera:
                    continue
                if not is_new(clip_id):
                    continue
                path = str(Path(download_dir) / f"clip-{clip_id}.mp4")
                await item.prepare_download(self._blink)
                if not await item.download_video(self._blink, path):
                    log.warning("Clip %s konnte nicht heruntergeladen werden", clip_id)
                    continue
                results.append((clip_id, path, _recorded_at(item)))
                if len(results) >= MAX_CLIPS_PER_POLL:
                    return results
        return results

    # ==================== Kamera-Dashboard ====================

    def _require_login(self):
        if not self.logged_in:
            raise BlinkNotLoggedInError("Nicht bei Blink angemeldet.")
        return self._blink

    def _require_camera(self, camera_id: str):
        """Loest die camera_id auf oder wirft - der immer gleiche Einstieg der
        Dashboard-Methoden. Liefert AUCH das Sync-Modul der Kamera: alles
        Weitere muss gegen genau dieses eine laufen, sonst waere die Aufloesung
        ueber die stabile camera_id gleich wieder ausgehebelt (zwei Standorte in
        einem Konto duerfen gleichnamige Kameras haben)."""
        blink = self._require_login()
        found = _find_in_syncs(blink.sync, camera_id)
        if found is None:
            raise KeyError(f"Kamera {camera_id} nicht gefunden")
        name, cam, sync = found
        return blink, name, cam, sync

    async def list_cameras(self, force: bool = False) -> list[dict]:
        """Alle Kameras aller Sync-Module (auch Minis/Owls - BlinkOwl erbt von
        BlinkSyncModule und taucht in blink.sync auf).

        force=True ist nach einem Schaltbefehl PFLICHT und keine Optimierung:
        async_arm() setzt cam.arm nicht lokal (camera.py:134), der Wert kommt
        erst mit dem naechsten Refresh - und ein refresh() ohne force ist ueber
        refresh_rate (30 s) gedrosselt und tut dann schlicht nichts. Ohne force
        antwortete die Liste direkt nach dem Schalten mit dem ALTEN Zustand, und
        die Anzeige wuerde sich auf einen Klick hin scheinbar nicht ruehren.
        """
        blink = self._require_login()
        await blink.refresh(force=force)
        result: list[dict] = []
        for sync_name, sync in blink.sync.items():
            for cam_name, cam in sync.cameras.items():
                result.append(_camera_summary(cam_name, cam, sync_name, bool(sync.arm)))
        return result

    async def set_camera_armed(self, camera_id: str, armed: bool) -> None:
        _, _, cam, _ = self._require_camera(camera_id)
        await cam.async_arm(armed)

    async def set_sync_armed(self, sync_name: str, armed: bool) -> None:
        blink = self._require_login()
        if sync_name not in blink.sync:  # CaseInsensitiveDict
            raise KeyError(f"Sync-Modul {sync_name} nicht gefunden")
        await blink.sync[sync_name].async_arm(armed)

    async def snapshot(self, camera_id: str) -> bytes:
        """Loest ein neues Standbild aus und wartet, bis es wirklich da ist.

        snap_picture() weist die Kamera nur an, ein Bild zu machen; das Hochladen
        dauert Sekunden. blinkpy laedt das Bild neu, sobald sich cam.thumbnail
        (die Bild-URL) aendert (camera.py:415) - genau daran erkennen wir ein
        FRISCHES Bild. Ohne diese Warteschleife lieferte der Schnappschuss-Knopf
        stillschweigend das alte Bild zurueck, und niemand saehe den Unterschied.
        """
        blink, _, cam, _ = self._require_camera(camera_id)
        previous_url = cam.thumbnail
        await cam.snap_picture()
        for _ in range(SNAPSHOT_MAX_POLLS):
            await asyncio.sleep(SNAPSHOT_POLL_SECONDS)
            await blink.refresh(force=True)
            if cam.thumbnail != previous_url and cam.image_from_cache:
                return cam.image_from_cache
        # Zeitbudget aufgebraucht: lieber ein ehrlicher Fehler als das alte Bild
        # als "neuer Schnappschuss" auszugeben.
        raise TimeoutError("Blink hat kein neues Standbild geliefert")

    async def thumbnail(self, camera_id: str) -> bytes:
        blink, _, cam, _ = self._require_camera(camera_id)
        image = cam.image_from_cache
        if not image:
            await blink.refresh(force=True)
            image = cam.image_from_cache
        if not image:
            raise RuntimeError("Kein Standbild verfuegbar")
        return image

    async def list_clips(self, camera_id: str) -> list[dict]:
        """Clips der Kamera aus dem Local-Storage-Manifest, neueste zuerst.
        WICHTIG: liest nur - der Dedupe-Store des Erkennungs-Pollers bleibt unberuehrt."""
        _, cam_name, _, sync = self._require_camera(camera_id)
        return [_clip_summary(item) for item in await _manifest_newest_first(sync)
                if item.name == cam_name]

    async def fetch_clip(self, camera_id: str, clip_id: str, cache_dir: str) -> str:
        """Laedt einen Clip in den Cache (einmal pro clip_id) und liefert den Pfad.

        Der Cache waechst unbegrenzt - es gibt bewusst KEIN Aufraeumen in dieser
        Ausbaustufe (wie bei tractive_position und zigbee_measurement). Anders als
        dort sind das echte Videodateien: wird das Dashboard viel genutzt, ist das
        hier die erste Stelle zum Nachziehen.
        """
        blink, cam_name, _, sync = self._require_camera(camera_id)
        target = Path(cache_dir) / f"clip-{clip_id}.mp4"
        if target.exists():
            return str(target)
        for item in await _manifest_newest_first(sync):
            if str(item.id) == clip_id and item.name == cam_name:
                target.parent.mkdir(parents=True, exist_ok=True)
                await item.prepare_download(blink)
                if not await item.download_video(blink, str(target)):
                    raise RuntimeError(f"Clip {clip_id} konnte nicht geladen werden")
                return str(target)
        raise KeyError(f"Clip {clip_id} nicht gefunden")

    async def manifest_snapshot(self) -> list[dict]:
        """Manifest-Metadaten ALLER Kameras, neueste zuerst - Datenquelle des
        Bewegungs-Waechters.

        Liest ausschliesslich Metadaten: kein prepare_download/download_video und
        kein Kontakt zum Dedupe-Store der Gesichtserkennung. Beides waere ein
        Eingriff in den Pfad, an dem der Auto-Unlock haengt - ein hier
        heruntergeladener Clip koennte dort als "schon gesehen" fehlen.

        Die Kamera wird ueber ihre stabile camera_id ausgewiesen; das Manifest
        kennt nur Namen. Ein Clip einer Kamera, die im Sync-Modul nicht (mehr)
        existiert, wird verworfen statt geraten - eine falsche Zuordnung wuerde
        eine Bewegung der falschen Kamera melden.

        Die Reihenfolge ist NUR je Sync-Modul absteigend, modulweit nicht global.
        Der Waechter fuehrt Hochwassermarken je Kamera, fuer ihn ist das
        gleichgueltig; wer hier je eine globale Ordnung braucht, muss sortieren.
        """
        blink = self._require_login()
        snapshot: list[dict] = []
        for sync in blink.sync.values():
            names_to_ids = {name: str(cam.camera_id) for name, cam in sync.cameras.items()}
            for item in await _manifest_newest_first(sync):
                camera_id = names_to_ids.get(item.name)
                if camera_id is None:
                    continue
                snapshot.append({
                    "cameraId": camera_id,
                    "cameraName": item.name,
                    "clipId": str(item.id),
                    "createdAt": item.created_at.isoformat(),
                })
        return snapshot

    def doorbells(self) -> list[dict]:
        """All doorbell cameras of the account; empty while not logged in."""
        if not self.logged_in:
            return []
        return [{"cameraId": str(cam.camera_id), "name": name}
                for sync in self._blink.sync.values()
                for name, cam in sync.cameras.items()
                if getattr(cam, "camera_type", "") == DOORBELL_TYPE]

    def push_client_id(self) -> str | None:
        """Blink's id of this login; push messages go to one login, not to the account.
        European accounts report a hardware UUID here, see _numeric_client_id."""
        client_id = self._blink.auth.client_id if self.logged_in else None
        return str(client_id) if client_id else None

    async def register_push_token(self, token: str) -> None:
        """Attaches a push token to the current Blink login, as the phone app does."""
        client_id = await self._numeric_client_id()
        await self._post_as_client(f"/clients/{client_id}/update",
                                   {**PUSH_CLIENT, "notification_key": token}, client_id)

    async def acknowledge_push(self, transaction_id: str) -> None:
        await self._post_as_client(
            "/api/v2/notification",
            {"transaction_id": transaction_id, "status": "RECEIVED"},
            await self._numeric_client_id())

    async def _numeric_client_id(self) -> str:
        """The number Blink knows this login by. On European accounts the Client-Id header,
        which blinkpy keeps, is a hardware UUID and /clients/{uuid}/update answers 404;
        the account info carries the number."""
        blink = self._require_login()
        reported = self.push_client_id()
        if reported is None:
            raise RuntimeError("Blink gave no client id for this login")
        if _is_client_number(reported):
            return reported
        if self._client_number is not None and self._client_number[0] == reported:
            return self._client_number[1]
        response = await blink.auth.query(
            url=f"{blink.urls.base_url}/api/v2/users/info",
            headers=dict(blink.auth.header), reqtype="get", json_resp=False)
        if response is None or response.status != 200:
            status = "no answer" if response is None else f"HTTP {response.status}"
            raise RuntimeError(f"Blink rejected users/info: {status}")
        info = await response.json(content_type=None)
        number = str(info.get("client_id", ""))
        if str(info.get("account_id")) != str(blink.account_id) or not _is_client_number(number):
            raise RuntimeError("Blink's account info has no client id for this login")
        self._client_number = (reported, number)
        return number

    async def _post_as_client(self, path: str, body: dict, client_id: str) -> None:
        blink = self._require_login()
        response = await blink.auth.query(
            url=f"{blink.urls.base_url}{path}", data=json.dumps(body), reqtype="post",
            headers={**blink.auth.header, "Client-Id": client_id}, json_resp=False)
        if response is None or response.status >= 300:
            status = "no answer" if response is None else f"HTTP {response.status}"
            raise RuntimeError(f"Blink rejected {path.rsplit('/', 1)[-1]}: {status}")

    async def open_livestream(self, camera_id: str):
        """Asks Blink for a live view (blinkpy's BlinkLiveStream, not yet connected)."""
        _, _, cam, _ = self._require_camera(camera_id)
        try:
            return await cam.init_livestream()
        except (KeyError, TypeError) as ex:
            # Without a "server" in the answer Blink refused, e.g. because the camera is busy.
            raise RuntimeError("Blink did not offer a live view") from ex

    def _save_session(self) -> None:
        """Persists the active session. Also blinkpy's callback after every token refresh:
        without it a restart would start with an outdated refresh token."""
        if self._blink is None or self._pending_2fa:
            return
        try:
            self._write_session(self._blink.auth)
        except OSError as ex:
            log.warning("Blink session could not be saved: %s", ex)

    def _write_session(self, auth) -> None:
        """Writes the session WITHOUT credentials (see SECRET_KEYS), atomically."""
        safe = {k: v for k, v in auth.login_attributes.items() if k not in SECRET_KEYS}
        self._creds.parent.mkdir(parents=True, exist_ok=True)
        temp = self._creds.with_suffix(".tmp")
        temp.write_text(json.dumps(safe), encoding="utf-8")
        temp.replace(self._creds)

    async def close(self) -> None:
        self._blink = None
        self._pending_2fa = False
        if self._session is not None:
            await self._session.close()
            self._session = None
