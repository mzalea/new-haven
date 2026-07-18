#!/usr/bin/env bash
# Stage the full New Haven demo modpack into the Gradle hot-reload run dirs.
# Hearthfolk itself is intentionally omitted: ModDevGradle loads it from
# build/classes + build/resources so class redefinition can work. ClimateRivers
# is also omitted because NeoForge dev launch runs vanilla command/registry
# validation before FML's mod list is populated; ClimateRivers -> PuzzlesLib
# dereferences that list during validation and crashes only in this dev path.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REPO="$(cd "$ROOT/.." && pwd)"
SOURCE_MODS="${HOT_RELOAD_MODS_SOURCE:-$REPO/demo/data/mods}"

if [[ ! -d "$SOURCE_MODS" ]]; then
  echo "FAIL: hot-reload mod source not found: $SOURCE_MODS" >&2
  echo "Run ./demo/assemble-mods.sh from the repo root, or set HOT_RELOAD_MODS_SOURCE." >&2
  exit 1
fi

stage_one() {
  local dir="$1"
  mkdir -p "$dir/mods"
  rm -f "$dir/mods"/*.jar

  local count=0
  local jar base
  for jar in "$SOURCE_MODS"/*.jar; do
    [[ -e "$jar" ]] || continue
    base="$(basename "$jar")"
    case "$base" in
      hearthfolk*.jar) continue ;;
      ClimateRivers*.jar) continue ;;
    esac
    cp "$jar" "$dir/mods/$base"
    count=$((count + 1))
  done
  echo "staged $count dependency jar(s) into $dir/mods"
}

case "${1:-both}" in
  client)
    stage_one "$ROOT/runs/hot-client"
    ;;
  server)
    stage_one "$ROOT/runs/hot-server"
    ;;
  both)
    stage_one "$ROOT/runs/hot-client"
    stage_one "$ROOT/runs/hot-server"
    ;;
  *)
    echo "usage: $0 {client|server|both}" >&2
    exit 2
    ;;
esac
