#!/usr/bin/env bash
# Shared save-safe deploy primitives for New Haven (spike §4b "Data safety").
#
# Sourced by beta-deploy.sh and prod-deploy.sh. Never SIGKILLs a live world:
# the sequence is chunky pause -> announce+countdown -> save-all (queue writes)
# -> wait for IO to settle -> save-all flush -> save-off -> kick -> GRACEFUL
# stop (itzg mc-server-runner traps SIGTERM; `docker compose stop -t <grace>`)
# -> swap jars/config (caller does this) -> up -d -> wait healthy -> save-on
# -> chunky continue.
#
# NEVER `docker kill`, `docker compose down -t 0`, or SIGKILL — region writes
# must finish or the world corrupts.
#
# Console driver abstraction: prod uses RCON (ENABLE_RCON=true, rcon-cli); beta
# has no RCON secret and drives its console via CREATE_CONSOLE_IN_PIPE
# (mc-send-to-console). The caller sets NH_CONSOLE=rcon|pipe.
set -euo pipefail

# Required env, set by the caller before sourcing functions:
#   NH_COMPOSE_FILE   path to the compose.yml
#   NH_SERVICE        compose service name (the mc service)
#   NH_CONTAINER      container_name (new-haven | new-haven-beta)
#   NH_CONSOLE        rcon | pipe
#   NH_EXEC_USER      optional uid/name to `docker compose exec -u` as (default:
#                     none). Beta's CREATE_CONSOLE_IN_PIPE console is owned by
#                     uid 1000, so mc-send-to-console must exec as 1000; prod
#                     (rcon) leaves this unset.
#   NH_STOP_GRACE     seconds to allow for a clean stop (default 120)
#   NH_HEALTH_TIMEOUT seconds to wait for the server to come back (default 600)

NH_STOP_GRACE="${NH_STOP_GRACE:-120}"
NH_HEALTH_TIMEOUT="${NH_HEALTH_TIMEOUT:-600}"
NH_HEALTH_STABILITY_SECONDS="${NH_HEALTH_STABILITY_SECONDS:-30}"
NH_RELOAD_CONFIRM_DELAY="${NH_RELOAD_CONFIRM_DELAY:-5}"
NH_RELOAD_CONFIRM_TIMEOUT="${NH_RELOAD_CONFIRM_TIMEOUT:-120}"
# Hard deadline for every console round-trip. `docker compose exec` into a wedged
# container blocks forever otherwise, hanging a deploy or a rollback with no
# timeout of their own. Sized against the slowest legitimate console op — the
# pre-stop `save-all flush` — and kept in line with NH_STOP_GRACE so it only
# trips on a genuinely stuck container. 0 disables it (hermetic tests only).
NH_CONSOLE_TIMEOUT="${NH_CONSOLE_TIMEOUT:-120}"
# `save-all flush` blocks the server thread until every dirty chunk is on disk.
# After a Chunky pass that is hundreds of thousands of fsynced region writes,
# longer than the 60 s ServerHangWatchdog allows (#368, #372). The dirty set
# lives in memory, so it is invisible to IO pressure until something writes it:
# pre-stop pauses Chunky, queues the writes with a plain `save-all`, waits for
# host IO pressure (PSI) to settle, and only then flushes what little is left.
# NH_PSI_IO is overridable so tests can feed a fake pressure file.
NH_CHUNKY_CONFIRM_TIMEOUT="${NH_CHUNKY_CONFIRM_TIMEOUT:-15}"
NH_IO_SETTLE_TIMEOUT="${NH_IO_SETTLE_TIMEOUT:-300}"
NH_IO_SETTLE_AVG10="${NH_IO_SETTLE_AVG10:-2}"
NH_IO_SETTLE_POLL="${NH_IO_SETTLE_POLL:-5}"
NH_PSI_IO="${NH_PSI_IO:-/proc/pressure/io}"

log() { echo "[$(date -u +%H:%M:%S)] $*"; }
die() { echo "[$(date -u +%H:%M:%S)] FATAL: $*" >&2; exit 1; }

_compose() { docker compose -f "$NH_COMPOSE_FILE" "$@"; }

# Send one Minecraft server console command into the running container. Every
# call is bounded by NH_CONSOLE_TIMEOUT: `timeout` execs `docker` directly (a
# shell function is not a real command it can supervise), so the compose
# invocation is spelled out here rather than going through `_compose`.
nh_console() {
  local cmd="$1"
  # Optional `-u <user>` for the exec (beta's pipe console needs uid 1000).
  local u=()
  [ -n "${NH_EXEC_USER:-}" ] && u=(-u "$NH_EXEC_USER")
  local guard=()
  [ "${NH_CONSOLE_TIMEOUT:-60}" = "0" ] || guard=(timeout "${NH_CONSOLE_TIMEOUT:-60}")
  case "$NH_CONSOLE" in
    rcon)
      # RCON stays loopback-only inside the container; rcon-cli reads the
      # password from the container env (RCON_PASSWORD), never from us.
      "${guard[@]}" docker compose -f "$NH_COMPOSE_FILE" exec "${u[@]}" -T "$NH_SERVICE" rcon-cli "$cmd"
      ;;
    pipe)
      "${guard[@]}" docker compose -f "$NH_COMPOSE_FILE" exec "${u[@]}" -T "$NH_SERVICE" mc-send-to-console "$cmd"
      ;;
    *)
      die "NH_CONSOLE must be rcon|pipe, got '${NH_CONSOLE:-}'"
      ;;
  esac
}

# True if the mc container is up. Idempotent: safe to call any time.
nh_is_running() {
  [ "$(docker inspect -f '{{.State.Running}}' "$NH_CONTAINER" 2>/dev/null || echo false)" = "true" ]
}

