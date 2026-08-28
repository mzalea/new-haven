#!/usr/bin/env bash
# Clone one prod player plus nearby overworld region files into the local beta world.
# Defaults target SirZalea and the 3x3 region-file square around the prod player position.
set -euo pipefail

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

PROD_HOST="${PROD_HOST:-mzalea-mc}"
PROD_WORLD="${PROD_WORLD:-/opt/new-haven/server/data/world}"
PROD_CONTAINER="${PROD_CONTAINER:-new-haven}"
BETA_COMPOSE="${BETA_COMPOSE:-$REPO/server/beta/compose.yml}"
BETA_WORLD="${BETA_WORLD:-$REPO/server/beta/data/world}"
BETA_SERVICE="${BETA_SERVICE:-minecraft}"
PLAYER_NAME="${PLAYER_NAME:-SirZalea}"
PLAYER_UUID="${PLAYER_UUID:-869df9f2-9e26-49c2-9147-a99a1d774996}"
REGION_RADIUS="${REGION_RADIUS:-1}"
DRY_RUN=""

usage() {
  cat <<USAGE
Usage: $(basename "$0") [options]

Options:
  --player-name NAME     Label for logs only (default: $PLAYER_NAME)
  --uuid UUID            Player UUID to clone (default: $PLAYER_UUID)
  --region-radius N      Region-file radius around player region (default: $REGION_RADIUS; 1 = 3x3 = up to 9216 chunks)
  --prod-host HOST       SSH host for prod (default: $PROD_HOST)
  --prod-world PATH      Prod world path on host (default: $PROD_WORLD)
  --beta-world PATH      Local beta world path (default: $BETA_WORLD)
  --dry-run              Print what would be copied, but do not stop/copy beta
USAGE
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --player-name) PLAYER_NAME="$2"; shift 2 ;;
    --uuid) PLAYER_UUID="$2"; shift 2 ;;
    --region-radius) REGION_RADIUS="$2"; shift 2 ;;
    --prod-host) PROD_HOST="$2"; shift 2 ;;
    --prod-world) PROD_WORLD="$2"; shift 2 ;;
    --beta-world) BETA_WORLD="$2"; shift 2 ;;
    --dry-run) DRY_RUN=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "ERROR: unknown option: $1" >&2; usage >&2; exit 1 ;;
  esac
done

case "$REGION_RADIUS" in
  ''|*[!0-9]*) echo "ERROR: --region-radius must be a non-negative integer" >&2; exit 1 ;;
esac

require() {
  command -v "$1" >/dev/null 2>&1 || { echo "ERROR: required command missing: $1" >&2; exit 1; }
}

log() { printf '[%s] %s\n' "$(date -u +%H:%M:%S)" "$*"; }

remote_mc() {
  ssh "$PROD_HOST" "docker exec $PROD_CONTAINER rcon-cli '$*'"
}

require ssh
require rsync
require python3

[[ -d "$BETA_WORLD" ]] || { echo "ERROR: beta world missing: $BETA_WORLD" >&2; exit 1; }

STAMP="$(date -u +%Y%m%d-%H%M%S)"
STAGE="/tmp/opencode/newhaven-prod-to-beta-$STAMP"
mkdir -p "$STAGE/world"

PLAYER_DAT="$STAGE/$PLAYER_UUID.dat"
log "fetch prod playerdata for $PLAYER_NAME ($PLAYER_UUID)"
scp -q "$PROD_HOST:$PROD_WORLD/playerdata/$PLAYER_UUID.dat" "$PLAYER_DAT"

read -r DIMENSION BLOCK_X BLOCK_Y BLOCK_Z CHUNK_X CHUNK_Z REGION_X REGION_Z < <(
  python3 - "$PLAYER_DAT" <<'PY'
import math
import sys
import nbtlib

nbt = nbtlib.load(sys.argv[1])
pos = [float(v) for v in nbt["Pos"]]
dimension = str(nbt.get("Dimension", "minecraft:overworld"))
chunk_x = math.floor(pos[0]) // 16
chunk_z = math.floor(pos[2]) // 16
region_x = chunk_x // 32
region_z = chunk_z // 32
print(dimension, math.floor(pos[0]), math.floor(pos[1]), math.floor(pos[2]), chunk_x, chunk_z, region_x, region_z)
PY
)

if [[ "$DIMENSION" != "minecraft:overworld" ]]; then
  echo "ERROR: $PLAYER_NAME is in $DIMENSION; this script only clones overworld regions" >&2
  exit 1
fi

LIST="$STAGE/files.txt"
{
  printf 'playerdata/%s.dat\n' "$PLAYER_UUID"
  printf 'playerdata/%s.dat_old\n' "$PLAYER_UUID"
  printf 'playerdata/%s.cosarmor\n' "$PLAYER_UUID"
  printf 'stats/%s.json\n' "$PLAYER_UUID"
  printf 'advancements/%s.json\n' "$PLAYER_UUID"
  printf 'deaths/%s/\n' "$PLAYER_UUID"
  for rx in $(seq $((REGION_X - REGION_RADIUS)) $((REGION_X + REGION_RADIUS))); do
    for rz in $(seq $((REGION_Z - REGION_RADIUS)) $((REGION_Z + REGION_RADIUS))); do
      printf 'region/r.%s.%s.mca\n' "$rx" "$rz"
      printf 'entities/r.%s.%s.mca\n' "$rx" "$rz"
      printf 'poi/r.%s.%s.mca\n' "$rx" "$rz"
    done
  done
} > "$LIST"

log "target: $PLAYER_NAME at block $BLOCK_X,$BLOCK_Y,$BLOCK_Z chunk $CHUNK_X,$CHUNK_Z region $REGION_X,$REGION_Z"
log "copy set: $(wc -l < "$LIST") paths from prod; radius=$REGION_RADIUS region files"

if [[ -n "$DRY_RUN" ]]; then
  log "dry run file list:"
  sed 's/^/  /' "$LIST"
  exit 0
fi

BACKUP="$REPO/server/beta/data/backups/prod-clone-$STAMP"
mkdir -p "$BACKUP/world"

log "flush prod world to disk"
remote_mc "save-all flush" >/dev/null || log "WARN: prod save-all flush failed; continuing from current disk state"

log "freeze prod disk saves during rsync"
SAVE_OFF=1
remote_mc "save-off" >/dev/null || { SAVE_OFF=""; log "WARN: prod save-off failed; continuing without save freeze"; }
cleanup() {
  if [[ -n "${SAVE_OFF:-}" ]]; then
    remote_mc "save-on" >/dev/null || true
  fi
}
trap cleanup EXIT

log "stage prod files -> $STAGE/world"
rsync -rt --ignore-missing-args --files-from="$LIST" "$PROD_HOST:$PROD_WORLD/" "$STAGE/world/"

log "unfreeze prod disk saves"
cleanup
SAVE_OFF=""

log "stop beta minecraft before overwriting world files"
docker compose -f "$BETA_COMPOSE" stop "$BETA_SERVICE"

log "backup current beta targets -> $BACKUP/world"
rsync -rt --ignore-missing-args --files-from="$LIST" "$BETA_WORLD/" "$BACKUP/world/"

log "apply staged prod files -> beta world"
rsync -rt "$STAGE/world/" "$BETA_WORLD/"

log "start beta minecraft"
docker compose -f "$BETA_COMPOSE" up -d "$BETA_SERVICE"

log "done; beta backup is $BACKUP"
