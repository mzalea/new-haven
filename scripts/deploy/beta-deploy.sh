#!/usr/bin/env bash
# Beta deploy — save-safe local docker restart of `new-haven-beta` on Arcturus.
# Phase 1 of the CI/CD spike (§6). Called by .github/workflows/deploy-beta.yml
# on the self-hosted [self-hosted, beta] runner, but is a plain script so the
# logic is testable outside CI.
#
# Beta is the canary: it runs the exact built artifact ahead of prod. This is a
# LOCAL exec — no network hop, no secrets. Beta drives its console via
# CREATE_CONSOLE_IN_PIPE (mc-send-to-console), so NH_CONSOLE=pipe.
#
# Assumes the caller (CI) has already built the mod jars in THIS checkout
# (mods/*/build/libs). This script does NOT build. When NH_BETA_ROOT points at a
# different tree than this checkout (the normal CI case: the runner builds in its
# ephemeral workspace, but beta actually runs from a permanent checkout), the
# repository-owned runtime inputs and freshly built custom-mod jars are synced
# into NH_BETA_ROOT before the restart. The persistent server/beta/data tree is
# untouched except for the exact repository-owned datapack and quest destinations
# mirrored after the server stops.
#
# Env (with defaults suitable for the Arcturus checkout layout):
#   NH_BETA_ROOT      repo/checkout root that holds server/beta/compose.yml AND the
#                     bind-mounted world/mods (default: this script's own repo root).
#                     In CI set the `NH_BETA_ROOT` Actions variable to the permanent
#                     beta home so the restart
#                     acts on the real world, not the runner's empty checkout.
#   NH_STOP_GRACE     graceful-stop seconds (default 120; matches spike)
#   NH_HEALTH_TIMEOUT seconds to wait for the world to come back (default 600)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT_DEFAULT="$(cd "$SCRIPT_DIR/../.." && pwd)"
NH_BETA_ROOT="${NH_BETA_ROOT:-$REPO_ROOT_DEFAULT}"
MODE="${1:-}"
if [[ "$MODE" != "prepare" && "$MODE" != "activate" ]]; then
  echo "Usage: $0 prepare|activate" >&2
  exit 1
fi

