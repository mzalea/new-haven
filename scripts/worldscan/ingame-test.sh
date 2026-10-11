#!/usr/bin/env bash
# Boot a throwaway full-pack server on a COPY of a few world regions with a
# candidate treepack, and check what existing trees resolve to and drop.
#
# usage: ingame-test.sh <treepack src dir> <resolved.npz> <region copy dir> [up|check|down|all]
#
# Never touches beta, prod, or the committed treepack jar: the candidate is
# zipped into the scratch dir and mounted over /data/mods/newhaven-trees.jar.
set -euo pipefail

SRC="${1:?treepack src dir}"; RESOLVED="${2:?resolved.npz}"; REGIONS="${3:?region copy dir}"; STEP="${4:-all}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# the compose mounts built jars relative to server/beta, so it must come from a checkout that has them
REPO="${NH_REPO:-$HOME/projects/new-haven}"
S="${NH_TREES_TEST_DIR:-$HOME/.cache/nh-trees-check/run}"
MOD_CACHE="${NH_MOD_CACHE:-$HOME/.cache/nh-cljoin/server-data}"
LEVEL_DAT="${NH_LEVEL_DAT:-$HOME/projects/new-haven/server/beta/data/world/level.dat}"
CONTAINER=nh-dev-trees-b
GAME_PORT=25596; RCON_PORT=25696; RCON_PW=treestest
BOOT_TIMEOUT="${BOOT_TIMEOUT:-420}"
DC=(docker compose --env-file /dev/null -p "$CONTAINER" -f "$S/compose.yml" -f "$S/override.yml" --project-directory "$REPO/server/beta")

log() { printf '[trees-test] %s\n' "$*"; }
fail() { printf '[trees-test] FAIL: %s\n' "$*" >&2; exit 1; }
rcon() { docker exec "$CONTAINER" rcon-cli "$@"; }

