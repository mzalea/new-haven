#!/usr/bin/env bash
# Record a push that changed nothing the running server can see.
#
#   record-noop.sh beta    # on Arcturus, against the permanent beta home
#   record-noop.sh prod    # on the VPS, against NH_PROD_ROOT
#
# Used for `noop` pushes and, after the pack is published, for `client` pushes:
# both leave every server input unchanged.
#
# A `noop` push still advances the branch, so without this the channel's deploy
# marker keeps naming the previous commit. Two things then go wrong:
#
#   1. The dashboard reads "desired SHA ahead of marker" forever.
#   2. verify-delivery.py's beta_ran_it compares the promotion candidate's TREE
#      against beta's deployed tree. A no-op push changes the tree (docs, deploy
#      mechanics, CI, tests) even though it cannot change the server, so beta's
#      marker falls behind the candidate and the contract refuses every promotion
#      until some unrelated `full` change happens to catch it up.
#
# (2) is the one that bites: two docs/CI-only merges are enough to block a real
# promotion that has nothing to do with them.
#
# Nothing shippable changed, so the running bytes ARE this revision -- that is what
# classify-change.py asserts, and it fails safe to `full` on anything ambiguous.
# Refresh the marker in place, stopping nothing.
#
# Refuses unless the channel is currently healthy and not quarantined, so the
# marker never claims a state nobody observed. NH_SOURCE_SHA is required for the
# same reason: a marker naming no revision is worse than a stale one.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
CHANNEL="${1:-}"

case "$CHANNEL" in
  beta)
    NH_ROOT="${NH_BETA_ROOT:-$REPO_ROOT}"
    case "$NH_ROOT" in
      */actions-runner/_work/*)
        echo "[FATAL] NH_BETA_ROOT resolves to an ephemeral runner checkout ($NH_ROOT)." >&2
        exit 1
        ;;
    esac
    export NH_COMPOSE_FILE="$NH_ROOT/server/beta/compose.yml"
    NH_CONTAINER="new-haven-beta"
    MARKER_REPO="$REPO_ROOT"
    ;;
  prod)
    NH_ROOT="${NH_PROD_ROOT:-/opt/new-haven}"
    export NH_COMPOSE_FILE="$NH_ROOT/server/compose.yml"
    if [ ! -f "$NH_COMPOSE_FILE" ] && [ -f "$NH_ROOT/compose.yml" ]; then
      export NH_COMPOSE_FILE="$NH_ROOT/compose.yml"
    fi
    NH_CONTAINER="new-haven"
    # The VPS tree has no git objects; the runner computes the tree SHA and passes
    # it through, so --repo is only the pack/version.toml fallback.
    MARKER_REPO="$NH_ROOT"
    ;;
  *)
    echo "Usage: $0 beta|prod" >&2
    exit 1
    ;;
esac

export NH_SERVICE="minecraft"
export NH_STATUS_WRITER="$SCRIPT_DIR/write-status-marker.py"

# shellcheck source=lib-safe-restart.sh
source "$SCRIPT_DIR/lib-safe-restart.sh"

DATA_DIR="$(dirname "$NH_COMPOSE_FILE")/data"
MARKER="$DATA_DIR/.newhaven-deploy.json"
FAILURE_MARKER="$DATA_DIR/.newhaven-handoff-failure.json"

[ -f "$NH_COMPOSE_FILE" ] || die "$CHANNEL compose not found at $NH_COMPOSE_FILE"
[ -n "${NH_SOURCE_SHA:-}" ] || die "NH_SOURCE_SHA is required; refusing to record a marker with no revision"

[ ! -e "$FAILURE_MARKER" ] \
  || die "$CHANNEL is quarantined ($FAILURE_MARKER); refusing to refresh the marker"

# Running AND healthy. A container that is up but failing its healthcheck is not
# evidence that this revision is serving anybody.
state="$(docker inspect -f '{{.State.Running}} {{if .State.Health}}{{.State.Health.Status}}{{end}}' \
  "$NH_CONTAINER" 2>/dev/null || echo "unknown")"
case "$state" in
  "true healthy") ;;
  "true ") die "$NH_CONTAINER reports no healthcheck; refusing to claim a health nobody observed" ;;
  *) die "$NH_CONTAINER is not healthy (state: $state); refusing to refresh the marker" ;;
esac

log "no server-side change; recording $CHANNEL at ${NH_SOURCE_SHA:0:12} without stopping anything"
nh_write_deploy_marker "$MARKER" "$CHANNEL" "$MARKER_REPO"
log "marker refreshed: $MARKER"
