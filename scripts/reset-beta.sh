#!/usr/bin/env bash
# Reset the BETA server safely and repeatably. BETA-ONLY — never touches prod.
#
#   scripts/reset-beta.sh --player          # wipe only your character (fresh onboarding), keep the world
#   scripts/reset-beta.sh --world           # fresh world (itzg regenerates on start)
#   scripts/reset-beta.sh --player --world  # both
#
# Every mode: announce + save-all flush + save-off -> graceful stop -> timestamped
# backup -> apply the wipe -> start -> wait healthy -> save-on. Reuses the save-safe
# primitives in scripts/deploy/lib-safe-restart.sh.
#
# Feedback safety: the /feedback outbox (events.jsonl) and its projections live in the
# server /data root, OUTSIDE world/. They are ALWAYS copied into the backup and are
# NEVER wiped by either flag.
#
# Env:
#   NH_BETA_ROOT     permanent beta home holding server/beta + the world (default: this
#                    checkout). Set it on Arcturus; refuses an ephemeral runner checkout.
#   NH_PLAYER_UUID   UUID wiped by --player (default: SirZalea 869df9f2-…).
#   NH_COUNTDOWN     stop countdown (default "5 3 2 1" — beta is usually empty).
#   NH_RESOLVE_ONLY  "1" -> print resolved paths and exit before any side effect.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

# --- args ---
DO_PLAYER=0; DO_WORLD=0
for a in "$@"; do
  case "$a" in
    --player) DO_PLAYER=1 ;;
    --world)  DO_WORLD=1 ;;
    -h|--help) sed -n '2,25p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "unknown arg: $a" >&2; echo "usage: $0 [--player] [--world]" >&2; exit 2 ;;
  esac
done
if [ "$DO_PLAYER" = 0 ] && [ "$DO_WORLD" = 0 ]; then
  echo "nothing to do: pass --player and/or --world" >&2
  echo "usage: $0 [--player] [--world]" >&2
  exit 2
fi

PLAYER_UUID="${NH_PLAYER_UUID:-869df9f2-9e26-49c2-9147-a99a1d774996}"
export NH_COUNTDOWN="${NH_COUNTDOWN:-5 3 2 1}"

# --- beta wiring (mirrors scripts/deploy/silent-reload.sh) ---
NH_ROOT="${NH_BETA_ROOT:-$REPO_ROOT}"
case "$NH_ROOT" in
  */actions-runner/_work/*)
    echo "[FATAL] NH_BETA_ROOT resolves to an ephemeral runner checkout ($NH_ROOT)." >&2
    echo "        Set NH_BETA_ROOT to the permanent beta checkout on Arcturus." >&2
    exit 1 ;;
esac
export NH_COMPOSE_FILE="$NH_ROOT/server/beta/compose.yml"
export NH_SERVICE="minecraft"
export NH_CONTAINER="new-haven-beta"
export NH_CONSOLE="pipe"
export NH_EXEC_USER="${NH_EXEC_USER:-1000}"

# Hard prod guard: only ever operate on the beta compose.
case "$NH_COMPOSE_FILE" in
  */server/beta/compose.yml) : ;;
  *) echo "[FATAL] reset-beta only operates on server/beta/compose.yml (got $NH_COMPOSE_FILE)." >&2; exit 1 ;;
esac

DATA_DIR="$(dirname "$NH_COMPOSE_FILE")/data"   # .../server/beta/data
WORLD_DIR="$DATA_DIR/world"
BACKUP_ROOT="$NH_ROOT/server/beta/backups"
TS="$(date -u +%Y%m%dT%H%M%SZ)"
BACKUP_DIR="$BACKUP_ROOT/reset-$TS"

if [ "${NH_RESOLVE_ONLY:-0}" = "1" ]; then
  printf 'NH_COMPOSE_FILE=%s\nDATA_DIR=%s\nWORLD_DIR=%s\nBACKUP_DIR=%s\nPLAYER_UUID=%s\nDO_PLAYER=%s DO_WORLD=%s\n' \
    "$NH_COMPOSE_FILE" "$DATA_DIR" "$WORLD_DIR" "$BACKUP_DIR" "$PLAYER_UUID" "$DO_PLAYER" "$DO_WORLD"
  exit 0
fi

# shellcheck source=deploy/lib-safe-restart.sh
source "$SCRIPT_DIR/deploy/lib-safe-restart.sh"
[ -f "$NH_COMPOSE_FILE" ] || die "beta compose not found at $NH_COMPOSE_FILE"

log "=== New Haven BETA reset ($([ "$DO_WORLD" = 1 ] && printf 'world '; [ "$DO_PLAYER" = 1 ] && printf 'player')) ==="
log "compose: $NH_COMPOSE_FILE"

# 1. Save-safe stop.
nh_pre_stop_save
nh_graceful_stop

# 2. Backup — ALWAYS preserve the feedback outbox + projections (they sit outside world/).
mkdir -p "$BACKUP_DIR"
for f in events.jsonl feedback-status.json feedback-online.json; do
  if [ -f "$DATA_DIR/$f" ]; then cp -a "$DATA_DIR/$f" "$BACKUP_DIR/$f"; log "preserved $f"; fi
done
if [ -d "$NH_ROOT/server/beta/feedback-state" ]; then
  cp -a "$NH_ROOT/server/beta/feedback-state" "$BACKUP_DIR/feedback-state"; log "preserved feedback-state/"
fi

# 3. Player wipe (character only; world kept). Backup then remove.
if [ "$DO_PLAYER" = 1 ]; then
  log "wiping player $PLAYER_UUID (backup -> $BACKUP_DIR/player)"
  mkdir -p "$BACKUP_DIR/player"
  moved=0
  for p in \
    "$WORLD_DIR/playerdata/$PLAYER_UUID.dat" \
    "$WORLD_DIR/playerdata/$PLAYER_UUID.dat_old" \
    "$WORLD_DIR/playerdata/$PLAYER_UUID.cosarmor" \
    "$WORLD_DIR/stats/$PLAYER_UUID.json" \
    "$WORLD_DIR/advancements/$PLAYER_UUID.json"
  do
    [ -e "$p" ] || continue
    cp -a "$p" "$BACKUP_DIR/player/"; rm -f "$p"; moved=$((moved + 1))
  done
  if [ -d "$WORLD_DIR/deaths/$PLAYER_UUID" ]; then
    cp -a "$WORLD_DIR/deaths/$PLAYER_UUID" "$BACKUP_DIR/player/deaths-$PLAYER_UUID"
    rm -rf "$WORLD_DIR/deaths/$PLAYER_UUID"; moved=$((moved + 1))
  fi
  log "player files reset: $moved"
fi

# 4. World wipe (fresh regen). itzg recreates the world + re-applies datapacks on start.
if [ "$DO_WORLD" = 1 ]; then
  if [ -d "$WORLD_DIR" ]; then log "moving world aside -> $BACKUP_DIR/world"; mv "$WORLD_DIR" "$BACKUP_DIR/world"; fi
  mkdir -p "$WORLD_DIR"
  log "fresh empty world at $WORLD_DIR"
fi

# 5. Start + wait healthy + re-enable autosave.
nh_start
nh_wait_healthy
nh_post_start_save_on

log "=== beta reset complete (backup: $BACKUP_DIR) ==="
[ "$DO_WORLD" = 1 ] && log "world regenerates on first join; the next deploy or silent-reload re-syncs datapacks."
exit 0