# Safety net: never operate on a CI runner's ephemeral checkout. `up -d` from
# there recreates beta on a throwaway world (and the tree is wiped between runs).
# The caller (CI) must point NH_BETA_ROOT at the permanent beta home.
case "$NH_BETA_ROOT" in
  */actions-runner/_work/*)
    echo "[FATAL] NH_BETA_ROOT resolves to an ephemeral runner checkout ($NH_BETA_ROOT)." >&2
    echo "        Set NH_BETA_ROOT to the permanent beta checkout on Arcturus." >&2
    exit 1
    ;;
esac

export NH_COMPOSE_FILE="$NH_BETA_ROOT/server/beta/compose.yml"
export NH_SERVICE="minecraft"     # compose service name for the mc container
export NH_CONTAINER="new-haven-beta"
export NH_CONSOLE="pipe"
# Beta's console is a named pipe (CREATE_CONSOLE_IN_PIPE) owned by uid 1000, so
# `mc-send-to-console` must exec as that user — otherwise it aborts with
# "Exec needs to be run with user ID 1000" and the save-safe restart fails closed.
export NH_EXEC_USER="${NH_EXEC_USER:-1000}"
export NH_STOP_GRACE="${NH_STOP_GRACE:-120}"
export NH_HEALTH_TIMEOUT="${NH_HEALTH_TIMEOUT:-600}"
# Beta is a canary that boots in ~15s; the restart-loop observation window can be
# much shorter than prod's default 30s. Saves ~22s per deploy.
export NH_HEALTH_STABILITY_SECONDS="${NH_HEALTH_STABILITY_SECONDS:-8}"
# Beta is a canary (usually empty or just the operator); the prod-default 60s
# player countdown is dead time here. A brief 3s courtesy warning is plenty — this
# was the single biggest chunk of a beta deploy (~57s saved). Prod keeps its 60s.
export NH_COUNTDOWN="${NH_COUNTDOWN:-3}"
export NH_STATUS_WRITER="$SCRIPT_DIR/write-status-marker.py"

# shellcheck source=lib-safe-restart.sh
source "$SCRIPT_DIR/lib-safe-restart.sh"

write_beta_marker() {
  local marker="$NH_BETA_ROOT/server/beta/data/.newhaven-deploy.json"
  local workflow_url=""
  local cmd=(
    python3 "$SCRIPT_DIR/write-status-marker.py"
    --kind server_deploy
    --channel beta
    --output "$marker"
    --repo "$REPO_ROOT_DEFAULT"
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

[ -f "$NH_COMPOSE_FILE" ] || die "beta compose not found at $NH_COMPOSE_FILE (set NH_BETA_ROOT)"
FAILURE_MARKER="$NH_BETA_ROOT/server/beta/data/.newhaven-handoff-failure.json"

log "=== New Haven BETA deploy ($MODE) ==="
log "compose: $NH_COMPOSE_FILE  container: $NH_CONTAINER"

if [[ "$MODE" == "prepare" ]]; then
  [[ "${NH_CLIENT_STAGED_VERIFIED:-}" == "1" ]] \
    || die "exact beta client stage was not verified; refusing countdown"
  nh_arm_live_preservation
  nh_pre_stop_save
  # Only a completed flush/freeze crosses the quarantine boundary. Failures
  # before here preserve the live server and the orchestrator leaves client live.
  nh_arm_quarantine "$FAILURE_MARKER" beta
  nh_handoff_phase "server-stop"
  nh_graceful_stop
  nh_mark_stopped "$FAILURE_MARKER" beta
  log "=== BETA stopped save-safely; awaiting client activation ==="
  exit 0
fi

[[ -f "$FAILURE_MARKER" ]] || die "beta has no durable stopped-handoff state; refusing activation"
nh_arm_quarantine "$FAILURE_MARKER" beta
nh_handoff_phase "runtime-swap"

# 3. Sync repository-owned runtime inputs into the permanent beta home. The
#    compose file bind-mounts these paths from NH_BETA_ROOT, so restarting with
#    only fresh jars would test stale datapacks/config instead of this revision.
#    Keep the runtime data/world tree outside this list.
if [ "$REPO_ROOT_DEFAULT" != "$NH_BETA_ROOT" ]; then
  for tree in \
    server/config-overrides \
    pack/config \
    pack/datapacks \
    pack/worldgen \
    mods-vendored \
    mods/newhaven-trees/build/libs; do
    src="$REPO_ROOT_DEFAULT/$tree"
    dst="$NH_BETA_ROOT/$tree"
    [ -d "$src" ] || die "expected runtime source tree at $src"
    mkdir -p "$dst"
    rsync -a --delete "$src/" "$dst/"
    log "synced $tree -> $dst"
  done

  mkdir -p "$NH_BETA_ROOT/server/beta"
  cp -f "$REPO_ROOT_DEFAULT/server/beta/compose.yml" "$NH_COMPOSE_FILE"
  cp -f "$REPO_ROOT_DEFAULT/server/server-icon.png" "$NH_BETA_ROOT/server/server-icon.png"
  log "synced beta compose + server icon"

  # Beta's compose bind-mounts the custom jars named by mods/manifest.toml
  # (flag: deploy_beta) — the single source of truth for the deploy set.
  mapfile -t deploy_mods < <(python3 "$REPO_ROOT_DEFAULT/scripts/ci/mod-manifest.py" list deploy_beta)
  [ ${#deploy_mods[@]} -gt 0 ] || die "mods/manifest.toml lists no deploy_beta mods"
  for mod in "${deploy_mods[@]}"; do
    src="$REPO_ROOT_DEFAULT/mods/$mod/build/libs"
    dst="$NH_BETA_ROOT/mods/$mod/build/libs"
    if compgen -G "$src/*.jar" >/dev/null; then
      mkdir -p "$dst"
      cp -f "$src"/*.jar "$dst"/
      log "synced $mod jar(s) -> $dst"
    else
      die "expected built jar for $mod at $src but found none — did the build step run?"
    fi
  done
else
  log "swap step: NH_BETA_ROOT is this checkout — runtime inputs already current (no copy)"
fi

# itzg's DATAPACKS copy does not delete files removed from a directory source.
# While beta is stopped, mirror only this repository-owned overlay into its exact
# persistent destination; unknown/operator datapacks beside it remain untouched.
mob_biomes_src="$REPO_ROOT_DEFAULT/pack/datapacks/zz_newhaven_mob_biomes"
mob_biomes_dst="$NH_BETA_ROOT/server/beta/data/world/datapacks/zz_newhaven_mob_biomes"
[ -d "$mob_biomes_src" ] || die "expected mob-biome datapack at $mob_biomes_src"
mkdir -p "$mob_biomes_dst"
rsync -a --delete "$mob_biomes_src/" "$mob_biomes_dst/"
log "mirrored zz_newhaven_mob_biomes -> $mob_biomes_dst"

# Remove retired recipe overrides from this exact authored overlay. The itzg
# startup copy alone would leave the old four-track recipe in the live world.
create_tweaks_src="$REPO_ROOT_DEFAULT/pack/datapacks/zz_newhaven_create_tweaks"
create_tweaks_dst="$NH_BETA_ROOT/server/beta/data/world/datapacks/zz_newhaven_create_tweaks"
[ -d "$create_tweaks_src" ] || die "expected Create tweaks at $create_tweaks_src"
mkdir -p "$create_tweaks_dst"
rsync -a --delete "$create_tweaks_src/" "$create_tweaks_dst/"
log "mirrored zz_newhaven_create_tweaks -> $create_tweaks_dst"

# FTB Quests rewrites its writable runtime copy, and COPY_CONFIG does not delete
# removed source files. Mirror authored definitions, including defaults and
# reward tables, while stopped. Progress lives separately in world/ftbquests;
# world/ftbteams and world/data server-first history are never sync destinations.
quest_definitions_src="$REPO_ROOT_DEFAULT/pack/config/ftbquests/quests"
quest_definitions_dst="$NH_BETA_ROOT/server/beta/data/config/ftbquests/quests"
[ -d "$quest_definitions_src/chapters" ] || die "expected FTB quest chapters at $quest_definitions_src"
mkdir -p "$quest_definitions_dst"
rsync -a --delete "$quest_definitions_src/" "$quest_definitions_dst/"
log "mirrored FTB quest definitions -> $quest_definitions_dst"

# Hearthfolk is parked, but its old bind-mount target can survive in persistent
# /data after the mount is removed. Purge that exact retired artifact while the
# server is stopped so NeoForge cannot discover a stale or empty jar.
rm -f "$NH_BETA_ROOT/server/beta/data/mods/hearthfolk.jar"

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
write_beta_marker
nh_complete_handoff "$FAILURE_MARKER"

log "=== BETA activation complete ==="
