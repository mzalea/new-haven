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
  )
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

log "=== New Haven PROD deploy (live world) ==="
log "compose: $NH_COMPOSE_FILE  container: $NH_CONTAINER"
log "NOTE: this script assumes backup-prod.sh already succeeded and jars are rsynced"

# 1. Flush + freeze + warn players (prod is whitelisted; warn+save+proceed is fine).
#    Prod always tells players to relaunch their launcher on the kick: packwiz just
#    no-ops if the client pack is unchanged, so it's always safe and keeps client +
#    server in lockstep after a deploy. 60s countdown via the lib default.
export NH_CLIENT_UPDATE="${NH_CLIENT_UPDATE:-1}"
nh_pre_stop_save

# 2. Graceful stop (never SIGKILL — a mid-write kill corrupts the live world).
nh_graceful_stop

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

# Hearthfolk is parked, but its old bind-mount target can survive in persistent
# /data after the mount is removed. Purge that exact retired artifact while the
# server is stopped so NeoForge cannot discover a stale or empty jar.
rm -f "$NH_PROD_ROOT/server/data/mods/hearthfolk.jar"

# 4. Bring it back up.
nh_start

# 5. Wait until the world is loaded and responding.
nh_wait_healthy

# 6. Re-enable autosave.
nh_post_start_save_on

# 7. Record the exact runtime we just verified as healthy. Marker evidence is
# observability-only: never strand clients behind a healthy server if it fails.
if ! write_prod_marker; then
  log "WARNING: prod is healthy, but its deployment marker could not be written"
fi

log "=== PROD deploy complete ==="
