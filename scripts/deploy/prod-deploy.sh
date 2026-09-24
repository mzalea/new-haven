#!/usr/bin/env bash
# Prod deploy — save-safe restart of the LIVE New Haven world on the VPS.
# Phase 2 of the CI/CD spike (§6, §4b). This script runs ON THE VPS
# (/opt/new-haven), invoked over SSH by the Arcturus self-hosted runner AFTER:
#   1. scripts/deploy/backup-prod.sh has succeeded (the hard backup gate), and
#   2. the runner has rsynced the already-built jars/tree to /opt/new-haven.
# The VPS NEVER builds. This script only swaps in what was rsynced and restarts
# the world safely.
#
# Prod has real RCON (ENABLE_RCON=true), so NH_CONSOLE=rcon; rcon-cli reads the
# password from the container env — this script never sees it.
#
# Env (set on the VPS / passed by the SSH invocation; NO secrets baked here):
#   NH_PROD_ROOT      dir holding server/compose.yml on the VPS (default /opt/new-haven)
#   NH_STOP_GRACE     graceful-stop seconds (default 120; matches spike)
#   NH_HEALTH_TIMEOUT seconds to wait for the world to come back (default 600)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
NH_PROD_ROOT="${NH_PROD_ROOT:-/opt/new-haven}"
MODE="${1:-}"
if [[ "$MODE" != "prepare" && "$MODE" != "activate" ]]; then
  echo "Usage: $0 prepare|activate" >&2
  exit 1
fi

export NH_COMPOSE_FILE="$NH_PROD_ROOT/server/compose.yml"
# The VPS deploy may keep compose.yml at the root of /opt/new-haven; accept both.
if [ ! -f "$NH_COMPOSE_FILE" ] && [ -f "$NH_PROD_ROOT/compose.yml" ]; then
  export NH_COMPOSE_FILE="$NH_PROD_ROOT/compose.yml"
fi
export NH_SERVICE="minecraft"
export NH_CONTAINER="new-haven"
export NH_CONSOLE="rcon"
export NH_STOP_GRACE="${NH_STOP_GRACE:-120}"
export NH_HEALTH_TIMEOUT="${NH_HEALTH_TIMEOUT:-600}"
export NH_STATUS_WRITER="$SCRIPT_DIR/write-status-marker.py"

# shellcheck source=lib-safe-restart.sh
source "$SCRIPT_DIR/lib-safe-restart.sh"

write_prod_marker() {
  local marker="$NH_PROD_ROOT/server/data/.newhaven-deploy.json"
  local workflow_url=""
  local cmd=(
    python3 "$SCRIPT_DIR/write-status-marker.py"
    --kind server_deploy
    --channel prod
    --output "$marker"
    --repo "$NH_PROD_ROOT"
    --version "${NH_VERSION:-}"
    --source-sha "${NH_SOURCE_SHA:-}"
    --source-kind "${NH_SOURCE_KIND:-local}"
    --compose "$NH_COMPOSE_FILE"
    --progress-file "$NH_PROD_ROOT/server/data/.newhaven-handoff-progress.json"
  )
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

[ -f "$NH_COMPOSE_FILE" ] || die "prod compose not found under $NH_PROD_ROOT (set NH_PROD_ROOT)"
FAILURE_MARKER="$NH_PROD_ROOT/server/data/.newhaven-handoff-failure.json"

log "=== New Haven PROD deploy ($MODE, live world) ==="
log "compose: $NH_COMPOSE_FILE  container: $NH_CONTAINER"
log "NOTE: this script assumes backup-prod.sh already succeeded and jars are rsynced"

if [[ "$MODE" == "prepare" ]]; then
  [[ "${NH_CLIENT_STAGED_VERIFIED:-}" == "1" ]] \
    || die "exact prod client stage was not verified; refusing countdown"
  export NH_CLIENT_UPDATE="${NH_CLIENT_UPDATE:-1}"
  # A prior handoff that failed after the stop boundary leaves the server down
  # with a durable failure marker whose recorded action is "rerun the prod
  # handoff". That rerun re-enters here with nothing to save or stop: the
  # stopped window it needs is already open, so hand it straight back.
  if [[ -f "$FAILURE_MARKER" ]] && ! nh_is_running; then
    log "=== PROD already stopped with a durable handoff marker; reusing the open stopped window ==="
    exit 0
  fi
  nh_arm_live_preservation
  nh_pre_stop_save
  nh_arm_quarantine "$FAILURE_MARKER" prod
  nh_handoff_phase "server-stop"
  nh_graceful_stop
  nh_mark_stopped "$FAILURE_MARKER" prod
  log "=== PROD stopped save-safely; awaiting client activation ==="
  exit 0
fi

[[ -f "$FAILURE_MARKER" ]] || die "prod has no durable stopped-handoff state; refusing activation"
nh_arm_quarantine "$FAILURE_MARKER" prod
nh_handoff_phase "runtime-swap"

# 3. Jars/config/datapacks were rsynced into $NH_PROD_ROOT by the runner before
#    this ran; compose bind mounts re-read them on up -d.
log "swap step: rsynced jars/config already in place at $NH_PROD_ROOT"

# itzg's DATAPACKS copy does not delete files removed from a directory source.
# While prod is stopped, mirror only this repository-owned overlay into its exact
# persistent destination; unknown/operator datapacks beside it remain untouched.
mob_biomes_src="$NH_PROD_ROOT/pack/datapacks/zz_newhaven_mob_biomes"
mob_biomes_dst="$NH_PROD_ROOT/server/data/world/datapacks/zz_newhaven_mob_biomes"
[ -d "$mob_biomes_src" ] || die "expected mob-biome datapack at $mob_biomes_src"
mkdir -p "$mob_biomes_dst"
rsync -a --delete "$mob_biomes_src/" "$mob_biomes_dst/"
log "mirrored zz_newhaven_mob_biomes -> $mob_biomes_dst"

# Remove parked feature inputs only while stopped; keep progress and player saves.
python3 "$SCRIPT_DIR/park-reference-content.py" "$NH_PROD_ROOT/server/data"

# Hearthfolk is archived (archive/hearthfolk branch), but its old bind-mount
# target can survive in persistent
# /data after the mount is removed. Purge that exact retired artifact while the
# server is stopped so NeoForge cannot discover a stale or empty jar.
rm -f "$NH_PROD_ROOT/server/data/mods/hearthfolk.jar"

# Citadel was dropped from MODRINTH_PROJECTS (no mod in the pack declares it as a
# dependency). REMOVE_OLD_MODS is "false", so itzg leaves the downloaded jar in
# place; purge it while stopped or NeoForge keeps loading it.
rm -f "$NH_PROD_ROOT"/server/data/mods/citadel-*.jar

# 4. Bring it back up.
nh_handoff_phase "target-startup"
nh_start

# 5. Wait until the world is loaded and responding.
nh_wait_healthy

# 6. Re-enable autosave.
nh_post_start_save_on

# 7. Record the exact runtime we just verified as healthy. Marker failure keeps
# the channel quarantined because a successful handoff requires durable evidence.
nh_handoff_phase "deployment-marker"
write_prod_marker
nh_complete_handoff "$FAILURE_MARKER"

log "=== PROD activation complete ==="
