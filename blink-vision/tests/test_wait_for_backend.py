"""No clip may be analysed before the backend is up and the persons are known."""
import asyncio

from app import main


def test_persons_are_loaded_once_the_backend_answers(monkeypatch):
    answers = [ConnectionError("starting"), ConnectionError("starting"), ["person"]]
    loaded = []

    async def fetch():
        answer = answers.pop(0)
        if isinstance(answer, Exception):
            raise answer
        return answer

    monkeypatch.setattr(main.backend_client, "fetch_embeddings", fetch)
    monkeypatch.setattr(main.persons, "replace", loaded.append)
    monkeypatch.setattr(main, "BACKEND_RETRY_SECONDS", 0)

    asyncio.run(main._load_persons_from_backend())

    assert loaded == [["person"]]
    assert answers == []
