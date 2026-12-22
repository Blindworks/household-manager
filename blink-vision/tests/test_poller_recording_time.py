"""The recording time of a clip must reach the backend, not the time of the analysis."""
import asyncio
from datetime import datetime, timezone

from app import backend_client, config
from app.poller import ClipDedupe, Poller

RECORDED = datetime(2026, 12, 21, 23, 14, 8, tzinfo=timezone.utc)


class _Blink:
    def __init__(self, clip_path):
        self._clip_path = clip_path

    async def fetch_new_clips(self, is_new, data_dir):
        return [("1", str(self._clip_path), RECORDED)] if is_new("1") else []


class _Analyzer:
    def analyze_clip(self, path):
        return [[1.0, 0.0]], b"jpg", b"large"


class _Persons:
    def all(self):
        return []


def test_recording_time_is_sent_with_the_recognition(tmp_path, monkeypatch):
    monkeypatch.setattr(config, "DATA_DIR", str(tmp_path))
    sent = []

    class _Response:
        def raise_for_status(self):
            pass

    class _Client:
        def __init__(self, **kwargs):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, *args):
            return False

        async def post(self, url, json=None):
            sent.append(json)
            return _Response()

    monkeypatch.setattr(backend_client.httpx, "AsyncClient", _Client)

    asyncio.run(Poller(_Blink(tmp_path / "clip.mp4"), _Analyzer(), _Persons())._poll_once())

    assert [payload["recordedAt"] for payload in sent] == ["2026-12-21T23:14:08+00:00"]
    assert [payload["imageBase64"] for payload in sent] == ["bGFyZ2U="]


def test_dedupe_remembers_far_more_clips_than_the_stick_holds(tmp_path):
    """With the former limit of 200 the whole stick was analysed again and again."""
    dedupe = ClipDedupe(state_file=str(tmp_path / "state.json"))
    for i in range(1000):
        dedupe.mark_processed(str(i))

    assert not any(dedupe.is_new(str(i)) for i in range(1000))
