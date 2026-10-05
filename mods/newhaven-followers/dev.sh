#!/usr/bin/env bash
# dev.sh — the Followers inner loop in one command.
#
#   ./dev.sh build     compile + assemble the mod jar
#   ./dev.sh gametest  headless GameTest server (the test gate)
set -euo pipefail

cd "$(dirname "$0")"

case "${1:-build}" in
  build)
    exec ./gradlew build --console=plain
    ;;
  gametest)
    exec ./gradlew runGameTestServer --console=plain
    ;;
  *)
    echo "usage: dev.sh {build|gametest}" >&2
    exit 2
    ;;
esac
