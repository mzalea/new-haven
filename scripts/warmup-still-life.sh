#!/usr/bin/env bash
# Warmup for Still Life/Lithosphere seed scanning. Downloads NeoForge, Noisium,
# and the Still Life + Lithosphere datapacks into .run/seed-test/still-life-cache/.
set -euo pipefail

cd "$(dirname "$0")/.."

DOCKER="sudo docker"
COMPOSE_FILE="archive/compose.still-life-seed-test.yml"
CACHE=".run/seed-test/still-life-cache"
WARM_SLOT=0
WARM_DIR=".run/seed-test/still-life-slot${WARM_SLOT}"
TIMEOUT="${WARMUP_TIMEOUT:-900}"

MODRINTH_PROJECTS='datapack:still-life
datapack:lithosphere
noisium'

echo "==> Warmup: downloading Still Life stack into ${CACHE} (needs network)"
sudo env SLOT="$WARM_SLOT" SEED=1 MC_PORT=$((25700 + WARM_SLOT)) RCON_HOST_PORT=$((25710 + WARM_SLOT)) \
  docker compose -p "new-haven-still-life-seed-slot${WARM_SLOT}" --project-directory . -f "$COMPOSE_FILE" down >/dev/null 2>&1 || true
sudo rm -rf "$WARM_DIR"
mkdir -p "${WARM_DIR}/mods"

sudo env SLOT="$WARM_SLOT" SEED=1 MC_PORT=$((25700 + WARM_SLOT)) RCON_HOST_PORT=$((25710 + WARM_SLOT)) \
  MODRINTH_PROJECTS="$MODRINTH_PROJECTS" \
  docker compose -p "new-haven-still-life-seed-slot${WARM_SLOT}" --project-directory . -f "$COMPOSE_FILE" up -d >/dev/null 2>&1

echo "==> Waiting for stack to land (up to ${TIMEOUT}s)"
container="new-haven-still-life-seed-slot${WARM_SLOT}"
deadline=$((SECONDS + TIMEOUT)) ok=""
while [ "$SECONDS" -lt "$deadline" ]; do
  if $DOCKER logs "$container" 2>&1 | grep -q "SCANNER_COMPLETE:"; then ok=1; break; fi
  if [ "$($DOCKER inspect -f '{{.State.Running}}' "$container" 2>/dev/null)" != "true" ] \
     && ! $DOCKER logs "$container" 2>&1 | grep -q "SCANNER_COMPLETE:"; then break; fi
  sleep 5
done

sudo env SLOT="$WARM_SLOT" MODRINTH_PROJECTS="$MODRINTH_PROJECTS" \
  docker compose -p "new-haven-still-life-seed-slot${WARM_SLOT}" --project-directory . -f "$COMPOSE_FILE" down >/dev/null 2>&1 || true

[ -n "$ok" ] || { echo "!! Warmup did not complete - check: $DOCKER logs ${container}" >&2; exit 1; }

echo "==> Building cache"
rm -rf "$CACHE"
mkdir -p "${CACHE}/mods" "${CACHE}/libraries" "${CACHE}/datapacks" "${CACHE}/neoforge-meta"
cp "${WARM_DIR}"/mods/*.jar "${CACHE}/mods/" 2>/dev/null || true
rm -f "${CACHE}/mods/newhaven-scanner.jar"
sudo cp -a "${WARM_DIR}/libraries/." "${CACHE}/libraries/"
for f in .neoforge-manifest.json run.sh run.bat user_jvm_args.txt .run-neoforge.env; do
  [ -f "${WARM_DIR}/${f}" ] && cp -a "${WARM_DIR}/${f}" "${CACHE}/neoforge-meta/${f}"
done
shopt -s nullglob
datapacks=("${WARM_DIR}"/world/datapacks/*.zip)
shopt -u nullglob
[ "${#datapacks[@]}" -gt 0 ] || { echo "!! No Still Life/Lithosphere datapacks were cached" >&2; exit 1; }
cp "${datapacks[@]}" "${CACHE}/datapacks/"
sudo chown -R "$(id -u):$(id -g)" "$CACHE"
touch "${CACHE}/.warmed"

echo "==> Still Life cache ready. Run: SLOTS=2 bash scripts/seed-cycler-still-life.sh scripts/seeds.txt"
