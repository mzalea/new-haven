#!/usr/bin/env bash
# Isolated bot service update. Minecraft, .env and SQLite state are never synced.
set -euo pipefail
: "${NH_PROD_ROOT:?}" "${NH_SOURCE_REPO:?}"
LOCK_ROOT="${NH_HANDOFF_LOCK_ROOT:-${XDG_RUNTIME_DIR:-/tmp}/new-haven-handoffs}"
mkdir -p "$LOCK_ROOT"
exec 9>"$LOCK_ROOT/prod.lock"
flock -w 1800 9
TARGET="$NH_PROD_ROOT/server/discord-bot"
[[ -f "$TARGET/.env" && -d "$TARGET/state" ]] || { echo 'Bot private configuration/state missing' >&2; exit 1; }
BACKUP="$(mktemp -d "$NH_PROD_ROOT/.newhaven-bot.XXXXXXXX")"
# Compare bytes for both delivery and compensation of timestamp-normalized inputs.
rsync -ac --exclude='.env' --exclude='*.env' --exclude='state/' --exclude='node_modules/' "$TARGET/" "$BACKUP/"
complete=0
cleanup() {
  local result=$?
  if [[ "$complete" != 1 ]]; then
    rsync -ac --delete --exclude='.env' --exclude='*.env' --exclude='state/' --exclude='node_modules/' "$BACKUP/" "$TARGET/" || true
    echo "Bot update failed; source restored. Inspect service health; backup retained at $BACKUP" >&2
  else rm -rf -- "$BACKUP"; fi
  exit "$result"
}
trap cleanup EXIT
rsync -ac --delete --exclude='.env' --exclude='*.env' --exclude='state/' --exclude='node_modules/' "$NH_SOURCE_REPO/server/discord-bot/" "$TARGET/"
cd "$NH_PROD_ROOT/server"
docker compose build discord-bot
docker compose up -d --no-build --no-deps discord-bot
[[ "$(docker compose ps --status running --services discord-bot)" == 'discord-bot' ]] || exit 1
complete=1
