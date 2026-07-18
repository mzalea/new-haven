#!/usr/bin/env bash
# Warmup — the ONE online step. Downloads the worldgen mod stack + NeoForge install
# + the terratonic datapack once, into .run/seed-test/cache/. After this, seed-cycler.sh
# provisions every slot from the cache and runs fully offline.
#
# Re-run only when the modlist changes (edit MODRINTH_PROJECTS in archive/compose.seed-test.yml
# and here in lockstep, then: rm -rf .run/seed-test/cache && bash scripts/warmup.sh).
#
# Usage:  bash scripts/warmup.sh
set -euo pipefail

cd "$(dirname "$0")/.."

DOCKER="sudo docker"
COMPOSE_FILE="archive/compose.seed-test.yml"
CACHE=".run/seed-test/cache"
WARM_SLOT=0
WARM_DIR=".run/seed-test/slot${WARM_SLOT}"
TIMEOUT="${WARMUP_TIMEOUT:-900}"

MODRINTH_PROJECTS='tectonic
terralith
datapack:terratonic
lithostitched
biolith
climate-rivers
terrablender
puzzles-lib
noisium
biome-replacer'

echo "==> Warmup: downloading worldgen stack into ${CACHE} (needs network)"
sudo env SLOT="$WARM_SLOT" SEED=1 MC_PORT=$((25600 + WARM_SLOT)) RCON_HOST_PORT=$((25610 + WARM_SLOT)) \
  docker compose -p "new-haven-seed-slot${WARM_SLOT}" --project-directory . -f "$COMPOSE_FILE" down >/dev/null 2>&1 || true
sudo rm -rf "$WARM_DIR"
mkdir -p "${WARM_DIR}/mods"

# Boot once with the full project list so itzg installs NeoForge, downloads mods, and
# drops the terratonic datapack into the world. The scanner mod halts the server once
# it finishes, which is enough to have everything on disk.
sudo env SLOT="$WARM_SLOT" SEED=1 MC_PORT=$((25600 + WARM_SLOT)) RCON_HOST_PORT=$((25610 + WARM_SLOT)) \
  MODRINTH_PROJECTS="$MODRINTH_PROJECTS" \
  docker compose -p "new-haven-seed-slot${WARM_SLOT}" --project-directory . -f "$COMPOSE_FILE" up -d >/dev/null 2>&1

echo "==> Waiting for mods + datapack to land (up to ${TIMEOUT}s, first run is slow)"
container="new-haven-seed-slot${WARM_SLOT}"
deadline=$((SECONDS + TIMEOUT)) ok=""
while [ "$SECONDS" -lt "$deadline" ]; do
  if $DOCKER logs "$container" 2>&1 | grep -q "SCANNER_COMPLETE:"; then ok=1; break; fi
  if [ "$($DOCKER inspect -f '{{.State.Running}}' "$container" 2>/dev/null)" != "true" ] \
     && ! $DOCKER logs "$container" 2>&1 | grep -q "SCANNER_COMPLETE:"; then break; fi
  sleep 5
done

sudo env SLOT="$WARM_SLOT" MODRINTH_PROJECTS="$MODRINTH_PROJECTS" \
  docker compose -p "new-haven-seed-slot${WARM_SLOT}" --project-directory . -f "$COMPOSE_FILE" down >/dev/null 2>&1 || true

if [ -z "$ok" ]; then
  echo "!! Warmup did not complete — check: $DOCKER logs ${container}" >&2
  exit 1
fi

echo "==> Building cache"
rm -rf "$CACHE"
mkdir -p "${CACHE}/mods" "${CACHE}/libraries" "${CACHE}/datapacks" "${CACHE}/neoforge-meta"
# Mods (drop the bind-mounted scanner jar — compose mounts it fresh each run).
cp "${WARM_DIR}"/mods/*.jar "${CACHE}/mods/" 2>/dev/null || true
rm -f "${CACHE}/mods/newhaven-scanner.jar"
# NeoForge install + the marker/run files that make itzg treat it as installed offline.
sudo cp -a "${WARM_DIR}/libraries/." "${CACHE}/libraries/"
for f in .neoforge-manifest.json run.sh run.bat user_jvm_args.txt .run-neoforge.env; do
  [ -f "${WARM_DIR}/${f}" ] && cp -a "${WARM_DIR}/${f}" "${CACHE}/neoforge-meta/${f}"
done
# terratonic datapack zip (lives in the world, which scans wipe — so cache it).
shopt -s nullglob
datapacks=("${WARM_DIR}"/world/datapacks/terratonic-*.zip)
shopt -u nullglob
[ "${#datapacks[@]}" -gt 0 ] || {
  echo "!! Warmup completed but Terratonic datapack was not installed into ${WARM_DIR}/world/datapacks" >&2
  exit 1
}
cp "${datapacks[@]}" "${CACHE}/datapacks/"
sudo chown -R "$(id -u):$(id -g)" "$CACHE"
touch "${CACHE}/.warmed"

echo "==> Cache ready:"
du -sh "${CACHE}"/mods "${CACHE}"/libraries "${CACHE}"/datapacks 2>/dev/null
echo "    Now run offline scans:  SLOTS=2 bash scripts/seed-cycler.sh scripts/seeds.txt"
