# Suflyor inbox: @suflyorbot

The server behind the Telegram option of Suflyor (the online APK). A person links their phone to the bot once, then sends or
forwards scripts to the bot as messages or files, and Suflyor takes them the next time it is open.

One Python process (`python -m suflyor_inbox`): the bot by long polling, a small HTTP API for the phones and a cleanup
every 10 minutes. One dependency, aiohttp. SQLite database.

## What it keeps

- A script (text or file) until every phone linked to that chat has taken it, 7 days at most. Deleted rows are
  overwritten on disk (`secure_delete`).
- For 30 days after that: which Telegram message became which script (ids and the title), so that an edit of the
  message can update the script on the phone.
- Linked phones: the model name the phone reported, the Telegram name (@username or first name), the chat id, the
  SHA-256 of the phone's token, dates. A phone that hasn't called for 90 days is dropped. Blocking the bot deletes all
  of it at once.
- Logs have no texts, titles or names.
- Limits: 50 scripts or 100 MB waiting per chat, a file of 20 MB at most, 2 GB waiting on the whole server, and 1 GB of
  the disk always left free. Past a limit the bot says so and stores nothing (`bot.py`, `MAX_*` and `MIN_FREE_BYTES`).

Telegram delivers messages to bots unencrypted, so the server sees the script while it waits for the phone.

## API

All calls but the first need `Authorization: Bearer <token>`.

| Call | |
|---|---|
| `POST /v1/devices` `{"model": "..."}` | new phone: `token`, `link.url` (t.me deep link), `link.short` (6 characters for `/link`) |
| `GET /v1/devices/me?wait=25` | `{linked, telegram, model}`; while not linked, waits up to 25 s for the link |
| `POST /v1/devices/me/link` | a fresh link code |
| `POST /v1/send` | Linked device only. JSON text field, up to 400,000 characters, 50 per chat per hour. Sent to the owning chat as a message or script.txt. Update the Caddy body limit for this route before rollout. |
| `DELETE /v1/devices/me` | disconnect |
| `GET /v1/inbox?wait=25` | scripts waiting for this phone: `id, origin, revision, kind, title, filename, size, created` |
| `GET /v1/items/{id}` | the text (`text/plain; charset=utf-8`) or the file (`application/octet-stream`) |
| `POST /v1/items/{id}/ack` | taken; the script is deleted once every linked phone took it |

A script edited in the bot chat after delivery comes again with the same `origin` and a higher `revision`.

## Resending and removal

The bot uses the original message IDs for `/last`. Telegram forwards them into the same chat and the bot
queues a fresh copy. Deleted or protected originals may be unavailable. No extra body is retained after delivery.
Phones that request `GET /v1/inbox?commands=1` also receive pending delete records with an origin and revision.
The phone checks its local snapshot and acknowledges the command through the existing item endpoint.
Commands expire after seven days or when the device is unlinked.

## Tests

```
uv venv .venv && uv pip install -r requirements.lock pytest
.venv/bin/python -m pytest
```

## Deploy

`server/deploy/deploy.sh` (see the comment at its top). The unit runs as its own user with a systemd sandbox that
hides the other projects on the server.
