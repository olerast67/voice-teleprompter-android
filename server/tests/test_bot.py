import asyncio

from conftest import CHAT, OTHER_CHAT

from suflyor_inbox import bot as botmod
from suflyor_inbox.bot import joiner, shorten, title_of


def run(coro):
    return asyncio.run(coro)


def test_title_and_shorten():
    assert title_of("\n\n# Видео про Astra\nтекст", "ru") == "Видео про Astra"
    assert title_of("   \n", "en") == "From Telegram"
    long = "слово " * 30
    t = shorten(long)
    assert len(t) <= 61 and t.endswith("…") and "  " not in t


def test_joiner():
    assert joiner("Конец фразы.") == "\n"
    assert joiner("посреди фразы") == " "


def test_unlinked_chat_gets_instructions_and_nothing_is_stored(env):
    async def body():
        await env.send("Мой сценарий")
        assert "подключи телефон" in env.tg.last_text()
        assert env.store.items_of(CHAT) == []
    run(body())


def test_link_by_deep_link_and_short_code(env):
    async def body():
        device, _ = env.store.create_device("Pixel 7")
        await env.send(f"/start {device.link_code}")
        # nothing is linked until the person reads the phone's name and confirms
        assert env.store.device(device.id).chat_id is None
        assert "«Pixel 7»" in env.tg.last_text() and "Уже подключены" not in env.tg.last_text()
        await env.press(env.link_button())
        linked = env.store.device(device.id)
        assert linked.chat_id == CHAT and linked.tg_name == "@olerast" and linked.link_code is None
        assert "Pixel 7" in env.tg.sent("editMessageText")[-1]["text"]

        second, _ = env.store.create_device("Tab S9")
        await env.send(f"/link {second.link_short.lower()}")
        assert "Уже подключены: «Pixel 7»" in env.tg.last_text()
        await env.press(env.link_button())
        assert env.store.device(second.id).chat_id == CHAT
        assert len(env.store.devices_of(CHAT)) == 2
    run(body())


def test_link_can_be_declined_and_a_stranger_link_needs_a_tap(env):
    async def body():
        await env.linked_device()
        # someone sends the victim a link to their own phone: one /start links nothing
        stranger, stranger_token = env.store.create_device("Galaxy S24")
        await env.send(f"/start {stranger.link_code}")
        assert env.store.device(stranger.id).chat_id is None
        await env.press("n:")
        assert env.store.device(stranger.id).chat_id is None
        assert env.tg.sent("editMessageText")[-1]["text"] == "Не подключаю."
        # a forged button from another chat can't link a phone into this one
        await env.press(f"l:{stranger.link_code}", chat=OTHER_CHAT)
        assert env.store.device(stranger.id).chat_id == OTHER_CHAT
        assert len(env.store.devices_of(CHAT)) == 1
    run(body())


def test_link_code_is_single_use_and_expires(env):
    async def body():
        device, _ = env.store.create_device("Pixel")
        code = device.link_code
        env.clock.t += 601
        await env.send(f"/start {code}")
        assert env.store.device(device.id).chat_id is None
        assert "не подошёл" in env.tg.last_text()

        device = env.store.new_link_code(device.id)
        await env.link(device.link_code)
        await env.send(f"/start {device.link_code}", chat=OTHER_CHAT)
        assert "не подошёл" in env.tg.last_text()
        await env.press(f"l:{device.link_code}", chat=OTHER_CHAT)
        assert env.store.device(device.id).chat_id == CHAT
    run(body())


def test_link_attempts_are_limited(env):
    async def body():
        for _ in range(botmod.LINK_TRIES):
            await env.send("/link ZZZZZZ")
        device, _ = env.store.create_device("Pixel")
        await env.send(f"/link {device.link_short}")
        assert "Слишком много" in env.tg.last_text()
        assert env.store.device(device.id).chat_id is None
    run(body())


