"""blink-vision-Sidecar: Blink-Clips -> Gesichtserkennung -> Backend-Webhook."""
import asyncio
import base64
import logging
from contextlib import asynccontextmanager, suppress

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel

from app import backend_client, config
from app.analyzer import FaceAnalyzer
from app.blink_client import BlinkClient
from app.cameras import build_router as build_camera_router
from app.doorbell.live import LiveView, build_router as build_live_router
from app.doorbell.push import DoorbellPush
from app.persons import PersonStore
from app.poller import Poller

logging.basicConfig(level=logging.INFO)
log = logging.getLogger(__name__)

BACKEND_RETRY_SECONDS = 5

blink = BlinkClient(config.DATA_DIR, config.CAMERA_NAME)
doorbell = DoorbellPush(blink, config.DATA_DIR, config.BLINK_FCM_API_KEY, backend_client.post_ring)
persons = PersonStore()
analyzer: FaceAnalyzer | None = None
poller: Poller | None = None


class LoginRequest(BaseModel):
    username: str
    password: str


class VerifyRequest(BaseModel):
    code: str


class EmbeddingRequest(BaseModel):
    imageBase64: str  # noqa: N815 - Feldname ist Teil des Backend-Vertrags


async def _load_persons_from_backend() -> None:
    """Waits until the backend answers and takes over its persons.

    A clip counts as processed after one attempt. Without this wait, every clip
    analysed while the backend is still starting (each deploy) would be lost, or
    stored as "unknown" because no person is known yet."""
    while True:
        try:
            persons.replace(await backend_client.fetch_embeddings())
            return
        except Exception as ex:
            log.warning("Backend not ready, clips are analysed later: %s", ex)
            await asyncio.sleep(BACKEND_RETRY_SECONDS)


async def _run_sidecar() -> None:
    """Hintergrund-Start: laedt Personen und Modell und pollt danach dauerhaft.

    Bewusst NICHT im Startup-Pfad: der erste FaceAnalyzer() laedt das Modell
    buffalo_s (~124 MB) und wuerde den Serverstart - und damit jeden
    Container-Healthcheck auf /health - minutenlang blockieren."""
    global analyzer, poller
    restore = asyncio.create_task(blink.restore_session_with_retries())
    try:
        analyzer = await asyncio.to_thread(FaceAnalyzer)
        poller = Poller(blink, analyzer, persons)
        await _load_persons_from_backend()
        await poller.run_forever()
    finally:
        restore.cancel()


@asynccontextmanager
async def lifespan(_: FastAPI):
    # The doorbell runs on its own: neither the model download nor a slow clip
    # may delay the moment somebody rings.
    tasks = [asyncio.create_task(_supervised_sidecar()),
             asyncio.create_task(doorbell.run_forever())]
    yield
    for task in tasks:
        task.cancel()
    for task in tasks:
        with suppress(asyncio.CancelledError):
            await task
    await blink.close()


async def _supervised_sidecar() -> None:
    """Sorgt dafuer, dass ein Absturz des Hintergrundtasks sichtbar wird, statt
    lautlos in einem nie abgefragten Task-Ergebnis zu verschwinden."""
    try:
        await _run_sidecar()
    except asyncio.CancelledError:
        raise
    except Exception:
        log.exception("Sidecar-Hintergrundtask beendet - es werden keine Clips mehr geprueft")


app = FastAPI(title="blink-vision", lifespan=lifespan)

# Kamera-Dashboard: eigene Datei, damit main.py der Gesichtserkennungs-Pfad bleibt.
app.include_router(build_camera_router(blink))
app.include_router(build_live_router(LiveView(blink, config.LIVE_MAX_SECONDS)))


def _require_analyzer() -> FaceAnalyzer:
    if analyzer is None:
        raise HTTPException(status_code=503, detail={
            "error": "Gesichtserkennung startet noch (Modell wird geladen) - bitte gleich erneut versuchen."})
    return analyzer


@app.get("/health")
async def health():
    return {"status": "ok"}


@app.get("/status")
async def status():
    return {
        "loggedIn": blink.logged_in,
        "pending2fa": blink.pending_2fa,
        "cameraFound": blink.camera_name() is not None,
        "cameraName": blink.camera_name(),
        "analyzerReady": analyzer is not None,
        "lastPollAt": poller.last_poll_at if poller else None,
        "doorbell": doorbell.status(),
    }


@app.post("/auth/login")
async def login(request: LoginRequest):
    try:
        await blink.login(request.username, request.password)
    except Exception as ex:
        raise HTTPException(status_code=502, detail={"error": f"Blink-Login fehlgeschlagen: {ex}"})
    return {"pending2fa": blink.pending_2fa}


@app.post("/auth/verify")
async def verify(request: VerifyRequest):
    try:
        await blink.verify(request.code)
    except Exception as ex:
        raise HTTPException(status_code=502, detail={"error": f"2FA fehlgeschlagen: {ex}"})
    return {"loggedIn": blink.logged_in}


@app.post("/embeddings")
async def embeddings(request: EmbeddingRequest):
    face_analyzer = _require_analyzer()
    try:
        image = base64.b64decode(request.imageBase64)
    except Exception:
        raise HTTPException(status_code=400, detail={"error": "Foto ist kein gueltiges Base64."})
    result = await asyncio.to_thread(face_analyzer.embeddings_from_image, image)
    if not result:
        return {"embedding": None, "faces": 0}
    if len(result) > 1:
        raise HTTPException(status_code=400,
                            detail={"error": "Mehrere Gesichter auf dem Referenzfoto - bitte Einzelportraet."})
    return {"embedding": [float(x) for x in result[0]], "faces": 1}


@app.put("/persons")
async def put_persons(payload: list[dict]):
    persons.replace(payload)
    return {"count": len(payload)}
