#!/usr/bin/env bash
# Launch the opt-in Hearthfolk dedicated server hot-reload run, auto-detecting
# the local JBR installed by the spike when HOT_RELOAD_JAVA_HOME is not set.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
LOCAL_JBR_MARKER="$DATA_HOME/new-haven/hot-reload/current-jbr-home"

if [[ -z "${HOT_RELOAD_JAVA_HOME:-}" && -f "$LOCAL_JBR_MARKER" ]]; then
  export HOT_RELOAD_JAVA_HOME="$(<"$LOCAL_JBR_MARKER")"
fi

if [[ -n "${HOT_RELOAD_JAVA_HOME:-}" ]]; then
  export JAVA_HOME="$HOT_RELOAD_JAVA_HOME"
fi

cd "$ROOT"
./scripts/hot-reload-sync-mods.sh server
exec ./gradlew \
  "-Dorg.gradle.java.installations.paths=${HOT_RELOAD_JAVA_HOME:-}" \
  -Dorg.gradle.java.installations.auto-detect=false \
  runServerHotReload --console=plain