# Marker that survives from the pre-stop (prepare) to the healthy start
# (activate): it exists only while a Chunky task we paused for a restart is
# waiting to be continued. Chunky's continueOnRestart is off and newhaven-core's
# ChunkyAutoPause leaves a manual pause alone, so nothing else resumes it.
nh_chunky_marker_path() {
  printf '%s' "${NH_CHUNKY_RESUME_MARKER:-$(dirname -- "$NH_COMPOSE_FILE")/data/.newhaven-chunky-resume}"
}

# Pause Chunky before a stop. RCON returns Chunky's reply directly; the pipe
# console returns nothing, so the reply is read back from the server log.
# Sets NH_CHUNKY_STATE to paused | idle | absent | unknown.
nh_pause_chunky() {
  local cursor out text marker deadline
  NH_CHUNKY_STATE=unknown
  cursor="$(nh_log_cursor)"
  if ! out="$(nh_console "chunky pause" 2>&1)"; then
    log "WARN: chunky pause command failed: ${out:-no output}"
    return 0
  fi
  deadline=$((SECONDS + NH_CHUNKY_CONFIRM_TIMEOUT))
  while :; do
    text="$out"$'\n'"$(nh_container_log_since "$cursor" 2>/dev/null || true)"
    if grep -q 'Task paused for' <<<"$text"; then
      NH_CHUNKY_STATE=paused
      break
    elif grep -q 'No tasks to pause' <<<"$text"; then
      NH_CHUNKY_STATE=idle
      break
    elif grep -Eq 'Unknown or incomplete command|Unknown command' <<<"$text"; then
      NH_CHUNKY_STATE=absent
      break
    fi
    [ "$SECONDS" -lt "$deadline" ] || break
    sleep 1
  done

  case "$NH_CHUNKY_STATE" in
    paused)
      marker="$(nh_chunky_marker_path)"
      if ! : >"$marker"; then
        nh_console "chunky continue" || log "ERROR: could not continue Chunky; run 'chunky continue' on the console"
        die "could not record the Chunky pause at $marker"
      fi
      log "paused Chunky pregeneration for the restart; it continues after the healthy start"
      ;;
    idle) log "Chunky has no running task; nothing to pause" ;;
    absent) log "Chunky is not installed; nothing to pause" ;;
    *) log "WARN: no reply to chunky pause within ${NH_CHUNKY_CONFIRM_TIMEOUT}s; treating it as possibly running" ;;
  esac
}

# Print PSI `some avg10` for IO, or nothing if the file has no such field.
nh_io_some_avg10() {
  awk '$1 == "some" { for (i = 2; i <= NF; i++) if ($i ~ /^avg10=/) { sub(/^avg10=/, "", $i); print $i; exit } }' "$NH_PSI_IO"
}

# Wait, bounded, for host IO pressure to drop so the region writes queued by
# `save-all` drain before `save-all flush`. PSI avg10 is a trailing average, so
# the first reading is taken one poll after the save, not at once: an immediate
# read still shows the idle disk from before the writes started. Never fails:
# when pressure stays high the flush runs anyway, as it did before this wait.
nh_wait_io_settled() {
  if [ ! -r "$NH_PSI_IO" ]; then
    log "no IO pressure data at $NH_PSI_IO; skipping the IO settle wait"
    return 0
  fi
  local avg deadline=$((SECONDS + NH_IO_SETTLE_TIMEOUT))
  log "waiting up to ${NH_IO_SETTLE_TIMEOUT}s for IO pressure (some avg10) below ${NH_IO_SETTLE_AVG10}"
  sleep "$NH_IO_SETTLE_POLL"
  while :; do
    avg="$(nh_io_some_avg10)" || avg=""
    if [ -z "$avg" ]; then
      log "WARN: could not read some avg10 from $NH_PSI_IO; skipping the IO settle wait"
      return 0
    fi
    if awk -v a="$avg" -v t="$NH_IO_SETTLE_AVG10" 'BEGIN { exit !(a + 0 < t + 0) }'; then
      log "IO pressure settled (some avg10=$avg)"
      return 0
    fi
    if [ "$SECONDS" -ge "$deadline" ]; then
      log "WARN: IO pressure still some avg10=$avg after ${NH_IO_SETTLE_TIMEOUT}s; saving anyway"
      return 0
    fi
    log "IO pressure some avg10=$avg; waiting"
    sleep "$NH_IO_SETTLE_POLL"
  done
}

# Continue the Chunky task paused for this restart. Best-effort: a failure keeps
# the marker so the next healthy start tries again, and never fails a deploy.
nh_resume_chunky_if_paused() {
  local marker
  marker="$(nh_chunky_marker_path)"
  [ -f "$marker" ] || return 0
  log "continuing the Chunky pregeneration paused for the restart"
  if nh_console "chunky continue"; then
    rm -f -- "$marker"
  else
    log "WARN: chunky continue failed; run 'chunky continue' on the console (marker kept at $marker)"
  fi
  return 0
}

