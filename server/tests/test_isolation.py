"""Nobody gets or changes another person's scripts, and the gaps an audit found stay closed."""

import asyncio

import pytest
from aiohttp.test_utils import TestClient, TestServer
from conftest import CHAT, OTHER_CHAT

from suflyor_inbox import api as apimod
from suflyor_inbox.api import Api, client_ip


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


def button(env, data, chat, message_chat=None):
    return env.bot.handle({"update_id": 2, "callback_query": {
        "id": "q", "data": data, "from": {"id": chat},
        "message": {"message_id": 1, "chat": {"id": message_chat if message_chat is not None else chat}}}})


def test_removal_is_revision_bound_and_expires(env):
    async def scenario(c):
        device, _ = await env.linked_device(CHAT)
        await env.send("sample")
        [item] = env.store.items_of(CHAT)
        await env.bot.delivered(item, device)
        assert not env.store.request_removal(CHAT, item.origin, item.revision + 1)
        for _ in range(2):
            assert env.store.request_removal(CHAT, item.origin, item.revision)
        assert len(env.store.removals(device)) == 1
        env.clock.t += 8 * 86400
        assert not env.store.removals(device)
        env.store.sweep()
        assert not env.store.db.execute("SELECT 1 FROM removals").fetchone()
    run(env, scenario)


def test_last_missing_original(env):
    async def scenario(c):
        await env.linked_device(CHAT)
        await env.send("/last", lang="uk")
        assert not env.store.items_of(CHAT)
        assert "недоступне" in env.tg.last_text()
    run(env, scenario)


def test_remove_and_last(env, monkeypatch):
    async def scenario(c):
        device, token = await env.linked_device(CHAT)
        _, other = await env.linked_device(OTHER_CHAT)
        await env.send("original")
        [item] = env.store.items_of(CHAT)
        await env.bot.delivered(item, device)
        assert not env.store.items_of(CHAT)
        data = env.tg.calls[-1][1]["reply_markup"]["inline_keyboard"][0][0]["callback_data"]
        assert data.startswith("d:")
        await env.press(data, chat=OTHER_CHAT)
        assert not env.store.removals(device)
        await env.press(data)
        assert not (await (await c.get("/v1/inbox", headers=auth(token))).json())["items"]
        [cmd] = (await (await c.get("/v1/inbox?commands=1", headers=auth(token))).json())["items"]
        assert cmd["kind"] == "delete"
        path = "/v1/items/" + cmd["id"] + "/ack"
        await c.post(path, headers=auth(other))
        assert env.store.removals(device)
        await c.post(path, headers=auth(token))
        assert not env.store.removals(device)
        old = env.tg.quiet
        async def forward(method, **kw):
            if method == "forwardMessage":
                assert kw["from_chat_id"] == kw["chat_id"] == CHAT
                return dict(text="original", message_id=1234)
            return await old(method, **kw)
        monkeypatch.setattr(env.tg, "quiet", forward)
        await env.send("/last")
        assert env.store.items_of(CHAT)[0].text == "original"
    run(env, scenario)


def test_send_failure_does_not_report_success(env, monkeypatch):
    async def scenario(c):
        _, token = await env.linked_device(CHAT)
        async def unavailable(method, **kw):
            assert kw["chat_id"] == CHAT
            return None
        monkeypatch.setattr(env.tg, "quiet", unavailable)
        for text in ("sample", "я" * 5000):
            response = await c.post("/v1/send", headers=auth(token), json={"text": text})
            assert response.status == 502
        assert not env.store.items_of(CHAT)
    run(env, scenario)


def test_outgoing_is_bound_to_device_chat(env):
    async def scenario(c):
        _, token = await env.linked_device(CHAT)
        _, other = await env.linked_device(OTHER_CHAT)
        for key, chat in [(other, OTHER_CHAT), (token, CHAT)]:
            response = await c.post("/v1/send", headers=auth(key), json={"text": "hello", "chat_id": CHAT})
            assert response.status == 204
            assert env.tg.calls[-1][1]["chat_id"] == chat
        assert (await c.post("/v1/send", json={"text": "x"})).status == 401
        await c.post("/v1/send", headers=auth(token), json={"text": "x" * 5000})
        assert env.tg.calls[-1][0] == "sendDocument"
        assert (await c.post("/v1/send", headers=auth(token), json={"text": "x" * 400001})).status == 413
    run(env, scenario)


def test_another_chat_sees_and_confirms_nothing_through_the_api(env):
    async def scenario(c):
        await env.linked_device(CHAT)
        _, stranger = await env.linked_device(OTHER_CHAT, model="Stranger")
        await env.send("секрет")
        [item] = env.store.items_of(CHAT)
        assert (await c.get(f"/v1/items/{item.id}", headers=auth(stranger))).status == 404
        assert (await c.post(f"/v1/items/{item.id}/ack", headers=auth(stranger))).status == 204
        assert env.store.delivered_to(item.id) == []
        assert (await (await c.get("/v1/inbox", headers=auth(stranger))).json())["items"] == []
    run(env, scenario)


