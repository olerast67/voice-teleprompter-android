"""SQLite storage: linked phones, scripts waiting for them, and which phone took what.

A script's text or file lives here only until every phone linked to that Telegram chat has taken it, and never
longer than [ITEM_TTL]. What stays after delivery is ids and sizes ([sources]), so that an edit of a delivered
message can still be matched to the script it came from.
"""

from __future__ import annotations

import hashlib
import json
import os
import shutil
import secrets
import sqlite3
import time
from dataclasses import dataclass
from typing import Callable, Optional

ITEM_TTL = 7 * 86400
SOURCE_TTL = 30 * 86400
LINK_TTL = 600
UNLINKED_DEVICE_TTL = 86400
IDLE_DEVICE_TTL = 90 * 86400
SHORT_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"  # no 0/O, 1/I

SCHEMA = """
CREATE TABLE IF NOT EXISTS meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS devices(
    id TEXT PRIMARY KEY,
    token_hash BLOB NOT NULL UNIQUE,
    model TEXT NOT NULL,
    chat_id INTEGER,
    tg_name TEXT,
    lang TEXT NOT NULL DEFAULT 'en',
    link_code TEXT UNIQUE,
    link_short TEXT UNIQUE,
    link_expires INTEGER,
    created INTEGER NOT NULL,
    linked_at INTEGER,
    last_seen INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS devices_chat ON devices(chat_id);
CREATE TABLE IF NOT EXISTS items(
    id TEXT PRIMARY KEY,
    origin TEXT NOT NULL,
    revision INTEGER NOT NULL,
    chat_id INTEGER NOT NULL,
    kind TEXT NOT NULL CHECK (kind IN ('text', 'file')),
    title TEXT NOT NULL,
    filename TEXT,
    mime TEXT,
    body BLOB NOT NULL,
    parts TEXT NOT NULL DEFAULT '[]',
    lang TEXT NOT NULL,
    reply_msg_id INTEGER,
    rename_prompt_id INTEGER,
    created INTEGER NOT NULL,
    updated INTEGER NOT NULL,
    ready_at INTEGER NOT NULL,
    expires INTEGER NOT NULL,
    fetched INTEGER NOT NULL DEFAULT 0,
    forward TEXT
);
CREATE INDEX IF NOT EXISTS items_chat ON items(chat_id, created);
CREATE TABLE IF NOT EXISTS deliveries(
    item_id TEXT NOT NULL REFERENCES items(id) ON DELETE CASCADE,
    device_id TEXT NOT NULL,
    delivered_at INTEGER NOT NULL,
    failed INTEGER NOT NULL DEFAULT 0,
    reason TEXT,
    PRIMARY KEY (item_id, device_id)
);
CREATE TABLE IF NOT EXISTS removals(
    id TEXT PRIMARY KEY,
    device_id TEXT NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
    origin TEXT NOT NULL,
    revision INTEGER NOT NULL,
    expires INTEGER NOT NULL,
    UNIQUE(device_id, origin, revision)
);
CREATE TABLE IF NOT EXISTS sources(
    chat_id INTEGER NOT NULL,
    msg_id INTEGER NOT NULL,
    origin TEXT NOT NULL,
    revision INTEGER NOT NULL,
    single INTEGER NOT NULL,
    title TEXT NOT NULL,
    expires INTEGER NOT NULL,
    PRIMARY KEY (chat_id, msg_id)
);
"""


def token_hash(token: str) -> bytes:
    return hashlib.sha256(token.encode()).digest()


def new_id() -> str:
    return secrets.token_urlsafe(12)


@dataclass
class Device:
    id: str
    model: str
    chat_id: Optional[int]
    tg_name: Optional[str]
    lang: str
    link_code: Optional[str]
    link_short: Optional[str]
    link_expires: Optional[int]
    created: int
    linked_at: Optional[int]
    last_seen: int


