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
  mv "$next_marker" "$MARKER"
  python3 "$SCRIPT_ROOT/scripts/validate-client-recovery.py" --channel "$CHANNEL" --marker "$MARKER"
  CURRENT_SHA="$(git -C "$REPO" rev-parse HEAD)"
  CURRENT_VERSION="$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$REPO/pack/version.toml")"
  python3 - "$MARKER" "$CURRENT_SHA" "$CURRENT_VERSION" <<'PY'
import json
import sys

marker = json.load(open(sys.argv[1], encoding="utf-8"))
if marker["source"]["sha"] != sys.argv[2] or marker["version"] != sys.argv[3]:
    raise SystemExit("deployed server changed while manual recovery was waiting; refusing publication")
PY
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
MARKER_SHA="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["source"]["sha"])' "$MARKER")"
MARKER_VERSION="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["version"])' "$MARKER")"
[[ "$(git -C "$REPO" rev-parse HEAD)" == "$MARKER_SHA" ]] \
  || { echo "ERROR: recovery checkout does not match deployed server SHA" >&2; exit 1; }
[[ "$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$REPO/pack/version.toml")" == "$MARKER_VERSION" ]] \
  || { echo "ERROR: recovery checkout does not match deployed server version" >&2; exit 1; }

bash "$SCRIPT_ROOT/scripts/client-server-handoff.sh" "$CHANNEL" \
  bash "$SCRIPT_ROOT/scripts/recover-client-pack.sh" --activate "$CHANNEL" "$MARKER" "$@"
