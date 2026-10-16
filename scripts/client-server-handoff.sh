#!/usr/bin/env bash
# Serialize one channel from client publication through target server health.
set -euo pipefail

SCRIPT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SOURCE_REPO="${NH_SOURCE_REPO:-$SCRIPT_ROOT}"
CHANNEL="${1:-}"
shift || true

case "$CHANNEL" in
  beta|prod) ;;
  *) echo "Usage: $0 beta|prod command [args...]" >&2; exit 1 ;;
esac
if [[ $# -eq 0 ]]; then
  echo "ERROR: a server deployment command is required" >&2
  exit 1
fi

LOCK_ROOT="${NH_HANDOFF_LOCK_ROOT:-${XDG_RUNTIME_DIR:-/tmp}/new-haven-handoffs}"
mkdir -p "$LOCK_ROOT"
exec 9>"$LOCK_ROOT/$CHANNEL.lock"
if ! flock -w "${NH_HANDOFF_LOCK_TIMEOUT:-1800}" 9; then
  echo "ERROR: timed out waiting for the $CHANNEL client/server handoff lock" >&2
  exit 1
fi
export NH_HANDOFF_LOCK_HELD=1

# The deploy command is never entered unless an immutable target stage is public.
# The live client channel remains unchanged until that command stops the server.
if [[ "${NH_CLIENT_UNCHANGED:-0}" != "1" ]]; then
  bash "${NH_PUBLISH_GATE:-$SCRIPT_ROOT/scripts/publish-client-pack-gate.sh}" "$CHANNEL"
else
  [[ "${NH_EXISTING_CLIENT_VERIFIED:-0}" == "1" ]] || { echo 'Existing client proof required' >&2; exit 1; }
  export NH_CLIENT_PUBLICATION_VERIFIED=1
fi
export NH_CLIENT_STAGED_VERIFIED=1
export NH_CLIENT_UPDATE="${NH_CLIENT_UPDATE:-1}"
export NH_VERSION="${NH_VERSION:-$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$SOURCE_REPO/pack/version.toml")}"
"$@"
