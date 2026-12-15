"""Runs the bot (long polling), the phone API and the hourly cleanup in one process."""

from __future__ import annotations

import asyncio
import logging
import os
import signal

from aiohttp import web

from .api import Api
from .bot import Bot
from .notifier import Notifier
from .store import Store
from .telegram import Telegram

log = logging.getLogger("suflyor_inbox")
SWEEP_EVERY = 600


async def sweeper(bot: Bot) -> None:
    while True:
        await asyncio.sleep(SWEEP_EVERY)
        try:
            await bot.sweep()
        except asyncio.CancelledError:
            raise
        except Exception:
            log.exception("sweep failed")


async def main() -> None:
    token = os.environ.get("BOT_TOKEN", "").strip()
    if not token:
        raise SystemExit("BOT_TOKEN is not set")
    db_path = os.environ.get("SUFLYOR_DB", "inbox.db")
    host = os.environ.get("SUFLYOR_HOST", "127.0.0.1")
    port = int(os.environ.get("SUFLYOR_PORT", "8120"))

    store = Store(db_path)
    tg = Telegram(token, os.environ.get("TELEGRAM_API", "https://api.telegram.org"))
    await tg.start()
    notifier = Notifier()
    bot = Bot(store, tg, notifier)
    await bot.setup()
    await bot.sweep()

    runner = web.AppRunner(Api(store, bot, notifier).app(), access_log=None)
    await runner.setup()
    await web.TCPSite(runner, host, port).start()
    log.info("listening on %s:%d as @%s", host, port, bot.username)

    stop = asyncio.Event()
    loop = asyncio.get_running_loop()
    for sig in (signal.SIGTERM, signal.SIGINT):
        try:
            loop.add_signal_handler(sig, stop.set)
        except NotImplementedError:  # Windows, local runs
            pass
    tasks = [asyncio.create_task(bot.poll()), asyncio.create_task(sweeper(bot))]
    await asyncio.wait([asyncio.create_task(stop.wait()), *tasks], return_when=asyncio.FIRST_COMPLETED)
    for task in tasks:
        task.cancel()
    await asyncio.gather(*tasks, return_exceptions=True)
    await runner.cleanup()
    await tg.close()
    store.close()


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(name)s: %(message)s")
    # aiohttp's client logs full URLs at debug level, and the bot's URLs carry its token
    logging.getLogger("aiohttp").setLevel(logging.WARNING)
    asyncio.run(main())
