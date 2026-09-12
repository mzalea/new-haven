#!/usr/bin/env bash
# Real pinned-Create gate. Minecraft may return exit 0 for an early mod-loading failure,
# so require both the scenario receipt and GameTest completion, not just Gradle success.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
./gradlew -PcreateIntegration runTrackSupportServer --console=plain "$@" 2>&1 | tee build/track-support-integration.log
grep -Fq '[track-support] pinned Create: all placement, deck, rejection atomicity and old-track checks passed' build/track-support-integration.log
grep -Fq 'All 1 required tests passed' build/track-support-integration.log
