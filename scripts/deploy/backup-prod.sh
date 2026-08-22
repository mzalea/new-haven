#!/usr/bin/env bash
# Pre-deploy prod backup — the HARD GATE before any prod deploy (spike §4b).
# Snapshots the live world + mods + config BEFORE the deploy touches anything,
# and FAILS CLOSED: if the snapshot does not complete, this exits non-zero and
# the deploy workflow aborts (deploy-prod.yml runs this first and stops on
# failure). Mod-set changes are the dangerous class and must be beta-soaked and
# backed up before reaching here.
#
# Two backends, chosen by NH_BACKUP_MODE:
#   restic  (intended path) — restic -> Backblaze B2. Repo/keys come from env
#           (RESTIC_REPOSITORY, RESTIC_PASSWORD, B2 creds); NO secrets baked here.
#   local   (fallback)      — a labeled local tarball with a matching restore path.
#
# Runs ON THE VPS (where the live world lives), invoked over SSH by the runner
# before the rsync + restart. First arg selects the action:
#   backup   (default) — take a snapshot; fail closed if it did not complete
#   restore <id|path>  — restore a snapshot (restic id, or tarball path in local mode)
#
# Env (NO secrets in this file — all provided by the environment/.env on the VPS):
#   NH_BACKUP_MODE     restic | local            (default: local — safe minimum)
#   NH_PROD_ROOT       /opt/new-haven            (default)
#   NH_WORLD_PATH      world dir  (default: $NH_PROD_ROOT/data/world)
#   NH_MODS_PATH       mods dir   (default: $NH_PROD_ROOT/data/mods)
#   NH_CONFIG_PATH     config dir (default: $NH_PROD_ROOT/data/config)
#   NH_BOT_STATE_PATH  Discord bot state dir (default: server/discord-bot/state)
#   NH_BACKUP_LOCAL_DIR  where local tarballs go (default: $NH_PROD_ROOT/backups)
#   NH_CONTAINER       mc container name for the pre-snapshot flush (default new-haven)
#   NH_COMPOSE_FILE    compose file for `save-all flush` (default $NH_PROD_ROOT/server/compose.yml)
#   RESTIC_REPOSITORY / RESTIC_PASSWORD / B2_ACCOUNT_ID / B2_ACCOUNT_KEY
#                      restic-mode only, from the environment — never committed
set -euo pipefail

NH_BACKUP_MODE="${NH_BACKUP_MODE:-local}"
NH_PROD_ROOT="${NH_PROD_ROOT:-/opt/new-haven}"
NH_WORLD_PATH="${NH_WORLD_PATH:-$NH_PROD_ROOT/data/world}"
NH_MODS_PATH="${NH_MODS_PATH:-$NH_PROD_ROOT/data/mods}"
NH_CONFIG_PATH="${NH_CONFIG_PATH:-$NH_PROD_ROOT/data/config}"
NH_BOT_STATE_PATH="${NH_BOT_STATE_PATH:-$NH_PROD_ROOT/server/discord-bot/state}"
NH_BACKUP_LOCAL_DIR="${NH_BACKUP_LOCAL_DIR:-$NH_PROD_ROOT/backups}"
NH_CONTAINER="${NH_CONTAINER:-new-haven}"
NH_BOT_CONTAINER="${NH_BOT_CONTAINER:-new-haven-discord-bot}"
NH_COMPOSE_FILE="${NH_COMPOSE_FILE:-$NH_PROD_ROOT/server/compose.yml}"
# Retention (local backend). Backups are tagged by CLASS so each class prunes
# independently: deploy-gate snapshots keep few (they're just rollback safety);
# a future daily timer runs with NH_BACKUP_CLASS=daily NH_BACKUP_KEEP=<X>.
NH_BACKUP_CLASS="${NH_BACKUP_CLASS:-deploy}"
NH_BACKUP_KEEP="${NH_BACKUP_KEEP:-2}"

log() { echo "[$(date -u +%H:%M:%S)] backup: $*"; }
die() { echo "[$(date -u +%H:%M:%S)] backup FATAL: $*" >&2; exit 1; }

BOT_STATE_SNAPSHOT=""
BOT_STOPPED_BY_BACKUP=false
cleanup_bot_snapshot() {
  if [ "$BOT_STOPPED_BY_BACKUP" = true ]; then
    docker start "$NH_BOT_CONTAINER" >/dev/null \
      || log "WARN: could not restart Discord bot during backup cleanup"
  fi
  if [ -n "$BOT_STATE_SNAPSHOT" ]; then
    rm -rf "$(dirname "$BOT_STATE_SNAPSHOT")"
  fi
}
trap cleanup_bot_snapshot EXIT

