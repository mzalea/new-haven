#!/usr/bin/env bash
# Launch a client hot-reload run for a mod.
#   scripts/hot-reload/client.sh newhaven-core
# Pair with scripts/hot-reload/loop.sh <mod> in a second terminal. See docs/hot-reload.md.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
hr_mod_dir "${1:-}"
hr_setup_java
cd "$MOD_DIR"
exec ./gradlew "${HR_GRADLE_ARGS[@]}" runClientHotReload --console=plain
