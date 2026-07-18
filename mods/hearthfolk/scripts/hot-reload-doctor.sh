#!/usr/bin/env bash
# Verify that this shell can launch the Hearthfolk hot-reload dev runs.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
LOCAL_JBR_MARKER="$DATA_HOME/new-haven/hot-reload/current-jbr-home"

if [[ -z "${HOT_RELOAD_JAVA_HOME:-}" && -f "$LOCAL_JBR_MARKER" ]]; then
  HOT_RELOAD_JAVA_HOME="$(<"$LOCAL_JBR_MARKER")"
fi

JAVA_BIN="${HOT_RELOAD_JAVA_HOME:-${JAVA_HOME:-}}"

if [[ -n "$JAVA_BIN" ]]; then
  JAVA_BIN="$JAVA_BIN/bin/java"
else
  JAVA_BIN="$(command -v java || true)"
fi

if [[ -z "$JAVA_BIN" || ! -x "$JAVA_BIN" ]]; then
  echo "FAIL: no java executable found. Set HOT_RELOAD_JAVA_HOME to a JBR/DCEVM JDK." >&2
  exit 1
fi

if [[ -n "${HOT_RELOAD_JAVA_HOME:-}" && ! -f "$HOT_RELOAD_JAVA_HOME/lib/hotswap/hotswap-agent-core.jar" ]]; then
  echo "FAIL: missing $HOT_RELOAD_JAVA_HOME/lib/hotswap/hotswap-agent-core.jar" >&2
  echo "Run ./scripts/hot-reload-install-runtime.sh to install the local runtime." >&2
  exit 1
fi

echo "java: $JAVA_BIN"
"$JAVA_BIN" -version

if "$JAVA_BIN" -XX:+AllowEnhancedClassRedefinition -XX:HotswapAgent=core -version >/tmp/hearthfolk-hotreload-java.out 2>&1 \
    && ! grep -q 'HotswapAgent not found' /tmp/hearthfolk-hotreload-java.out; then
  echo "PASS: JVM accepts enhanced hotswap flags."
else
  echo "FAIL: JVM rejected enhanced hotswap flags." >&2
  echo "Use JetBrains Runtime 21/25 with hotswap-agent.jar installed in lib/hotswap," >&2
  echo "then export HOT_RELOAD_JAVA_HOME=/path/to/jbrsdk." >&2
  cat /tmp/hearthfolk-hotreload-java.out >&2
  exit 1
fi

cd "$ROOT"
GRADLE_JAVA_ARGS=()
if [[ -n "${HOT_RELOAD_JAVA_HOME:-}" ]]; then
  export JAVA_HOME="$HOT_RELOAD_JAVA_HOME"
  GRADLE_JAVA_ARGS+=("-Dorg.gradle.java.installations.paths=$HOT_RELOAD_JAVA_HOME")
  GRADLE_JAVA_ARGS+=("-Dorg.gradle.java.installations.auto-detect=false")
fi
./gradlew "${GRADLE_JAVA_ARGS[@]}" tasks --all --console=plain | grep -q 'runClientHotReload'
./gradlew "${GRADLE_JAVA_ARGS[@]}" tasks --all --console=plain | grep -q 'runServerHotReload'
echo "PASS: Gradle hot-reload runs are registered."
