"""The bot side: turns Telegram messages and files into scripts waiting for the person's phones."""

from __future__ import annotations

import asyncio
import logging
import re
import time
from datetime import datetime, timezone
from typing import Optional

import aiohttp

from . import texts
from .notifier import Notifier
from .store import Device, Item, Store, new_id
from .telegram import Telegram, TelegramError
from .texts import esc, t

log = logging.getLogger(__name__)

# Telegram cuts a long text into messages of up to 4096 characters. A message this long that arrives right after the
# previous long one is taken as its continuation; a short message never is, so separate scripts forwarded together
# stay separate.
MERGE_MIN_PART = 3500
MERGE_WINDOW = 5
# while a script may still get a continuation, phones don't see it yet
SETTLE = 5
MAX_PARTS = 60
MAX_TEXT_CHARS = 400_000
MAX_FILE_BYTES = 20 * 1024 * 1024  # what getFile of the Bot API can download
MAX_ITEMS_PER_CHAT = 50
MAX_BYTES_PER_CHAT = 100 * 1024 * 1024
# The whole server: everything waiting in every chat, and the free space the disk keeps whatever happens.
MAX_TOTAL_BYTES = 2 * 1024 * 1024 * 1024
MIN_FREE_BYTES = 1024 * 1024 * 1024
FILE_TYPES = {"docx", "odt", "rtf", "txt", "text", "md", "markdown", "html", "htm", "xhtml", "pdf", "srt", "vtt"}
COMMANDS = {"start", "link", "help", "inbox", "devices", "last"}
LINK_TRIES = 10
LINK_TRIES_WINDOW = 600
TITLE_MAX = 60


def words_in(text: str) -> int:
    return len(re.findall(r"\w+", text))


def title_of(text: str, lang: str) -> str:
    for line in text.splitlines():
        s = line.strip().lstrip("#").strip()
        if s:
            return shorten(s)
    if lang == "uk":
        return "З Телеграму"
    if lang == "es":
        return "De Telegram"
    return "Из Телеграма" if lang == "ru" else "From Telegram"


def shorten(s: str) -> str:
    s = " ".join(s.split())
    if len(s) <= TITLE_MAX:
        return s
    cut = s[:TITLE_MAX].rsplit(" ", 1)[0] or s[:TITLE_MAX]
    return cut.rstrip(" ,.;:-") + "…"


def forward_key(msg: dict) -> Optional[str]:
    """Where a forwarded message came from: the parts of one long text share the sender and the date."""
    origin = msg.get("forward_origin")
    if not isinstance(origin, dict):
        return None
    who = (origin.get("sender_user") or {}).get("id") or (origin.get("chat") or {}).get("id") \
        or (origin.get("sender_chat") or {}).get("id") or origin.get("sender_user_name")
    return f"{origin.get('type')}:{who}:{origin.get('date')}"


def joiner(previous: str) -> str:
    """How two parts of a cut message are glued: Telegram cuts at a line break or a space and drops it."""
    return "\n" if previous.rstrip(" ")[-1:] in set(".!?…:;»\"')]") else " "