def test_text_becomes_item_with_reply_and_buttons(env):
    async def body():
        await env.linked_device()
        msg = await env.send("Видео про Astra\nПривет, это сценарий из пяти слов.")
        [item] = env.store.items_of(CHAT)
        assert item.title == "Видео про Astra" and item.kind == "text"
        reply = env.tg.sent()[-1]
        assert reply["reply_parameters"]["message_id"] == msg["message_id"]
        assert "<b>Видео про Astra</b>" in reply["text"] and "Ждёт телефон" in reply["text"]
        buttons = [b["callback_data"] for b in reply["reply_markup"]["inline_keyboard"][0]]
        assert buttons == [f"r:{item.id}", f"c:{item.id}"]
        assert item.reply_msg_id is not None
    run(body())


def test_html_in_titles_is_escaped(env):
    async def body():
        await env.linked_device()
        await env.send("<b>жирный</b> & <script>")
        assert "&lt;b&gt;жирный&lt;/b&gt; &amp; &lt;script&gt;" in env.tg.sent()[-1]["text"]
    run(body())


def test_long_text_cut_by_telegram_is_merged(env):
    async def body():
        await env.linked_device()
        part1 = ("а" * 50 + " ") * 70  # 3570 chars, no end punctuation
        part2 = "продолжение. " * 300
        part3 = "Конец."
        await env.send(part1)
        env.clock.t += 1
        await env.send(part2)
        env.clock.t += 1
        await env.send(part3)
        [item] = env.store.items_of(CHAT)
        assert len(item.parts) == 3
        assert item.text == part1 + " " + part2 + "\n" + part3
        for _, s, e in item.parts:
            assert item.text[s:e] in (part1, part2, part3)
        # the phone doesn't see it until it settles
        device = env.store.devices_of(CHAT)[0]
        assert env.store.inbox(device) == []
        env.clock.t += botmod.SETTLE
        assert len(env.store.inbox(device)) == 1
        assert "Разделить" in str(env.tg.sent("editMessageText")[-1]["reply_markup"])
    run(body())


def test_short_messages_are_never_merged(env):
    async def body():
        await env.linked_device()
        await env.send("Первый сценарий")
        await env.send("Второй сценарий")
        assert [i.title for i in env.store.items_of(CHAT)] == ["Первый сценарий", "Второй сценарий"]
    run(body())


def test_merge_window(env):
    async def body():
        await env.linked_device()
        await env.send("х " * 2000)
        env.clock.t += botmod.MERGE_WINDOW + 1
        await env.send("отдельный")
        assert len(env.store.items_of(CHAT)) == 2
    run(body())


def test_split_button(env):
    async def body():
        await env.linked_device()
        a, b = "а " * 1900, "б " * 1900
        await env.send(a)
        await env.send(b)
        [item] = env.store.items_of(CHAT)
        await env.bot.handle({"update_id": 2, "callback_query": {
            "id": "q", "data": f"s:{item.id}", "from": {"language_code": "ru"},
            "message": {"message_id": item.reply_msg_id, "chat": {"id": CHAT}}}})
        items = env.store.items_of(CHAT)
        assert [i.text for i in items] == [a, b]
    run(body())


def test_document_is_stored_as_is(env):
    async def body():
        await env.linked_device()
        env.tg.files["F1"] = b"PK\x03\x04docx bytes"
        await env.send(document={"file_id": "F1", "file_name": "Сценарий 3.docx", "file_size": 17,
                                 "mime_type": "application/vnd.openxmlformats-officedocument.wordprocessingml.document"})
        [item] = env.store.items_of(CHAT)
        assert item.kind == "file" and item.body == b"PK\x03\x04docx bytes"
        assert item.title == "Сценарий 3" and item.filename == "Сценарий 3.docx"
        assert "файл docx" in env.tg.last_text()
    run(body())


def test_document_caption_is_title_and_path_is_stripped(env):
    async def body():
        await env.linked_device()
        env.tg.files["F2"] = b"text"
        await env.send(caption="Ролик про пайку", document={"file_id": "F2", "file_name": "../../x.txt", "file_size": 4})
        [item] = env.store.items_of(CHAT)
        assert item.title == "Ролик про пайку" and "/" not in item.filename
    run(body())


