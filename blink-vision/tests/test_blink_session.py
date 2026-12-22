"""Tests fuer die Session-Persistenz des Blink-Clients.

Sicherheitskritisch: blinkpys eigenes ``blink.save()`` wuerde ``username`` UND
``password`` im Klartext ins Volume schreiben (``Auth.login_attributes`` liefert
das komplette data-Dict). ``BlinkClient._save_session()`` filtert beide ueber
SECRET_KEYS heraus. Faellt dieser Filter weg, liegen die Zugangsdaten auf der
Platte - genau das sichern diese Tests ab.
"""
import asyncio
import json

from app import blink_client
from app.blink_client import SECRET_KEYS, BlinkClient

USERNAME = "bewohner@example.invalid"
PASSWORD = "sehr-geheimes-blink-passwort"

LOGIN_ATTRIBUTES = {
    "username": USERNAME,
    "password": PASSWORD,
    "token": "auth-token-xyz",
    "host": "rest-prde.immedia-semi.com",
    "region_id": "prde",
    "account_id": 4711,
    "client_id": 1234,
    "device_id": "blink-vision",
}


class _FakeAuth:
    """Minimaler Ersatz fuer blinkpy.auth.Auth - nur login_attributes wird genutzt."""

    def __init__(self, attributes: dict):
        self.login_attributes = attributes


class _FakeBlink:
    def __init__(self, attributes: dict):
        self.auth = _FakeAuth(attributes)


def _client(tmp_path, attributes: dict | None = None) -> BlinkClient:
    client = BlinkClient(data_dir=str(tmp_path / "data"), camera_name="Haustuer")
    client._blink = _FakeBlink(dict(LOGIN_ATTRIBUTES if attributes is None else attributes))
    return client


def _session_file(tmp_path):
    return tmp_path / "data" / "blink-session.json"


def test_secret_keys_cover_username_and_password():
    assert set(SECRET_KEYS) == {"username", "password"}


def test_saved_file_contains_no_credentials_as_raw_text(tmp_path):
    """Rohtext-Pruefung: faengt auch Zugangsdaten, die (etwa nach einem Umbau auf
    verschachtelte Strukturen) in einem ANDEREN Feld landen und einer reinen
    Schluessel-Pruefung entgehen wuerden."""
    client = _client(tmp_path)

    client._save_session()

    raw = _session_file(tmp_path).read_text(encoding="utf-8")
    assert PASSWORD not in raw
    assert USERNAME not in raw
    assert "password" not in raw
    assert "username" not in raw


def test_saved_file_keeps_all_non_secret_fields(tmp_path):
    client = _client(tmp_path)

    client._save_session()

    saved = json.loads(_session_file(tmp_path).read_text(encoding="utf-8"))
    assert saved == {k: v for k, v in LOGIN_ATTRIBUTES.items() if k not in ("username", "password")}
    assert "username" not in saved
    assert "password" not in saved
    assert saved["token"] == "auth-token-xyz"
    assert saved["region_id"] == "prde"


def test_session_is_written_when_data_dir_does_not_exist_yet(tmp_path):
    """data_dir existiert beim ersten Login noch nicht (frisches Volume)."""
    client = _client(tmp_path)
    assert not (tmp_path / "data").exists()

    client._save_session()

    assert _session_file(tmp_path).exists()


def test_without_active_login_nothing_is_written(tmp_path):
    client = BlinkClient(data_dir=str(tmp_path / "data"), camera_name="Haustuer")

    client._save_session()

    assert not _session_file(tmp_path).exists()


def test_saved_session_can_be_restored_as_auth_dict(tmp_path):
    """Die gefilterte Datei muss weiterhin ein gueltiges Auth-data-Dict sein -
    sonst waere die Session nach einem Neustart wertlos."""
    client = _client(tmp_path)

    client._save_session()

    restored = json.loads(_session_file(tmp_path).read_text(encoding="utf-8"))
    assert isinstance(restored, dict)
    assert restored["account_id"] == 4711
    assert restored["client_id"] == 1234


# --- restore after a restart ---


class _RestoreAuth(_FakeAuth):
    def __init__(self, data, no_prompt=False, session=None, callback=None):
        super().__init__(data)
        self.refresh_token = data.get("refresh_token")
        self.callback = callback

    @property
    def login_attributes(self):
        return {**self._attributes, "refresh_token": self.refresh_token}

    @login_attributes.setter
    def login_attributes(self, value):
        self._attributes = value


