#!/usr/bin/env bash
# Install the demo datapack into the running server's world, then reload.
# Run once after the server reaches "Done". The scene itself (blocks, villagers,
# stores, dogs) is built in-game by /function demo:go, so that villagers summon
# into entity-ticking chunks near you and persist — a headless summon while no
# player is online gets culled by the pack, so staging must happen in-game.
#
#   ./demo/stage.sh
#   # then join and run  /function demo:go
set -uo pipefail

CONTAINER="${CONTAINER:-new-haven-demo}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
rc() { docker exec "$CONTAINER" rcon-cli "$@"; }

echo "== install demo datapack into the world =="
docker exec "$CONTAINER" sh -c 'rm -rf /data/world/datapacks/demo && mkdir -p /data/world/datapacks'
docker cp "$HERE/datapack" "$CONTAINER:/data/world/datapacks/demo"
rc "reload" >/dev/null           # discover + auto-enable the freshly-copied pack
rc "datapack enable \"file/demo\"" >/dev/null 2>&1   # idempotent belt-and-suspenders

echo "== verify datapack loaded =="
if rc "datapack list enabled" | grep -q "demo"; then
  echo "  OK  demo datapack enabled"
else
  echo "  WARN datapack not listed as enabled — check 'datapack list'"
fi

echo
echo "Datapack installed. Now join localhost:${MC_PORT:-26700} and run:"
echo "  /function demo:go"
