#!/usr/bin/env bash
# Republish only the client matching an explicitly verified healthy server marker.
set -euo pipefail

SCRIPT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REPO="${NH_SOURCE_REPO:-$SCRIPT_ROOT}"
if [[ "${1:-}" == "--activate" ]]; then
  shift
  CHANNEL="${1:-}"
  MARKER="${2:-}"
  shift 2
  [[ $# -gt 0 ]] || { echo "ERROR: recovery marker recheck command is required" >&2; exit 1; }
  next_marker="$MARKER.next"
  "$@" > "$next_marker"
  cmp -s "$MARKER" "$next_marker" \
    || { echo 'ERROR: deployment changed during client recovery' >&2; exit 1; }
  mv "$next_marker" "$MARKER"
  python3 "$SCRIPT_ROOT/scripts/validate-client-recovery.py" --channel "$CHANNEL" --marker "$MARKER"
  CURRENT_SHA="$(git -C "$REPO" rev-parse HEAD)"
  CURRENT_VERSION="$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$REPO/pack/version.toml")"
  contract() { python3 "$SCRIPT_ROOT/scripts/validate-client-recovery.py" --channel "$CHANNEL" --marker "$MARKER" --field "$1"; }
  [[ "$(contract source_sha)" == "$CURRENT_SHA" && "$(contract version)" == "$CURRENT_VERSION" ]] \
    || { echo 'ERROR: recovery checkout differs from applied client identity' >&2; exit 1; }
  expected_hash="$(contract pack_sha256)"
  if [[ -n "$expected_hash" ]]; then
    stage_pack="$PACK_REPO/handoff/$CHANNEL/$CURRENT_SHA/pack.toml"
    actual_hash="$(sha256sum "$stage_pack")"
    [[ "${actual_hash%% *}" == "$expected_hash" ]] \
      || { echo 'ERROR: regenerated client differs from applied bytes; recover the retained publication instead' >&2; exit 1; }
  fi
  bash "$SCRIPT_ROOT/scripts/promote-client-pack.sh" "$CHANNEL"
  exit 0
fi

CHANNEL="${1:-}"
MARKER="${2:-}"
shift 2 || true
case "$CHANNEL" in beta|prod) ;; *) echo "Usage: $0 beta|prod server-marker.json" >&2; exit 1 ;; esac
[[ -f "$MARKER" ]] || { echo "ERROR: server marker is required" >&2; exit 1; }
[[ $# -gt 0 ]] || { echo "ERROR: recovery marker recheck command is required" >&2; exit 1; }

python3 "$SCRIPT_ROOT/scripts/validate-client-recovery.py" --channel "$CHANNEL" --marker "$MARKER"
MARKER_SHA="$(python3 "$SCRIPT_ROOT/scripts/validate-client-recovery.py" --channel "$CHANNEL" --marker "$MARKER" --field source_sha)"
MARKER_VERSION="$(python3 "$SCRIPT_ROOT/scripts/validate-client-recovery.py" --channel "$CHANNEL" --marker "$MARKER" --field version)"
[[ "$(git -C "$REPO" rev-parse HEAD)" == "$MARKER_SHA" ]] \
  || { echo "ERROR: recovery checkout does not match deployed server SHA" >&2; exit 1; }
[[ "$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$REPO/pack/version.toml")" == "$MARKER_VERSION" ]] \
  || { echo "ERROR: recovery checkout does not match deployed server version" >&2; exit 1; }

export NH_CLIENT_RECOVERY=1
NH_RECOVERY_PACK_HASH="$(python3 "$SCRIPT_ROOT/scripts/validate-client-recovery.py" --channel "$CHANNEL" --marker "$MARKER" --field pack_sha256)"
export NH_RECOVERY_PACK_HASH
bash "$SCRIPT_ROOT/scripts/client-server-handoff.sh" "$CHANNEL" \
  bash "$SCRIPT_ROOT/scripts/recover-client-pack.sh" --activate "$CHANNEL" "$MARKER" "$@"
