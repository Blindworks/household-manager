"""The doorbell press: recognising it in Blink's push messages and reporting it once."""
import asyncio
import json
import time

import pytest

from app.doorbell import push as push_module
from app.doorbell.push import DoorbellPush, find_doorbell, is_button_press
from app.doorbell.push_proto import blob, fields, frame, number, read_frame

FRONTDOOR = {"cameraId": "393180", "name": "Frontdoor"}


class _FakeBlink:
    def __init__(self, doorbells=None):
        self.logged_in = True
        self.client_id = "77"
        self.tokens = []
        self.receipts = []
        self._doorbells = [FRONTDOOR] if doorbells is None else doorbells

    def doorbells(self):
        return self._doorbells

    def push_client_id(self):
        return self.client_id

    async def register_push_token(self, token):
        self.tokens.append(token)

    async def acknowledge_push(self, transaction_id):
        self.receipts.append(transaction_id)


def _message(persistent_id="p1", sent=None, **payload):
    data = {"category": "media", "event_type": "button_press", "camera_id": 393180, **payload}
    raw = b"".join(blob(7, blob(1, key) + blob(2, str(value))) for key, value in data.items())
    raw += blob(9, persistent_id) + number(10, 5)
    raw += number(18, int((time.time() if sent is None else sent) * 1000))
    return raw


def _receiver(tmp_path, blink=None):
    rings = []

    async def on_ring(ring):
        rings.append(ring)

    return DoorbellPush(blink or _FakeBlink(), str(tmp_path), "key", on_ring), rings


def _handle(receiver, *messages):
    async def run():
        for raw in messages:
            await receiver.handle_message(fields(raw))
        await asyncio.gather(*receiver._background)

    asyncio.run(run())


def test_press_is_reported_with_the_camera(tmp_path):
    receiver, rings = _receiver(tmp_path)
    _handle(receiver, _message())
    assert [(r["cameraId"], r["cameraName"]) for r in rings] == [("393180", "Frontdoor")]
    assert receiver.status()["lastRingAt"] == rings[0]["rangAt"]


def test_payload_wrapped_as_json_is_understood(tmp_path):
    receiver, rings = _receiver(tmp_path)
    inner = json.dumps({"category": "media", "event_type": "button_press", "camera_id": 393180})
    _handle(receiver, blob(7, blob(1, "data") + blob(2, inner)) + blob(9, "p")
            + number(18, int(time.time() * 1000)))
    assert len(rings) == 1


@pytest.mark.parametrize("payload", [
    {"event_type": "pir"},
    {"event_type": "cv_motion"},
    {"category": "motion", "event_type": "cloud_motion"},
    {},
])
def test_motion_is_not_a_press(payload):
    assert not is_button_press({"category": "media", **payload})


def test_same_message_is_reported_once_even_after_a_restart(tmp_path):
    receiver, rings = _receiver(tmp_path)
    _handle(receiver, _message(), _message())
    restarted, more_rings = _receiver(tmp_path)
    _handle(restarted, _message())
    assert len(rings) == 1
    assert more_rings == []


@pytest.mark.parametrize("offset", [-121, 60])
def test_press_from_another_time_is_ignored(tmp_path, offset):
    receiver, rings = _receiver(tmp_path)
    _handle(receiver, _message(sent=time.time() + offset))
    assert rings == []


def test_unknown_camera_id_never_falls_back_to_another_doorbell():
    assert find_doorbell([FRONTDOOR], {"camera_id": 1, "camera_name": "Frontdoor"}) is None


def test_camera_is_found_by_name_or_as_the_only_doorbell():
    other = {"cameraId": "2", "name": "Garten"}
    assert find_doorbell([FRONTDOOR, other], {"camera_name": "Garten"}) == other
    assert find_doorbell([FRONTDOOR], {}) == FRONTDOOR
    assert find_doorbell([FRONTDOOR, other], {}) is None


def test_receipt_only_when_blink_asks_for_it(tmp_path):
    blink = _FakeBlink()
    receiver, _ = _receiver(tmp_path, blink)
    _handle(receiver, _message("a", unique_id="u1", return_receipt="true"),
            _message("b", unique_id="u2"))
    assert blink.receipts == ["u1"]


def test_backend_failure_is_retried(tmp_path, monkeypatch):
    calls = []

    async def on_ring(ring):
        calls.append(ring)
        if len(calls) < 3:
            raise RuntimeError("backend down")

    async def no_sleep(_):
        return None

    receiver = DoorbellPush(_FakeBlink(), str(tmp_path), "key", on_ring)
    monkeypatch.setattr(push_module.asyncio, "sleep", no_sleep)
    _handle(receiver, _message())
    assert len(calls) == 3


def test_without_key_nothing_runs(tmp_path):
    receiver = DoorbellPush(_FakeBlink(), str(tmp_path), "", None)
    asyncio.run(receiver.run_forever())
    assert receiver.status()["state"] == "not_configured"


def test_whole_connection_against_a_local_server(tmp_path, monkeypatch):
    """Login, message, acknowledgement - over a real socket, only without TLS."""
    acknowledged = []

    async def serve(reader, writer):
        assert await reader.readexactly(1) == b"\x29"
        tag, _ = await read_frame(reader)
        assert tag == 2
        writer.write(b"\x29" + frame(3, blob(1, "login")) + frame(8, _message()))
        await writer.drain()
        acknowledged.append((await read_frame(reader))[0])
        writer.close()

    class _Registration:
        def __init__(self, _session, _key, state, _save):
            self._state = state

        async def ensure(self, **_):
            self._state.update(fcm_token="token", android_id=1, security_token=2)

    async def run():
        server = await asyncio.start_server(serve, "127.0.0.1", 0)
        port = server.sockets[0].getsockname()[1]
        connect = asyncio.open_connection
        monkeypatch.setattr(push_module.asyncio, "open_connection",
                            lambda *_, **__: connect("127.0.0.1", port))
        monkeypatch.setattr(push_module, "PushRegistration", _Registration)
        task = asyncio.create_task(receiver.run_forever())
        async with asyncio.timeout(5):
            while not (rings and acknowledged):
                await asyncio.sleep(0.01)
        task.cancel()
        await asyncio.gather(task, return_exceptions=True)
        server.close()

    blink = _FakeBlink()
    receiver, rings = _receiver(tmp_path, blink)
    asyncio.run(run())
    assert blink.tokens == ["token"]
    assert acknowledged == [7]
    assert rings[0]["cameraId"] == "393180"
