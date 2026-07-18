#!/usr/bin/env bash
# Runs the scanner mod over Still Life/Lithosphere seeds using N parallel Docker slots.
set -euo pipefail

cd "$(dirname "$0")/.."

SEEDS_FILE="${1:?usage: seed-cycler-still-life.sh <seeds-file>}"
SLOTS="${SLOTS:-2}"
SLOT_BASE="${SLOT_BASE:-0}"   # first slot number: concurrent invocations use disjoint ranges
SCAN_TIMEOUT="${SCAN_TIMEOUT:-180}"
DOCKER="sudo docker"
COMPOSE_FILE="archive/compose.still-life-seed-test.yml"
CACHE=".run/seed-test/still-life-cache"
OVERLAY="${OVERLAY:-server/datapacks/zz_new_haven_still_life_tuning}"
RESULTS="${RESULTS:-.run/seed-test/still-life-scan-results}"

[ -f "${CACHE}/.warmed" ] || { echo "No cache at ${CACHE} - run 'bash scripts/warmup-still-life.sh' first." >&2; exit 1; }
[ -d "$OVERLAY" ] || { echo "Overlay not found: ${OVERLAY}" >&2; exit 1; }

mkdir -p "$RESULTS"

compose() {
  local slot="$1"; shift
  sudo env SLOT="$slot" SEED="${SEED:-}" \
    SCAN_RADIUS="${SCAN_RADIUS:-10000}" SCAN_SHAPE="${SCAN_SHAPE:-square}" \
    CENTER_X="${CENTER_X:-0}" CENTER_Z="${CENTER_Z:-0}" \
    MC_PORT=$((25700 + slot)) RCON_HOST_PORT=$((25710 + slot)) \
    docker compose -p "new-haven-still-life-seed-slot${slot}" --project-directory . -f "$COMPOSE_FILE" "$@"
}

provision_slot() {
  local slot="$1"
  local dir=".run/seed-test/still-life-slot${slot}"
  [ -f "${dir}/.provisioned" ] && return 0
  echo "[slot ${slot}] provisioning Still Life cache"
  rm -rf "$dir"
  mkdir -p "${dir}/mods" "${dir}/config"
  cp "${CACHE}"/mods/*.jar "${dir}/mods/" 2>/dev/null || true
  cp -a "${CACHE}/libraries" "${dir}/libraries"
  for f in .neoforge-manifest.json run.sh run.bat user_jvm_args.txt .run-neoforge.env; do
    [ -f "${CACHE}/neoforge-meta/${f}" ] && cp -a "${CACHE}/neoforge-meta/${f}" "${dir}/${f}"
  done
  touch "${dir}/.provisioned"
}

run_seed() {
  local slot="$1" seed="$2"
  local container="new-haven-still-life-seed-slot${slot}"
  local dir=".run/seed-test/still-life-slot${slot}"

  echo "[slot ${slot}] seed ${seed}: starting"
  SEED="$seed" compose "$slot" down >/dev/null 2>&1 || true
  sudo rm -rf "${dir}/world" "${dir}/server.properties"

  mkdir -p "${dir}/world/datapacks"
  shopt -s nullglob
  local datapacks=("${CACHE}"/datapacks/*.zip)
  shopt -u nullglob
  [ "${#datapacks[@]}" -gt 0 ] || { echo "[slot ${slot}] seed ${seed}: FAILED (missing cached datapacks)" >&2; return 1; }
  cp "${datapacks[@]}" "${dir}/world/datapacks/"
  cp -a "$OVERLAY" "${dir}/world/datapacks/"

  SEED="$seed" compose "$slot" up -d >/dev/null 2>&1

  local deadline=$((SECONDS + SCAN_TIMEOUT)) ok=""
  while [ "$SECONDS" -lt "$deadline" ]; do
    if $DOCKER logs "$container" 2>&1 | grep -q "SCANNER_COMPLETE:${seed}\b"; then ok=1; break; fi
    if [ "$($DOCKER inspect -f '{{.State.Running}}' "$container" 2>/dev/null)" != "true" ] \
       && ! $DOCKER logs "$container" 2>&1 | grep -q "SCANNER_COMPLETE:"; then break; fi
    sleep 3
  done

  if [ -n "$ok" ] && [ -f "${dir}/scan-results/${seed}.json" ]; then
    cp "${dir}/scan-results/${seed}.json" "$RESULTS/"
    echo "[slot ${slot}] seed ${seed}: OK"
  else
    echo "[slot ${slot}] seed ${seed}: FAILED (no result after ${SCAN_TIMEOUT}s - check: $DOCKER logs ${container})" >&2
  fi
  SEED="$seed" compose "$slot" down >/dev/null 2>&1 || true
}

for s in $(seq "$SLOT_BASE" $((SLOT_BASE + SLOTS - 1))); do provision_slot "$s"; done

declare -A slot_pid=()
free_slots=($(seq "$SLOT_BASE" $((SLOT_BASE + SLOTS - 1))))

while read -r seed; do
  [[ -z "$seed" || "$seed" == \#* ]] && continue
  if [ "${#free_slots[@]}" -eq 0 ]; then
    wait -n || true
    for s in "${!slot_pid[@]}"; do
      if ! kill -0 "${slot_pid[$s]}" 2>/dev/null; then
        free_slots+=("$s")
        unset "slot_pid[$s]"
      fi
    done
  fi
  slot="${free_slots[0]}"
  free_slots=("${free_slots[@]:1}")
  run_seed "$slot" "$seed" &
  slot_pid["$slot"]=$!
done < "$SEEDS_FILE"

wait
echo "Done. Results in ${RESULTS}/"
