#!/usr/bin/env bash
# Seed cycler — runs the scanner mod over a list of seeds using N parallel Docker
# slots, fully OFFLINE. Each slot is provisioned once from .run/seed-test/cache/ (built by
# scripts/warmup.sh); per seed only the world is regenerated. No mod downloads, no
# network — itzg loads the cached jars and NeoForge install as-is.
#
# Usage:   SLOTS=2 bash scripts/seed-cycler.sh scripts/seeds.txt
#   SLOTS         parallel slots (default 2)
#   SCAN_TIMEOUT  per-seed timeout in seconds (default 180)
#
# Prereq:  bash scripts/warmup.sh   (one online run to populate the cache)
# Results: .run/seed-test/scan-results/{seed}.json — rank with scripts/filter-seeds.py
set -euo pipefail

cd "$(dirname "$0")/.."

SEEDS_FILE="${1:?usage: seed-cycler.sh <seeds-file>}"
SLOTS="${SLOTS:-2}"
SCAN_TIMEOUT="${SCAN_TIMEOUT:-180}"
DOCKER="docker"
COMPOSE_FILE="archive/compose.seed-test.yml"
CACHE=".run/seed-test/cache"

[ -f "${CACHE}/.warmed" ] || {
  echo "No cache at ${CACHE} — run 'bash scripts/warmup.sh' once (online) first." >&2
  exit 1
}

mkdir -p .run/seed-test/scan-results

compose() { # compose <slot> <args...>
  local slot="$1"; shift
  # Pass compose's variables explicitly or the SEED never reaches itzg and the
  # world generates random. MODRINTH_PROJECTS stays unset here → compose defaults
  # it to empty → offline.
  env SLOT="$slot" SEED="${SEED:-}" \
    SCAN_RADIUS="${SCAN_RADIUS:-5000}" SCAN_SHAPE="${SCAN_SHAPE:-circle}" \
    MC_PORT=$((25600 + slot)) RCON_HOST_PORT=$((25610 + slot)) \
    docker compose -p "new-haven-seed-slot${slot}" --project-directory . -f "$COMPOSE_FILE" "$@"
}

provision_slot() { # provision_slot <slot> — one-time, from the cache
  local slot="$1"
  local dir=".run/seed-test/slot${slot}"
  [ -f "${dir}/.provisioned" ] && return 0
  echo "[slot ${slot}] provisioning from cache"
  rm -rf "$dir"
  mkdir -p "${dir}/mods" "${dir}/config"
  cp "${CACHE}"/mods/*.jar "${dir}/mods/"
  cp -a "${CACHE}/libraries" "${dir}/libraries"
  for f in .neoforge-manifest.json run.sh run.bat user_jvm_args.txt .run-neoforge.env; do
    [ -f "${CACHE}/neoforge-meta/${f}" ] && cp -a "${CACHE}/neoforge-meta/${f}" "${dir}/${f}"
  done
  touch "${dir}/.provisioned"
}

run_seed() { # run_seed <slot> <seed>
  local slot="$1" seed="$2"
  local container="new-haven-seed-slot${slot}"
  local dir=".run/seed-test/slot${slot}"

  # Idempotent across restarts/reboots (systemd unit): a seed with a result on
  # disk is done. Delete .run/seed-test/scan-results/<seed>.json to force a re-scan.
  if [ -f ".run/seed-test/scan-results/${seed}.json" ]; then
    echo "[slot ${slot}] seed ${seed}: already scanned, skipping"
    return 0
  fi

  echo "[slot ${slot}] seed ${seed}: starting"
  SEED="$seed" compose "$slot" down >/dev/null 2>&1 || true

  # Fresh world every seed. Delete server.properties too so itzg regenerates it from
  # the SEED env var rather than reusing the previous boot's level-seed line.
  rm -rf "${dir}/world" "${dir}/server.properties"

  # Restore the terratonic datapack into the fresh world (it lives in the world dir,
  # which we just wiped) and re-seed the tuned worldgen config.
  mkdir -p "${dir}/world/datapacks" "${dir}/config"
  shopt -s nullglob
  local datapacks=("${CACHE}"/datapacks/*.zip)
  shopt -u nullglob
  [ "${#datapacks[@]}" -gt 0 ] || {
    echo "[slot ${slot}] seed ${seed}: FAILED (no cached Terratonic datapack in ${CACHE}/datapacks - rerun scripts/warmup.sh)" >&2
    return 1
  }
  cp "${datapacks[@]}" "${dir}/world/datapacks/"
  cp server/data/config/tectonic.json "${dir}/config/tectonic.json"
  [ -f server/data/config/terralith.json ] && cp server/data/config/terralith.json "${dir}/config/terralith.json"
  [ -f server/data/config/biome_replacer.properties ] && cp server/data/config/biome_replacer.properties "${dir}/config/biome_replacer.properties"

  SEED="$seed" compose "$slot" up -d >/dev/null 2>&1

  local deadline=$((SECONDS + SCAN_TIMEOUT)) ok=""
  while [ "$SECONDS" -lt "$deadline" ]; do
    if $DOCKER logs "$container" 2>&1 | grep -q "SCANNER_COMPLETE:${seed}\b"; then ok=1; break; fi
    if [ "$($DOCKER inspect -f '{{.State.Running}}' "$container" 2>/dev/null)" != "true" ] \
       && ! $DOCKER logs "$container" 2>&1 | grep -q "SCANNER_COMPLETE:"; then break; fi
    sleep 3
  done

  if [ -n "$ok" ] && [ -f "${dir}/scan-results/${seed}.json" ]; then
    cp "${dir}/scan-results/${seed}.json" .run/seed-test/scan-results/
    echo "[slot ${slot}] seed ${seed}: OK"
  else
    echo "[slot ${slot}] seed ${seed}: FAILED (no result after ${SCAN_TIMEOUT}s — check: $DOCKER logs ${container})" >&2
  fi
  SEED="$seed" compose "$slot" down >/dev/null 2>&1 || true
}

for s in $(seq 0 $((SLOTS - 1))); do provision_slot "$s"; done

# Feed seeds to slots as they free up.
declare -A slot_pid=()
free_slots=($(seq 0 $((SLOTS - 1))))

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
echo "Done. Results in .run/seed-test/scan-results/ — rank with: python3 scripts/filter-seeds.py"
