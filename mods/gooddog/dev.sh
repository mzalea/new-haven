#!/usr/bin/env bash
# dev.sh — the Good Dog inner loop in one command.
#
#   ./dev.sh test      fast pure-logic unit tests (warm daemon, ~sub-second)
#   ./dev.sh build     compile + test + assemble the mod jar
#   ./dev.sh deploy    build, then restart the throwaway test server on the new jar
#   ./dev.sh logs      follow the test server log
#   ./dev.sh rcon      open an rcon console into the test server
#
# The test server is archive/compose.gooddog-test.yml (port 25800) which bind-mounts
# build/libs/gooddog-0.1.0.jar, so `deploy` just needs a rebuild + restart.
set -euo pipefail

cd "$(dirname "$0")"
ROOT="$(cd ../.. && pwd)"
COMPOSE="$ROOT/archive/compose.gooddog-test.yml"
SERVICE="minecraft-gooddog-test"

case "${1:-test}" in
  test)
    exec ./gradlew test --console=plain
    ;;
  build)
    exec ./gradlew build --console=plain
    ;;
  deploy)
    ./gradlew build --console=plain
    echo "[dev] restarting test server on the fresh jar..."
    docker compose --project-directory "$ROOT" -f "$COMPOSE" up -d --force-recreate
    echo "[dev] up on :25800 — './dev.sh logs' to watch it load."
    ;;
  logs)
    exec docker compose --project-directory "$ROOT" -f "$COMPOSE" logs -f "$SERVICE"
    ;;
  rcon)
    exec docker compose --project-directory "$ROOT" -f "$COMPOSE" exec "$SERVICE" rcon-cli
    ;;
  *)
    echo "usage: dev.sh {test|build|deploy|logs|rcon}" >&2
    exit 2
    ;;
esac