# Flush the world to disk before snapshotting so the backup is consistent.
# Best-effort: if the container is down there is nothing to flush, but a stopped
# world is already flushed, so that is fine.
flush_world() {
  if [ "$(docker inspect -f '{{.State.Running}}' "$NH_CONTAINER" 2>/dev/null || echo false)" = "true" ]; then
    log "save-all flush before snapshot"
    docker compose -f "$NH_COMPOSE_FILE" exec -T minecraft rcon-cli "save-all flush" \
      || log "WARN: save-all flush failed; snapshotting current on-disk state anyway"
  else
    log "container not running; on-disk world is already flushed"
  fi
}

require_paths() {
  [ -d "$NH_WORLD_PATH" ] || die "world path missing: $NH_WORLD_PATH"
  # mods/config may be bind-mounted from the repo; warn but don't fail if absent.
  [ -d "$NH_MODS_PATH" ]   || log "WARN: mods path missing: $NH_MODS_PATH (continuing)"
  [ -d "$NH_CONFIG_PATH" ] || log "WARN: config path missing: $NH_CONFIG_PATH (continuing)"
}

# SQLite runs in WAL mode. Briefly stop only the bot, copy all database files,
# then restart it before the slower world backup begins. This gives both backup
# backends a consistent bot snapshot without extending Minecraft downtime.
snapshot_bot_state() {
  if [ ! -d "$NH_BOT_STATE_PATH" ]; then
    log "WARN: bot state missing: $NH_BOT_STATE_PATH (continuing)"
    return 0
  fi

  local tmp was_running=false
  tmp="$(mktemp -d)"
  BOT_STATE_SNAPSHOT="$tmp/discord-bot-state"
  if [ "$(docker inspect -f '{{.State.Running}}' "$NH_BOT_CONTAINER" 2>/dev/null || echo false)" = "true" ]; then
    was_running=true
    log "briefly stopping Discord bot for a consistent SQLite snapshot"
    docker stop -t 30 "$NH_BOT_CONTAINER" >/dev/null \
      || die "could not stop Discord bot for backup"
    BOT_STOPPED_BY_BACKUP=true
  fi

  if ! cp -a "$NH_BOT_STATE_PATH" "$BOT_STATE_SNAPSHOT"; then
    [ "$was_running" = true ] && docker start "$NH_BOT_CONTAINER" >/dev/null || true
    die "could not snapshot Discord bot state"
  fi
  if [ "$was_running" = true ]; then
    docker start "$NH_BOT_CONTAINER" >/dev/null \
      || die "Discord bot state was copied, but the bot could not restart"
    BOT_STOPPED_BY_BACKUP=false
  fi
  log "Discord bot state snapshot ready"
}

# --- restic backend --------------------------------------------------------
restic_backup() {
  command -v restic >/dev/null 2>&1 || die "restic not installed (NH_BACKUP_MODE=restic)"
  [ -n "${RESTIC_REPOSITORY:-}" ] || die "RESTIC_REPOSITORY unset (provide via env/.env)"
  [ -n "${RESTIC_PASSWORD:-}" ]   || die "RESTIC_PASSWORD unset (provide via env/.env)"
  log "restic backup -> ${RESTIC_REPOSITORY%%:*}:<hidden>"
  local paths=("$NH_WORLD_PATH")
  [ -d "$NH_MODS_PATH" ]   && paths+=("$NH_MODS_PATH")
  [ -d "$NH_CONFIG_PATH" ] && paths+=("$NH_CONFIG_PATH")
  [ -d "$BOT_STATE_SNAPSHOT" ] && paths+=("$BOT_STATE_SNAPSHOT")
  # Tag the snapshot so restores are findable; fail closed on any restic error.
  restic backup --tag new-haven-prod --tag pre-deploy "${paths[@]}" \
    || die "restic backup failed — deploy MUST abort"
  # Prove the snapshot landed by reading it back.
  restic snapshots --tag pre-deploy --latest 1 >/dev/null \
    || die "restic snapshot not confirmed — deploy MUST abort"
  log "restic snapshot confirmed"
}

restic_restore() {
  local id="$1"
  [ -n "$id" ] || die "restore needs a restic snapshot id (or 'latest')"
  command -v restic >/dev/null 2>&1 || die "restic not installed"
  local target="${NH_RESTORE_TARGET:-$NH_PROD_ROOT/restore-$(date -u +%Y%m%d-%H%M%S)}"
  log "restic restore $id -> $target (server MUST be stopped first)"
  mkdir -p "$target"
  restic restore "$id" --target "$target" || die "restic restore failed"
  log "restored to $target — inspect, then swap into $NH_PROD_ROOT/data with the server stopped"
}

