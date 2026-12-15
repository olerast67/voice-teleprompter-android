"""HTTP API for the phones. Every call but the first carries `Authorization: Bearer <device token>`."""

from __future__ import annotations

import asyncio
import ipaddress
import logging
import time
from collections import deque
from typing import Optional

from aiohttp import web

from .bot import Bot, MAX_TEXT_CHARS, MAX_ITEMS_PER_CHAT
from .notifier import Notifier, wait
from .store import Device, Store

log = logging.getLogger(__name__)

MAX_WAIT = 25
DEVICES_PER_IP_HOUR = 10
REQUESTS_PER_DEVICE_MINUTE = 120
MODEL_MAX = 40
# why a phone couldn't open a file: the bot names these, anything else is just "couldn't open"
FAIL_REASONS = {"too_long", "no_text", "pdf_unsupported", "password", "unsupported"}
# A body of up to 20 MB is read into memory to be sent: few at a time, one per phone, so the 300 MB the service may
# use are never in reach of one person's requests.
BODIES_AT_ONCE = 3
# long polls one phone may hold open; more answer at once
WAITS_PER_DEVICE = 2

class RateLimit:
    def __init__(self, limit: int, window: float, clock=time.monotonic):
        self.limit, self.window, self.clock = limit, window, clock
        self.hits: dict[str, deque] = {}

    def allow(self, key: str) -> bool:
        now = self.clock()
        q = self.hits.setdefault(key, deque())
        while q and q[0] <= now - self.window:
            q.popleft()
        if len(q) >= self.limit:
            return False
        q.append(now)
        if len(self.hits) > 50_000:  # keep the table from growing without end
            for k in [k for k, v in self.hits.items() if not v or v[-1] <= now - self.window]:
                del self.hits[k]
        return True


def error(status: int, code: str) -> web.Response:
    return web.json_response({"error": code}, status=status)


@web.middleware
async def headers(request: web.Request, handler):
    try:
        response = await handler(request)
    except web.HTTPException as e:
        response = web.json_response({"error": e.reason.lower().replace(" ", "_")}, status=e.status)
    if not response.prepared:
        secure(response)
    return response


def secure(response: web.StreamResponse) -> None:
    response.headers["Cache-Control"] = "no-store"
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["Content-Security-Policy"] = "default-src 'none'; frame-ancestors 'none'"
    response.headers["Referrer-Policy"] = "no-referrer"


def client_ip(request: web.Request) -> str:
    # The API listens on 127.0.0.1 behind Caddy, which appends the real address as the last X-Forwarded-For entry.
    forwarded = request.headers.get("X-Forwarded-For", "")
    ip = forwarded.split(",")[-1].strip() or (request.remote or "?")
    try:
        address = ipaddress.ip_address(ip)
    except ValueError:
        return ip
    # one IPv6 connection usually has a whole /64 to pick addresses from
    return str(ipaddress.ip_network(f"{address}/64", strict=False)) if address.version == 6 else ip


def clean_model(raw) -> str:
    s = "".join(c if c.isprintable() else " " for c in str(raw or ""))
    return " ".join(s.split())[:MODEL_MAX] or "Android"


def link_json(device: Device, username: str, now: int) -> dict:
    return {"code": device.link_code, "short": device.link_short,
            "url": f"https://t.me/{username}?start={device.link_code}",
            "expires_in": max(0, (device.link_expires or now) - now)}


def device_json(device: Device, username: str, now: int) -> dict:
    out = {"linked": device.chat_id is not None, "telegram": device.tg_name, "model": device.model}
    if device.chat_id is None and device.link_code and (device.link_expires or 0) > now:
        out["link"] = link_json(device, username, now)
    return out


def item_json(item) -> dict:
    return {"id": item.id, "origin": item.origin, "revision": item.revision, "kind": item.kind, "title": item.title,
            "filename": item.filename, "size": len(item.body), "created": item.created}


