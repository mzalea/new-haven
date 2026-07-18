#!/usr/bin/env bash
# Build continuously so HotswapAgent can pick up changed class files while a
# hot-reload client/server run is alive.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
LOCAL_JBR_MARKER="$DATA_HOME/new-haven/hot-reload/current-jbr-home"

if [[ -z "${HOT_RELOAD_JAVA_HOME:-}" && -f "$LOCAL_JBR_MARKER" ]]; then
  export HOT_RELOAD_JAVA_HOME="$(<"$LOCAL_JBR_MARKER")"
fi

GRADLE_JAVA_ARGS=()
if [[ -n "${HOT_RELOAD_JAVA_HOME:-}" ]]; then
  export JAVA_HOME="$HOT_RELOAD_JAVA_HOME"
  GRADLE_JAVA_ARGS+=("-Dorg.gradle.java.installations.paths=$HOT_RELOAD_JAVA_HOME")
  GRADLE_JAVA_ARGS+=("-Dorg.gradle.java.installations.auto-detect=false")
fi

cd "$ROOT"

exec ./gradlew "${GRADLE_JAVA_ARGS[@]}" compileJava --continuous --console=plain
