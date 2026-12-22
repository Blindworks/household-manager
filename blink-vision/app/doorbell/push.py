"""Receives Blink's push messages and reports presses of the doorbell button.

Blink's REST API has no "somebody rang" - the press only goes out as a push message to
registered phones. This receiver registers like a phone (Google FCM), attaches its push
token to the existing Blink session and keeps one outgoing TLS connection to Google.

Adapted from madmachinations/blink (MIT), see NOTICE in this folder.
"""
import asyncio
import hashlib
import json
import logging
import os
import ssl
import time
from collections.abc import Awaitable, Callable
from datetime import UTC, datetime
from pathlib import Path

import aiohttp

from app.doorbell.errors import PushError, PushLoginRejected
from app.doorbell.push_proto import (
    fields,
    frame,
    integer,
    login_request,
    number,
    read_frame,
    stream_ack,
    string,
)
from app.doorbell.push_registration import PushRegistration

log = logging.getLogger(__name__)

MCS_HOST = "mtalk.google.com"
MCS_PORT = 5228
MAX_RECENT = 200
HEARTBEAT_SECONDS = 600
HEARTBEAT_TIMEOUT = 60
REGISTRATION_SECONDS = 86400
SESSION_CHECK_SECONDS = 15
LOGIN_WAIT_SECONDS = 10

# A press older than this is not shown any more: Google delivers messages that piled up
# during an outage, and a dialog for a visitor from two hours ago would be wrong.
MAX_EVENT_AGE = 120
MAX_CLOCK_SKEW = 30

CAMERA_ID_FIELDS = ("camera_id", "device_id", "camera", "target_id")


def payload_fields(message: dict) -> dict:
    """Flattens the JSON wrappers Blink uses into one dict."""
    app = {}
    for entry in message.get(7, []):
        data = fields(entry)
        app[string(data, 1)] = string(data, 2)
    payload = {}
    for value in [
        *message.get(21, []),
        *(app.get(key) for key in ("data", "payload", "message", "notification")),
    ]:
        if not value:
            continue
        try:
            data = json.loads(value)
        except (ValueError, TypeError):
            continue
        if isinstance(data, dict):
            payload.update(data)
    payload.update(app)
    category = string(message, 5)
    if category in ("media", "motion"):
        payload.setdefault("category", category)
    return payload


def is_button_press(payload: dict) -> bool:
    """The only definition of "somebody rang". Motion uses other event types."""
    return (str(payload.get("category", "")).strip().lower() == "media"
            and str(payload.get("event_type", "")).strip().lower() == "button_press")


def sent_at(message: dict, payload: dict) -> float | None:
    """Epoch seconds of the press, None if the message carries no usable time."""
    sent = integer(message, 18) / 1000
    if sent:
        return sent
    created_at = payload.get("created_at")
    if isinstance(created_at, str):
        try:
            parsed = datetime.fromisoformat(created_at.replace("Z", "+00:00"))
        except ValueError:
            return None
        if parsed.tzinfo:
            return parsed.timestamp()
    return None


def find_doorbell(doorbells: list[dict], payload: dict) -> dict | None:
    """Matches the press to a doorbell camera; ambiguous or unknown means None.

    An id that is present but unknown never falls back to the name.
    """
    for field in CAMERA_ID_FIELDS:
        value = payload.get(field)
        if value not in (None, "") and str(value).isdigit():
            return next((d for d in doorbells if d["cameraId"] == str(value)), None)
    name = str(payload.get("camera_name") or "").strip()
    if name:
        matches = [d for d in doorbells if d["name"].strip() == name]
        return matches[0] if len(matches) == 1 else None
    return doorbells[0] if len(doorbells) == 1 else None


