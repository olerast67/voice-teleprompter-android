"""A thin Bot API client: JSON calls, long polling and file downloads, nothing else."""

from __future__ import annotations

import asyncio
import logging
from typing import Any, Optional

import aiohttp

log = logging.getLogger(__name__)


class TelegramError(Exception):
    def __init__(self, method: str, description: str, code: int = 0):
        super().__init__(f"{method}: {description}")
        self.description = description
        self.code = code


class Telegram:
    def __init__(self, token: str, base: str = "https://api.telegram.org"):
        self._token = token
        self._base = base.rstrip("/")
        self._session: Optional[aiohttp.ClientSession] = None

    async def start(self) -> None:
        self._session = aiohttp.ClientSession(timeout=aiohttp.ClientTimeout(total=None, sock_connect=15, sock_read=70))

    async def close(self) -> None:
        if self._session:
            await self._session.close()

    async def call(self, method: str, **params: Any) -> Any:
        payload = {k: v for k, v in params.items() if v is not None}
        for attempt in range(3):
            options = {"json": payload}
            if method == "sendDocument" and isinstance(payload.get("document"), bytes):
                form = aiohttp.FormData()
                form.add_field("chat_id", str(payload["chat_id"]))
                form.add_field("document", payload["document"], filename="script.txt", content_type="text/plain")
                options = {"data": form}
            async with self._session.post(f"{self._base}/bot{self._token}/{method}", **options) as r:
                data = await r.json(content_type=None)
            if data.get("ok"):
                return data["result"]
            retry = (data.get("parameters") or {}).get("retry_after")
            if r.status == 429 and retry is not None and attempt < 2:
                await asyncio.sleep(min(int(retry), 30))
                continue
            raise TelegramError(method, data.get("description", "unknown error"), data.get("error_code", r.status))
        raise TelegramError(method, "too many retries")

    async def quiet(self, method: str, **params: Any) -> Any:
        """A call whose failure must not stop the caller (editing an old reply, answering a button)."""
        try:
            return await self.call(method, **params)
        except (TelegramError, aiohttp.ClientError, asyncio.TimeoutError) as e:
            description = getattr(e, "description", type(e).__name__)
            # an edit that changes nothing (a part was edited back to the same word count) is not a failure
            if "message is not modified" not in description:
                log.info("%s failed: %s", method, description)
            return None

    async def download(self, file_id: str, max_bytes: int) -> bytes:
        info = await self.call("getFile", file_id=file_id)
        path = info.get("file_path")
        if not path or (info.get("file_size") or 0) > max_bytes:
            raise TelegramError("getFile", "file too big or not available")
        async with self._session.get(f"{self._base}/file/bot{self._token}/{path}") as r:
            if r.status != 200:
                raise TelegramError("download", f"HTTP {r.status}", r.status)
            chunks, size = [], 0
            async for chunk in r.content.iter_chunked(65536):
                size += len(chunk)
                if size > max_bytes:
                    raise TelegramError("download", "file too big")
                chunks.append(chunk)
            return b"".join(chunks)