def test_rejected_files_and_media(env):
    async def body():
        await env.linked_device()
        await env.send(document={"file_id": "X", "file_name": "app.apk", "file_size": 10})
        assert "не откроет" in env.tg.last_text()
        await env.send(document={"file_id": "X", "file_name": "big.pdf", "file_size": 21 * 1024 * 1024})
        assert "20 МБ" in env.tg.last_text()
        await env.send(photo=[{"file_id": "P"}])
        assert "только текст и файлы" in env.tg.last_text()
        await env.send(document={"file_id": "missing", "file_name": "a.txt", "file_size": 3})
        assert "Не получилось скачать" in env.tg.last_text()
        assert env.store.items_of(CHAT) == []
    run(body())


def test_queue_limit(env):
    async def body():
        await env.linked_device()
        for i in range(botmod.MAX_ITEMS_PER_CHAT):
            await env.send(f"сценарий {i}")
        await env.send("лишний")
        assert "в очереди" in env.tg.last_text()
        assert len(env.store.items_of(CHAT)) == botmod.MAX_ITEMS_PER_CHAT
    run(body())


def test_cancel_and_other_chat_cannot_touch(env):
    async def body():
        await env.linked_device()
        await env.send("сценарий")
        [item] = env.store.items_of(CHAT)

        def press(data, chat):
            return env.bot.handle({"update_id": 3, "callback_query": {
                "id": "q", "data": data, "from": {"language_code": "ru"},
                "message": {"message_id": item.reply_msg_id, "chat": {"id": chat}}}})
        await press(f"c:{item.id}", OTHER_CHAT)
        assert env.store.item(item.id) is not None
        await press(f"c:{item.id}", CHAT)
        assert env.store.item(item.id) is None
        assert "Отменено" in env.tg.sent("editMessageText")[-1]["text"]
    run(body())


def test_rename_flow(env):
    async def body():
        await env.linked_device()
        await env.send("старое название")
        [item] = env.store.items_of(CHAT)
        await env.bot.handle({"update_id": 4, "callback_query": {
            "id": "q", "data": f"r:{item.id}", "from": {"language_code": "ru"},
            "message": {"message_id": item.reply_msg_id, "chat": {"id": CHAT}}}})
        prompt = env.store.item(item.id).rename_prompt_id
        assert prompt and env.tg.sent()[-1]["reply_markup"]["force_reply"]
        await env.send("Новое название", reply_to_message={"message_id": prompt})
        assert env.store.item(item.id).title == "Новое название"
        assert len(env.store.items_of(CHAT)) == 1
    run(body())


def test_edit_before_delivery_changes_the_part(env):
    async def body():
        await env.linked_device()
        a = "а " * 1900
        m1 = await env.send(a)
        m2 = await env.send("б " * 1900)
        edited = dict(m1, text="Новое начало.")
        await env.bot.handle({"update_id": 5, "edited_message": edited})
        [item] = env.store.items_of(CHAT)
        assert item.text.startswith("Новое начало.")
        _, s, e = item.parts[1]
        assert item.text[s:e] == m2["text"]
    run(body())


def test_edit_after_delivery_sends_new_revision(env):
    async def body():
        device, _ = await env.linked_device()
        m = await env.send("Версия один")
        [item] = env.store.items_of(CHAT)
        await env.bot.delivered(item, device)
        assert env.store.items_of(CHAT) == []
        await env.bot.handle({"update_id": 6, "edited_message": dict(m, text="Версия два")})
        [new] = env.store.items_of(CHAT)
        assert new.origin == item.origin and new.revision == 2 and new.text == "Версия два"
    run(body())


def test_edit_after_delivery_of_merged_script_asks_to_resend(env):
    async def body():
        device, _ = await env.linked_device()
        m1 = await env.send("а " * 1900)
        await env.send("б " * 1900)
        [item] = env.store.items_of(CHAT)
        await env.bot.delivered(item, device)
        await env.bot.handle({"update_id": 7, "edited_message": dict(m1, text="правка")})
        assert "пришли текст заново" in env.tg.last_text()
        assert env.store.items_of(CHAT) == []
    run(body())


def test_delivery_to_two_phones(env):
    async def body():
        phone, _ = await env.linked_device(model="Galaxy S24 FE")
        tablet, _ = await env.linked_device(model="Tab S9")
        await env.send("сценарий")
        [item] = env.store.items_of(CHAT)
        await env.bot.delivered(item, phone)
        assert env.store.item(item.id) is not None
        text = env.tg.sent("editMessageText")[-1]["text"]
        assert "На телефоне: Galaxy S24 FE" in text and "Ждёт: Tab S9" in text
        await env.bot.delivered(item, tablet)
        assert env.store.item(item.id) is None
    run(body())


