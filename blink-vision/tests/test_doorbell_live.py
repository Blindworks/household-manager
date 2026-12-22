"""Live video: unwrapping Blink's framing, repackaging for the browser, cleaning up."""
import asyncio
import shutil
import subprocess

import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient

from app.blink_client import BlinkNotLoggedInError
from app.doorbell.errors import LiveBusyError
from app.doorbell.live import LiveView, build_router, copy_video

needs_ffmpeg = pytest.mark.skipif(shutil.which("ffmpeg") is None, reason="ffmpeg missing")


def _packet(payload: bytes, kind: int = 0) -> bytes:
    return bytes([kind]) + (1).to_bytes(4, "big") + len(payload).to_bytes(4, "big") + payload


class _Sink:
    def __init__(self):
        self.data = b""

    def write(self, data):
        self.data += data

    async def drain(self):
        pass


class _Source:
    """Stands in for blinkpy's BlinkLiveStream."""

    def __init__(self, video: bytes, ends: bool = True):
        self._video = video
        self._ends = ends
        self.done = False
        self.stopped = False

    async def auth(self):
        self.target_reader = asyncio.StreamReader()
        for start in range(0, len(self._video), 188 * 20):
            self.target_reader.feed_data(_packet(self._video[start:start + 188 * 20]))
        if self._ends:
            self.target_reader.feed_eof()

    async def send(self):
        await asyncio.Event().wait()

    async def poll(self):
        try:
            await asyncio.Event().wait()
        finally:
            self.done = True

    def stop(self):
        self.stopped = True


class _FakeBlink:
    def __init__(self, source=None, error=None):
        self.source, self.error = source, error

    async def open_livestream(self, _camera_id):
        if self.error:
            raise self.error
        return self.source


def _client(blink) -> TestClient:
    app = FastAPI()
    app.include_router(build_router(LiveView(blink, 5)))
    return TestClient(app)


@pytest.fixture(scope="module")
def video() -> bytes:
    return subprocess.run(
        ["ffmpeg", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc=size=320x240:rate=15",
         "-t", "3", "-c:v", "libx264", "-pix_fmt", "yuv420p", "-g", "15", "-f", "mpegts", "-"],
        capture_output=True, check=True).stdout


def test_only_video_packets_pass_and_split_reads_are_joined():
    async def run():
        reader, sink = asyncio.StreamReader(), _Sink()
        task = asyncio.create_task(copy_video(reader, sink))
        data = _packet(b"\x47abc") + _packet(b"\x47skip", kind=0x12) + _packet(b"xyz") \
            + _packet(b"") + _packet(b"\x47def")
        for byte in data:
            reader.feed_data(bytes([byte]))
            await asyncio.sleep(0)
        reader.feed_eof()
        await task
        return sink.data

    assert asyncio.run(run()) == b"\x47abc\x47def"


@needs_ffmpeg
def test_browser_gets_playable_mp4(video):
    source = _Source(video)
    response = _client(_FakeBlink(source)).get("/cameras/1/live")
    assert response.status_code == 200
    assert response.headers["content-type"] == "video/mp4"
    probe = subprocess.run(
        ["ffprobe", "-v", "error", "-count_packets", "-show_entries",
         "stream=codec_name,nb_read_packets", "-of", "csv=p=0", "-"],
        input=response.content, capture_output=True, check=True).stdout.decode()
    codec, packets = probe.strip().split(",")
    assert codec == "h264"
    assert int(packets) >= 40
    assert source.done and source.stopped


@needs_ffmpeg
def test_time_limit_ends_a_stream_that_never_stops(video):
    async def run():
        source = _Source(video, ends=False)
        live = LiveView(_FakeBlink(source), 1)
        chunks = await live.open("1")
        async with asyncio.timeout(5):
            async for _ in chunks:
                pass
        return source

    source = asyncio.run(run())
    assert source.done and source.stopped


@needs_ffmpeg
def test_second_viewer_is_refused_and_closing_frees_the_camera(video):
    async def run():
        live = LiveView(_FakeBlink(_Source(video, ends=False)), 5)
        chunks = await live.open("1")
        with pytest.raises(LiveBusyError):
            await live.open("1")
        await anext(chunks)
        await chunks.aclose()
        live._blink.source = _Source(video)
        again = await live.open("1")
        await again.aclose()

    asyncio.run(run())


@pytest.mark.parametrize("error, status", [
    (BlinkNotLoggedInError("x"), 409),
    (KeyError("x"), 404),
    (RuntimeError("busy"), 502),
])
def test_failures_are_error_codes_and_free_the_camera(error, status):
    client = _client(_FakeBlink(error=error))
    assert client.get("/cameras/1/live").status_code == status
    assert client.get("/cameras/1/live").status_code == status