# Warn players, THEN flush + freeze saves, THEN kick everyone off cleanly, right
# before the caller takes the server down. Order matters: the countdown runs
# while the world is still live and writable, and the save-all happens after it,
# so nothing a player does during the countdown is lost. The kick reason tells
# them whether they need to update their client.
#
# Caller-set knobs:
#   NH_CLIENT_UPDATE  "1" if a new client pack was pushed (players must restart
#                     their launcher to re-sync); anything else = server-only, so
#                     they just reconnect. Default "0".
#   NH_COUNTDOWN      space-separated countdown seconds. Default "10 5 3 2 1".
#   NH_CHUNKY_RESUME_MARKER  where the paused-Chunky marker lives (default:
#                     <compose dir>/data/.newhaven-chunky-resume).
#   NH_IO_SETTLE_TIMEOUT / NH_IO_SETTLE_AVG10  bound (default 300 s) and target
#                     (default 2) of the IO-pressure wait between the queued
#                     save-all and the flush.
# Only a positively identified zero-player response permits an empty-only test.
nh_require_empty() {
  [ "${NH_REQUIRE_EMPTY:-0}" = "1" ] || return 0
  local response
  response="$(nh_console "list")" || die "cannot verify player count; conditional promotion aborted"
  grep -Eq '^There are 0 of a max(imum)? of [0-9]+ players online:' <<<"$response" \
    || die "server is occupied or player count is unverified; conditional promotion aborted"
}

nh_pre_stop_save() {
  if ! nh_is_running; then
    log "container $NH_CONTAINER not running; skipping pre-stop save"
    return 0
  fi

  nh_require_empty

  # 0. Stop Chunky adding to the region-write backlog. Done before the countdown
  #    so the backlog drains while players get their warning.
  nh_pause_chunky

  # 1. Simple heads-up + countdown FIRST — world still live, players can wrap up.
  #    Announces at each mark and sleeps the real gap between them, so the total
  #    lead time is the first number (e.g. a true 60s warning), not one tick each.
  local counts="${NH_COUNTDOWN:-60 30 10 5 3 2 1}"
  local lead="${counts%% *}"
  local players
  players="$(nh_console "list" 2>/dev/null)" || players=""
  if grep -Eq 'There are 0 of a max(imum)? of [0-9]+ players online' <<<"$players"; then
    counts=""; log "server is empty; skipping player countdown"
  fi
  log "announcing update to players (${lead}s countdown)"
  local prev=""
  for n in $counts; do
    [ -n "$prev" ] && sleep $(( prev - n ))
    if [ -z "$prev" ]; then
      nh_console "say New Haven restarts for an update in ${n}s. Wrap up and find safe ground." || true
    else
      nh_console "say Restart in ${n}s." || true
    fi
    prev="$n"
  done
  [ -z "$prev" ] || sleep "$prev" # ride out the final mark (e.g. 1s after "Restart in 1s")

  # 2. Save AFTER the countdown, then freeze writes. A plain `save-all` hands the
  #    dirty chunks to the IO workers and returns; the disk drains them while IO
  #    pressure is readable. The flush then only waits on what changed since,
  #    instead of blocking the tick past the hang watchdog (#372).
  log "save-all (queue region writes)"
  nh_console "save-all" || die "save-all failed — refusing to stop"
  nh_wait_io_settled
  log "save-all flush"
  nh_console "save-all flush" || die "save-all flush failed — refusing to stop"
  log "save-off (freeze writes)"
  nh_console "save-off" || die "save-off failed — refusing to stop"

  # Empty-only tests never kick a newly arrived player. Let the caller abort
  # while live-preservation is still armed, before stopped-window quarantine.
  if [ "${NH_REQUIRE_EMPTY:-0}" = "1" ]; then
    nh_require_empty
    return 0
  fi

  # 3. Kick everyone with a clear reason — client-update-aware.
  local kick_msg
  if [ "${NH_CLIENT_UPDATE:-0}" = "1" ]; then
    kick_msg="New Haven is updating. Restart your launcher after the server returns, then rejoin."
  else
    kick_msg="New Haven is restarting. Rejoin in a moment."
  fi
  log "kicking players: ${kick_msg}"
  nh_console "kick @a ${kick_msg}" || true
}

# Graceful stop. Respects stop_grace_period via -t; mc-server-runner catches
# SIGTERM and shuts the world down cleanly. NEVER SIGKILL.
nh_graceful_stop() {
  log "graceful stop (compose stop -t ${NH_STOP_GRACE})"
  _compose stop -t "$NH_STOP_GRACE" "$NH_SERVICE" || die "graceful stop failed"
}

# Bring the server back up. Idempotent (up -d is a no-op if already current).
nh_start() {
  log "up -d"
  _compose up -d "$NH_SERVICE"
}

# Wait until the server answers a console command (world loaded), or time out.
nh_wait_healthy() {
  log "waiting up to ${NH_HEALTH_TIMEOUT}s for the server to respond"
  local deadline=$(( $(date +%s) + NH_HEALTH_TIMEOUT ))
  while [ "$(date +%s)" -lt "$deadline" ]; do
    if nh_is_running && nh_console "list" >/dev/null 2>&1; then
      local started
      started=$(docker inspect -f '{{.State.StartedAt}}' "$NH_CONTAINER")
      log "server is responding; observing ${NH_HEALTH_STABILITY_SECONDS}s for restart loops"
      sleep "$NH_HEALTH_STABILITY_SECONDS"
      if nh_is_running \
        && [ "$(docker inspect -f '{{.State.StartedAt}}' "$NH_CONTAINER")" = "$started" ] \
        && nh_console "list" >/dev/null 2>&1; then
        log "server remained responsive without restarting (healthy)"
        return 0
      fi
      log "server restarted or stopped responding during the stability window"
    fi
    sleep 5
  done
  die "server did not become healthy within ${NH_HEALTH_TIMEOUT}s"
}

# Re-enable autosave. Best-effort but logged.
nh_post_start_save_on() {
  log "save-on (re-enable autosave)"
  nh_console "save-on" || log "WARN: save-on failed; autosave may be off — check the server"
  nh_resume_chunky_if_paused
}

