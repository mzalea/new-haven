#!/usr/bin/env bash
# dev.sh — the Followers inner loop in one command.
#
#   ./dev.sh test      fast pure-logic unit tests (warm daemon, ~sub-second)
#   ./dev.sh build     compile + test + assemble the mod jar
#   ./dev.sh gametest  headless GameTest server (the integration gate)
set -euo pipefail

cd "$(dirname "$0")"

case "${1:-test}" in
  test)
    exec ./gradlew test --console=plain
    ;;
  build)
    exec ./gradlew build --console=plain
    ;;
  gametest)
    exec ./gradlew runGameTestServer --console=plain
    ;;
  *)
    echo "usage: dev.sh {test|build|gametest}" >&2
    exit 2
    ;;
esac