class DoorbellPush:
    """Keeps the push connection alive and calls on_ring for each new press."""

    def __init__(self, blink, data_dir: str, api_key: str,
                 on_ring: Callable[[dict], Awaitable[None]]):
        self._blink = blink
        self._state_file = Path(data_dir) / "blink-push.json"
        self._api_key = api_key
        self._on_ring = on_ring
        self._state = self._load()
        self._stream_id = 0
        self._interval: float = HEARTBEAT_SECONDS
        self._reader: asyncio.StreamReader | None = None
        self._writer: asyncio.StreamWriter | None = None
        self._write_lock = asyncio.Lock()
        self._heartbeat_ack = asyncio.Event()
        self._background: set[asyncio.Task] = set()
        self._associated_with: str | None = None
        self.state = "starting" if api_key else "not_configured"
        self.last_error: str | None = None
        self.last_ring_at: str | None = None
        self.last_message_at: str | None = None

    def status(self) -> dict:
        return {
            "state": self.state,
            "error": self.last_error,
            "lastRingAt": self.last_ring_at,
            "lastMessageAt": self.last_message_at,
        }

    async def run_forever(self) -> None:
        if not self._api_key:
            log.info("Doorbell detection is off: BLINK_FCM_API_KEY is not set")
            return
        failures = 0
        reset_android = False
        async with aiohttp.ClientSession() as session:
            registration = PushRegistration(session, self._api_key, self._state, self._save)
            while True:
                if not self._blink.logged_in:
                    self.state = "waiting_for_login"
                    await asyncio.sleep(LOGIN_WAIT_SECONDS)
                    continue
                connected_at = None
                try:
                    self.state = "registering"
                    await registration.ensure(reset_android=reset_android)
                    reset_android = False
                    self._associated_with = self._blink.push_client_id()
                    await self._blink.register_push_token(self._state["fcm_token"])
                    self.state = "connecting"
                    await self._connect()
                    connected_at = time.monotonic()
                    self.state, self.last_error = "connected", None
                    log.info("Doorbell detection connected")
                    # Renew the registration daily even if the socket stays healthy.
                    async with asyncio.timeout(REGISTRATION_SECONDS):
                        await self._listen()
                except asyncio.CancelledError:
                    raise
                except Exception as ex:
                    if connected_at is not None and time.monotonic() - connected_at >= 60:
                        failures = 0
                    failures += 1
                    reset_android = isinstance(ex, PushLoginRejected)
                    self.last_error = f"{self.state}: {str(ex) or type(ex).__name__}"
                    log.warning("Doorbell detection interrupted (%s)", self.last_error)
                finally:
                    await self._disconnect()
                self.state = "reconnecting"
                await asyncio.sleep(min(300, 2 ** min(failures, 8)))

    async def _connect(self) -> None:
        context = await asyncio.to_thread(ssl.create_default_context)
        async with asyncio.timeout(30):
            self._reader, self._writer = await asyncio.open_connection(
                MCS_HOST, MCS_PORT, ssl=context, server_hostname=MCS_HOST)
            await self._send(b"\x29" + frame(2, login_request(self._state)))
            if (await self._reader.readexactly(1))[0] not in (38, 41):
                raise PushError("Unsupported MCS version")
            tag, data = await read_frame(self._reader)
        if tag != 3:
            raise PushError("Missing MCS login response")
        response = fields(data)
        if response.get(3) and integer(fields(response[3][-1]), 1):
            raise PushLoginRejected("MCS login rejected")
        self._stream_id = integer(response, 5)
        self._interval = HEARTBEAT_SECONDS
        if response.get(7):
            interval = integer(fields(response[7][-1]), 3)
            if interval > 0:
                self._interval = max(1, min(HEARTBEAT_SECONDS, interval / 1000))
        self._heartbeat_ack.clear()

    async def _disconnect(self) -> None:
        writer, self._writer = self._writer, None
        if writer is None:
            return
        writer.close()
        try:
            async with asyncio.timeout(5):
                await writer.wait_closed()
        except (OSError, TimeoutError):
            pass

    async def _send(self, data: bytes) -> None:
        async with self._write_lock:
            if self._writer is None:
                raise PushError("MCS disconnected")
            self._writer.write(data)
            async with asyncio.timeout(30):
                await self._writer.drain()

    async def _listen(self) -> None:
        tasks = [asyncio.create_task(self._read()),
                 asyncio.create_task(self._heartbeat()),
                 asyncio.create_task(self._watch_session())]
        try:
            done, _ = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
            for task in done:
                task.result()
        finally:
            for task in tasks:
                task.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)

    async def _watch_session(self) -> None:
        """The token hangs on one Blink client id. A new login gets a new one."""
        while True:
            await asyncio.sleep(SESSION_CHECK_SECONDS)
            if self._blink.push_client_id() != self._associated_with:
                raise PushError("Blink session changed")

    async def _heartbeat(self) -> None:
        while True:
            await asyncio.sleep(self._interval)
            self._heartbeat_ack.clear()
            await self._send(frame(0, number(2, self._stream_id)))
            async with asyncio.timeout(HEARTBEAT_TIMEOUT):
                await self._heartbeat_ack.wait()

    async def _read(self) -> None:
        while True:
            # A half-sent frame must not keep a dead connection alive forever.
            async with asyncio.timeout(self._interval + HEARTBEAT_TIMEOUT + 30):
                tag, data = await read_frame(self._reader)
            if tag == 0:
                await self._send(frame(1, number(2, self._stream_id)))
            elif tag == 1:
                self._heartbeat_ack.set()
            elif tag in (4, 10):
                raise PushError("MCS closed the connection")
            elif tag == 8:
                message = fields(data)
                await self.handle_message(message)
                self._stream_id = max(self._stream_id, integer(message, 10))
                await self._send(frame(7, stream_ack(self._stream_id)))

    async def handle_message(self, message: dict) -> None:
        """Remembers the message first and only then reports it: after a crash a press may
        be lost, but a reconnect never shows the same press twice."""
        try:
            payload = payload_fields(message)
        except (ValueError, TypeError, UnicodeError):
            payload = {}
        self.last_message_at = datetime.now(UTC).isoformat()
        persistent_id = string(message, 9)
        identity = persistent_id or string(message, 2) or str(payload.get("unique_id") or "")
        if not identity or len(identity) > 4096:
            return
        event_id = hashlib.sha256(identity.encode()).hexdigest()
        recent = self._state.get("event_ids", [])
        if event_id in recent:
            return
        updated = {**self._state, "event_ids": [*recent, event_id][-MAX_RECENT:]}
        if persistent_id:
            updated["persistent_ids"] = [
                *self._state.get("persistent_ids", []), persistent_id][-MAX_RECENT:]
        await self._save(updated)
        self._state.update(updated)
        self._spawn(self._acknowledge(payload))

        # The event type is logged for every message: it is the only trace that tells
        # "Blink sent nothing" from "Blink sent something we do not recognise".
        log.info("Blink push: category=%r event_type=%r",
                 payload.get("category"), payload.get("event_type"))
        if not is_button_press(payload):
            return
        sent = sent_at(message, payload)
        age = None if sent is None else time.time() - sent
        if age is None or age > MAX_EVENT_AGE or age < -MAX_CLOCK_SKEW:
            log.warning("Doorbell press ignored, age %s s", age)
            return
        doorbell = find_doorbell(self._blink.doorbells(), payload)
        if doorbell is None:
            log.warning("Doorbell press ignored, no matching doorbell camera")
            return
        rang_at = datetime.fromtimestamp(sent, UTC).isoformat()
        self.last_ring_at = rang_at
        self._spawn(self._report({
            "cameraId": doorbell["cameraId"],
            "cameraName": doorbell["name"],
            "ringId": event_id,
            "rangAt": rang_at,
        }))

    def _spawn(self, coro) -> None:
        """Side calls must not delay reading; the set keeps the tasks referenced."""
        task = asyncio.create_task(coro)
        self._background.add(task)
        task.add_done_callback(self._background.discard)

    async def _report(self, ring: dict) -> None:
        for attempt in range(3):
            try:
                await self._on_ring(ring)
                return
            except Exception as ex:
                log.warning("Backend did not take the doorbell press: %s", ex)
                await asyncio.sleep(1 + attempt)

    async def _acknowledge(self, payload: dict) -> None:
        if str(payload.get("return_receipt", "")).lower() not in ("1", "true", "yes"):
            return
        if not payload.get("unique_id"):
            return
        try:
            await self._blink.acknowledge_push(str(payload["unique_id"]))
        except Exception as ex:
            log.warning("Blink push receipt failed: %s", ex)

    def _load(self) -> dict:
        try:
            state = json.loads(self._state_file.read_text(encoding="utf-8"))
            return state if isinstance(state, dict) else {}
        except FileNotFoundError:
            return {}
        except (OSError, ValueError) as ex:
            log.warning("Push registration not readable, registering anew: %s", ex)
            return {}

    async def _save(self, state: dict) -> None:
        def write() -> None:
            self._state_file.parent.mkdir(parents=True, exist_ok=True)
            temporary = self._state_file.with_suffix(".tmp")
            descriptor = os.open(temporary, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
            with os.fdopen(descriptor, "w", encoding="utf-8") as file:
                json.dump(state, file)
            temporary.replace(self._state_file)

        await asyncio.to_thread(write)
