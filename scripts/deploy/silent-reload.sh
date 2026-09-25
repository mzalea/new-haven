#!/usr/bin/env bash
# Silent reload — apply a datapack-only change to the LIVE world WITHOUT kicking
# players. The full deploy path (beta-deploy.sh / prod-deploy.sh) announces a
# countdown, freezes saves, kicks everyone, and restarts. When the only thing
# that changed is server-data datapacks (recipes, loot, tags, advancements,
# functions, predicates, item modifiers), that is overkill: `/reload` applies
# them to the running world and players never notice.
#
#   scripts/deploy/silent-reload.sh beta   # local pipe console on Arcturus
#   scripts/deploy/silent-reload.sh prod   # RCON console on the VPS
#
# NOT for: mod jars, mod/compose config (read only at startup), or worldgen
# (`/reload` never re-runs it for existing chunks). Those still need a full
# restart. This script FAILS CLOSED if it detects a worldgen datapack change,
# and it never swaps a jar or touches compose — so a pending jar/config change
# is simply not applied here. Use it only when the change set is datapacks.
#
# Env:
#   NH_BETA_ROOT   (beta) permanent beta home holding server/beta + the world
#                  (default: this checkout). REQUIRED in CI — see beta-deploy.sh.
#   NH_PROD_ROOT   (prod) dir holding server/compose.yml on the VPS (default
#                  /opt/new-haven).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
CHANNEL="${1:-}"