def test_another_chat_cannot_use_the_buttons_edits_or_rename_prompts(env):
    async def body():
        victim, _ = await env.linked_device(CHAT)
        await env.linked_device(OTHER_CHAT, model="Stranger")
        await env.send("секрет")
        [item] = env.store.items_of(CHAT)
        for kind in "crs":
            await button(env, f"{kind}:{item.id}", OTHER_CHAT)
        await button(env, f"u:{victim.id}", OTHER_CHAT)
        await button(env, f"c:{item.id}", OTHER_CHAT, message_chat=-100123)  # the keyboard forwarded to a group
        assert env.store.item(item.id).title == item.title and env.store.device(victim.id) is not None
        await env.bot.handle({"update_id": 3, "edited_message": {
            "message_id": item.parts[0][0], "text": "подмена", "chat": {"id": OTHER_CHAT, "type": "private"},
            "from": {"id": OTHER_CHAT}}})
        assert env.store.item(item.id).text == "секрет"
        await button(env, f"r:{item.id}", CHAT)
        prompt = env.store.item(item.id).rename_prompt_id
        await env.send("взлом", chat=OTHER_CHAT, reply_to_message={"message_id": prompt})
        assert env.store.item(item.id).title == item.title
    asyncio.run(body())


def test_a_link_from_someone_else_needs_the_person_to_confirm(env):
    async def scenario(c):
        _, own = await env.linked_device(CHAT)
        stranger = await (await c.post("/v1/devices", json={"model": "Galaxy S24"})).json()
        await env.send(f"/start {stranger['link']['code']}")
        text = env.tg.last_text()
        assert "«Galaxy S24»" in text and "Уже подключены: «Galaxy S24 FE»" in text
        me = await (await c.get("/v1/devices/me", headers=auth(stranger["token"]))).json()
        assert me["linked"] is False and me["telegram"] is None
        await env.send("новый сценарий")
        assert (await c.get("/v1/inbox", headers=auth(stranger["token"]))).status == 403
    run(env, scenario)


def test_an_edit_while_the_phone_downloads_comes_as_the_next_revision(env):
    async def scenario(c):
        _, token = await env.linked_device()
        m = await env.send("старый текст")
        [item] = (await (await c.get("/v1/inbox", headers=auth(token))).json())["items"]
        assert await (await c.get(f"/v1/items/{item['id']}", headers=auth(token))).text() == "старый текст"
        await env.bot.handle({"update_id": 9, "edited_message": dict(m, text="новый текст")})
        await c.post(f"/v1/items/{item['id']}/ack", headers=auth(token))
        [next_item] = (await (await c.get("/v1/inbox", headers=auth(token))).json())["items"]
        assert next_item["origin"] == item["origin"] and next_item["revision"] == 2
        assert await (await c.get(f"/v1/items/{next_item['id']}", headers=auth(token))).text() == "новый текст"
    run(env, scenario)


def test_no_merge_once_the_phones_can_see_the_script(env):
    async def scenario(c):
        _, token = await env.linked_device()
        await env.send("а" * 3600)
        env.clock.t += 5  # settled: in the inbox now
        [item] = (await (await c.get("/v1/inbox", headers=auth(token))).json())["items"]
        await env.send("б" * 3600)
        assert len(env.store.items_of(CHAT)) == 2
        await c.post(f"/v1/items/{item['id']}/ack", headers=auth(token))
        env.clock.t += 5
        [rest] = (await (await c.get("/v1/inbox", headers=auth(token))).json())["items"]
        assert await (await c.get(f"/v1/items/{rest['id']}", headers=auth(token))).text() == "б" * 3600
    run(env, scenario)


def test_long_forwards_from_different_senders_stay_apart(env):
    async def body():
        await env.linked_device()
        await env.send("а " * 1900, forward_origin={"type": "user", "sender_user": {"id": 7}, "date": 1})
        await env.send("б " * 1900, forward_origin={"type": "user", "sender_user": {"id": 8}, "date": 2})
        assert len(env.store.items_of(CHAT)) == 2
        await env.send("в " * 1900, forward_origin={"type": "user", "sender_user": {"id": 8}, "date": 2})
        assert len(env.store.items_of(CHAT)) == 2  # the same forwarded text, cut by Telegram
    asyncio.run(body())


