#!/usr/bin/env bash
# Deploy the Discord onboarding sidecar to prod.
#
# Performs EXACTLY ONE minecraft recreate — the one needed to activate
# CONSOLE_IN_NAMED_PIPE so the console FIFO lands on /data. Starting the sidecar
# afterwards targets only the discord-bot service and does NOT touch the mc
# container. No bare `docker compose up -d` (which would reconcile — and possibly
# recreate — every service).
#
# Preconditions (delivered via your normal bundle sync of merged main):
#   - server/compose.yml contains CONSOLE_IN_NAMED_PIPE + the discord-bot service
#   - server/discord-bot/ source is present
#   - server/discord-bot/.env exists (holds the bot token)
set -euo pipefail

cd "$(dirname "$0")/.."   # -> server/
COMPOSE=(docker compose -f compose.yml)
PIPE=data/.console.in

fail() { echo "ERROR: $*" >&2; exit 1; }

grep -q 'CONSOLE_IN_NAMED_PIPE' compose.yml || fail "compose.yml lacks CONSOLE_IN_NAMED_PIPE — deliver merged main first."
grep -q 'discord-bot:' compose.yml         || fail "compose.yml lacks the discord-bot service — deliver merged main first."
[ -d discord-bot ]                         || fail "server/discord-bot/ source missing — deliver merged main first."
[ -f discord-bot/.env ]                    || fail "server/discord-bot/.env missing — place it first (never commit it)."

# State dir for the bot's SQLite DB. itzg + the node image both run as uid 1000;
# create it owned by the current user (uid 1000 on this host) so the container can write.
mkdir -p discord-bot/state

echo
echo "This will RECREATE the 'minecraft' container ONCE to activate the console pipe."
echo "It is save-safe (no worldgen), but players are briefly disconnected."
read -r -p "Proceed? [y/N] " ans
[ "${ans:-}" = "y" ] || { echo "aborted."; exit 1; }

# ---- THE one recreate: activates CONSOLE_IN_NAMED_PIPE=/data/.console.in ----
"${COMPOSE[@]}" up -d minecraft

# Wait for the relocated FIFO to appear (server boot).
printf 'waiting for %s' "$PIPE"
for _ in $(seq 1 60); do
  [ -p "$PIPE" ] && { printf ' ✓\n'; break; }
  printf '.'; sleep 5
done
[ -p "$PIPE" ] || fail "FIFO $PIPE never appeared — check: docker logs new-haven"

# ---- Start ONLY the sidecar — does not touch the mc container ----
"${COMPOSE[@]}" up -d --build discord-bot

echo
echo "✅ Deployed. The bot registers commands + posts the link prompt, and logs a"
echo "   reconcile report to the admin channel."
echo "   Next: backfill pre-bot players with /admin link. Whitelist ENFORCEMENT stays"
echo "   off until you enable it (whitelist on) — the bot never toggles it."
