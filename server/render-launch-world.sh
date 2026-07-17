#!/usr/bin/env bash
# render-launch-world.sh — boot the LOCKED launch world (seed 424015194276,
# iter-1707 climate + 2.2x islands overlay) and render it in BlueMap centered on
# the real spawn (-15811, -2055), pre-generating a 40k x 40k window with Chunky.
#
# This is the Phase-2 launch-world bake, not a throwaway seed preview: it uses the
# committed zz_new_haven_still_life_tuning overlay (apply-final-worldgen.py output)
# and the fixed spawn. Reuses the still-life preview server (compose.still-life.yml:
# BlueMap :8101, Chunky, ports 25566/25576) so it is isolated from any real server.
#
# Usage:  ./render-launch-world.sh
#   RADIUS           pre-gen radius in blocks from spawn (default 20000 = 40k window)
#   BLUEMAP_THREADS  BlueMap render threads (default 8)
#   FRESH=1          wipe the existing world + tiles and start over (default: resume)
#
# Multi-day job: 40k window ~= 6.2M chunks. Monitor + control below.
set -euo pipefail
cd "$(dirname "$0")"

DOCKER="sudo docker"
COMPOSE="$DOCKER compose -f compose.still-life.yml"
CONTAINER="new-haven-still-life-view"
SEED="424015194276"
CENTER_X="-15811"
CENTER_Z="-2055"
RADIUS="${RADIUS:-20000}"
BLUEMAP_THREADS="${BLUEMAP_THREADS:-8}"
FRESH="${FRESH:-0}"
DATA_DIR="still_life_view_data"
OVERLAY_DIR="datapacks/zz_new_haven_still_life_tuning"
# Version-locked worldgen datapacks (Still Life 0.1.1 + Lithosphere 1.7),
# vendored byte-identical to what the seed cycler ranked the champion on. Copied
# into the world directly instead of via itzg `datapack:` auto-download, which
# pulls latest and drifted Lithosphere to an incompatible 1.8 mid-bake 2026-07-16.
WGDP_DIR="worldgen-datapacks"

set_conf_key() {
  local file="$1" key="$2" value="$3"
  if grep -Eq "^#?${key}:" "$file"; then
    sed -i -E "s|^#?${key}:.*|${key}: ${value}|" "$file"
  else
    printf '\n%s: %s\n' "$key" "$value" >> "$file"
  fi
}

configure_bluemap() {
  local core="${DATA_DIR}/config/bluemap/core.conf"
  local map="${DATA_DIR}/config/bluemap/maps/world.conf"
  [ -f "$core" ] && { set_conf_key "$core" accept-download true
                      set_conf_key "$core" render-thread-count "$BLUEMAP_THREADS"; }
  if [ -f "$map" ]; then
    # render bounds centered on the real spawn, not origin
    set_conf_key "$map" min-x "$((CENTER_X - RADIUS))"
    set_conf_key "$map" max-x "$((CENTER_X + RADIUS))"
    set_conf_key "$map" min-z "$((CENTER_Z - RADIUS))"
    set_conf_key "$map" max-z "$((CENTER_Z + RADIUS))"
    set_conf_key "$map" enable-perspective-view false
    set_conf_key "$map" enable-flat-view true
    set_conf_key "$map" enable-free-flight-view false
    set_conf_key "$map" enable-hires false      # flat overview — keeps tiles small over 40k
    set_conf_key "$map" remove-caves-below-y 10000
  fi
}

if [ "$FRESH" = "1" ]; then
  echo "==> FRESH: wiping previous world + BlueMap tiles (reclaims the old preview render)"
  $COMPOSE down >/dev/null 2>&1 || true
  sudo rm -rf "${DATA_DIR}/world" "${DATA_DIR}/bluemap/web/maps"
  # Chunky persists its task position under config/chunky/tasks/ (outside world/),
  # so it survives the world wipe and would resume mid-spiral against the fresh
  # world — leaving the already-"processed" spawn area ungenerated. Clear it so
  # the pre-gen restarts from chunk 0.
  sudo rm -rf "${DATA_DIR}/config/chunky/tasks"
