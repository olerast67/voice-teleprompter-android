import asyncio

import pytest
from aiohttp import web
from aiohttp.test_utils import TestServer

from suflyor_inbox.telegram import Telegram, TelegramError

TOKEN = "123456:TEST"


def make_app(state):
    async def method(request):
        assert request.match_info["token"] == TOKEN
        name = request.match_info["method"]
        state.setdefault("calls", []).append(name)
        if name == "sendDocument":
            assert request.content_type == "multipart/form-data"
            reader = await request.multipart()
            chat = await reader.next()
            assert chat.name == "chat_id"
            target = await chat.text()
            document = await reader.next()
            state.setdefault("uploads", []).append((target, document.filename, bytes(await document.read())))
            assert await reader.next() is None
            if state.get("throttle"):
                state["throttle"] -= 1
                return web.json_response({"ok": False, "parameters": {"retry_after": 0}}, status=429)
        if name == "sendMessage" and state.get("throttle"):
            state["throttle"] -= 1
            return web.json_response({"ok": False, "error_code": 429, "parameters": {"retry_after": 0}}, status=429)
        if name == "getFile":
            body = await request.json()
            size = 20 if body["file_id"] == "small" else 10 ** 9
            return web.json_response({"ok": True, "result": {"file_path": "docs/a.txt", "file_size": size}})
        if name == "bad":
            return web.json_response({"ok": False, "error_code": 400, "description": "Bad Request: nope"}, status=400)
        return web.json_response({"ok": True, "result": {"message_id": 1}})

    async def file(request):
        return web.Response(body=b"x" * state.get("file_size", 20))

    app = web.Application()
    app.add_routes([web.post("/bot{token}/{method}", method), web.get("/file/bot{token}/{path:.*}", file)])
    return app


def run(state, scenario):
    async def body():
        server = TestServer(make_app(state))
        await server.start_server()
        tg = Telegram(TOKEN, str(server.make_url("")))
        await tg.start()
        try:
            await scenario(tg)
        finally:
            await tg.close()
            await server.close()
    asyncio.run(body())


def test_script_upload_survives_retry():
    state = {"throttle": 1}
    body = ("Первая строка\nВторая строка\n" * 400).encode()

    async def scenario(tg):
        assert await tg.call("sendDocument", chat_id=123, document=body) == {"message_id": 1}
        assert state["uploads"] == [("123", "script.txt", body)] * 2
    run(state, scenario)


def test_call_retries_after_429():
    state = {"throttle": 1}

    async def scenario(tg):
        assert await tg.call("sendMessage", chat_id=1, text="a") == {"message_id": 1}
        assert state["calls"] == ["sendMessage", "sendMessage"]
    run(state, scenario)


def test_error_and_quiet():
    async def scenario(tg):
        with pytest.raises(TelegramError) as e:
            await tg.call("bad")
        assert "nope" in str(e.value) and TOKEN not in str(e.value)
        assert await tg.quiet("bad") is None
    run({}, scenario)


def test_download_limits():
    state = {"file_size": 20}

    async def scenario(tg):
        assert await tg.download("small", 100) == b"x" * 20
        with pytest.raises(TelegramError):
            await tg.download("huge", 100)
        state["file_size"] = 500  # the file is bigger than getFile said
        with pytest.raises(TelegramError):
            await tg.download("small", 100)
    run(state, scenario)
