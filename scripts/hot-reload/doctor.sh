#!/usr/bin/env bash
# Verify this shell can launch a mod's hot-reload dev runs.
#   scripts/hot-reload/doctor.sh newhaven-core
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
hr_mod_dir "${1:-}"
hr_setup_java

JAVA_BIN="${HOT_RELOAD_JAVA_HOME:-${JAVA_HOME:-}}"
if [[ -n "$JAVA_BIN" ]]; then JAVA_BIN="$JAVA_BIN/bin/java"; else JAVA_BIN="$(command -v java || true)"; fi
if [[ -z "$JAVA_BIN" || ! -x "$JAVA_BIN" ]]; then
  echo "FAIL: no java. Run scripts/hot-reload/install-runtime.sh or set HOT_RELOAD_JAVA_HOME." >&2
  exit 1
fi
if [[ -n "${HOT_RELOAD_JAVA_HOME:-}" && ! -f "$HOT_RELOAD_JAVA_HOME/lib/hotswap/hotswap-agent-core.jar" ]]; then
  echo "FAIL: missing $HOT_RELOAD_JAVA_HOME/lib/hotswap/hotswap-agent-core.jar — run scripts/hot-reload/install-runtime.sh." >&2
  exit 1
fi

echo "java: $JAVA_BIN"
"$JAVA_BIN" -version
out="$(mktemp)"
if "$JAVA_BIN" -XX:+AllowEnhancedClassRedefinition -XX:HotswapAgent=core -version >"$out" 2>&1 \
    && ! grep -q 'HotswapAgent not found' "$out"; then
  echo "PASS: JVM accepts enhanced hotswap flags."
else
  echo "FAIL: JVM rejected enhanced hotswap flags — need JetBrains Runtime 21 with" >&2
  echo "      hotswap-agent in lib/hotswap (install-runtime.sh does this)." >&2
  cat "$out" >&2; rm -f "$out"; exit 1
fi
rm -f "$out"

cd "$MOD_DIR"
./gradlew "${HR_GRADLE_ARGS[@]}" tasks --all --console=plain | grep -q 'runServerHotReload'
./gradlew "${HR_GRADLE_ARGS[@]}" tasks --all --console=plain | grep -q 'runClientHotReload'
echo "PASS: hot-reload runs are registered for mods/$1."
