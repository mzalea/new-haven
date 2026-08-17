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
# Assumes the caller (CI) has already built the mod jars this deploy checkout
# needs (mods/*/build/libs). This script does NOT build.
#
# Env (with defaults suitable for the Arcturus checkout layout):
#   NH_BETA_ROOT      repo/checkout root that holds server/beta/compose.yml
#                     (default: repo root inferred from this script's location)
#   NH_STOP_GRACE     graceful-stop seconds (default 120; matches spike)
#   NH_HEALTH_TIMEOUT seconds to wait for the world to come back (default 600)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT_DEFAULT="$(cd "$SCRIPT_DIR/../.." && pwd)"
NH_BETA_ROOT="${NH_BETA_ROOT:-$REPO_ROOT_DEFAULT}"

export NH_COMPOSE_FILE="$NH_BETA_ROOT/server/beta/compose.yml"
export NH_SERVICE="minecraft"     # compose service name for the mc container
export NH_CONTAINER="new-haven-beta"
export NH_CONSOLE="pipe"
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

# 3. Jars/config are already on disk in this checkout (bind-mounted by compose);
#    swapping them is just having the up-to-date tree here. Nothing to copy for
#    the local canary — compose re-reads the bind mounts on `up -d`.
log "swap step: bind-mounted jars/config come from this checkout (no copy needed)"

# 4. Bring it back up.
nh_start

# 5. Wait until the world is loaded and responding.
nh_wait_healthy

# 6. Re-enable autosave.
nh_post_start_save_on

log "=== BETA deploy complete ==="
