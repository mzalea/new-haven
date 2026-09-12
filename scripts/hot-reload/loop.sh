#!/usr/bin/env bash
# Continuously recompile a mod's classes so a live hot-reload run (server.sh/
# client.sh) can redefine changed method bodies via HotswapAgent.
#   scripts/hot-reload/loop.sh newhaven-core
# Save a .java edit -> this recompiles -> the running server picks it up (no restart).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
hr_mod_dir "${1:-}"
hr_setup_java
cd "$MOD_DIR"
exec ./gradlew "${HR_GRADLE_ARGS[@]}" compileJava --continuous --console=plain