fi
mkdir -p "${DATA_DIR}/world/datapacks"
echo "==> Installing version-locked worldgen (Still Life 0.1.1 + Lithosphere 1.7)"
cp -a "$WGDP_DIR"/*.zip "${DATA_DIR}/world/datapacks/"
echo "==> Installing locked overlay (iter-1707 climate + 2.2x islands)"
sudo rm -rf "${DATA_DIR}/world/datapacks/$(basename "$OVERLAY_DIR")"
cp -a "$OVERLAY_DIR" "${DATA_DIR}/world/datapacks/"

echo "==> Booting launch world (seed $SEED)"
sudo env SEED="$SEED" docker compose -f compose.still-life.yml up -d

echo "==> Waiting for server + RCON"
for i in $(seq 1 120); do
  $DOCKER exec "$CONTAINER" rcon-cli list >/dev/null 2>&1 && { echo "    up."; break; }
  sleep 5
  [ "$i" = 120 ] && { echo "    timed out; check: $COMPOSE logs -f"; exit 1; }
done

echo "==> Setting world spawn to (-15811, -2055) + BlueMap bounds"
$DOCKER exec "$CONTAINER" rcon-cli "setworldspawn ${CENTER_X} 100 ${CENTER_Z}" >/dev/null 2>&1 || true
for i in $(seq 1 60); do [ -f "${DATA_DIR}/config/bluemap/maps/world.conf" ] && break; sleep 1; done
configure_bluemap
$DOCKER exec "$CONTAINER" rcon-cli "bluemap reload" >/dev/null 2>&1 || true

# continueOnRestart: this is an unattended multi-day bake with no players. If the
# container ever restarts, Chunky must auto-resume its task instead of parking it
# paused (the default), which would silently strand the render. Set it, then
# restart once so the running JVM picks it up before the long task begins.
CHUNKY_CFG="${DATA_DIR}/config/chunky/config.json"
for i in $(seq 1 60); do [ -f "$CHUNKY_CFG" ] && break; sleep 1; done
if [ -f "$CHUNKY_CFG" ] && ! grep -q '"continueOnRestart": true' "$CHUNKY_CFG"; then
  sudo sed -i 's/"continueOnRestart": false/"continueOnRestart": true/' "$CHUNKY_CFG"
  echo "    continueOnRestart -> true (restarting to apply)"
  $COMPOSE restart >/dev/null 2>&1
  for i in $(seq 1 60); do $DOCKER exec "$CONTAINER" rcon-cli list >/dev/null 2>&1 && break; sleep 3; done
fi

echo "==> Chunky pre-gen: center ${CENTER_X},${CENTER_Z} radius ${RADIUS} (40k window)"
$DOCKER exec "$CONTAINER" rcon-cli "chunky world minecraft:overworld"
$DOCKER exec "$CONTAINER" rcon-cli "chunky center ${CENTER_X} ${CENTER_Z}"
$DOCKER exec "$CONTAINER" rcon-cli "chunky radius ${RADIUS}"
$DOCKER exec "$CONTAINER" rcon-cli "chunky start"
$DOCKER exec "$CONTAINER" rcon-cli "bluemap update world" >/dev/null 2>&1 || true

cat <<EOF

==> Launch-world bake running (multi-day job).
    BlueMap:   http://localhost:8101          (tiles fill in as Chunky generates)
    Progress:  $DOCKER exec $CONTAINER rcon-cli "chunky progress"
    Logs:      $COMPOSE logs -f
    Pause:     $DOCKER exec $CONTAINER rcon-cli "chunky pause"    (resume: chunky continue)
    Stop all:  $COMPOSE down    (Chunky resumes with 'chunky continue' on next boot)
EOF
