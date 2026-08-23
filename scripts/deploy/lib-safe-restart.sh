#!/usr/bin/env bash
# Shared save-safe deploy primitives for New Haven (spike §4b "Data safety").
#
# Sourced by beta-deploy.sh and prod-deploy.sh. Never SIGKILLs a live world:
# the sequence is save-all flush -> save-off -> announce+countdown -> GRACEFUL
# stop (itzg mc-server-runner traps SIGTERM; `docker compose stop -t <grace>`)
# -> swap jars/config (caller does this) -> up -d -> wait healthy -> save-on.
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

log() { echo "[$(date -u +%H:%M:%S)] $*"; }
die() { echo "[$(date -u +%H:%M:%S)] FATAL: $*" >&2; exit 1; }

_compose() { docker compose -f "$NH_COMPOSE_FILE" "$@"; }

# Send one Minecraft server console command into the running container.
nh_console() {
  local cmd="$1"
  # Optional `-u <user>` for the exec (beta's pipe console needs uid 1000).
  local u=()
  [ -n "${NH_EXEC_USER:-}" ] && u=(-u "$NH_EXEC_USER")
  case "$NH_CONSOLE" in
    rcon)
      # RCON stays loopback-only inside the container; rcon-cli reads the
      # password from the container env (RCON_PASSWORD), never from us.
      _compose exec "${u[@]}" -T "$NH_SERVICE" rcon-cli "$cmd"
      ;;
    pipe)
      _compose exec "${u[@]}" -T "$NH_SERVICE" mc-send-to-console "$cmd"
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
nh_pre_stop_save() {
  if ! nh_is_running; then
    log "container $NH_CONTAINER not running; skipping pre-stop save"
    return 0
  fi

  # 1. Simple heads-up + countdown FIRST — world still live, players can wrap up.
  #    Announces at each mark and sleeps the real gap between them, so the total
  #    lead time is the first number (e.g. a true 60s warning), not one tick each.
  local counts="${NH_COUNTDOWN:-60 30 10 5 3 2 1}"
  local lead="${counts%% *}"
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
  sleep "$prev" # ride out the final mark (e.g. 1s after "Restart in 1s")

  # 2. Save AFTER the countdown, then freeze writes.
  log "save-all flush"
  nh_console "save-all flush" || die "save-all flush failed — refusing to stop"
  log "save-off (freeze writes)"
  nh_console "save-off" || die "save-off failed — refusing to stop"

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
}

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
}

nh_write_failure_state() {
  local marker="$1" channel="$2" stage="$3" message="$4" action="$5"
  python3 "${NH_STATUS_WRITER:?NH_STATUS_WRITER must point to write-status-marker.py}" \
    --kind handoff_failure \
    --channel "$channel" \
    --output "$marker" \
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
nh_arm_live_preservation() {
  trap 'rc=$?; if [ "$rc" -ne 0 ] && nh_is_running; then nh_console "save-on" || log "ERROR: could not restore autosave after pre-stop failure"; fi' EXIT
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
  NH_HANDOFF_PHASE="pre-stop"
  NH_HANDOFF_ARMED=1
  trap 'rc=$?; if [ "${NH_HANDOFF_ARMED:-0}" = 1 ] && [ "$rc" -ne 0 ]; then nh_quarantine "$NH_HANDOFF_FAILURE_MARKER" "$NH_HANDOFF_CHANNEL" "$NH_HANDOFF_PHASE" "$rc"; fi' EXIT
  trap 'exit 130' INT
  trap 'exit 143' TERM
}

nh_handoff_phase() {
  NH_HANDOFF_PHASE="$1"
}

nh_mark_stopped() {
  local marker="$1" channel="$2"
  nh_write_failure_state "$marker" "$channel" "client-activation" \
    "server stopped save-safely; live client activation has not completed" \
    "rerun the $channel handoff to activate the verified client and target server"
  NH_HANDOFF_ARMED=0
  trap - EXIT INT TERM
}

nh_complete_handoff() {
  local marker="$1"
  rm -f "$marker"
  NH_HANDOFF_ARMED=0
  trap - EXIT INT TERM
}