# --- local tarball backend -------------------------------------------------
# Retention: after a confirmed new snapshot, keep only the newest NH_BACKUP_KEEP
# tarballs OF THE SAME CLASS. Pruning runs AFTER the new backup lands, so a
# failed backup never deletes an existing good one (fail-safe).
prune_local_backups() {
  local keep="$NH_BACKUP_KEEP"
  case "$keep" in ''|*[!0-9]*) log "WARN: NH_BACKUP_KEEP='$keep' not numeric; skipping prune"; return 0;; esac
  [ "$keep" -lt 1 ] && { log "NH_BACKUP_KEEP<1 — keeping all ${NH_BACKUP_CLASS} backups"; return 0; }
  local n=0 f
  while IFS= read -r f; do
    [ -z "$f" ] && continue
    n=$((n+1))
    [ "$n" -le "$keep" ] && continue
    rm -f "$f" && log "pruned old ${NH_BACKUP_CLASS} backup: $(basename "$f")"
  done < <(ls -1t "$NH_BACKUP_LOCAL_DIR"/new-haven-prod-"${NH_BACKUP_CLASS}"-*.tar 2>/dev/null)
  log "retention: kept newest $keep ${NH_BACKUP_CLASS} backup(s)"
}

local_backup() {
  mkdir -p "$NH_BACKUP_LOCAL_DIR"
  local label="new-haven-prod-${NH_BACKUP_CLASS}-$(date -u +%Y%m%d-%H%M%S)"
  # Uncompressed tar on purpose: the world is mostly already-compressed .mca
  # region data, so gzip gains ~15% for a large CPU cost on the live box. Plain
  # tar is I/O-bound (minutes, not tens of minutes). Disk headroom is ample.
  local out="$NH_BACKUP_LOCAL_DIR/$label.tar"
  log "local tarball -> $out"
  local targets=()
  targets+=("-C" "$(dirname "$NH_WORLD_PATH")" "$(basename "$NH_WORLD_PATH")")
  [ -d "$NH_MODS_PATH" ]   && targets+=("-C" "$(dirname "$NH_MODS_PATH")" "$(basename "$NH_MODS_PATH")")
  [ -d "$NH_CONFIG_PATH" ] && targets+=("-C" "$(dirname "$NH_CONFIG_PATH")" "$(basename "$NH_CONFIG_PATH")")
  [ -d "$BOT_STATE_SNAPSHOT" ] && targets+=("-C" "$(dirname "$BOT_STATE_SNAPSHOT")" "$(basename "$BOT_STATE_SNAPSHOT")")
  # The world is LIVE: the server autosaves region files (and the DistantHorizons LOD
  # cache) while tar reads them, so tar exits 1 ("file changed as we read it"). That is a
  # WARNING, not corruption — the archive is a valid rollback point. Only a real error
  # (exit >=2) aborts. DistantHorizons.sqlite* is a regenerable render cache and the
  # highest-churn offender, so exclude it (smaller, quieter snapshot). The tar -tf
  # integrity check below stays the true fail-closed gate.
  local rc=0
  tar --warning=no-file-changed --exclude='DistantHorizons.sqlite*' \
      -cf "$out" "${targets[@]}" || rc=$?
  [ "$rc" -ge 2 ] && die "tar failed (exit $rc) — deploy MUST abort"
  [ "$rc" -eq 1 ] && log "note: some files changed during snapshot (live autosave) — archive still valid"
  # Fail closed: confirm the archive exists, is non-empty, and lists cleanly.
  [ -s "$out" ] || die "tarball is empty/missing — deploy MUST abort"
  tar -tf "$out" >/dev/null || die "tarball is corrupt (tar -t failed) — deploy MUST abort"
  echo "$out" > "$NH_BACKUP_LOCAL_DIR/latest"
  log "local snapshot confirmed: $out ($(du -h "$out" | cut -f1))"
  prune_local_backups
}

local_restore() {
  local path="$1"
  [ -z "$path" ] && path="$(cat "$NH_BACKUP_LOCAL_DIR/latest" 2>/dev/null || true)"
  [ -n "$path" ] || die "restore needs a tarball path (or a recorded 'latest')"
  [ -f "$path" ] || die "tarball not found: $path"
  local target="${NH_RESTORE_TARGET:-$NH_PROD_ROOT/restore-$(date -u +%Y%m%d-%H%M%S)}"
  log "local restore $path -> $target (server MUST be stopped first)"
  mkdir -p "$target"
  tar -xf "$path" -C "$target" || die "restore extraction failed"
  log "restored to $target — inspect, then swap into $NH_PROD_ROOT/data with the server stopped"
}

# --- dispatch --------------------------------------------------------------
action="${1:-backup}"
case "$action" in
  backup)
    log "=== PROD pre-deploy backup (mode=$NH_BACKUP_MODE) ==="
    require_paths
    flush_world
    snapshot_bot_state
    case "$NH_BACKUP_MODE" in
      restic) restic_backup ;;
      local)  local_backup ;;
      *) die "NH_BACKUP_MODE must be restic|local, got '$NH_BACKUP_MODE'" ;;
    esac
    log "=== backup gate PASSED — safe to deploy ==="
    ;;
  restore)
    shift || true
    case "$NH_BACKUP_MODE" in
      restic) restic_restore "${1:-latest}" ;;
      local)  local_restore "${1:-}" ;;
      *) die "NH_BACKUP_MODE must be restic|local, got '$NH_BACKUP_MODE'" ;;
    esac
    ;;
  *)
    die "unknown action '$action' (use: backup | restore <id|path>)"
    ;;
esac