@dataclass
class Item:
    id: str
    origin: str
    revision: int
    chat_id: int
    kind: str
    title: str
    filename: Optional[str]
    mime: Optional[str]
    body: bytes
    parts: list  # [[msg_id, start, end], ...] for text built from several messages
    lang: str
    reply_msg_id: Optional[int]
    rename_prompt_id: Optional[int]
    created: int
    updated: int
    ready_at: int
    expires: int
    fetched: int = 0  # a phone has downloaded it: from then on an edit makes a new revision, never a silent change
    forward: Optional[str] = None  # who the forwarded message came from: parts of one text share it

    @property
    def text(self) -> str:
        return self.body.decode("utf-8")


DEVICE_COLS = "id, model, chat_id, tg_name, lang, link_code, link_short, link_expires, created, linked_at, last_seen"
ITEM_COLS = ("id, origin, revision, chat_id, kind, title, filename, mime, body, parts, lang, reply_msg_id, "
             "rename_prompt_id, created, updated, ready_at, expires, fetched, forward")


def _device(row) -> Optional[Device]:
    return Device(*row) if row else None


def _item(row) -> Optional[Item]:
    if not row:
        return None
    values = list(row)
    values[9] = json.loads(values[9])
    return Item(*values)


class Store:
    def __init__(self, path: str, clock: Callable[[], float] = time.time):
        self.clock = clock
        self.path = path
        self.db = sqlite3.connect(path, isolation_level=None)
        self.db.execute("PRAGMA foreign_keys = ON")
        if path != ":memory:":
            self.db.execute("PRAGMA journal_mode = WAL")
            # deleted scripts are overwritten on disk, not just unlinked from the b-tree
            self.db.execute("PRAGMA secure_delete = ON")
        self.db.executescript(SCHEMA)
        for table, name, ddl in (("items", "fetched", "INTEGER NOT NULL DEFAULT 0"), ("items", "forward", "TEXT"),
                                 ("deliveries", "failed", "INTEGER NOT NULL DEFAULT 0"), ("deliveries", "reason", "TEXT")):
            if name not in {r[1] for r in self.db.execute(f"PRAGMA table_info({table})")}:
                self.db.execute(f"ALTER TABLE {table} ADD COLUMN {name} {ddl}")  # a database from before it

    def now(self) -> int:
        return int(self.clock())

    def close(self) -> None:
        self.db.close()

    # meta

    def get_meta(self, key: str) -> Optional[str]:
        row = self.db.execute("SELECT value FROM meta WHERE key = ?", (key,)).fetchone()
        return row[0] if row else None

    def set_meta(self, key: str, value: str) -> None:
        self.db.execute("INSERT INTO meta(key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                        (key, value))

    # devices

    def create_device(self, model: str) -> tuple[Device, str]:
        """A new phone that is not linked yet. Returns it with its secret token (only the hash is stored)."""
        token = secrets.token_urlsafe(32)
        device_id = new_id()
        now = self.now()
        self.db.execute(
            "INSERT INTO devices(id, token_hash, model, created, last_seen) VALUES (?, ?, ?, ?, ?)",
            (device_id, token_hash(token), model, now, now))
        self.new_link_code(device_id)
        return self.device(device_id), token

    def new_link_code(self, device_id: str) -> Device:
        expires = self.now() + LINK_TTL
        while True:
            code = secrets.token_urlsafe(24)
            short = "".join(secrets.choice(SHORT_ALPHABET) for _ in range(6))
            try:
                self.db.execute("UPDATE devices SET link_code = ?, link_short = ?, link_expires = ? WHERE id = ?",
                                (code, short, expires, device_id))
                return self.device(device_id)
            except sqlite3.IntegrityError:
                continue  # a collision of the short code: draw again

    def device(self, device_id: str) -> Optional[Device]:
        return _device(self.db.execute(f"SELECT {DEVICE_COLS} FROM devices WHERE id = ?", (device_id,)).fetchone())

    def device_by_token(self, token: str) -> Optional[Device]:
        return _device(self.db.execute(f"SELECT {DEVICE_COLS} FROM devices WHERE token_hash = ?",
                                       (token_hash(token),)).fetchone())

    def touch(self, device: Device) -> None:
        now = self.now()
        if now - device.last_seen >= 60:
            self.db.execute("UPDATE devices SET last_seen = ? WHERE id = ?", (now, device.id))
            device.last_seen = now

    def device_by_link_code(self, code: str) -> Optional[Device]:
        """The phone waiting to be linked with [code]: the long deep-link code or the 6-letter one."""
        return _device(self.db.execute(
            f"SELECT {DEVICE_COLS} FROM devices WHERE (link_code = ? OR link_short = ?) AND link_expires >= ? "
            "AND chat_id IS NULL", (code, code.upper(), self.now())).fetchone())

    def link(self, code: str, chat_id: int, tg_name: str, lang: str) -> Optional[Device]:
        """Links the phone holding [code] to a chat."""
        now = self.now()
        device = self.device_by_link_code(code)
        if device is None:
            return None
        self.db.execute(
            "UPDATE devices SET chat_id = ?, tg_name = ?, lang = ?, linked_at = ?, link_code = NULL, link_short = NULL, "
            "link_expires = NULL WHERE id = ?", (chat_id, tg_name, lang, now, device.id))
        return self.device(device.id)

    def devices_of(self, chat_id: int) -> list[Device]:
        rows = self.db.execute(f"SELECT {DEVICE_COLS} FROM devices WHERE chat_id = ? ORDER BY linked_at", (chat_id,))
        return [_device(r) for r in rows]

    def delete_device(self, device_id: str) -> None:
        device = self.device(device_id)
        self.db.execute("DELETE FROM deliveries WHERE device_id = ?", (device_id,))
        self.db.execute("DELETE FROM devices WHERE id = ?", (device_id,))
        if device is not None and device.chat_id is not None and not self.devices_of(device.chat_id):
            # the last phone of this chat is gone: nothing is kept for nobody
            self.db.execute("DELETE FROM items WHERE chat_id = ?", (device.chat_id,))
            self.db.execute("DELETE FROM sources WHERE chat_id = ?", (device.chat_id,))

    def forget_chat(self, chat_id: int) -> None:
        """The person blocked the bot: everything of theirs goes."""
        for d in self.devices_of(chat_id):
            self.delete_device(d.id)
        self.db.execute("DELETE FROM items WHERE chat_id = ?", (chat_id,))
        self.db.execute("DELETE FROM sources WHERE chat_id = ?", (chat_id,))

    # items

    def add_item(self, *, chat_id: int, kind: str, title: str, body: bytes, lang: str, ready_at: int,
                 filename: Optional[str] = None, mime: Optional[str] = None, parts: Optional[list] = None,
                 origin: Optional[str] = None, revision: int = 1, item_id: Optional[str] = None,
                 reply_msg_id: Optional[int] = None, forward: Optional[str] = None) -> Item:
        now = self.now()
        item_id = item_id or new_id()
        self.db.execute(
            "INSERT INTO items(id, origin, revision, chat_id, kind, title, filename, mime, body, parts, lang, "
            "reply_msg_id, created, updated, ready_at, expires, forward) "
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            (item_id, origin or item_id, revision, chat_id, kind, title, filename, mime, body, json.dumps(parts or []),
             lang, reply_msg_id, now, now, ready_at, now + ITEM_TTL, forward))
        return self.item(item_id)

    def item(self, item_id: str) -> Optional[Item]:
        return _item(self.db.execute(f"SELECT {ITEM_COLS} FROM items WHERE id = ?", (item_id,)).fetchone())

    def update_item(self, item: Item, **fields) -> Item:
        if "parts" in fields:
            fields["parts"] = json.dumps(fields["parts"])
        sets = ", ".join(f"{k} = ?" for k in fields)
        self.db.execute(f"UPDATE items SET {sets} WHERE id = ?", (*fields.values(), item.id))
        return self.item(item.id)

    def mark_fetched(self, item_id: str) -> None:
        self.db.execute("UPDATE items SET fetched = 1 WHERE id = ?", (item_id,))

    def item_size(self, item_id: str) -> Optional[tuple[int, str]]:
        """(chat_id, kind) and nothing else: the API checks ownership before it reads a body of up to 20 MB."""
        row = self.db.execute("SELECT chat_id, kind FROM items WHERE id = ?", (item_id,)).fetchone()
        return (row[0], row[1]) if row else None

    def delete_item(self, item_id: str) -> None:
        self.db.execute("DELETE FROM items WHERE id = ?", (item_id,))

    def items_of(self, chat_id: int) -> list[Item]:
        rows = self.db.execute(f"SELECT {ITEM_COLS} FROM items WHERE chat_id = ? ORDER BY created", (chat_id,))
        return [_item(r) for r in rows]

    def last_text_item(self, chat_id: int) -> Optional[Item]:
        return _item(self.db.execute(
            f"SELECT {ITEM_COLS} FROM items WHERE chat_id = ? AND kind = 'text' ORDER BY updated DESC, rowid DESC LIMIT 1",
            (chat_id,)).fetchone())

    def item_by_rename_prompt(self, chat_id: int, prompt_id: int) -> Optional[Item]:
        return _item(self.db.execute(f"SELECT {ITEM_COLS} FROM items WHERE chat_id = ? AND rename_prompt_id = ?",
                                     (chat_id, prompt_id)).fetchone())

    def total_bytes(self) -> int:
        """All the scripts waiting on the server, every chat together."""
        return self.db.execute("SELECT coalesce(sum(length(body)), 0) FROM items").fetchone()[0]

    def free_bytes(self) -> int:
        """Free space on the disk that holds the database."""
        if self.path == ":memory:":
            return 1 << 62
        return shutil.disk_usage(os.path.dirname(os.path.abspath(self.path))).free

    def pending_stats(self, chat_id: int) -> tuple[int, int]:
        n, size = self.db.execute("SELECT count(*), coalesce(sum(length(body)), 0) FROM items WHERE chat_id = ?",
                                  (chat_id,)).fetchone()
        return n, size

    def delivered_to(self, item_id: str) -> list[str]:
        return [r[0] for r in self.db.execute("SELECT device_id FROM deliveries WHERE item_id = ?", (item_id,))]

    def inbox(self, device: Device) -> list[Item]:
        rows = self.db.execute(
            f"SELECT {ITEM_COLS} FROM items WHERE chat_id = ? AND ready_at <= ? AND id NOT IN "
            "(SELECT item_id FROM deliveries WHERE device_id = ?) ORDER BY created",
            (device.chat_id, self.now(), device.id))
        return [_item(r) for r in rows]

    def next_ready_at(self, chat_id: int) -> Optional[int]:
        row = self.db.execute("SELECT min(ready_at) FROM items WHERE chat_id = ? AND ready_at > ?",
                              (chat_id, self.now())).fetchone()
        return row[0]

    def mark_delivered(self, item: Item, device: Device, failed: bool = False, reason: Optional[str] = None) -> None:
        self.db.execute(
            "INSERT OR IGNORE INTO deliveries(item_id, device_id, delivered_at, failed, reason) VALUES (?, ?, ?, ?, ?)",
            (item.id, device.id, self.now(), 1 if failed else 0, reason if failed else None))

    def failed_on(self, item_id: str) -> dict[str, Optional[str]]:
        """The phones that took the script but couldn't open it, with the reason each one gave."""
        return dict(self.db.execute("SELECT device_id, reason FROM deliveries WHERE item_id = ? AND failed = 1",
                                    (item_id,)).fetchall())

    def fully_delivered(self, item: Item) -> bool:
        devices = {d.id for d in self.devices_of(item.chat_id)}
        return bool(devices) and devices <= set(self.delivered_to(item.id))

    # sources: which Telegram message became which script, kept after delivery for edits

    def remember_sources(self, item: Item) -> None:
        msg_ids = [p[0] for p in item.parts]
        single = 1 if len(msg_ids) == 1 else 0
        for msg_id in msg_ids:
            self.db.execute(
                "INSERT INTO sources(chat_id, msg_id, origin, revision, single, title, expires) VALUES (?, ?, ?, ?, ?, ?, ?) "
                "ON CONFLICT(chat_id, msg_id) DO UPDATE SET origin = excluded.origin, revision = excluded.revision, "
                "single = excluded.single, title = excluded.title, expires = excluded.expires",
                (item.chat_id, msg_id, item.origin, item.revision, single, item.title, self.now() + SOURCE_TTL))

    def forget_sources(self, chat_id: int, msg_ids: list[int]) -> None:
        for msg_id in msg_ids:
            self.db.execute("DELETE FROM sources WHERE chat_id = ? AND msg_id = ?", (chat_id, msg_id))

    def last_sources(self, chat_id):
        return self.db.execute(
            "SELECT msg_id,title FROM sources WHERE chat_id=? AND expires>? AND origin=("
            "SELECT origin FROM sources WHERE chat_id=? AND expires>? ORDER BY msg_id DESC LIMIT 1) ORDER BY msg_id",
            (chat_id, self.now(), chat_id, self.now())).fetchall()

    def request_removal(self, chat_id, origin, revision):
        if not self.db.execute("SELECT 1 FROM sources WHERE chat_id=? AND origin=? AND revision=? AND expires>?",
                               (chat_id, origin, revision, self.now())).fetchone():
            return False
        for device in self.devices_of(chat_id):
            self.db.execute("INSERT OR IGNORE INTO removals VALUES(?,?,?,?,?)",
                            (new_id(), device.id, origin, revision, self.now() + ITEM_TTL))
        return True

    def removals(self, device):
        rows = self.db.execute("SELECT id,origin,revision FROM removals WHERE device_id=? AND expires>? LIMIT 50",
                               (device.id, self.now()))
        return [dict(id=row[0], origin=row[1], revision=row[2], kind="delete") for row in rows]

    def source(self, chat_id: int, msg_id: int) -> Optional[tuple[str, int, bool, str]]:
        row = self.db.execute("SELECT origin, revision, single, title FROM sources WHERE chat_id = ? AND msg_id = ?",
                              (chat_id, msg_id)).fetchone()
        return (row[0], row[1], bool(row[2]), row[3]) if row else None

    def item_by_origin(self, chat_id: int, origin: str) -> Optional[Item]:
        return _item(self.db.execute(
            f"SELECT {ITEM_COLS} FROM items WHERE chat_id = ? AND origin = ? ORDER BY revision DESC LIMIT 1",
            (chat_id, origin)).fetchone())

    # cleanup

    def expired_items(self) -> list[Item]:
        rows = self.db.execute(f"SELECT {ITEM_COLS} FROM items WHERE expires < ?", (self.now(),))
        return [_item(r) for r in rows]

    def sweep(self) -> None:
        now = self.now()
        self.db.execute("DELETE FROM devices WHERE chat_id IS NULL AND created < ?", (now - UNLINKED_DEVICE_TTL,))
        self.db.execute("UPDATE devices SET link_code = NULL, link_short = NULL, link_expires = NULL "
                        "WHERE link_expires IS NOT NULL AND link_expires < ?", (now,))
        for (device_id,) in self.db.execute("SELECT id FROM devices WHERE last_seen < ?",
                                            (now - IDLE_DEVICE_TTL,)).fetchall():
            self.delete_device(device_id)
        self.db.execute("DELETE FROM sources WHERE expires < ?", (now,))
        self.db.execute("DELETE FROM removals WHERE expires < ?", (now,))
