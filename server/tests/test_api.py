import asyncio
import time

from aiohttp.test_utils import TestClient, TestServer
from conftest import CHAT, OTHER_CHAT

from suflyor_inbox import api as apimod
from suflyor_inbox.api import Api


def run(env, scenario):
    async def body():
        client = TestClient(TestServer(Api(env.store, env.bot, env.notifier).app()))
        await client.start_server()
        try:
            await scenario(client)
        finally:
            await client.close()
    asyncio.run(body())


def auth(token):
    return {"Authorization": f"Bearer {token}"}


def test_create_and_link_device(env):
    async def scenario(c):
        r = await c.post("/v1/devices", json={"model": "Galaxy\nS24 FE\x00"})
        assert r.status == 201
        data = await r.json()
        token = data["token"]
        assert data["linked"] is False and data["model"] == "Galaxy S24 FE"
        assert data["link"]["url"] == f"https://t.me/suflyorbot?start={data['link']['code']}"
        assert len(data["link"]["short"]) == 6
        assert r.headers["Cache-Control"] == "no-store"

        waiting = asyncio.create_task(c.get("/v1/devices/me?wait=5", headers=auth(token)))
        await asyncio.sleep(0.1)
        await env.send(f"/start {data['link']['code']}")
        r = await waiting
        me = await r.json()
        assert me == {"linked": True, "telegram": "@olerast", "model": "Galaxy S24 FE"}
        r = await c.post("/v1/devices/me/link", headers=auth(token))
        assert r.status == 409
    run(env, scenario)


def test_auth_required(env):
    async def scenario(c):
        for path in ("/v1/devices/me", "/v1/inbox", "/v1/items/x"):
            r = await c.get(path)
            assert r.status == 401
            r = await c.get(path, headers=auth("x" * 43))
            assert r.status == 401
        r = await c.post("/v1/devices", json={})
        token = (await r.json())["token"]
        r = await c.get("/v1/inbox", headers=auth(token))
        assert r.status == 403 and (await r.json())["error"] == "not_linked"
    run(env, scenario)


def test_inbox_fetch_ack(env):
    async def scenario(c):
        device, token = await env.linked_device()
        await env.send("Мой сценарий\nтекст")
        r = await c.get("/v1/inbox", headers=auth(token))
        [item] = (await r.json())["items"]
        assert item["title"] == "Мой сценарий" and item["kind"] == "text" and item["revision"] == 1
        r = await c.get(f"/v1/items/{item['id']}", headers=auth(token))
        assert r.headers["Content-Type"].startswith("text/plain") and await r.text() == "Мой сценарий\nтекст"
        r = await c.post(f"/v1/items/{item['id']}/ack", headers=auth(token))
        assert r.status == 204
        assert env.store.item(item["id"]) is None
        assert "На телефоне: Galaxy S24 FE" in env.tg.sent("editMessageText")[-1]["text"]
        r = await c.post(f"/v1/items/{item['id']}/ack", headers=auth(token))
        assert r.status == 204
        r = await c.get("/v1/inbox", headers=auth(token))
        assert (await r.json())["items"] == []
    run(env, scenario)


def test_file_goes_out_as_octet_stream(env):
    async def scenario(c):
        _, token = await env.linked_device()
        env.tg.files["F"] = b"<html><script>x</script></html>"
        await env.send(document={"file_id": "F", "file_name": "a.html", "file_size": 30, "mime_type": "text/html"})
        [item] = (await (await c.get("/v1/inbox", headers=auth(token))).json())["items"]
        assert item["filename"] == "a.html"
        r = await c.get(f"/v1/items/{item['id']}", headers=auth(token))
        assert r.headers["Content-Type"] == "application/octet-stream"
        assert r.headers["X-Content-Type-Options"] == "nosniff"
        assert await r.read() == b"<html><script>x</script></html>"
    run(env, scenario)


def test_long_poll_wakes_on_new_script(env):
    async def scenario(c):
        _, token = await env.linked_device()
        started = time.monotonic()
        waiting = asyncio.create_task(c.get("/v1/inbox?wait=10", headers=auth(token)))
        await asyncio.sleep(0.2)
        await env.send("новый")
        items = (await (await waiting).json())["items"]
        assert len(items) == 1 and time.monotonic() - started < 3
    run(env, scenario)


def test_long_poll_times_out_empty(env):
    async def scenario(c):
        _, token = await env.linked_device()
        r = await c.get("/v1/inbox?wait=0.3", headers=auth(token))
        assert (await r.json())["items"] == []
    run(env, scenario)


def test_other_chat_items_are_invisible(env):
    async def scenario(c):
        _, token = await env.linked_device(chat=CHAT)
        _, other_token = await env.linked_device(chat=OTHER_CHAT)
        await env.send("секрет", chat=CHAT)
        [item] = env.store.items_of(CHAT)
        r = await c.get("/v1/inbox", headers=auth(other_token))
        assert (await r.json())["items"] == []
        r = await c.get(f"/v1/items/{item.id}", headers=auth(other_token))
        assert r.status == 404
        await c.post(f"/v1/items/{item.id}/ack", headers=auth(other_token))
        assert env.store.item(item.id) is not None
    run(env, scenario)


def test_unlinked_from_bot_loses_access(env):
    async def scenario(c):
        device, token = await env.linked_device()
        env.store.delete_device(device.id)
        r = await c.get("/v1/inbox", headers=auth(token))
        assert r.status == 401
    run(env, scenario)


def test_delete_device(env):
    async def scenario(c):
        device, token = await env.linked_device()
        r = await c.delete("/v1/devices/me", headers=auth(token))
        assert r.status == 204 and env.store.device(device.id) is None
    run(env, scenario)


def test_device_creation_rate_limit(env):
    async def scenario(c):
        statuses = []
        for _ in range(apimod.DEVICES_PER_IP_HOUR + 1):
            r = await c.post("/v1/devices", json={}, headers={"X-Forwarded-For": "203.0.113.5"})
            statuses.append(r.status)
        assert statuses[-1] == 429 and statuses.count(201) == apimod.DEVICES_PER_IP_HOUR
        r = await c.post("/v1/devices", json={}, headers={"X-Forwarded-For": "203.0.113.6"})
        assert r.status == 201
    run(env, scenario)


def test_body_size_limit_and_root(env):
    async def scenario(c):
        r = await c.post("/v1/devices", data=b"x" * 10000, headers={"Content-Type": "application/json"})
        assert r.status == 413
        r = await c.get("/", allow_redirects=False)
        assert r.status == 302 and "github.com" in r.headers["Location"]
    run(env, scenario)