class Bot:
    def __init__(self, store: Store, tg: Telegram, notifier: Notifier, clock=time.time):
        self.store = store
        self.tg = tg
        self.notifier = notifier
        self.clock = clock
        self.username = "suflyorbot"
        self._link_tries: dict[int, list[float]] = {}

    # setup and polling

    async def setup(self) -> None:
        me = await self.tg.call("getMe")
        self.username = me.get("username") or self.username
        await self.tg.call("deleteWebhook")
        for lang, scope_lang in (("en", None), ("ru", "ru"), ("uk", "uk"), ("es", "es")):
            commands = [{"command": c, "description": d} for c, d in texts.COMMANDS[lang]]
            await self.tg.quiet("setMyCommands", commands=commands, language_code=scope_lang)
            await self.tg.quiet("setMyDescription", description=texts.DESCRIPTIONS[lang], language_code=scope_lang)
            await self.tg.quiet("setMyShortDescription", short_description=texts.SHORT_DESCRIPTIONS[lang],
                                language_code=scope_lang)

    async def poll(self) -> None:
        offset = int(self.store.get_meta("offset") or 0)
        while True:
            try:
                updates = await self.tg.call(
                    "getUpdates", offset=offset, timeout=50,
                    allowed_updates=["message", "edited_message", "callback_query", "my_chat_member"])
            except asyncio.CancelledError:
                raise
            except Exception as e:  # network trouble or a Telegram outage: try again a bit later
                log.warning("getUpdates failed: %s", type(e).__name__)
                await asyncio.sleep(5)
                continue
            for update in updates:
                offset = update["update_id"] + 1
                try:
                    await self.handle(update)
                except asyncio.CancelledError:
                    raise
                except Exception:
                    log.exception("update %s failed", update.get("update_id"))
                self.store.set_meta("offset", str(offset))

    async def handle(self, update: dict) -> None:
        if "message" in update:
            await self.on_message(update["message"])
        elif "edited_message" in update:
            await self.on_edit(update["edited_message"])
        elif "callback_query" in update:
            await self.on_button(update["callback_query"])
        elif "my_chat_member" in update:
            m = update["my_chat_member"]
            if m.get("chat", {}).get("type") == "private" and m.get("new_chat_member", {}).get("status") == "kicked":
                self.forget(m["chat"]["id"])

    def forget(self, chat_id: int) -> None:
        devices = self.store.devices_of(chat_id)
        self.store.forget_chat(chat_id)
        for d in devices:
            self.notifier.notify(f"device:{d.id}")
        log.info("chat forgotten after a block")

    # messages

    async def say(self, chat_id: int, text: str, reply_to: Optional[int] = None, markup: Optional[dict] = None,
                  **extra) -> Optional[dict]:
        return await self.tg.quiet(
            "sendMessage", chat_id=chat_id, text=text, parse_mode="HTML", link_preview_options={"is_disabled": True},
            reply_parameters={"message_id": reply_to, "allow_sending_without_reply": True} if reply_to else None,
            reply_markup=markup, **extra)

    async def on_message(self, msg: dict) -> None:
        chat = msg.get("chat", {})
        if chat.get("type") != "private":
            return
        chat_id = chat["id"]
        user = msg.get("from") or {}
        lang = texts.lang_of(user)
        text = msg.get("text")

        # only the bot's own commands: a script may well start with "/"
        if text and text.startswith("/") and "forward_origin" not in msg \
                and text[1:].split(None, 1)[0].split("@", 1)[0].lower() in COMMANDS:
            await self.on_command(msg, chat_id, user, lang, text)
            return
        reply_to = (msg.get("reply_to_message") or {}).get("message_id")
        if text and reply_to:
            item = self.store.item_by_rename_prompt(chat_id, reply_to)
            if item is not None:
                await self.rename(item, text, msg["message_id"])
                return
        if not self.store.devices_of(chat_id):
            await self.say(chat_id, t(lang, "not_linked"))
            return
        if text is not None:
            await self.on_text(msg, chat_id, lang, text)
        elif "document" in msg:
            await self.on_document(msg, chat_id, lang)
        else:
            await self.say(chat_id, t(lang, "not_text"), reply_to=msg["message_id"])

    async def on_command(self, msg: dict, chat_id: int, user: dict, lang: str, text: str) -> None:
        head, _, arg = text.strip().partition(" ")
        command = head[1:].split("@", 1)[0].lower()
        arg = arg.strip()
        if command in ("start", "link"):
            if arg:
                await self.link(chat_id, user, lang, arg)
            elif command == "link":
                await self.say(chat_id, t(lang, "link_usage"))
            elif self.store.devices_of(chat_id):
                await self.say(chat_id, t(lang, "help"))
            else:
                await self.say(chat_id, t(lang, "welcome"))
        elif command == "last" and self.store.devices_of(chat_id):
            await self.resend(chat_id, lang)
        elif command == "help":
            await self.say(chat_id, t(lang, "help"))
        elif command == "inbox":
            await self.show_inbox(chat_id, lang)
        elif command == "devices":
            await self.show_devices(chat_id, lang)

    async def resend(self, chat_id, lang):
        sources = self.store.last_sources(chat_id)
        if not sources or len(sources) > MAX_PARTS:
            await self.say(chat_id, t(lang, "missing"))
            return
        body, parts = "", []
        for msg_id, title in sources:
            msg = await self.tg.quiet("forwardMessage", chat_id=chat_id, from_chat_id=chat_id, message_id=msg_id)
            if not isinstance(msg, dict) or not self.store.devices_of(chat_id):
                await self.say(chat_id, t(lang, "missing"))
                return
            if len(sources) == 1 and msg.get("document"):
                await self.on_document(msg, chat_id, lang)
                return
            text = msg.get("text")
            if not text:
                await self.say(chat_id, t(lang, "missing"))
                return
            body += joiner(body) if body else ""
            parts.append([msg["message_id"], len(body), len(body) + len(text)])
            body += text
        if len(body) > MAX_TEXT_CHARS or await self.refused(chat_id, lang, len(body.encode()), parts[0][0]):
            return
        await self.new_item(chat_id=chat_id, lang=lang, kind="text", title=title, body=body.encode(), parts=parts,
                            ready_at=self.store.now(), reply_to=parts[0][0])

    async def link(self, chat_id: int, user: dict, lang: str, code: str) -> None:
        now = self.clock()
        tries = [x for x in self._link_tries.get(chat_id, []) if x > now - LINK_TRIES_WINDOW]
        if len(tries) >= LINK_TRIES:
            await self.say(chat_id, t(lang, "too_many_tries"))
            return
        tries.append(now)
        self._link_tries[chat_id] = tries
        if not re.fullmatch(r"[A-Za-z0-9_-]{6,64}", code):
            await self.say(chat_id, t(lang, "bad_code"))
            return
        device = self.store.device_by_link_code(code)
        if device is None:
            await self.say(chat_id, t(lang, "bad_code"))
            return
        # A link someone else sent would otherwise hand them every script of this chat with one tap: the phone is
        # linked only after the person reads its name and confirms.
        lines = [t(lang, "confirm_link", model=esc(device.model))]
        others = self.store.devices_of(chat_id)
        if others:
            lines.append(t(lang, "confirm_link_more", names=esc(", ".join(f"«{d.model}»" if lang in ("ru", "uk", "es") else
                                                                         f"“{d.model}”" for d in others))))
        await self.say(chat_id, "\n\n".join(lines), markup={"inline_keyboard": [[
            {"text": t(lang, "btn_link"), "callback_data": f"l:{device.link_code}"},
            {"text": t(lang, "btn_no"), "callback_data": "n:"}]]})

    async def confirm_link(self, q: dict, chat_id: int, lang: str, code: str) -> Optional[str]:
        user = q.get("from") or {}
        name = "@" + user["username"] if user.get("username") else (user.get("first_name") or "Telegram")
        message_id = q["message"]["message_id"]
        device = self.store.link(code, chat_id, name[:64], lang) if code else None
        if device is None:
            await self.tg.quiet("editMessageText", chat_id=chat_id, message_id=message_id, text=t(lang, "bad_code"),
                                reply_markup={"inline_keyboard": []})
            return None
        self._link_tries.pop(chat_id, None)
        self.notifier.notify(f"device:{device.id}")
        await self.tg.quiet("editMessageText", chat_id=chat_id, message_id=message_id, parse_mode="HTML",
                            text=t(lang, "linked", model=esc(device.model)), reply_markup={"inline_keyboard": []})
        log.info("device linked")
        return None

    def no_room(self, chat_id: int, extra_bytes: int) -> Optional[str]:
        """Why a new script of [extra_bytes] can't be stored (a text key), or None."""
        n, size = self.store.pending_stats(chat_id)
        if n >= MAX_ITEMS_PER_CHAT or size + extra_bytes > MAX_BYTES_PER_CHAT:
            return "queue_full"
        total, free = self.store.total_bytes(), self.store.free_bytes()
        if total + extra_bytes > MAX_TOTAL_BYTES or free - extra_bytes < MIN_FREE_BYTES:
            log.warning("no room: %d MB waiting, %d MB free on disk", total >> 20, free >> 20)
            return "server_full"
        return None

    async def refused(self, chat_id: int, lang: str, extra_bytes: int, reply_to: int) -> bool:
        """Says why there is no room and returns True, or returns False when the script fits."""
        why = self.no_room(chat_id, extra_bytes)
        if why:
            await self.say(chat_id, t(lang, why, n=MAX_ITEMS_PER_CHAT), reply_to=reply_to)
        return why is not None

    async def on_text(self, msg: dict, chat_id: int, lang: str, text: str) -> None:
        if not text.strip():
            await self.say(chat_id, t(lang, "empty_text"), reply_to=msg["message_id"])
            return
        now = self.store.now()
        ready_at = now + SETTLE if len(text) >= MERGE_MIN_PART else now
        last = self.store.last_text_item(chat_id)
        if last is not None and self.can_merge(last, msg, text, now):
            body = last.text
            glue = joiner(body)
            start = len(body) + len(glue)
            parts = last.parts + [[msg["message_id"], start, start + len(text)]]
            # the phones don't see it until it settled again
            item = self.store.update_item(last, body=(body + glue + text).encode(), parts=parts, updated=now,
                                          ready_at=max(ready_at, last.ready_at, now + 1))
            self.store.remember_sources(item)
            await self.refresh_reply(item)
            self.wake(item)
            return
        if await self.refused(chat_id, lang, len(text.encode()), msg["message_id"]):
            return
        await self.new_item(chat_id=chat_id, lang=lang, kind="text", title=title_of(text, lang), body=text.encode(),
                            parts=[[msg["message_id"], 0, len(text)]], ready_at=ready_at, reply_to=msg["message_id"],
                            forward=forward_key(msg))

    def can_merge(self, last: Item, msg: dict, text: str, now: int) -> bool:
        if not last.parts or len(last.parts) >= MAX_PARTS or last.fetched or self.store.delivered_to(last.id):
            return False
        _, start, end = last.parts[-1]
        # Before ready_at no phone could have seen it; at ready_at it is in the inbox already, so that is too late.
        # Two forwarded texts from different senders or times are two scripts, however long.
        return (end - start >= MERGE_MIN_PART and now - last.updated <= MERGE_WINDOW and now < last.ready_at
                and forward_key(msg) == last.forward and len(last.text) + len(text) <= MAX_TEXT_CHARS)

    async def on_document(self, msg: dict, chat_id: int, lang: str) -> None:
        doc = msg["document"]
        filename = (doc.get("file_name") or "file").replace("/", "_").replace("\\", "_")[:120]
        ext = filename.rsplit(".", 1)[-1].lower() if "." in filename else ""
        if ext not in FILE_TYPES:
            await self.say(chat_id, t(lang, "unsupported_file"), reply_to=msg["message_id"])
            return
        size = doc.get("file_size") or 0
        if size > MAX_FILE_BYTES:
            await self.say(chat_id, t(lang, "file_too_big"), reply_to=msg["message_id"])
            return
        if await self.refused(chat_id, lang, size, msg["message_id"]):
            return
        try:
            body = await self.tg.download(doc["file_id"], MAX_FILE_BYTES)
        except (TelegramError, aiohttp.ClientError, asyncio.TimeoutError) as e:
            log.info("download failed: %s", type(e).__name__)
            await self.say(chat_id, t(lang, "download_failed"), reply_to=msg["message_id"])
            return
        caption = (msg.get("caption") or "").strip()
        title = shorten(caption.splitlines()[0]) if caption else shorten(filename.rsplit(".", 1)[0] or filename)
        mime = doc.get("mime_type") if re.fullmatch(r"[\w.+-]+/[\w.+-]+", doc.get("mime_type") or "") else None
        await self.new_item(chat_id=chat_id, lang=lang, kind="file", title=title, body=body, filename=filename,
                            mime=mime, parts=[[msg["message_id"], 0, 0]], ready_at=self.store.now(),
                            reply_to=msg["message_id"])

    async def new_item(self, *, chat_id: int, lang: str, kind: str, title: str, body: bytes, parts: list,
                       ready_at: int, reply_to: int, filename: Optional[str] = None, mime: Optional[str] = None,
                       origin: Optional[str] = None, revision: int = 1, forward: Optional[str] = None) -> Item:
        # The reply goes out before the script is stored: a phone that is waiting takes a stored script at once, and
        # its "on the phone" edit needs the reply to exist already.
        item_id = new_id()
        draft = Item(id=item_id, origin=origin or item_id, revision=revision, chat_id=chat_id, kind=kind, title=title,
                     filename=filename, mime=mime, body=body, parts=parts, lang=lang, reply_msg_id=None,
                     rename_prompt_id=None, created=0, updated=0, ready_at=ready_at, expires=0)
        sent = await self.say(chat_id, self.reply_text(draft, []), reply_to=reply_to,
                              markup=self.reply_markup(draft, []))
        item = self.store.add_item(chat_id=chat_id, kind=kind, title=title, body=body, lang=lang, ready_at=ready_at,
                                   filename=filename, mime=mime, parts=parts, origin=origin, revision=revision,
                                   item_id=item_id, reply_msg_id=(sent or {}).get("message_id"), forward=forward)
        self.store.remember_sources(item)
        self.wake(item)
        log.info("item stored: %s, %d bytes", kind, len(body))
        return item

    def wake(self, item: Item) -> None:
        key = f"chat:{item.chat_id}"
        delay = item.ready_at - self.store.now()
        if delay > 0:
            self.notifier.notify_later(key, delay)
        else:
            self.notifier.notify(key)

    # the reply under each script

    def reply_text(self, item: Item, delivered: list[str], failed: Optional[dict] = None) -> str:
        lang = item.lang
        if item.kind == "text":
            detail = texts.stats(lang, words_in(item.text))
        else:
            ext = (item.filename or "").rsplit(".", 1)[-1].lower()
            detail = t(lang, "file_kind", ext=esc(ext), size=texts.size(lang, len(item.body)))
        lines = [f"<b>{esc(item.title)}</b>", detail]
        devices = self.store.devices_of(item.chat_id)
        failed = (self.store.failed_on(item.id) if failed is None else failed) if delivered else {}
        taken = [d.model for d in devices if d.id in delivered and d.id not in failed]
        broken = [d.model for d in devices if d.id in failed]
        reasons = {failed[d.id] for d in devices if d.id in failed} - {None}
        waiting = [d.model for d in devices if d.id not in delivered]
        if taken:
            lines.append(t(lang, "on_phone", names=esc(", ".join(taken))))
        if broken:
            lines.append(t(lang, "not_opened", names=esc(", ".join(broken))))
            lines += [t(lang, "why_" + r) for r in sorted(reasons)]
        if taken or broken:
            if waiting:
                lines.append(t(lang, "still_waiting", names=esc(", ".join(waiting))))
        else:
            lines.append(t(lang, "waiting"))
        return "\n".join(lines)

    def reply_markup(self, item: Item, delivered: list[str]) -> Optional[dict]:
        if delivered:
            return None
        row = [{"text": t(item.lang, "btn_rename"), "callback_data": f"r:{item.id}"},
               {"text": t(item.lang, "btn_cancel"), "callback_data": f"c:{item.id}"}]
        if len(item.parts) > 1:
            row.append({"text": t(item.lang, "btn_split"), "callback_data": f"s:{item.id}"})
        return {"inline_keyboard": [row]}

    async def refresh_reply(self, item: Item, delivered: Optional[list[str]] = None, text: Optional[str] = None,
                            removable: bool = False) -> None:
        if not item.reply_msg_id:
            return
        delivered = self.store.delivered_to(item.id) if delivered is None else delivered
        markup = None if text is not None else self.reply_markup(item, delivered)
        if removable:
            markup = {"inline_keyboard": [[{"text": t(item.lang, "remove"),
                                            "callback_data": f"d:{item.origin}:{item.revision}"}]]}
        await self.tg.quiet("editMessageText", chat_id=item.chat_id, message_id=item.reply_msg_id,
                            text=text if text is not None else self.reply_text(item, delivered), parse_mode="HTML",
                            reply_markup=markup or {"inline_keyboard": []})

    # edits

    async def on_edit(self, msg: dict) -> None:
        if msg.get("chat", {}).get("type") != "private" or msg.get("text") is None:
            return
        chat_id = msg["chat"]["id"]
        msg_id = msg["message_id"]
        text = msg["text"]
        source = self.store.source(chat_id, msg_id)
        if source is None or not text.strip():
            return
        origin, revision, single, title = source
        lang = texts.lang_of(msg.get("from"))
        if not self.store.devices_of(chat_id):
            return
        item = self.store.item_by_origin(chat_id, origin)
        if item is not None and not self.store.delivered_to(item.id):
            part = next((p for p in item.parts if p[0] == msg_id), None)
            if part is None:
                return
            body = item.text
            _, start, end = part
            delta = len(text) - (end - start)
            parts = [[m, s + delta if s > start else s, e + delta if s >= start else e] for m, s, e in item.parts]
            new_body = body[:start] + text + body[end:]
            if not item.fetched:
                item = self.store.update_item(item, body=new_body.encode(), parts=parts,
                                              ready_at=max(item.ready_at, self.store.now()))
                await self.refresh_reply(item)
                self.wake(item)
                return
            # A phone is downloading the old text right now and will confirm it: the edit comes after it as the next
            # revision, which the phone puts in place of the script it just got.
            if await self.refused(chat_id, lang, len(new_body.encode()), msg_id):
                return
            await self.new_item(chat_id=chat_id, lang=lang, kind="text", title=item.title, body=new_body.encode(),
                                parts=parts, ready_at=self.store.now(), reply_to=msg_id, origin=item.origin,
                                revision=item.revision + 1, forward=item.forward)
            return
        if not single:
            await self.say(chat_id, t(lang, "edit_multi"), reply_to=msg_id)
            return
        if item is not None:  # taken by some phones, not all: the new version replaces it for everyone
            await self.refresh_reply(item, text=self.reply_text(item, self.store.delivered_to(item.id)))
            self.store.delete_item(item.id)
        if await self.refused(chat_id, lang, len(text.encode()), msg_id):
            return
        await self.new_item(chat_id=chat_id, lang=lang, kind="text", title=title, body=text.encode(),
                            parts=[[msg_id, 0, len(text)]], ready_at=self.store.now(), reply_to=msg_id,
                            origin=origin, revision=revision + 1)

    # buttons

    async def on_button(self, q: dict) -> None:
        data = q.get("data") or ""
        chat_id = ((q.get("message") or {}).get("chat") or {}).get("id")
        lang = texts.lang_of(q.get("from"))
        answer = None
        kind, _, ref = data.partition(":")
        if chat_id is not None and kind == "d" and chat_id == q.get("from", {}).get("id"):
            origin, _, rev = ref.partition(":")
            if rev.isascii() and rev.isdigit() and len(rev) <= 9 and self.store.request_removal(chat_id, origin, int(rev)):
                self.notifier.notify(f"chat:{chat_id}")
                answer = t(lang, "queued")
            else:
                answer = t(lang, "missing")
        elif chat_id is not None and kind == "l":
            answer = await self.confirm_link(q, chat_id, lang, ref)
        elif chat_id is not None and kind == "n":
            await self.tg.quiet("editMessageText", chat_id=chat_id, message_id=q["message"]["message_id"],
                                text=t(lang, "link_declined"), reply_markup={"inline_keyboard": []})
        elif chat_id is not None and kind in ("c", "r", "s"):
            item = self.store.item(ref)
            if item is None or item.chat_id != chat_id:
                answer = t(lang, "already_taken")
            elif self.store.delivered_to(item.id):
                answer = t(lang, "already_taken")
            elif kind == "c":
                self.store.delete_item(item.id)
                self.store.forget_sources(chat_id, [p[0] for p in item.parts])
                await self.refresh_reply(item, text=f"<b>{esc(item.title)}</b>\n{t(item.lang, 'cancelled')}")
            elif kind == "r":
                sent = await self.say(chat_id, t(item.lang, "rename_prompt", title=esc(item.title)),
                                      markup={"force_reply": True, "input_field_placeholder": item.title[:64]})
                if sent:
                    self.store.update_item(item, rename_prompt_id=sent["message_id"])
            elif kind == "s":
                await self.split(item)
        elif chat_id is not None and kind == "u":
            device = self.store.device(ref)
            if device is not None and device.chat_id == chat_id:
                self.store.delete_device(device.id)
                self.notifier.notify(f"device:{device.id}")
                answer = t(lang, "unlinked", model=device.model)
                await self.show_devices(chat_id, lang, edit=q["message"]["message_id"])
        await self.tg.quiet("answerCallbackQuery", callback_query_id=q["id"], text=answer)

    async def rename(self, item: Item, text: str, msg_id: int) -> None:
        if self.store.delivered_to(item.id):
            await self.say(item.chat_id, t(item.lang, "already_taken"), reply_to=msg_id)
            return
        title = shorten(text.strip().splitlines()[0]) if text.strip() else item.title
        item = self.store.update_item(item, title=title, rename_prompt_id=None)
        self.store.remember_sources(item)
        await self.refresh_reply(item)
        await self.say(item.chat_id, t(item.lang, "renamed", title=esc(title)), reply_to=msg_id)

    async def split(self, item: Item) -> None:
        if len(item.parts) < 2:
            return
        body = item.text
        pieces = [(m, body[s:e]) for m, s, e in item.parts]
        first_id, first_text = pieces[0]
        first = self.store.update_item(item, body=first_text.encode(), parts=[[first_id, 0, len(first_text)]],
                                       ready_at=self.store.now())
        self.store.remember_sources(first)
        await self.refresh_reply(first)
        self.wake(first)
        for msg_id, text in pieces[1:]:
            await self.new_item(chat_id=item.chat_id, lang=item.lang, kind="text", title=title_of(text, item.lang),
                                body=text.encode(), parts=[[msg_id, 0, len(text)]], ready_at=self.store.now(),
                                reply_to=msg_id)

    # lists

    async def show_inbox(self, chat_id: int, lang: str) -> None:
        items = self.store.items_of(chat_id)
        if not items:
            await self.say(chat_id, t(lang, "inbox_empty"))
            return
        lines = [t(lang, "inbox_head")] + [f"{i + 1}. {esc(it.title)}" for i, it in enumerate(items)]
        await self.say(chat_id, "\n".join(lines))

    async def show_devices(self, chat_id: int, lang: str, edit: Optional[int] = None) -> None:
        devices = self.store.devices_of(chat_id)
        if not devices:
            text, markup = t(lang, "devices_none"), {"inline_keyboard": []}
        else:
            lines = [t(lang, "devices_head")]
            for d in devices:
                date = datetime.fromtimestamp(d.linked_at or d.created, timezone.utc).strftime("%d.%m.%Y")
                lines.append(t(lang, "device_line", model=esc(d.model), date=date))
            text = "\n".join(lines)
            markup = {"inline_keyboard": [[{"text": t(lang, "btn_unlink", model=d.model[:40]),
                                            "callback_data": f"u:{d.id}"}] for d in devices]}
        if edit:
            await self.tg.quiet("editMessageText", chat_id=chat_id, message_id=edit, text=text, parse_mode="HTML",
                                reply_markup=markup)
        else:
            await self.say(chat_id, text, markup=markup)

    # called by the API and the cleanup task

    async def delivered(self, item: Item, device: Device, failed: bool = False, reason: Optional[str] = None) -> None:
        self.store.mark_delivered(item, device, failed, reason)
        delivered = self.store.delivered_to(item.id)
        failures = self.store.failed_on(item.id)  # read before the deliveries go with the item
        complete = self.store.fully_delivered(item)
        if complete:
            self.store.delete_item(item.id)
        await self.refresh_reply(item, delivered=delivered, text=self.reply_text(item, delivered, failures),
                                 removable=complete and bool(set(delivered) - failures.keys()))

    async def sweep(self) -> None:
        for item in self.store.expired_items():
            delivered = self.store.delivered_to(item.id)
            self.store.delete_item(item.id)
            if not delivered:
                await self.refresh_reply(item, text=f"<b>{esc(item.title)}</b>\n{t(item.lang, 'expired')}")
        # fully taken scripts whose last missing phone was disconnected
        for (chat_id,) in self.store.db.execute("SELECT DISTINCT chat_id FROM items").fetchall():
            for item in self.store.items_of(chat_id):
                if self.store.fully_delivered(item):
                    self.store.delete_item(item.id)
        self.store.sweep()
        now = self.clock()
        self._link_tries = {c: t for c, t in self._link_tries.items() if t and t[-1] > now - LINK_TRIES_WINDOW}