def test_expiry(env):
    async def body():
        await env.linked_device()
        await env.send("сценарий")
        env.clock.t += 7 * 86400 + 1
        await env.bot.sweep()
        assert env.store.items_of(CHAT) == []
        assert "7 дней" in env.tg.sent("editMessageText")[-1]["text"]
    run(body())


def test_devices_and_unlink(env):
    async def body():
        device, _ = await env.linked_device()
        await env.send("/devices")
        markup = env.tg.sent()[-1]["reply_markup"]
        assert markup["inline_keyboard"][0][0]["callback_data"] == f"u:{device.id}"
        await env.bot.handle({"update_id": 8, "callback_query": {
            "id": "q", "data": f"u:{device.id}", "from": {"language_code": "ru"},
            "message": {"message_id": 1, "chat": {"id": OTHER_CHAT}}}})
        assert env.store.device(device.id) is not None
        await env.bot.handle({"update_id": 9, "callback_query": {
            "id": "q", "data": f"u:{device.id}", "from": {"language_code": "ru"},
            "message": {"message_id": 1, "chat": {"id": CHAT}}}})
        assert env.store.device(device.id) is None
    run(body())


def test_block_forgets_everything(env):
    async def body():
        await env.linked_device()
        await env.send("сценарий")
        await env.bot.handle({"update_id": 10, "my_chat_member": {
            "chat": {"id": CHAT, "type": "private"}, "new_chat_member": {"status": "kicked"}}})
        assert env.store.devices_of(CHAT) == [] and env.store.items_of(CHAT) == []
    run(body())


def test_groups_are_ignored(env):
    async def body():
        m = env.message("привет")
        m["chat"]["type"] = "group"
        await env.bot.handle({"update_id": 11, "message": m})
        assert env.tg.calls == []
    run(body())


def test_english(env):
    async def body():
        await env.send("hi", lang="en")
        assert "Connect your phone" in env.tg.last_text()
    run(body())


def test_spanish(env):
    from string import Formatter

    from suflyor_inbox import texts

    assert texts.lang_of({"language_code": "es"}) == "es"
    assert texts.lang_of({"language_code": "es-MX"}) == "es"
    assert set(texts.T["es"]) == set(texts.T["en"])
    for key, text in texts.T["en"].items():
        if isinstance(text, str):
            fields = [{f for _, f, _, _ in Formatter().parse(s) if f} for s in (text, texts.T["es"][key])]
            assert fields[0] == fields[1], key
    assert texts.size("es", 2 * 1024 * 1024) == "2,0 MB"
    assert texts.stats("es", 1) == "1 palabra, alrededor de 1 min de lectura"

    async def body():
        await env.send("/start", lang="es")
        assert "Ajustes, Telegram, Conectar" in env.tg.last_text()
        await env.send("Mi guion", lang="es")
        assert "Primero conecta el teléfono" in env.tg.last_text()
    run(body())


def test_ukrainian(env):
    from suflyor_inbox import texts

    assert texts.lang_of({"language_code": "uk"}) == "uk"
    assert texts.lang_of({"language_code": "uk-UA"}) == "uk"
    assert set(texts.T["uk"]) == set(texts.T["ru"]) == set(texts.T["en"])
    assert texts.size("uk", 2048) == "2 КБ"
    assert texts.size("uk", 2 * 1024 * 1024) == "2,0 МБ"
    assert "слів" in texts.stats("uk", 5)

    async def body():
        await env.send("/start", lang="uk")
        assert "Налаштування" in env.tg.last_text()
        assert "Підключити" in env.tg.last_text()
        await env.send("Мій сценарій", lang="uk")
        assert "Спочатку підключи телефон" in env.tg.last_text()

        await env.bot.setup()
        scoped_langs = [p.get("language_code") for p in env.tg.sent("setMyCommands")]
        assert scoped_langs == [None, "ru", "uk", "es"]
    run(body())
