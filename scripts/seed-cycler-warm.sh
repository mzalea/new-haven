#!/usr/bin/env bash
# Warm seed scanner: boot ONE Still Life server, then scan every seed in the list
# over RCON via /scanseed <seed>. Registries/mods/datapacks load once (~50s), then
# each seed is just a re-seeded noise sample (~seconds). Contrast seed-cycler-still-life.sh,
# which pays the full boot per seed.
set -euo pipefail

cd "$(dirname "$0")/.."

SEEDS_FILE="${1:?usage: seed-cycler-warm.sh <seeds-file>}"
SLOT="${SLOT:-0}"
SCAN_TIMEOUT="${SCAN_TIMEOUT:-240}"    # per-seed scan cap; must exceed the scan time
                                       # (a 20k-radius scan is ~60-90s), or a timeout
                                       # copies a stale leftover JSON.
BOOT_TIMEOUT="${BOOT_TIMEOUT:-240}"
DOCKER="sudo docker"
COMPOSE_FILE="archive/compose.still-life-seed-test.yml"
CACHE=".run/seed-test/still-life-cache"
OVERLAY="server/datapacks/zz_new_haven_still_life_tuning"
RESULTS="${RESULTS:-.run/seed-test/still-life-scan-results}"
CONTAINER="new-haven-still-life-seed-slot${SLOT}"
DIR=".run/seed-test/still-life-slot${SLOT}"
# Backpressure: stop cycling once this many un-reviewed tiles sit in the queue.
# Resumes as you downvote/keep them (which removes tiles from LIVE_DIR).
MAX_QUEUE="${MAX_QUEUE:-500}"
LIVE_DIR="${LIVE_DIR:-archive/preview-shots/worldgen-phase-1/live}"

[ -f "${CACHE}/.warmed" ] || { echo "No cache at ${CACHE} - run scripts/warmup-still-life.sh first." >&2; exit 1; }
mkdir -p "$RESULTS"

compose() {
  sudo env SLOT="$SLOT" SEED="0" \
    SCAN_RADIUS="${SCAN_RADIUS:-10000}" SCAN_SHAPE="${SCAN_SHAPE:-square}" SCAN_WARM="1" \
    MC_PORT=$((25700 + SLOT)) RCON_HOST_PORT=$((25710 + SLOT)) \
    docker compose -p "new-haven-still-life-seed-slot${SLOT}" --project-directory . -f "$COMPOSE_FILE" "$@"
}

# No -i: docker exec -i would consume the while-read loop's stdin (the seed file).
rcon() { $DOCKER exec "$CONTAINER" rcon-cli "$@" </dev/null; }

# --- provision slot (mods/libraries) once ----------------------------------
if [ ! -f "${DIR}/.provisioned" ]; then
  echo "[warm] provisioning slot ${SLOT}"
  rm -rf "$DIR"; mkdir -p "${DIR}/mods" "${DIR}/config"
  cp "${CACHE}"/mods/*.jar "${DIR}/mods/" 2>/dev/null || true
  cp -a "${CACHE}/libraries" "${DIR}/libraries"
  for f in .neoforge-manifest.json run.sh run.bat user_jvm_args.txt .run-neoforge.env; do
    [ -f "${CACHE}/neoforge-meta/${f}" ] && cp -a "${CACHE}/neoforge-meta/${f}" "${DIR}/${f}"
  done
  touch "${DIR}/.provisioned"
fi

# --- fresh world with the tuning datapack, then boot ONCE -------------------
compose down >/dev/null 2>&1 || true
sudo rm -rf "${DIR}/world" "${DIR}/server.properties"
# Clear stale scan outputs so a timeout can never copy a previous run's JSON.
rm -rf "${DIR}/scan-results"; mkdir -p "${DIR}/scan-results"
mkdir -p "${DIR}/world/datapacks"
shopt -s nullglob
datapacks=("${CACHE}"/datapacks/*.zip)
shopt -u nullglob
[ "${#datapacks[@]}" -gt 0 ] || { echo "[warm] FAILED: missing cached datapacks" >&2; exit 1; }
cp "${datapacks[@]}" "${DIR}/world/datapacks/"
cp -a "$OVERLAY" "${DIR}/world/datapacks/"

echo "[warm] booting server (one-time)…"
compose up -d >/dev/null 2>&1

deadline=$((SECONDS + BOOT_TIMEOUT))
until $DOCKER logs "$CONTAINER" 2>&1 | grep -q "SCANNER_WARM_READY"; do
  [ "$SECONDS" -lt "$deadline" ] || { echo "[warm] FAILED: server never reported SCANNER_WARM_READY" >&2; compose down >/dev/null 2>&1; exit 1; }
  sleep 2
done
echo "[warm] ready — feeding seeds"

# --- feed seeds over RCON, one at a time -----------------------------------
ok=0; fail=0
while read -r seed; do
  [[ -z "$seed" || "$seed" == \#* ]] && continue
  # Backpressure gate: wait while UN-reviewed tiles fill the queue. Rated tiles
  # stay visible but don't count, so rating (keep/maybe/pass) frees slots.
  while [ "$(python3 scripts/queue-depth.py "$LIVE_DIR" 2>/dev/null || echo 0)" -ge "$MAX_QUEUE" ]; do
    sleep 10
  done
  rcon "scanseed ${seed}" >/dev/null 2>&1 || true
  d=$((SECONDS + SCAN_TIMEOUT))
  until $DOCKER logs --since 2m "$CONTAINER" 2>&1 | grep -q "SCANNER_COMPLETE:${seed}\b"; do
    [ "$SECONDS" -lt "$d" ] || { echo "[warm] seed ${seed}: TIMEOUT" >&2; break; }
    sleep 1
  done
  if [ -f "${DIR}/scan-results/${seed}.json" ]; then
    cp "${DIR}/scan-results/${seed}.json" "$RESULTS/"
    ok=$((ok + 1)); printf '[warm] %s OK (%d done)\n' "$seed" "$ok"
  else
    fail=$((fail + 1)); echo "[warm] seed ${seed}: no result" >&2
  fi
done < "$SEEDS_FILE"

compose down >/dev/null 2>&1 || true
echo "[warm] done — ${ok} ok, ${fail} failed. Results in ${RESULTS}/"
