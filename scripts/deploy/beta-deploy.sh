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
# ephemeral workspace, but beta actually runs from ~/projects/new-haven), the
# freshly built custom-mod jars are synced into NH_BETA_ROOT before the restart.
#
# Env (with defaults suitable for the Arcturus checkout layout):
#   NH_BETA_ROOT      repo/checkout root that holds server/beta/compose.yml AND the
#                     bind-mounted world/mods (default: this script's own repo root).
#                     In CI set the `NH_BETA_ROOT` Actions variable to the permanent
#                     beta home (/home/michael/projects/new-haven) so the restart
#                     acts on the real world, not the runner's empty checkout.
#   NH_STOP_GRACE     graceful-stop seconds (default 120; matches spike)
#   NH_HEALTH_TIMEOUT seconds to wait for the world to come back (default 600)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT_DEFAULT="$(cd "$SCRIPT_DIR/../.." && pwd)"
NH_BETA_ROOT="${NH_BETA_ROOT:-$REPO_ROOT_DEFAULT}"

# Safety net: never operate on a CI runner's ephemeral checkout. `up -d` from
# there recreates beta on a throwaway world (and the tree is wiped between runs).
# The caller (CI) must point NH_BETA_ROOT at the permanent beta home.
case "$NH_BETA_ROOT" in
  */actions-runner/_work/*)
    echo "[FATAL] NH_BETA_ROOT resolves to an ephemeral runner checkout ($NH_BETA_ROOT)." >&2
    echo "        Set NH_BETA_ROOT to the permanent beta home (e.g. /home/michael/projects/new-haven)." >&2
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

# shellcheck source=lib-safe-restart.sh
source "$SCRIPT_DIR/lib-safe-restart.sh"

[ -f "$NH_COMPOSE_FILE" ] || die "beta compose not found at $NH_COMPOSE_FILE (set NH_BETA_ROOT)"

log "=== New Haven BETA deploy ==="
log "compose: $NH_COMPOSE_FILE  container: $NH_CONTAINER"

# 1. Flush + freeze + warn.
nh_pre_stop_save

# 2. Graceful stop (never SIGKILL).
nh_graceful_stop

# 3. Sync freshly built custom-mod jars into the beta home. Beta's compose
#    bind-mounts ../../mods/<mod>/build/libs; when we built in a different tree
#    (CI: the runner's ephemeral checkout) we must copy those jars into
#    NH_BETA_ROOT so `up -d` re-reads them. If NH_BETA_ROOT *is* this checkout
#    (local dry-run), this is a no-op. Only the gradle-built mods are synced;
#    newhaven-trees ships a prebuilt jar (no gradlew) and is left as-is in the
#    home, and gooddog is parked (not mounted on beta).
if [ "$REPO_ROOT_DEFAULT" != "$NH_BETA_ROOT" ]; then
  for mod in newhaven-core tempo hearthfolk; do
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
  log "swap step: NH_BETA_ROOT is this checkout — bind mounts already current (no copy)"
fi

# 4. Bring it back up.
nh_start

# 5. Wait until the world is loaded and responding.
nh_wait_healthy

# 6. Re-enable autosave.
nh_post_start_save_on

log "=== BETA deploy complete ==="
