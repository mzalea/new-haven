#!/usr/bin/env bash
# Terrain-preview launcher. Spins up an isolated throwaway world on the current tuned
# worldgen config and pre-generates it with Chunky so you can eyeball terrain/biome
# variety in BlueMap. Does NOT touch the real ./data/world.
#
# Usage:  ./view-seed.sh [SEED]
#   SEED     optional; omit for a random seed.
#   RADIUS   env override for pre-gen radius in blocks (default 1500).
#
# When done:  sudo docker compose -f compose.view.yml down
set -euo pipefail

cd "$(dirname "$0")"

DOCKER="sudo docker"
COMPOSE="$DOCKER compose -f compose.view.yml"
CONTAINER="new-haven-view"
SEED="${1:-}"
RADIUS="${RADIUS:-1500}"
BLUEMAP_THREADS="${BLUEMAP_THREADS:-8}"

set_conf_key() { # set_conf_key <file> <key> <value>
  local file="$1" key="$2" value="$3"
  if grep -Eq "^#?${key}:" "$file"; then
    sed -i -E "s|^#?${key}:.*|${key}: ${value}|" "$file"
  else
    printf '\n%s: %s\n' "$key" "$value" >> "$file"
  fi
}

configure_bluemap_for_preview() {
  local core="view_data/config/bluemap/core.conf"
  local map="view_data/config/bluemap/maps/world.conf"

  if [ -f "$core" ]; then
    set_conf_key "$core" accept-download true
    set_conf_key "$core" render-thread-count "$BLUEMAP_THREADS"
  fi

  if [ -f "$map" ]; then
    # Fast overview profile: render only the top-down map inside the requested
    # preview bounds. This is much faster than BlueMap's full 3D/free-flight view.
    set_conf_key "$map" min-x "-$RADIUS"
    set_conf_key "$map" max-x "$RADIUS"
    set_conf_key "$map" min-z "-$RADIUS"
    set_conf_key "$map" max-z "$RADIUS"
    set_conf_key "$map" enable-perspective-view false
    set_conf_key "$map" enable-flat-view true
    set_conf_key "$map" enable-free-flight-view false
    set_conf_key "$map" enable-hires false
    set_conf_key "$map" remove-caves-below-y 10000
  fi
}

echo "==> Resetting preview world (mods/config cache kept)"
$COMPOSE down >/dev/null 2>&1 || true
sudo rm -rf view_data/world view_data/bluemap/web/maps

echo "==> Seeding tuned worldgen config"
mkdir -p view_data/config
cp data/config/tectonic.json  view_data/config/tectonic.json
[ -f data/config/terralith.json ]          && cp data/config/terralith.json          view_data/config/terralith.json
[ -f data/config/biome_replacer.properties ] && cp data/config/biome_replacer.properties view_data/config/biome_replacer.properties

# BlueMap generates this config on first boot. If it already exists from an older
# preview, make sure previews render quickly and do not get blocked by the client
# resource consent gate.
if [ -f view_data/config/bluemap/core.conf ]; then
  configure_bluemap_for_preview
fi

echo "==> Starting preview server (SEED='${SEED:-random}')"
# sudo strips the environment — pass SEED through `sudo env` or the world
# silently generates with a random seed.
sudo env SEED="$SEED" docker compose -f compose.view.yml up -d

echo "==> Waiting for server to come up (first run downloads mods, be patient)"
for i in $(seq 1 120); do
  if $DOCKER exec "$CONTAINER" rcon-cli list >/dev/null 2>&1; then
    echo "    server is up."
    break
  fi
  sleep 5
  [ "$i" = 120 ] && { echo "    timed out waiting for server; check: $COMPOSE logs -f"; exit 1; }
done

echo "==> Configuring BlueMap for fast overview rendering"
for i in $(seq 1 60); do
  [ -f view_data/config/bluemap/maps/world.conf ] && break
  sleep 1
done
configure_bluemap_for_preview
$DOCKER exec "$CONTAINER" rcon-cli "bluemap reload" >/dev/null 2>&1 || true

echo "==> Pre-generating terrain with Chunky (radius ${RADIUS} blocks)"
$DOCKER exec "$CONTAINER" rcon-cli "chunky radius ${RADIUS}"
$DOCKER exec "$CONTAINER" rcon-cli "chunky start"
$DOCKER exec "$CONTAINER" rcon-cli "bluemap update world" >/dev/null 2>&1 || true

cat <<EOF

==> Preview running.
    BlueMap:   http://localhost:8101   (tiles fill in as Chunky generates)
    Progress:  $COMPOSE logs -f        (watch for Chunky % complete)
    Stop:      $COMPOSE down

    Bump the area with:  RADIUS=3000 ./view-seed.sh ${SEED}
EOF