def _patch_blink(monkeypatch, start):
    """Replaces blinkpy; `start(blink)` plays the role of Blink.start()."""

    class _Session:
        closed = False

        async def close(self):
            self.closed = True

    class _RestoreBlink:
        def __init__(self, session=None):
            self.cameras = {}

        async def start(self):
            return await start(self)

    monkeypatch.setattr(blink_client, "ClientSession", _Session)
    monkeypatch.setattr(blink_client, "Blink", _RestoreBlink)
    monkeypatch.setattr(blink_client, "Auth", _RestoreAuth)


def _stored_client(tmp_path) -> BlinkClient:
    _session_file(tmp_path).parent.mkdir(parents=True)
    _session_file(tmp_path).write_text(json.dumps({"refresh_token": "old"}), encoding="utf-8")
    return BlinkClient(data_dir=str(tmp_path / "data"), camera_name="")


def _stored_refresh_token(tmp_path) -> str:
    return json.loads(_session_file(tmp_path).read_text(encoding="utf-8"))["refresh_token"]


def test_restore_saves_the_refreshed_token(tmp_path, monkeypatch):
    async def start(blink):
        blink.auth.refresh_token = "new"
        return True

    _patch_blink(monkeypatch, start)
    client = _stored_client(tmp_path)

    assert asyncio.run(client.try_restore_session())
    assert client.logged_in
    assert _stored_refresh_token(tmp_path) == "new"


def test_token_refreshed_during_operation_is_saved(tmp_path, monkeypatch):
    async def start(blink):
        return True

    _patch_blink(monkeypatch, start)
    client = _stored_client(tmp_path)
    asyncio.run(client.try_restore_session())

    client._blink.auth.refresh_token = "rotated"
    client._blink.auth.callback()

    assert _stored_refresh_token(tmp_path) == "rotated"


def test_refreshed_token_survives_a_start_that_fails_afterwards(tmp_path, monkeypatch):
    async def start(blink):
        blink.auth.refresh_token = "new"
        raise RuntimeError("homescreen not reachable")

    _patch_blink(monkeypatch, start)
    client = _stored_client(tmp_path)

    assert not asyncio.run(client.try_restore_session())
    assert not client.logged_in
    assert _stored_refresh_token(tmp_path) == "new"


def test_answer_without_refresh_token_keeps_the_stored_one(tmp_path, monkeypatch):
    async def start(blink):
        blink.auth.refresh_token = None
        return True

    _patch_blink(monkeypatch, start)
    client = _stored_client(tmp_path)

    assert asyncio.run(client.try_restore_session())
    assert _stored_refresh_token(tmp_path) == "old"


def test_manual_login_during_restore_wins(tmp_path, monkeypatch):
    client = _stored_client(tmp_path)
    manual = _FakeBlink(dict(LOGIN_ATTRIBUTES))

    async def start(blink):
        client._blink = manual
        blink.auth.refresh_token = "new"
        return True

    _patch_blink(monkeypatch, start)

    assert not asyncio.run(client.try_restore_session())
    assert client._blink is manual
    assert _stored_refresh_token(tmp_path) == "old"


def test_restore_is_retried_until_it_succeeds(tmp_path, monkeypatch):
    results = [False, False, True]

    async def start(blink):
        return results.pop(0)

    _patch_blink(monkeypatch, start)
    monkeypatch.setattr(blink_client, "RESTORE_RETRY_DELAYS_SECONDS", (0, 0, 0))
    client = _stored_client(tmp_path)

    asyncio.run(client.restore_session_with_retries())

    assert client.logged_in
    assert results == []


def test_restore_gives_up_after_the_last_delay(tmp_path, monkeypatch):
    attempts = []

    async def start(blink):
        attempts.append(1)
        return False

    _patch_blink(monkeypatch, start)
    monkeypatch.setattr(blink_client, "RESTORE_RETRY_DELAYS_SECONDS", (0, 0))
    client = _stored_client(tmp_path)

    asyncio.run(client.restore_session_with_retries())

    assert len(attempts) == 3
    assert not client.logged_in
