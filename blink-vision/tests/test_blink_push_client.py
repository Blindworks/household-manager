"""Attaching the push token to the Blink login, against a local HTTP server and with
blinkpy's real Auth, so that path, method and headers are the ones really sent."""
import asyncio
import time
from types import SimpleNamespace

import pytest
from aiohttp import ClientSession, web
from blinkpy.auth import Auth

from app.blink_client import BlinkClient

HARDWARE_UUID = "0F4C1B9E-6B1B-4F0E-9C44-5B1D2A7E9F10"


def _run(tmp_path, client_id, action, info=None, info_status=200):
    """Runs the action like Blink's European region: only numeric client ids exist."""
    calls = []

    async def account_info(request):
        calls.append(("GET", request.path, request.headers["Authorization"]))
        return web.json_response(
            info or {"account_id": 99, "client_id": 456}, status=info_status)

    async def update(request):
        calls.append(("POST", request.path, request.headers["Client-Id"]))
        body = await request.json()
        known = request.match_info["client"].isdecimal() and body["notification_key"]
        return web.json_response({}, status=200 if known else 404)

    async def receipt(request):
        calls.append(("POST", request.path, request.headers["Client-Id"]))
        return web.json_response({})

    async def run():
        app = web.Application()
        app.router.add_get("/api/v2/users/info", account_info)
        app.router.add_post("/clients/{client}/update", update)
        app.router.add_post("/api/v2/notification", receipt)
        runner = web.AppRunner(app)
        await runner.setup()
        site = web.TCPSite(runner, "127.0.0.1", 0)
        await site.start()
        port = site._server.sockets[0].getsockname()[1]
        try:
            async with ClientSession() as session:
                auth = Auth({"token": "secret", "client_id": client_id, "account_id": 99,
                             "expiration_date": time.time() + 3600},
                            no_prompt=True, session=session)
                client = BlinkClient(data_dir=str(tmp_path), camera_name="")
                client._blink = SimpleNamespace(
                    auth=auth, account_id=auth.account_id, available=True,
                    urls=SimpleNamespace(base_url=f"http://127.0.0.1:{port}"))
                await action(client)
        finally:
            await runner.cleanup()

    try:
        asyncio.run(run())
    finally:
        _run.calls = calls  # readable even if the action raised
    return calls


def test_hardware_uuid_is_replaced_by_the_number_and_looked_up_once(tmp_path):
    async def action(client):
        await client.register_push_token("token")
        await client.acknowledge_push("t1")

    assert _run(tmp_path, HARDWARE_UUID, action) == [
        ("GET", "/api/v2/users/info", "Bearer secret"),
        ("POST", "/clients/456/update", "456"),
        ("POST", "/api/v2/notification", "456"),
    ]


def test_new_login_is_looked_up_again(tmp_path):
    async def action(client):
        await client.register_push_token("token")
        client._blink.auth.client_id = HARDWARE_UUID.replace("0F", "1F")
        await client.register_push_token("token")

    calls = _run(tmp_path, HARDWARE_UUID, action)
    assert [call[0] for call in calls] == ["GET", "POST", "GET", "POST"]


def test_numeric_client_id_is_used_as_it_is(tmp_path):
    calls = _run(tmp_path, "77", lambda client: client.register_push_token("token"))
    assert calls == [("POST", "/clients/77/update", "77")]


@pytest.mark.parametrize("answer", [
    {"info": {"account_id": 1, "client_id": 456}},
    {"info": {"account_id": 99, "client_id": HARDWARE_UUID}},
    {"info": {"account_id": 99}},
    {"info_status": 404},
])
def test_unusable_account_info_registers_nothing(tmp_path, answer):
    with pytest.raises(RuntimeError, match="client id|users/info: HTTP 404"):
        _run(tmp_path, HARDWARE_UUID, lambda client: client.register_push_token("token"), **answer)
    assert [call[0] for call in _run.calls] == ["GET"]
