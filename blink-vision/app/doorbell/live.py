"""Live video of a camera as fragmented MP4 that a browser can play while it arrives.

Blink sends H.264 in an MPEG transport stream inside its own framing. ffmpeg only
repackages it (no re-encoding, so hardly any CPU). No sound: the dialog starts muted.
"""
import asyncio
import contextlib
import logging
from collections.abc import AsyncIterator

from fastapi import APIRouter, HTTPException
from fastapi.responses import StreamingResponse

from app.blink_client import BlinkNotLoggedInError
from app.doorbell.errors import LiveBusyError

log = logging.getLogger(__name__)

FIRST_VIDEO_TIMEOUT_SECONDS = 25
CHUNK_BYTES = 32 * 1024
HEADER_BYTES = 9
MAX_PACKET_BYTES = 4 * 1024 * 1024
VIDEO_PACKET = 0x00
TRANSPORT_STREAM_SYNC = 0x47

# Without "nobuffer": it drops what was read for probing, i.e. the first key frame.
FFMPEG = (
    "ffmpeg", "-hide_banner", "-loglevel", "error",
    "-fflags", "+genpts", "-analyzeduration", "1000000", "-probesize", "200000",
    "-f", "mpegts", "-i", "pipe:0",
    "-map", "0:v:0", "-an", "-c:v", "copy",
    "-movflags", "+empty_moov+default_base_moof+frag_every_frame", "-flush_packets", "1",
    "-f", "mp4", "pipe:1",
)


async def copy_video(reader: asyncio.StreamReader, sink) -> None:
    """Unwraps Blink's framing and passes only the video packets on.

    blinkpy has the same loop, but reads with read(n), which may return less than a whole
    packet and then ends the stream; readexactly waits for the rest.
    """
    while True:
        try:
            header = await reader.readexactly(HEADER_BYTES)
            length = int.from_bytes(header[5:9], "big")
            if length > MAX_PACKET_BYTES:
                raise ValueError(f"Oversized live video packet: {length}")
            payload = await reader.readexactly(length)
        except asyncio.IncompleteReadError:
            return
        if header[0] == VIDEO_PACKET and payload[:1] == bytes([TRANSPORT_STREAM_SYNC]):
            sink.write(payload)
            await sink.drain()


class LiveView:
    def __init__(self, blink, max_seconds: int):
        self._blink = blink
        self._max_seconds = max_seconds
        self._active: set[str] = set()

    async def open(self, camera_id: str) -> AsyncIterator[bytes]:
        """Returns once the first video has arrived, so that a failure is still an error
        status and not an empty video."""
        if camera_id in self._active:
            raise LiveBusyError("Live view already open")
        self._active.add(camera_id)
        chunks = self._stream(camera_id)
        try:
            async with asyncio.timeout(FIRST_VIDEO_TIMEOUT_SECONDS):
                first = await anext(chunks)
        except StopAsyncIteration:
            raise RuntimeError("Blink sent no video") from None
        except BaseException:
            await chunks.aclose()
            self._active.discard(camera_id)
            raise
        return self._with_first(first, chunks)

    @staticmethod
    async def _with_first(first: bytes, chunks) -> AsyncIterator[bytes]:
        try:
            yield first
            async for chunk in chunks:
                yield chunk
        finally:
            await chunks.aclose()

    async def _stream(self, camera_id: str) -> AsyncIterator[bytes]:
        source = process = feeder = None
        try:
            source = await self._blink.open_livestream(camera_id)
            await source.auth()
            process = await asyncio.create_subprocess_exec(
                *FFMPEG, stdin=asyncio.subprocess.PIPE, stdout=asyncio.subprocess.PIPE)
            feeder = asyncio.create_task(self._feed(source, process.stdin))
            while chunk := await process.stdout.read(CHUNK_BYTES):
                yield chunk
        finally:
            await self._cleanup(source, process, feeder)
            self._active.discard(camera_id)

    async def _feed(self, source, sink) -> None:
        """Runs until Blink ends the stream, ffmpeg goes away or the time is up. poll()
        tells Blink that the view is over, therefore it always gets to run its end."""
        tasks = [asyncio.create_task(copy_video(source.target_reader, sink)),
                 asyncio.create_task(source.send()),
                 asyncio.create_task(source.poll())]
        try:
            await asyncio.wait(tasks, timeout=self._max_seconds,
                               return_when=asyncio.FIRST_COMPLETED)
        finally:
            for task in tasks:
                task.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)
            with contextlib.suppress(OSError, RuntimeError):
                sink.close()

    @staticmethod
    async def _cleanup(source, process, feeder) -> None:
        if feeder is not None:
            feeder.cancel()
            await asyncio.gather(feeder, return_exceptions=True)
        if source is not None:
            source.stop()
        if process is not None:
            if process.returncode is None:
                with contextlib.suppress(ProcessLookupError):
                    process.kill()
            await process.wait()


def build_router(live: LiveView) -> APIRouter:
    router = APIRouter()

    @router.get("/cameras/{camera_id}/live")
    async def live_video(camera_id: str):
        try:
            chunks = await live.open(camera_id)
        except BlinkNotLoggedInError:
            raise HTTPException(status_code=409, detail={"error": "Nicht bei Blink angemeldet."})
        except KeyError as ex:
            raise HTTPException(status_code=404, detail={"error": str(ex)})
        except LiveBusyError:
            raise HTTPException(status_code=503, detail={
                "error": "Das Live-Bild ist schon auf einem anderen Gerät offen."})
        except Exception as ex:
            log.warning("Live view of camera %s failed: %s", camera_id, str(ex) or type(ex).__name__)
            raise HTTPException(status_code=502, detail={"error": "Kein Live-Bild von Blink."})
        return StreamingResponse(chunks, media_type="video/mp4",
                                 headers={"Cache-Control": "no-store"})

    return router