case "$CHANNEL" in
  beta)
    NH_ROOT="${NH_BETA_ROOT:-$REPO_ROOT}"
    # Never operate on a CI runner's ephemeral checkout (mirrors beta-deploy.sh).
    case "$NH_ROOT" in
      */actions-runner/_work/*)
        echo "[FATAL] NH_BETA_ROOT resolves to an ephemeral runner checkout ($NH_ROOT)." >&2
        echo "        Set NH_BETA_ROOT to the permanent beta checkout on Arcturus." >&2
        exit 1
        ;;
    esac
    export NH_COMPOSE_FILE="$NH_ROOT/server/beta/compose.yml"
    export NH_SERVICE="minecraft"
    export NH_CONTAINER="new-haven-beta"
    export NH_CONSOLE="pipe"
    # Beta's CREATE_CONSOLE_IN_PIPE console is owned by uid 1000.
    export NH_EXEC_USER="${NH_EXEC_USER:-1000}"
    ;;
  prod)
    NH_ROOT="${NH_PROD_ROOT:-/opt/new-haven}"
    export NH_COMPOSE_FILE="$NH_ROOT/server/compose.yml"
    if [ ! -f "$NH_COMPOSE_FILE" ] && [ -f "$NH_ROOT/compose.yml" ]; then
      export NH_COMPOSE_FILE="$NH_ROOT/compose.yml"
    fi
    export NH_SERVICE="minecraft"
    export NH_CONTAINER="new-haven"
    export NH_CONSOLE="rcon"
    ;;
  *)
    echo "Usage: $0 beta|prod" >&2
    exit 1
    ;;
esac

# The itzg data dir is bind-mounted `./data:/data` relative to the compose file,
# so the live world always sits beside the compose that defines that mount.
# Derive it from the resolved compose path rather than assuming a fixed `server/`
# prefix — prod supports both `$NH_ROOT/server/compose.yml` and the flatter
# `$NH_ROOT/compose.yml`, and the world moves with the compose.
export NH_WORLD_DATAPACKS="$(dirname "$NH_COMPOSE_FILE")/data/world/datapacks"

# Apply the revision that owns this script. In beta CI, NH_BETA_ROOT is the
# permanent runtime tree and can lag behind the runner checkout; using its copy
# would silently reload stale data. On prod the script is already invoked from
# the tree rsynced to NH_PROD_ROOT.
export NH_DATAPACKS_SRC="$REPO_ROOT/pack/datapacks"

# The bind-mount source the compose hands the container as /datapacks-src, which
# itzg re-copies into the world on every start. nh_silent_reload writes straight
# into the world copy, so until this mirror is updated too the reload survives only
# until the next restart, and verify-delivery.py -- which hashes this path as a
# MANAGED_TREE to detect drift -- is comparing a tree nothing wrote to.
# On prod this IS the reload source (the runner rsyncs it over SSH before invoking
# this script, and NH_ROOT == REPO_ROOT there), so the publish below is a no-op.
NH_DATAPACK_MIRROR="$NH_ROOT/pack/datapacks"

# Test/inspection seam: print the resolved paths and exit before any side effect.
if [ "${NH_RESOLVE_ONLY:-0}" = "1" ]; then
  printf 'NH_COMPOSE_FILE=%s\nNH_WORLD_DATAPACKS=%s\nNH_DATAPACKS_SRC=%s\nNH_DATAPACK_MIRROR=%s\nNH_DEPLOY_MARKER=%s\n' \
    "$NH_COMPOSE_FILE" "$NH_WORLD_DATAPACKS" "$NH_DATAPACKS_SRC" "$NH_DATAPACK_MIRROR" \
    "$(dirname "$NH_COMPOSE_FILE")/data/.newhaven-deploy.json"
  exit 0
fi

# Serialize against full deploys and other silent reloads on the same channel,
# reusing the per-channel handoff lock that client-server-handoff.sh takes.
LOCK_ROOT="${NH_HANDOFF_LOCK_ROOT:-${XDG_RUNTIME_DIR:-/tmp}/new-haven-handoffs}"
mkdir -p "$LOCK_ROOT"
export NH_RELOAD_LOCK="$LOCK_ROOT/$CHANNEL.lock"
export NH_RELOAD_LOCK_TIMEOUT="${NH_RELOAD_LOCK_TIMEOUT:-${NH_HANDOFF_LOCK_TIMEOUT:-1800}}"

export NH_STATUS_WRITER="$SCRIPT_DIR/write-status-marker.py"

# shellcheck source=lib-safe-restart.sh
source "$SCRIPT_DIR/lib-safe-restart.sh"

[ -f "$NH_COMPOSE_FILE" ] || die "$CHANNEL compose not found at $NH_COMPOSE_FILE"

log "=== New Haven $CHANNEL silent reload (datapack-only, no kick) ==="
log "compose: $NH_COMPOSE_FILE  container: $NH_CONTAINER"
log "datapacks: $NH_DATAPACKS_SRC -> $NH_WORLD_DATAPACKS"

nh_silent_reload

# Everything below runs only on a verified reload: nh_silent_reload rolls the live
# world back and exits non-zero otherwise, and `set -e` stops us here. Publishing
# after the fact rather than before is what keeps a failed reload from leaving a
# mirror that the next restart would apply anyway.
if [ "$(realpath -m "$NH_DATAPACKS_SRC")" != "$(realpath -m "$NH_DATAPACK_MIRROR")" ]; then
  log "publishing reloaded datapacks to the runtime mirror: $NH_DATAPACK_MIRROR"
  mkdir -p "$NH_DATAPACK_MIRROR"
  # -c, matching how nh_silent_reload mirrors into the world. rsync's default quick
  # check skips a file whose size AND mtime both match, so it misses an edit that
  # keeps the byte count ({"old": true} -> {"new": true}) written within the same
  # mtime granularity. CI checks out fresh, which normally makes the source newer
  # and hides this -- but the mirror is what the next restart copies into the world,
  # so "normally" is not the bar. Checksumming 13M is free next to a reload.
  rsync -rlc --delete "$NH_DATAPACKS_SRC/" "$NH_DATAPACK_MIRROR/" \
    || die "reload applied but the runtime mirror was not updated; the next restart would revert it"
fi

# Advance the deployment marker. Without this the reloaded revision is invisible:
# the dashboard keeps showing the previous SHA, and verify-delivery.py resolves
# drift against a revision the world is no longer running. Only datapacks changed
# and the reload was confirmed against the live console, so the running bytes ARE
# this revision -- health included, since nh_silent_reload's last act is to prove
# the container and console are still answering.
MARKER="$(dirname "$NH_COMPOSE_FILE")/data/.newhaven-deploy.json"
if [ -n "${NH_SOURCE_SHA:-}" ]; then
  log "refreshing the deployment marker: $MARKER"
  nh_write_deploy_marker "$MARKER" "$CHANNEL" "$REPO_ROOT"
else
  # A hand-run reload has no revision to record. Writing a marker with a null SHA
  # would be worse than leaving the old one, so say what the cost is instead.
  log "WARN: NH_SOURCE_SHA is unset, so $MARKER still names the previous revision."
  log "WARN: the reloaded datapacks will read as drift until the next deploy."
fi

log "=== $CHANNEL silent reload complete ==="
