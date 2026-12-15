"""Wakes long-polling phones when something arrives for them."""

from __future__ import annotations

import asyncio
from contextlib import contextmanager
from typing import Iterator


class Notifier:
    def __init__(self, max_waiters: int = 2000):
        self._events: dict[str, set[asyncio.Event]] = {}
        self.max_waiters = max_waiters
        self.waiters = 0

    @contextmanager
    def listen(self, key: str) -> Iterator[asyncio.Event]:
        """Register before checking the state, then wait: a notify between the check and the wait is not lost."""
        event = asyncio.Event()
        self._events.setdefault(key, set()).add(event)
        self.waiters += 1
        try:
            yield event
        finally:
            self.waiters -= 1
            events = self._events.get(key)
            if events is not None:
                events.discard(event)
                if not events:
                    del self._events[key]

    def notify(self, key: str) -> None:
        for event in self._events.get(key, ()):
            event.set()

    def notify_later(self, key: str, delay: float) -> None:
        asyncio.get_running_loop().call_later(max(0.0, delay) + 0.05, self.notify, key)

    @property
    def full(self) -> bool:
        return self.waiters >= self.max_waiters


async def wait(event: asyncio.Event, timeout: float) -> bool:
    try:
        await asyncio.wait_for(event.wait(), timeout)
        return True
    except asyncio.TimeoutError:
        return False
