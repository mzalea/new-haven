#!/usr/bin/env bash
# Still Life / Lithosphere terrain-preview launcher. Does not touch the real
# server or the Tectonic/Terralith preview data.
#
# Usage:  ./view-still-life-seed.sh [SEED]
#   SEED             optional; omit for a random seed.
#   RADIUS           env override for pre-gen radius in blocks (default 1200).
#   BLUEMAP_THREADS  env override for BlueMap render threads (default 8).
set -euo pipefail

cd "$(dirname "$0")"

DOCKER="sudo docker"
COMPOSE="$DOCKER compose -f compose.still-life.yml"
CONTAINER="new-haven-still-life-view"
SEED="${1:-}"
RADIUS="${RADIUS:-1200}"
BLUEMAP_THREADS="${BLUEMAP_THREADS:-8}"
DATA_DIR="still_life_view_data"
OVERLAY_DIR="datapacks/zz_new_haven_still_life_tuning"

set_conf_key() { # set_conf_key <file> <key> <value>
  local file="$1" key="$2" value="$3"
  if grep -Eq "^#?${key}:" "$file"; then
    sed -i -E "s|^#?${key}:.*|${key}: ${value}|" "$file"
  else
    printf '\n%s: %s\n' "$key" "$value" >> "$file"
  fi
}

configure_bluemap_for_preview() {
  local core="${DATA_DIR}/config/bluemap/core.conf"
  local map="${DATA_DIR}/config/bluemap/maps/world.conf"

  if [ -f "$core" ]; then
    set_conf_key "$core" accept-download true
    set_conf_key "$core" render-thread-count "$BLUEMAP_THREADS"
  fi

  if [ -f "$map" ]; then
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

echo "==> Resetting Still Life preview world (mods/config cache kept)"
$DOCKER compose -f compose.view.yml down >/dev/null 2>&1 || true
$COMPOSE down >/dev/null 2>&1 || true
sudo rm -rf "${DATA_DIR}/world" "${DATA_DIR}/bluemap/web/maps"
mkdir -p "${DATA_DIR}/world/datapacks"
cp -a "$OVERLAY_DIR" "${DATA_DIR}/world/datapacks/"

echo "==> Configuring existing BlueMap cache, if present"
configure_bluemap_for_preview

echo "==> Starting Still Life preview server (SEED='${SEED:-random}')"
sudo env SEED="$SEED" docker compose -f compose.still-life.yml up -d

echo "==> Waiting for server to come up (first run downloads datapacks/mods)"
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
  [ -f "${DATA_DIR}/config/bluemap/maps/world.conf" ] && break
  sleep 1
done
configure_bluemap_for_preview
$DOCKER exec "$CONTAINER" rcon-cli "bluemap reload" >/dev/null 2>&1 || true

echo "==> Pre-generating terrain with Chunky (radius ${RADIUS} blocks)"
$DOCKER exec "$CONTAINER" rcon-cli "chunky radius ${RADIUS}"
$DOCKER exec "$CONTAINER" rcon-cli "chunky start"
$DOCKER exec "$CONTAINER" rcon-cli "bluemap update world" >/dev/null 2>&1 || true

cat <<EOF

==> Still Life preview running.
    BlueMap:   http://localhost:8101   (tiles fill in as Chunky generates)
    Progress:  $COMPOSE logs -f        (watch for Chunky % complete)
    Stop:      $COMPOSE down

    Bump the area with:  RADIUS=1800 BLUEMAP_THREADS=12 ./view-still-life-seed.sh ${SEED}
EOF