# --- Silent reload (datapack-only, no kick) --------------------------------
#
# A full deploy kicks everyone for a restart. But a change confined to
# server-data datapacks (recipes, loot, tags, advancements, functions,
# predicates, item modifiers) can be applied to the LIVE world with `/reload` —
# players stay connected and never see a countdown. This is the "silent reload"
# path. It is NOT for mod jars, mod/compose config, or worldgen: `/reload` never
# re-runs worldgen for chunks that already exist, so applying a worldgen edit
# this way would silently do nothing — those still need a full restart.

# Print the basenames from the compose service's literal DATAPACKS block. The
# repository compose files use this block as the channel-specific pack allowlist.
nh_configured_datapacks() {
  awk '
    /^[[:space:]]*DATAPACKS:[[:space:]]*\|[[:space:]]*$/ {
      in_datapacks = 1
      block_indent = match($0, /[^[:space:]]/) - 1
      next
    }
    in_datapacks && /^[[:space:]]*$/ { next }
    in_datapacks {
      line_indent = match($0, /[^[:space:]]/) - 1
      if (line_indent <= block_indent) exit
      path = $0
      sub(/^[[:space:]]*/, "", path)
      sub(/[[:space:]]*#.*/, "", path)
      sub(/^.*\//, "", path)
      if (path != "") print path
    }
  ' "$1"
}

nh_pack_is_configured() {
  local name="$1" configured="$2" candidate
  while IFS= read -r candidate; do
    [ "$candidate" = "$name" ] && return 0
  done <<<"$configured"
  return 1
}

# List changes to configured repository packs that already exist in the live
# world. Requiring all three prevents a stale live directory from crossing the
# beta/prod DATAPACKS boundary.
nh_datapack_changes() {
  local src="$1" dst="$2" configured="$3" pack name
  for pack in "$src"/*/; do
    [ -d "$pack" ] || continue
    name="$(basename "$pack")"
    nh_pack_is_configured "$name" "$configured" || continue
    [ -e "$dst/$name" ] || continue
    [ ! -L "$pack" ] || die "refusing symlinked datapack source: $pack"
    [ -d "$dst/$name" ] && [ ! -L "$dst/$name" ] \
      || die "live datapack must be a real directory: $dst/$name"
    [ -f "$pack/pack.mcmeta" ] || die "datapack source has no pack.mcmeta: $pack"
    [ -z "$(find "$pack" -type l -print -quit)" ] \
      || die "refusing datapack source containing a symlink: $pack"
    [ -z "$(find "$dst/$name" -type l -print -quit)" ] \
      || die "refusing live datapack containing a symlink: $dst/$name"

    # -c avoids the size+mtime quick check, which can miss same-size edits. Do
    # not preserve live ownership, permissions, or mtimes.
    rsync -rlcni --delete --out-format='%i|%n' "$pack" "$dst/$name/" \
      | awk -F '|' -v prefix="$name/" '$1 ~ /^\*deleting/ { print prefix $2; next } substr($1, 2, 1) == "f" { print prefix $2 }'
  done
}

# A datapack-relative path is a worldgen definition that `/reload` cannot apply
# to existing chunks when its registry directory (the segment after the
# namespace, data/<ns>/<registry>/...) is worldgen, dimension, dimension_type,
# or a structure template, or when it is a Neo/Forge biome modifier. Anchoring
# to the registry segment is deliberate: `data/<ns>/tags/worldgen/biome/...` is
# a biome *tag* — ordinary reloadable data — and must NOT be mistaken for a
# worldgen definition.
NH_WORLDGEN_PATTERN='(^|/)data/[^/]+/(worldgen|dimension|dimension_type|structures?)/|/(biome|structure)_modifier/'

# True if any change path in $1 (a newline-separated list) is such a worldgen
# definition. Fed from a here-string, NOT a `printf | grep -q` pipe: grep -q
# exits on the first match and SIGPIPEs the upstream printf, and under
# `set -o pipefail` that turns the pipeline's status into failure precisely when
# a match is found — silently skipping the caller's refusal for any change set
# large enough that printf cannot finish before grep exits. A here-string has no
# upstream process to signal, so the early exit is harmless.
nh_changes_touch_worldgen() {
  grep -Eq "$NH_WORLDGEN_PATTERN" <<<"$1"
}

# `/reload` is asynchronous: the pipe console returns nothing and RCON only
# echoes the immediate "Reloading!" acknowledgement, neither of which proves the
# datapacks parsed. The evidence is in the server log. These two seams isolate
# the only container-log reads in the silent-reload path so tests can stub them.
nh_log_cursor() { date -u +%Y-%m-%dT%H:%M:%S.%NZ; }
nh_container_log_since() { docker logs "$NH_CONTAINER" --since "$1" 2>&1; }

# Wait for the server's asynchronous resource reload to finish. An empty log or
# an unavailable log source is not evidence that a change loaded successfully.
nh_confirm_reload() {
  local cursor="$1" changes="$2" deadline=$((SECONDS + NH_RELOAD_CONFIRM_TIMEOUT))
  local text failures
  while :; do
    text="$(nh_container_log_since "$cursor")" || return 1
    failures="$(nh_reload_failure_lines "$text" "$changes")"
    if [ -n "$failures" ]; then
      printf '%s\n' "$failures" >&2
      return 1
    fi
    if grep -Eq 'Loaded [0-9]+ advancements' <<<"$text"; then
      return 0
    fi
    [ "$SECONDS" -lt "$deadline" ] || return 1
    sleep 1
  done
}

# Datapack load-failure signatures Minecraft/NeoForge emit during a reload.
NH_RELOAD_ERROR_PATTERN="Couldn't parse|Couldn't load|Couldn't read|Failed to load|Failed to parse|Error while loading|Parsing error|Failed to reload|failed to reload"

# Print the load-failure log lines that are ATTRIBUTABLE to the packs we just
# changed. A `/reload` re-parses every datapack, so it re-emits pre-existing
# warnings for packs we never touched (e.g. the wildlife weight=0 codec spam);
# those must not trigger a rollback. Attribution keeps only failure lines that
# name a changed pack directory or a changed leaf filename. $1 = new log text,
# $2 = the newline-separated change list. Empty output => no attributable
# failure (the caller treats that as "reload parsed our change cleanly").
nh_reload_failure_lines() {
  local logtext="$1" changes="$2" refs
  if [ "${NH_RELOAD_STRICT:-0}" = "1" ]; then
    local args=(--changes "$changes")
    [ -z "${NH_RELOAD_BASELINE_ERRORS:-}" ] || args+=(--baseline "$NH_RELOAD_BASELINE_ERRORS")
    python3 "${NH_RELOAD_ERROR_CHECKER:?}" "${args[@]}" <<<"$logtext"
    return
  fi
  refs="$(awk -F/ 'NF { print $1 }
    $2 == "data" && NF >= 5 {
      id = $5; for (i = 6; i <= NF; i++) id = id "/" $i
      sub(/\.[^.]+$/, "", id); print $3 ":" id
    }' <<<"$changes" \
    | sed '/^$/d; s/[][\.^$*+?(){}|]/\\&/g' | sort -u | paste -sd'|' -)"
  [ -n "$refs" ] || return 0
  grep -Ei "$NH_RELOAD_ERROR_PATTERN" <<<"$logtext" | grep -Ei "$refs|failed to reload" || true
}

nh_pack_has_changes() {
  local name="$1" changes="$2" change
  while IFS= read -r change; do
    [[ "$change" == "$name/"* ]] && return 0
  done <<<"$changes"
  return 1
}

nh_restore_datapacks() {
  local backup="$1" dst="$2" pack name failed=0
  for pack in "$backup"/*/; do
    [ -d "$pack" ] || continue
    name="$(basename "$pack")"
    rsync -rlc --delete "$pack" "$dst/$name/" || failed=1
  done
  return "$failed"
}

nh_remove_reload_backup() {
  local backup="$1" parent="$2"
  [ "$(dirname "$backup")" = "$parent" ] \
    && [[ "$(basename "$backup")" == new-haven-silent-reload.?????? ]] \
    || die "refusing to remove unexpected reload backup path: $backup"
  rm -rf -- "$backup"
}

# Mirror the repository-owned server-data datapacks into the running world and
# `/reload` — no countdown, no save-off, no kick, no restart. Fails closed if the
# server is down or if a worldgen datapack changed, and verifies that the
# container and configured console remain available after the reload.
#
# Caller-set:
#   NH_DATAPACKS_SRC    dir of repo-owned datapack directories (pack/datapacks)
#   NH_WORLD_DATAPACKS  the live world datapacks dir (.../data/world/datapacks)
#   NH_CONFIGURED_DATAPACKS optional newline-separated allowlist override for
#                           tests; production reads NH_COMPOSE_FILE
nh_silent_reload() (
  local src="${NH_DATAPACKS_SRC:?NH_DATAPACKS_SRC must point to the repo datapacks dir}"
  local dst="${NH_WORLD_DATAPACKS:?NH_WORLD_DATAPACKS must point to the live world datapacks dir}"
  local backup="" backup_parent="" live_modified=0
  local mirror="${NH_DATAPACK_MIRROR:-}"

  # Keep transaction traps local to this call. Any unexpected error or signal
  # after the first live write restores every affected pack from the complete
  # backup assembled below.
  _reload_exit() {
    local status="$1"
    trap - EXIT INT TERM
    if [ -n "$backup" ] && [ -d "$backup" ]; then
      if [ "$live_modified" = "1" ]; then
        if nh_restore_datapacks "$backup" "$dst" && {
          [ ! -d "$backup/.mirror" ] || nh_restore_datapacks "$backup/.mirror" "$mirror";
        }; then
          log "rollback restored the previous live datapack files"
          # The files on disk are back, but the live world still has the broken
          # data loaded until a compensating /reload re-reads the restored packs.
          # Verify that reload the same way as the forward path, and if it cannot
          # be confirmed, KEEP the backup and log where it is — a bare "could not
          # reload" warning is not enough for an operator to recover from.
          if ! nh_is_running; then
            log "ERROR: $NH_CONTAINER is not running after rollback restore; the restored datapacks are on disk but not loaded. Backup retained at $backup"
          else
            local rb_cursor
            rb_cursor="$(nh_log_cursor)"
            if ! nh_console "reload" >/dev/null 2>&1; then
              log "ERROR: compensating /reload command failed; restored files are on disk but not loaded. Backup retained at $backup"
            else
              [ "$NH_RELOAD_CONFIRM_DELAY" = "0" ] || sleep "$NH_RELOAD_CONFIRM_DELAY"
              if nh_confirm_reload "$rb_cursor" "$changes" && nh_is_running && nh_console "list" >/dev/null 2>&1; then
                log "compensating reload re-read the restored datapacks cleanly; live world is back to the previous state"
                nh_remove_reload_backup "$backup" "$backup_parent"
              else
                log "ERROR: compensating reload did not verify clean; the restored datapacks may not be loaded. Backup retained at $backup"
              fi
            fi
          fi
        else
          log "ERROR: datapack rollback failed; backup retained at $backup"
        fi
      else
        nh_remove_reload_backup "$backup" "$backup_parent"
      fi
    fi
    exit "$status"
  }
  trap '_reload_exit "$?"' EXIT
  trap 'exit 130' INT
  trap 'exit 143' TERM

  # Serialize against a concurrent full deploy or another silent reload. A deploy
  # swaps datapacks and restarts under the same per-channel handoff lock
  # (client-server-handoff.sh); silent reload takes that lock too so the two can
  # never interleave a mirror with a restart. The fd lives in this subshell, so
  # the lock releases the moment the reload transaction ends (including on
  # rollback). Held before any live read, so change detection sees a stable tree.
  if [ -n "${NH_RELOAD_LOCK:-}" ]; then
    exec {_reload_lock_fd}>"$NH_RELOAD_LOCK" \
      || die "cannot open reload lock: $NH_RELOAD_LOCK"
    if ! flock -w "${NH_RELOAD_LOCK_TIMEOUT:-1800}" "$_reload_lock_fd"; then
      die "another deploy or reload holds the $NH_CONTAINER lock ($NH_RELOAD_LOCK); refusing to run concurrently"
    fi
  fi

  nh_is_running || die "silent reload needs a live server, but $NH_CONTAINER is not running"
  [ -d "$src" ] || die "datapack source not found: $src"
  [ -d "$dst" ] || die "live world datapacks dir not found: $dst (is the world initialized?)"

  [ ! -L "$src" ] || die "refusing symlinked datapack source root: $src"
  [ ! -L "$dst" ] || die "refusing symlinked live datapack root: $dst"
  [[ "$NH_RELOAD_CONFIRM_DELAY" =~ ^[0-9]+$ ]] \
    || die "NH_RELOAD_CONFIRM_DELAY must be a non-negative integer"
  [[ "$NH_RELOAD_CONFIRM_TIMEOUT" =~ ^[0-9]+$ ]] \
    || die "NH_RELOAD_CONFIRM_TIMEOUT must be a non-negative integer"
  src="$(realpath -e "$src")"
  dst="$(realpath -e "$dst")"
  case "$src/" in
    "$dst/"* ) die "datapack source must not be inside the live datapack directory" ;;
  esac
  case "$dst/" in
    "$src/"* ) die "live datapack directory must not be inside the source" ;;
  esac

  local configured="${NH_CONFIGURED_DATAPACKS:-}"
  if [ -z "$configured" ]; then
    [ -f "${NH_COMPOSE_FILE:-}" ] || die "compose file not found: ${NH_COMPOSE_FILE:-unset}"
    configured="$(nh_configured_datapacks "$NH_COMPOSE_FILE")"
  fi
  [ -n "$configured" ] || die "no DATAPACKS entries found for $NH_SERVICE in $NH_COMPOSE_FILE"

  local active=0 pack name
  for pack in "$src"/*/; do
    [ -d "$pack" ] || continue
    name="$(basename "$pack")"
    if nh_pack_is_configured "$name" "$configured" && [ -e "$dst/$name" ]; then
      active=$((active + 1))
    fi
  done
  [ "$active" -gt 0 ] || die "no configured repository datapacks are deployed in $dst; refusing to reload the wrong world"

  # Do not touch disk unless the selected channel's console is usable.
  nh_console "list" >/dev/null 2>&1 || die "server console is not responding; refusing to modify live datapacks"

  # Refuse worldgen changes up front: /reload cannot apply them to existing
  # chunks, so a "silent" reload of one would be a lie. Full restart required.
  # Here-strings throughout — see nh_changes_touch_worldgen for why a
  # `printf | grep` pipe would fail open on large change sets under pipefail.
  local changes
  changes="$(nh_datapack_changes "$src" "$dst" "$configured")"
  if [ -n "$changes" ] && nh_changes_touch_worldgen "$changes"; then
    log "worldgen datapack change detected — /reload cannot apply it to existing chunks:"
    grep -E "$NH_WORLDGEN_PATTERN" <<<"$changes" | sed 's/^/  /' >&2
    die "use a full restart deploy (beta-deploy.sh / prod-deploy.sh) for worldgen changes"
  fi

  if [ -z "$changes" ]; then
    log "no repository datapack changes vs the live world; nothing to reload"
    return 0
  fi

  local count
  count="$(grep -c . <<<"$changes")"
  log "mirroring $count changed datapack file(s) into the live world (no kick); first 20:"
  head -n 20 <<<"$changes" | sed 's/^/  /'
  [ "$count" -gt 20 ] && log "  ... and $((count - 20)) more"

  backup_parent="$(realpath -e "${TMPDIR:-/tmp}")"
  backup="$(mktemp -d "$backup_parent/new-haven-silent-reload.XXXXXX")"

  # Build every backup before the first live write.
  for pack in "$src"/*/; do
    [ -d "$pack" ] || continue
    name="$(basename "$pack")"
    nh_pack_has_changes "$name" "$changes" || continue
    mkdir "$backup/$name"
    rsync -rlc "$dst/$name/" "$backup/$name/" \
      || die "failed backing up live datapack $name"
  done

  if [ -n "$mirror" ] && [ "$(realpath -m "$mirror")" != "$src" ]; then
    [ -d "$mirror" ] && [ ! -L "$mirror" ] || die "runtime mirror must exist and not be a symlink"
    mkdir "$backup/.mirror"
    for pack in "$backup"/*/; do
      [ -d "$pack" ] || continue
      name="$(basename "$pack")"
      [ -d "$mirror/$name" ] && [ ! -L "$mirror/$name" ] || die "missing runtime mirror pack $name"
      mkdir "$backup/.mirror/$name"
      rsync -rlc "$mirror/$name/" "$backup/.mirror/$name/" || die "failed backing up mirror $name"
    done
  fi

  live_modified=1
  for pack in "$src"/*/; do
    [ -d "$pack" ] || continue
    name="$(basename "$pack")"
    nh_pack_has_changes "$name" "$changes" || continue
    rsync -rlc --delete "$pack" "$dst/$name/" \
      || die "failed mirroring $name; rolling back live datapacks"
  done

  log "/reload (applying datapacks to the live world)"
  local reload_cursor
  reload_cursor="$(nh_log_cursor)"
  local reload_output
  reload_output="$(nh_console "reload")" \
    || die "/reload command failed; rolling back live datapacks"
  [ -z "$reload_output" ] || printf '%s\n' "$reload_output"
  if grep -Eqi 'reload (command )?failed|failed to (execute )?reload' <<<"$reload_output"; then
    die "/reload reported failure; rolling back live datapacks"
  fi

  # The pipe console cannot return Minecraft's async reload result, so give the
  # reload time to settle, then read the server log emitted since we sent the
  # command. A parse failure that names one of the packs we just changed is
  # proof the change broke; unrelated warnings that /reload re-emits for
  # untouched packs are filtered out by attribution. Do this BEFORE deleting the
  # backup so a broken change rolls back instead of silently loading.
  [ "$NH_RELOAD_CONFIRM_DELAY" = "0" ] || sleep "$NH_RELOAD_CONFIRM_DELAY"
  if ! nh_confirm_reload "$reload_cursor" "$changes"; then
    die "changed datapacks failed to parse or reload completion could not be verified; rolling back live datapacks"
  fi

  # Liveness backstop: the change parsed clean, so confirm the container and the
  # configured console are still answering before we call this a success.
  if nh_is_running && nh_console "list" >/dev/null 2>&1; then
    if [ -d "$backup/.mirror" ]; then
      for pack in "$backup/.mirror"/*/; do
        [ -d "$pack" ] || continue
        name="$(basename "$pack")"
        rsync -rlc --delete "$src/$name/" "$mirror/$name/" || die "runtime mirror update failed; rolling back both copies"
      done
    fi
    nh_remove_reload_backup "$backup" "$backup_parent"
    backup=""
    live_modified=0
    log "reload was accepted, parsed with no failures attributable to the change, and the console stayed live; players were not disconnected"
  else
    die "container or console became unavailable after /reload; rolling back live datapacks"
  fi
)

# Once the target client is public, a failed or cancelled server handoff must not
# expose an old joinable server. Stop whatever is running and atomically leave an
# operator-readable recovery contract beside the normal deployment marker.
nh_quarantine() {
  local marker="$1" channel="$2" stage="$3" status="$4" stop_state="stopped"
  log "QUARANTINE: $channel handoff failed at $stage (exit $status); keeping server unavailable"
  _compose stop -t "$NH_STOP_GRACE" "$NH_SERVICE" \
    || {
      stop_state="stop failed"
      log "ERROR: could not stop $NH_CONTAINER while quarantining; intervene immediately"
    }
  nh_write_failure_state "$marker" "$channel" "$stage" \
    "target server handoff exited with status $status after client activation began; quarantine $stop_state" \
    "verify $NH_CONTAINER is stopped, repair the target, and rerun the $channel handoff; do not restart the previous server"
  # Drop the progress marker only after the failure state is durable, so a real
  # quarantine goes loud immediately instead of waiting for the staleness budget.
  nh_remove_progress_state
}

# The successful-deployment marker. Everything downstream reads it: the dashboard
# renders it, verify-delivery.py resolves drift against the revision it names, and
# the client-pack recovery workflow will only publish what it records.
#
# One implementation for all three writers (beta-deploy, prod-deploy, silent-reload).
# beta's and prod's copies had drifted into byte-identical duplicates differing only
# in these arguments, and the reload path -- which needs exactly the same semantics --
# would have been a third.
#
#   $1 marker path   $2 channel   $3 repo root   $4 progress file (optional)
#
# The progress file is how the handoff's own phase trail and duration get folded in;
# a reload has no handoff, so it passes nothing and the marker simply omits them.
nh_write_deploy_marker() {
  local marker="$1" channel="$2" repo="$3" progress="${4:-}"
  local writer="${NH_STATUS_WRITER:?NH_STATUS_WRITER must point to write-status-marker.py}"
  local workflow_url=""
  local cmd=(
    python3 "$writer"
    --kind server_deploy
    --channel "$channel"
    --output "$marker"
    --repo "$repo"
    --version "${NH_VERSION:-}"
    --source-sha "${NH_SOURCE_SHA:-}"
    --source-kind "${NH_SOURCE_KIND:-local}"
    --compose "$NH_COMPOSE_FILE"
  )
  [ -n "$progress" ] && cmd+=(--progress-file "$progress")
  # /opt/new-haven is a synced tree with no git objects; the runner computes the
  # tree SHA and passes it through SSH. Absent var -> marker records null.
  if [ -n "${NH_SOURCE_TREE_SHA:-}" ]; then
    cmd+=(--tree-sha "$NH_SOURCE_TREE_SHA")
  fi
  if [ -n "${NH_WORKFLOW_RUN_ID:-}" ] && [ -n "${GITHUB_SERVER_URL:-}" ] && [ -n "${GITHUB_REPOSITORY:-}" ]; then
    workflow_url="${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${NH_WORKFLOW_RUN_ID}"
  elif [ -n "${NH_WORKFLOW_URL:-}" ]; then
    workflow_url="$NH_WORKFLOW_URL"
  fi

  if [ -n "${NH_SOURCE_DIRTY:-}" ]; then
    cmd+=(--source-dirty "$NH_SOURCE_DIRTY")
  fi
  if [ -n "${NH_WORKFLOW_RUN_ID:-}" ]; then
    cmd+=(--workflow-run-id "$NH_WORKFLOW_RUN_ID")
  fi
  if [ -n "$workflow_url" ]; then
    cmd+=(--workflow-url "$workflow_url")
  fi

  "${cmd[@]}"
}

nh_write_failure_state() {
  local marker="$1" channel="$2" stage="$3" message="$4" action="$5"
  local writer="${NH_STATUS_WRITER:?NH_STATUS_WRITER must point to write-status-marker.py}"
  # Pass --repo so the writer can fall back to pack/version.toml when NH_VERSION
  # is unset. Without it a manual (non-CI) run cannot write the durable stopped
  # state, which both trips the quarantine and leaves `activate` refusing to run.
  local repo_root
  repo_root="$(cd "$(dirname "$writer")/../.." && pwd)"
  python3 "$writer" \
    --kind handoff_failure \
    --channel "$channel" \
    --output "$marker" \
    --repo "$repo_root" \
    --version "${NH_VERSION:-}" \
    --source-sha "${NH_SOURCE_SHA:-}" \
    --source-kind "${NH_SOURCE_KIND:-local}" \
    --source-dirty "${NH_SOURCE_DIRTY:-false}" \
    --workflow-run-id "${NH_WORKFLOW_RUN_ID:-}" \
    --workflow-url "${NH_WORKFLOW_URL:-}" \
    --failure-stage "$stage" \
    --failure-message "$message" \
    --failure-action "$action"
}

# Before a clean save has completed, any failure leaves the live server running.
# save-on is harmless before save-off and repairs cancellation immediately after it.
# A Chunky task paused for the stop is continued too, since no restart follows.
nh_arm_live_preservation() {
  trap 'rc=$?; if [ "$rc" -ne 0 ] && nh_is_running; then nh_console "save-on" || log "ERROR: could not restore autosave after pre-stop failure"; nh_resume_chunky_if_paused; fi' EXIT
  trap 'exit 130' INT
  trap 'exit 143' TERM
}

nh_arm_quarantine() {
  local marker="$1" channel="$2"
  if [ "${NH_CLIENT_STAGED_VERIFIED:-}" != "1" ] && [ "${NH_CLIENT_PUBLICATION_VERIFIED:-}" != "1" ]; then
    die "exact $channel client stage or activation was not verified; refusing server handoff"
  fi
  NH_HANDOFF_FAILURE_MARKER="$marker"
  NH_HANDOFF_CHANNEL="$channel"
  NH_HANDOFF_ARMED=1
  # Publish "pre-stop" only on the prepare leg, so the deploy becomes visible the
  # moment it is armed. activate re-arms against an already-stopped server (it
  # hard-requires the stopped marker to exist), and labelling that pre-stop put a
  # second, false pre-stop in the middle of the phase trail.
  if [ -f "$marker" ]; then
    NH_HANDOFF_PHASE="re-armed"
  else
    nh_handoff_phase "pre-stop"
  fi
  trap 'rc=$?; if [ "${NH_HANDOFF_ARMED:-0}" = 1 ] && [ "$rc" -ne 0 ]; then nh_quarantine "$NH_HANDOFF_FAILURE_MARKER" "$NH_HANDOFF_CHANNEL" "$NH_HANDOFF_PHASE" "$rc"; fi' EXIT
  trap 'exit 130' INT
  trap 'exit 143' TERM
}

# Sibling of the failure marker. A separate file on purpose: the failure marker is
# also the handoff baton (activate refuses to run without it, and several consumers
# test its existence), so it cannot carry "a deploy is underway".
nh_progress_marker_path() {
  local marker="${NH_HANDOFF_FAILURE_MARKER:-}"
  case "$(basename -- "$marker")" in
    .newhaven-handoff-failure.json) ;;
    *) return 1 ;;
  esac
  printf '%s/.newhaven-handoff-progress.json' "$(dirname -- "$marker")"
}

nh_write_progress_state() {
  local phase="$1" progress
  progress="$(nh_progress_marker_path)" || return 1
  python3 "${NH_STATUS_WRITER:?NH_STATUS_WRITER must point to write-status-marker.py}" \
    --kind handoff_progress \
    --channel "${NH_HANDOFF_CHANNEL:?}" \
    --output "$progress" \
    --repo "$(cd "$(dirname "${NH_STATUS_WRITER}")/../.." && pwd)" \
    --version "${NH_VERSION:-}" \
    --source-sha "${NH_SOURCE_SHA:-}" \
    --source-kind "${NH_SOURCE_KIND:-local}" \
    --source-dirty "${NH_SOURCE_DIRTY:-false}" \
    --workflow-run-id "${NH_WORKFLOW_RUN_ID:-}" \
    --workflow-url "${NH_WORKFLOW_URL:-}" \
    --phase "$phase"
}

# Best-effort by design: this runs inside the save-off window, so reporting
# progress must never be able to abort a deploy.
nh_handoff_phase() {
  NH_HANDOFF_PHASE="$1"
  nh_write_progress_state "$1" || log "WARN: could not write progress marker for phase $1"
}

nh_remove_progress_state() {
  local progress
  progress="$(nh_progress_marker_path)" || return 0
  rm -f "$progress"
}

nh_mark_stopped() {
  local marker="$1" channel="$2"
  nh_write_failure_state "$marker" "$channel" "client-activation" \
    "server stopped save-safely; live client activation has not completed" \
    "rerun the $channel handoff to activate the verified client and target server"
  # The promote window runs on the GitHub runner with no VPS process alive, so
  # label it before this shell exits or it reads as a gap.
  nh_handoff_phase "client-activation"
  NH_HANDOFF_ARMED=0
  trap - EXIT INT TERM
}

nh_complete_handoff() {
  local marker="$1"
  rm -f "$marker"
  nh_remove_progress_state
  NH_HANDOFF_ARMED=0
  trap - EXIT INT TERM
}