def test_disconnecting_the_last_phone_deletes_what_waits(env):
    async def scenario(c):
        _, token = await env.linked_device()
        await env.send("ждёт")
        assert (await c.delete("/v1/devices/me", headers=auth(token))).status == 204
        assert env.store.items_of(CHAT) == []
        assert env.store.db.execute("SELECT count(*) FROM sources WHERE chat_id = ?", (CHAT,)).fetchone()[0] == 0
    run(env, scenario)


def test_a_file_the_phone_could_not_open_is_reported(env):
    async def scenario(c):
        _, token = await env.linked_device()
        env.tg.files["F"] = b"%PDF-1.4 no text"
        await env.send(document={"file_id": "F", "file_name": "scan.pdf", "file_size": 16})
        [item] = (await (await c.get("/v1/inbox", headers=auth(token))).json())["items"]
        r = await c.post(f"/v1/items/{item['id']}/ack", headers=auth(token), json={"ok": False, "error": "no_text"})
        assert r.status == 204
        text = env.tg.sent("editMessageText")[-1]["text"]
        assert "не смог открыть" in text and "На телефоне" not in text and "нет текста" in text
        # a reason the bot doesn't know is not shown
        await env.send(document={"file_id": "F", "file_name": "b.pdf", "file_size": 16})
        [item] = (await (await c.get("/v1/inbox", headers=auth(token))).json())["items"]
        await c.post(f"/v1/items/{item['id']}/ack", headers=auth(token), json={"ok": False, "error": "<b>x</b>"})
        text = env.tg.sent("editMessageText")[-1]["text"]
        assert "не смог открыть" in text and "<b>x" not in text
    run(env, scenario)


def test_a_script_starting_with_a_slash_is_a_script(env):
    async def body():
        await env.linked_device()
        await env.send("/// Вступление\nтекст")
        [item] = env.store.items_of(CHAT)
        assert item.text.startswith("///")
    asyncio.run(body())


def test_one_phone_holds_at_most_two_long_polls(env):
    async def scenario(c):
        _, token = await env.linked_device()
        waits = [asyncio.create_task(c.get("/v1/inbox?wait=5", headers=auth(token))) for _ in range(2)]
        await asyncio.sleep(0.1)
        r = await asyncio.wait_for(c.get("/v1/inbox?wait=5", headers=auth(token)), 1)
        assert r.status == 200 and (await r.json())["items"] == []
        await env.send("сценарий")
        for w in waits:
            assert len((await (await w).json())["items"]) == 1
    run(env, scenario)


def test_one_body_per_phone_at_a_time(env):
    async def scenario(c):
        _, token = await env.linked_device()
        await env.send("текст")
        [item] = env.store.items_of(CHAT)
        api = Api(env.store, env.bot, env.notifier)
        device = env.store.device_by_token(token)
        api.sending.add(device.id)
        server = TestClient(TestServer(api.app()))
        await server.start_server()
        try:
            assert (await server.get(f"/v1/items/{item.id}", headers=auth(token))).status == 429
        finally:
            await server.close()
    run(env, scenario)


@pytest.mark.parametrize("forwarded, key", [
    ("10.0.0.1", "10.0.0.1"),
    ("1.2.3.4, 2001:db8:1:2:aaaa::1", "2001:db8:1:2::/64"),
    ("2001:db8:1:2:bbbb::9", "2001:db8:1:2::/64"),
])
def test_ipv6_addresses_share_their_64(forwarded, key):
    class Request:
        headers = {"X-Forwarded-For": forwarded}
        remote = "127.0.0.1"
    assert client_ip(Request()) == key


def test_limits_are_small_enough_for_the_service_memory():
    # three bodies of 20 MB at once stay far under MemoryMax=300M of the unit
    assert apimod.BODIES_AT_ONCE * 20 <= 100


def test_the_server_refuses_when_its_storage_or_disk_is_full(env, monkeypatch):
    """Every chat together stays under MAX_TOTAL_BYTES, and the disk keeps MIN_FREE_BYTES free."""
    from suflyor_inbox import bot as bot_module

    async def body():
        await env.linked_device()
        monkeypatch.setattr(bot_module, "MAX_TOTAL_BYTES", 40)
        await env.send("x" * 30)
        assert env.store.total_bytes() == 30
        await env.send("y" * 30)
        assert "нет места" in env.tg.sent("sendMessage")[-1]["text"]
        assert env.store.total_bytes() == 30
        monkeypatch.setattr(bot_module, "MAX_TOTAL_BYTES", 1 << 40)
        monkeypatch.setattr(env.store, "free_bytes", lambda: bot_module.MIN_FREE_BYTES + 10)
        await env.send("z" * 30)
        assert "нет места" in env.tg.sent("sendMessage")[-1]["text"]
        monkeypatch.setattr(env.store, "free_bytes", lambda: 1 << 40)
        await env.send("w" * 30)
        assert env.store.total_bytes() == 60

    asyncio.run(body())
