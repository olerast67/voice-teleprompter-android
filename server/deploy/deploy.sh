#!/usr/bin/env bash
# Puts the committed server/ onto artel-vps:
#   server/deploy/deploy.sh
#
# 1. packs server/ from git HEAD (uncommitted changes are left out);
# 2. on the server: system user suflyor (no shell, no home), a new release in /opt/suflyor/releases/<time>, the venv
#    from requirements.lock with hashes, the link /opt/suflyor/app, the systemd unit, /etc/suflyor/bot.env if missing,
#    the Caddy site (checked before reload; a failed check puts the old file back);
# 3. starts the service only when bot.env holds a token. Set it once with
#    ssh -t artel-vps set-bot-token BOT_TOKEN /etc/suflyor/bot.env
#    and run this script again (or `systemctl enable --now suflyor-inbox`).
# Nothing of the other projects is touched: no shared files are edited, only suflyor-* files are added.
# Roll back: ln -sfn /opt/suflyor/releases/<previous> /opt/suflyor/app && systemctl restart suflyor-inbox
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT/server"
if ! git diff --quiet HEAD -- . ; then
  echo "warning: server/ has uncommitted changes, they are NOT deployed" >&2
fi
REV="$(git rev-parse --short HEAD)"
TS="$(date +%Y%m%d-%H%M%S)-$REV"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
git archive --format=tar HEAD -- suflyor_inbox requirements.lock deploy | gzip > "$TMP/app.tgz"

UP="$(ssh -o BatchMode=yes artel-vps 'mktemp -d /tmp/suflyor-deploy.XXXXXXXX')"
case "$UP" in /tmp/suflyor-deploy.*) ;; *) echo "no upload folder on the server" >&2; exit 1 ;; esac
scp -q "$TMP/app.tgz" "artel-vps:$UP/"

ssh -o BatchMode=yes artel-vps "TS=$TS UP=$UP bash -s" <<'REMOTE'
set -euo pipefail
trap 'rm -rf "$UP"' EXIT
[ "$(stat -c '%U %a' "$UP")" = "root 700" ] || { echo "$UP is not root 700" >&2; exit 1; }

id -u suflyor >/dev/null 2>&1 || useradd --system --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin suflyor

install -d -m 755 -o root -g root /opt/suflyor
install -d -m 750 -o root -g suflyor /opt/suflyor/releases
REL=/opt/suflyor/releases/$TS
install -d -m 750 -o root -g suflyor "$REL"
tar xzf "$UP/app.tgz" -C "$REL"
[ -x /opt/suflyor/.venv/bin/python ] || python3.12 -m venv /opt/suflyor/.venv
/opt/suflyor/.venv/bin/pip install -q --disable-pip-version-check --require-hashes -r "$REL/requirements.lock"
chown -R root:suflyor "$REL" && chmod -R u=rwX,g=rX,o= "$REL"
chmod -R go-w /opt/suflyor/.venv
ln -sfn "$REL" /opt/suflyor/app

install -d -m 750 -o root -g suflyor /etc/suflyor
if [ ! -f /etc/suflyor/bot.env ]; then
  install -m 640 -o root -g suflyor /dev/null /etc/suflyor/bot.env
  echo "BOT_TOKEN=" > /etc/suflyor/bot.env
fi
chown root:suflyor /etc/suflyor/bot.env && chmod 640 /etc/suflyor/bot.env

install -m 644 -o root -g root "$REL/deploy/suflyor-inbox.service" /etc/systemd/system/suflyor-inbox.service
systemctl daemon-reload

SITE=/etc/caddy/sites/suflyor.caddy
if ! cmp -s "$REL/deploy/suflyor.caddy" "$SITE"; then
  [ -f "$SITE" ] && cp "$SITE" "$SITE.bak"
  install -m 644 -o root -g root "$REL/deploy/suflyor.caddy" "$SITE"
  if runuser -u caddy -- env HOME=/var/lib/caddy caddy validate --config /etc/caddy/Caddyfile >/dev/null 2>&1; then
    systemctl reload caddy
    echo "caddy: suflyor.olerast.com applied"
  else
    echo "caddy: the config failed the check, the previous one stays" >&2
    if [ -f "$SITE.bak" ]; then mv "$SITE.bak" "$SITE"; else rm -f "$SITE"; fi
    exit 1
  fi
fi

if grep -Eq '^BOT_TOKEN=[0-9]{5,}:[A-Za-z0-9_-]{30,}$' /etc/suflyor/bot.env; then
  systemctl enable -q suflyor-inbox
  systemctl restart suflyor-inbox
  sleep 4
  systemctl is-active suflyor-inbox
  journalctl -u suflyor-inbox -n 12 --no-pager -o cat
else
  echo "no token yet: ssh -t artel-vps set-bot-token BOT_TOKEN /etc/suflyor/bot.env, then run deploy.sh again"
fi
ls -1dt /opt/suflyor/releases/* | tail -n +6 | xargs -r rm -rf
REMOTE
echo "deployed: $TS"