up() {
  [[ "$SRC" == committed || -d "$SRC/trees" ]] || fail "$SRC does not look like a treepack src dir"
  [[ -f "$LEVEL_DAT" ]] || fail "level.dat not found at $LEVEL_DAT"
  [[ -d "$MOD_CACHE/mods" ]] || fail "mod cache not found at $MOD_CACHE/mods"
  if docker ps -a --format '{{.Names}}' | grep -qx "$CONTAINER"; then fail "$CONTAINER already exists; run '$0 ... down' first"; fi
  [[ -n "$S" && "$S" == "$HOME"/.cache/* ]] || fail "refusing scratch dir outside ~/.cache: $S"
  rm -rf "$S"
  mkdir -p "$S/data/world/region"
  if [[ "$RESOLVED" != none ]]; then
  log "picking regions and sample trees"
  python3 "$HERE/ingame_plan.py" "$RESOLVED" "$S/plan.json" --per-species "${NH_PER_SPECIES:-8}"
  python3 - "$S/plan.json" "$REGIONS" "$S/data/world/region" <<'PY'
import json, shutil, sys, os
plan, src, dst = json.load(open(sys.argv[1])), sys.argv[2], sys.argv[3]
for r in plan['regions']:
    shutil.copy2(os.path.join(src, r), os.path.join(dst, r))
PY
  fi
  cp "$LEVEL_DAT" "$S/data/world/level.dat"
  cp -a "$MOD_CACHE/mods" "$S/data/mods"
  [[ -f "$MOD_CACHE/.modrinth-manifest.json" ]] && cp "$MOD_CACHE/.modrinth-manifest.json" "$S/data/"
  # copied placeholders for file mounts must be empty files the container can bind over
  find "$S/data/mods" -maxdepth 1 -name '*.jar' -size 0 -delete
  if [[ "$SRC" == committed ]]; then cp "$REPO/mods/newhaven-trees/build/libs/newhaven-trees-1.0.0.jar" "$S/newhaven-trees-candidate.jar"
  else (cd "$SRC" && python3 -c "import shutil,sys; shutil.make_archive(sys.argv[1], 'zip', '.')" "$S/candidate") && mv "$S/candidate.zip" "$S/newhaven-trees-candidate.jar"; fi
  # With no player online, newhaven-core's hibernation skips entity ticking and
  # ServerCore's activation range idles entities far from players. Felled trees are
  # entities until they land, so the scratch server runs with both off.
  python3 - "$REPO/server/config-overrides" "$S" <<'PY'
import re, sys, os
src, dst = sys.argv[1:]
def patch(rel, pattern, repl, out):
    text = open(os.path.join(src, rel)).read()
    text, n = re.subn(pattern, repl, text)
    if n != 1: sys.exit('%s: expected one match for %r' % (rel, pattern))
    open(os.path.join(dst, out), 'w').write(text)
patch('servercore/config.yml', r'(?m)^(activation-range:\n  # Enables activation range\.\n  enabled: )true$', r'\1false', 'servercore-config.yml')
patch('newhaven_core-common.toml', r'(?m)^(\[hibernation\]\n(?:\t#.*\n)*\tenabled = )true$', r'\1false', 'newhaven_core-common.toml')
# explosion felling keeps each dropped item with chance 1/radius (end crystal: 1/6);
# a fat harvest multiplier makes the surviving sample big enough to read
patch('dynamictrees-server.toml', r'(?m)^(\ttreeHarvestMultiplier = )1\.0$', r'\g<1>16.0', 'dynamictrees-server.toml')
PY
  python3 "$REPO/scripts/ci/cljoin-compose.py" "$REPO/server/beta/compose.yml" "$S/data" "$GAME_PORT" "$RCON_PORT" "$REPO/server/beta" "$S/compose.yml"
  cat > "$S/override.yml" <<YAML
services:
  minecraft:
    container_name: $CONTAINER
    restart: "no"
    mem_limit: ${NH_MEM_LIMIT:-5g}
    cpus: ${NH_CPUS:-3.0}
    environment:
      ONLINE_MODE: "false"
      ENABLE_WHITELIST: "false"
      ENFORCE_WHITELIST: "false"
      OVERRIDE_SERVER_PROPERTIES: "true"
      SPAWN_PROTECTION: "0"
      MAX_TICK_TIME: "-1"
      MEMORY: "${NH_HEAP:-4G}"
      MOTD: "NH trees test"
      ENABLE_RCON: "true"
      RCON_PASSWORD: "$RCON_PW"
    volumes:
      - $S/newhaven-trees-candidate.jar:/data/mods/newhaven-trees.jar:ro
      - $S/servercore-config.yml:/config/servercore/config.yml:ro
      - $S/newhaven_core-common.toml:/config/newhaven_core-common.toml:ro
      - $S/dynamictrees-server.toml:/config/dynamictrees-server.toml:ro
YAML
  "${DC[@]}" config >/dev/null || fail "generated compose is invalid"
  "${DC[@]}" config | grep -q "container_name: $CONTAINER" || fail "container name override did not apply"
  log "booting (up to ${BOOT_TIMEOUT}s)"
  "${DC[@]}" up -d minecraft
  local deadline=$(( SECONDS + BOOT_TIMEOUT ))
  until rcon list >/dev/null 2>&1; do
    if (( SECONDS >= deadline )); then "${DC[@]}" logs --tail 60 minecraft || true; fail "server not RCON-ready in ${BOOT_TIMEOUT}s"; fi
    sleep 3
  done
  log "server is up: $(rcon list)"
}

check() {
  python3 "$HERE/ingame_check.py" "$S/plan.json" "$CONTAINER" "$S/result.md" --fell
}

down() {
  # save-safe: stop lets the server flush, then remove
  "${DC[@]}" stop -t 120 minecraft || true
  "${DC[@]}" down --remove-orphans
  log "stopped; scratch world kept at $S/data/world for the after-census"
}

case "$STEP" in
  up) up ;; check) check ;; down) down ;;
  all) up; rc=0; check || rc=$?; down; exit "$rc" ;;
  *) fail "unknown step $STEP" ;;
esac
