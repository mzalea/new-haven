#!/usr/bin/env bash
# Install a local JBRSDK + HotswapAgent runtime for the hot-reload dev loop.
# Mod-agnostic: writes the selected JBR home to the shared marker that every
# scripts/hot-reload/ command reads:
#   ${XDG_DATA_HOME:-$HOME/.local/share}/new-haven/hot-reload/current-jbr-home
# Run once per machine. See docs/hot-reload.md.
set -euo pipefail

BASE="${XDG_DATA_HOME:-$HOME/.local/share}/new-haven/hot-reload"
DOWNLOADS="$BASE/downloads"
JDKS="$BASE/jdks"

JBR_NAME="jbrsdk-21.0.11-linux-x64-b1163.116"
JBR_URL="https://cache-redirector.jetbrains.com/intellij-jbr/${JBR_NAME}.tar.gz"
HOTSWAP_URL="https://github.com/HotswapProjects/HotswapAgent/releases/download/RELEASE-2.0.3/hotswap-agent-2.0.3.jar"
HOTSWAP_SHA256="4ef49724b7d8523536d2e2a7310f827f4db9f4fed3489224e05d7bf87f0594f9"
HOTSWAP_CORE_URL="https://repo1.maven.org/maven2/org/hotswapagent/hotswap-agent-core/2.0.3/hotswap-agent-core-2.0.3.jar"
HOTSWAP_CORE_SHA256="8c1d85119b78ab7b57c9fa6653359d09d524a4f7b85d25493950085aacfbaba0"

mkdir -p "$DOWNLOADS" "$JDKS"

if [[ ! -f "$DOWNLOADS/${JBR_NAME}.tar.gz" ]]; then
  curl -L --fail --show-error --output "$DOWNLOADS/${JBR_NAME}.tar.gz" "$JBR_URL"
fi
if [[ ! -f "$DOWNLOADS/hotswap-agent-2.0.3.jar" ]]; then
  curl -L --fail --show-error --output "$DOWNLOADS/hotswap-agent-2.0.3.jar" "$HOTSWAP_URL"
fi
if [[ ! -f "$DOWNLOADS/hotswap-agent-core-2.0.3.jar" ]]; then
  curl -L --fail --show-error --output "$DOWNLOADS/hotswap-agent-core-2.0.3.jar" "$HOTSWAP_CORE_URL"
fi

actual_sha="$(sha256sum "$DOWNLOADS/hotswap-agent-2.0.3.jar" | cut -d ' ' -f 1)"
if [[ "$actual_sha" != "$HOTSWAP_SHA256" ]]; then
  echo "FAIL: HotswapAgent checksum mismatch: $actual_sha" >&2
  exit 1
fi
actual_core_sha="$(sha256sum "$DOWNLOADS/hotswap-agent-core-2.0.3.jar" | cut -d ' ' -f 1)"
if [[ "$actual_core_sha" != "$HOTSWAP_CORE_SHA256" ]]; then
  echo "FAIL: HotswapAgent core checksum mismatch: $actual_core_sha" >&2
  exit 1
fi

if [[ ! -d "$JDKS/$JBR_NAME" ]]; then
  tar -xzf "$DOWNLOADS/${JBR_NAME}.tar.gz" -C "$JDKS"
fi
mkdir -p "$JDKS/$JBR_NAME/lib/hotswap"
cp "$DOWNLOADS/hotswap-agent-2.0.3.jar" "$JDKS/$JBR_NAME/lib/hotswap/hotswap-agent.jar"
cp "$DOWNLOADS/hotswap-agent-core-2.0.3.jar" "$JDKS/$JBR_NAME/lib/hotswap/hotswap-agent-core.jar"
printf '%s\n' "$JDKS/$JBR_NAME" > "$BASE/current-jbr-home"

"$JDKS/$JBR_NAME/bin/java" -XX:+AllowEnhancedClassRedefinition -XX:HotswapAgent=core -version
echo "Installed hot-reload JBR: $JDKS/$JBR_NAME"
