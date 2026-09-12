#!/usr/bin/env bash
# Launch a dedicated-server hot-reload run for a mod.
#   scripts/hot-reload/server.sh newhaven-core
# Run scripts/hot-reload/loop.sh <mod> in a second terminal so changed classes
# recompile and HotswapAgent redefines them live. See docs/hot-reload.md.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
hr_mod_dir "${1:-}"
hr_setup_java
cd "$MOD_DIR"
exec ./gradlew "${HR_GRADLE_ARGS[@]}" runServerHotReload --console=plain
