from __future__ import annotations

import asyncio
import itertools
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from suflyor_inbox.bot import Bot  # noqa: E402
from suflyor_inbox.notifier import Notifier  # noqa: E402
from suflyor_inbox.store import Store  # noqa: E402
from suflyor_inbox.telegram import TelegramError  # noqa: E402

CHAT = 1001
OTHER_CHAT = 2002


class Clock:
    def __init__(self, t: float = 1_800_000_000.0):
        self.t = t

    def __call__(self) -> float:
        return self.t


class FakeTelegram:
    """Records calls; hands out message ids; serves files from [files]."""

    def __init__(self):
        self.calls: list[tuple[str, dict]] = []
        self.ids = itertools.count(5000)
        self.files: dict[str, bytes] = {}

    async def call(self, method, **params):
        self.calls.append((method, params))
        if method == "sendMessage":
            return {"message_id": next(self.ids), "chat": {"id": params["chat_id"]}}
        if method == "getMe":
            return {"username": "suflyorbot"}
        return True

    async def quiet(self, method, **params):
        return await self.call(method, **params)

    async def download(self, file_id, max_bytes):
        if file_id not in self.files:
            raise TelegramError("getFile", "not found")
        return self.files[file_id]

    def sent(self, method="sendMessage"):
        return [p for m, p in self.calls if m == method]

    def last_text(self):
        return self.sent()[-1]["text"]


class Env:
    def __init__(self):
        self.clock = Clock()
        self.store = Store(":memory:", clock=self.clock)
        self.tg = FakeTelegram()
        self.notifier = Notifier()
        self.bot = Bot(self.store, self.tg, self.notifier, clock=self.clock)
        self.msg_ids = itertools.count(100)

    def message(self, text=None, chat=CHAT, lang="ru", **extra):
        m = {"message_id": next(self.msg_ids), "chat": {"id": chat, "type": "private"},
             "from": {"id": chat, "first_name": "Егор", "username": "olerast", "language_code": lang}, **extra}
        if text is not None:
            m["text"] = text
        return m

    async def send(self, text=None, **kw):
        m = self.message(text, **kw)
        await self.bot.handle({"update_id": 1, "message": m})
        return m

    async def press(self, data, chat=CHAT, message_id=1, lang="ru"):
        q = {"id": "q1", "data": data, "from": {"id": chat, "first_name": "Егор", "username": "olerast",
                                                "language_code": lang},
             "message": {"message_id": message_id, "chat": {"id": chat, "type": "private"}}}
        await self.bot.handle({"update_id": 2, "callback_query": q})

    def link_button(self):
        """The callback data of the Connect button in the last message the bot sent."""
        markup = self.tg.sent()[-1].get("reply_markup") or {}
        return next(b["callback_data"] for row in markup.get("inline_keyboard", []) for b in row
                    if b["callback_data"].startswith("l:"))

    async def link(self, code, chat=CHAT, command="start"):
        """/start or /link with [code], then the Connect button the bot answers with."""
        await self.send(f"/{command} {code}", chat=chat)
        await self.press(self.link_button(), chat=chat)

    async def linked_device(self, chat=CHAT, model="Galaxy S24 FE"):
        device, token = self.store.create_device(model)
        await self.link(device.link_code, chat=chat)
        return self.store.device(device.id), token


@pytest.fixture
def env():
    e = Env()
    yield e
    e.store.close()