class Api:
    def __init__(self, store: Store, bot: Bot, notifier: Notifier):
        self.store, self.bot, self.notifier = store, bot, notifier
        self.new_devices = RateLimit(DEVICES_PER_IP_HOUR, 3600)
        self.requests = RateLimit(REQUESTS_PER_DEVICE_MINUTE, 60)
        self.outgoing = RateLimit(MAX_ITEMS_PER_CHAT, 3600)
        self.bodies = asyncio.Semaphore(BODIES_AT_ONCE)
        self.sending: set[str] = set()
        self.waiting: dict[str, int] = {}

    def app(self) -> web.Application:
        app = web.Application(middlewares=[headers], client_max_size=4096)
        app.add_routes([
            web.get("/", self.root),
            web.post("/v1/send", self.send_script),
            web.post("/v1/devices", self.create_device),
            web.get("/v1/devices/me", self.get_device),
            web.post("/v1/devices/me/link", self.relink),
            web.delete("/v1/devices/me", self.delete_device),
            web.get("/v1/inbox", self.inbox),
            web.get("/v1/items/{id}", self.get_item),
            web.post("/v1/items/{id}/ack", self.ack),
        ])
        return app

    async def send_script(self, request: web.Request) -> web.Response:
        device = self.linked(request)
        if not self.outgoing.allow(str(device.chat_id)):
            return error(429, "rate_limit")
        async with self.bodies:
            body = bytearray()
            async for chunk in request.content.iter_chunked(65536):
                if len(body) + len(chunk) > MAX_TEXT_CHARS * 6 + 128:
                    return error(413, "too_long")
                body.extend(chunk)
            try:
                import json
                data = json.loads(body.decode("utf-8"))
                text = data["text"]
                if not isinstance(text, str) or not text.strip():
                    return error(400, "no_text")
                encoded = text.encode("utf-8")
            except (ValueError, TypeError, KeyError, RecursionError):
                return error(400, "invalid")
            if len(text) > MAX_TEXT_CHARS:
                return error(413, "too_long")
            if self.linked(request).chat_id != device.chat_id:
                return error(403, "unlinked")
            if len(text.encode("utf-16-le")) <= 8192:
                sent = await self.bot.tg.quiet("sendMessage", chat_id=device.chat_id, text=text,
                                               link_preview_options={"is_disabled": True})
            else:
                sent = await self.bot.tg.quiet("sendDocument", chat_id=device.chat_id, document=encoded)
            return web.Response(status=204) if sent else error(502, "telegram")

    async def root(self, request: web.Request) -> web.Response:
        return web.Response(status=302, headers={"Location": "https://github.com/olerast67/voice-teleprompter-android"})

    def auth(self, request: web.Request) -> Device:
        header = request.headers.get("Authorization", "")
        token = header[7:].strip() if header.startswith("Bearer ") else ""
        device = self.store.device_by_token(token) if 20 <= len(token) <= 100 else None
        if device is None:
            raise web.HTTPUnauthorized()
        if not self.requests.allow(device.id):
            raise web.HTTPTooManyRequests()
        self.store.touch(device)
        return device

    def linked(self, request: web.Request) -> Device:
        device = self.auth(request)
        if device.chat_id is None:
            raise web.HTTPForbidden(reason="Not linked")
        return device

    def wait_seconds(self, request: web.Request) -> float:
        try:
            return max(0.0, min(float(request.query.get("wait", "0")), MAX_WAIT))
        except ValueError:
            return 0.0

    def may_wait(self, device: Device) -> bool:
        return not self.notifier.full and self.waiting.get(device.id, 0) < WAITS_PER_DEVICE

    def start_wait(self, device: Device) -> None:
        self.waiting[device.id] = self.waiting.get(device.id, 0) + 1

    def end_wait(self, device: Device) -> None:
        n = self.waiting.get(device.id, 1) - 1
        if n > 0:
            self.waiting[device.id] = n
        else:
            self.waiting.pop(device.id, None)

    async def create_device(self, request: web.Request) -> web.Response:
        if not self.new_devices.allow(client_ip(request)):
            return error(429, "too_many_requests")
        try:
            body = await request.json()
        except web.HTTPException:
            raise
        except ValueError:
            body = {}
        model = clean_model(body.get("model") if isinstance(body, dict) else None)
        device, token = self.store.create_device(model)
        now = self.store.now()
        log.info("device created")
        return web.json_response({"token": token, **device_json(device, self.bot.username, now)}, status=201)

    async def get_device(self, request: web.Request) -> web.Response:
        device = self.auth(request)
        timeout = self.wait_seconds(request)
        if device.chat_id is None and timeout and self.may_wait(device):
            self.start_wait(device)
            try:
                with self.notifier.listen(f"device:{device.id}") as event:
                    await wait(event, timeout)
            finally:
                self.end_wait(device)
            device = self.store.device(device.id)
            if device is None:
                raise web.HTTPUnauthorized()
        return web.json_response(device_json(device, self.bot.username, self.store.now()))

    async def relink(self, request: web.Request) -> web.Response:
        device = self.auth(request)
        if device.chat_id is not None:
            return error(409, "already_linked")
        device = self.store.new_link_code(device.id)
        return web.json_response(device_json(device, self.bot.username, self.store.now()))

    async def delete_device(self, request: web.Request) -> web.Response:
        device = self.auth(request)
        self.store.delete_device(device.id)
        log.info("device deleted by the phone")
        return web.Response(status=204)

    async def inbox(self, request: web.Request) -> web.Response:
        device = self.linked(request)
        commands = request.query.get("commands") == "1"
        if not self.may_wait(device):
            return web.json_response({"items": [item_json(i) for i in self.store.inbox(device)] +
                                      (self.store.removals(device) if commands else [])})
        self.start_wait(device)
        try:
            return await self.poll(device, time.monotonic() + self.wait_seconds(request), commands)
        finally:
            self.end_wait(device)

    async def poll(self, device: Device, deadline: float, commands=False) -> web.Response:
        key = f"chat:{device.chat_id}"
        while True:
            if self.notifier.full or time.monotonic() >= deadline:
                items = self.store.inbox(device)
                break
            with self.notifier.listen(key) as event:
                items = self.store.inbox(device)
                if items or (commands and self.store.removals(device)):
                    break
                # a script that may still get its continuation wakes the phone once it settles
                ready = self.store.next_ready_at(device.chat_id)
                left = deadline - time.monotonic()
                if ready is not None:
                    left = min(left, ready - self.store.now() + 0.1)
                await wait(event, max(0.05, left))
            current = self.store.device(device.id)
            if current is None or current.chat_id != device.chat_id:
                raise web.HTTPUnauthorized()
        return web.json_response({"items": [item_json(i) for i in items] +
                                  (self.store.removals(device) if commands else [])})

    def own_item(self, request: web.Request, device: Device):
        item_id = request.match_info["id"]
        owner = self.store.item_size(item_id)  # ownership first, without reading the body
        if owner is None or owner[0] != device.chat_id:
            raise web.HTTPNotFound()
        item = self.store.item(item_id)
        if item is None:
            raise web.HTTPNotFound()
        return item

    async def get_item(self, request: web.Request) -> web.StreamResponse:
        device = self.linked(request)
        if device.id in self.sending:
            raise web.HTTPTooManyRequests()
        self.sending.add(device.id)
        try:
            async with self.bodies:
                item = self.own_item(request, device)
                # from now on an edit of this script comes as its next revision (bot.on_edit)
                self.store.mark_fetched(item.id)
                # files go out as opaque bytes: the phone picks the importer by content and file name, never by
                # this header
                response = web.StreamResponse(headers={"Content-Length": str(len(item.body))})
                response.content_type = "text/plain" if item.kind == "text" else "application/octet-stream"
                if item.kind == "text":
                    response.charset = "utf-8"
                secure(response)  # sent here, before the middleware sees the response
                await response.prepare(request)
                await response.write(item.body)
                await response.write_eof()
                return response
        finally:
            self.sending.discard(device.id)

    async def ack(self, request: web.Request) -> web.Response:
        device = self.linked(request)
        if self.store.db.execute("DELETE FROM removals WHERE device_id=? AND id=?",
                                 (device.id, request.match_info["id"])).rowcount:
            return web.Response(status=204)
        # {"ok": false} when the phone couldn't open the file; an empty body is a success
        failed, reason = False, None
        if request.can_read_body:
            try:
                body = await request.json()
                failed = isinstance(body, dict) and body.get("ok") is False
                if failed and body.get("error") in FAIL_REASONS:
                    reason = body["error"]
            except web.HTTPException:
                raise
            except ValueError:
                pass
        try:
            item = self.own_item(request, device)
        except web.HTTPNotFound:
            return web.Response(status=204)  # already gone: taken by every phone, cancelled or expired
        await self.bot.delivered(item, device, failed, reason)
        return web.Response(status=204)
