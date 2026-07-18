#!/usr/bin/env bash
# Live keeper watcher: as the scanner drops <seed>.json into the results dir, score
# each one and render the standouts into the live/ review gallery (best-first). Run
# this alongside a hunt; leave the gallery open and it fills in real time.
set -euo pipefail

cd "$(dirname "$0")/.."

RESULTS_DIR="${RESULTS_DIR:-.run/seed-test/still-life-scan-results}"
mkdir -p "$RESULTS_DIR"
echo "[keepers] watching ${RESULTS_DIR} (KEEPER_MIN=${KEEPER_MIN:-55})"

one() { RESULTS_DIR="$RESULTS_DIR" python3 scripts/filter-seeds.py --one "$1"; }

# Catch up on anything already scanned.
shopt -s nullglob
for j in "$RESULTS_DIR"/*.json; do one "$j"; done
shopt -u nullglob

if command -v inotifywait >/dev/null 2>&1; then
  inotifywait -m -q -e close_write -e moved_to --format '%f' "$RESULTS_DIR" | while read -r f; do
    [[ "$f" == *.json ]] && one "$RESULTS_DIR/$f"
  done
else
  echo "[keepers] inotifywait not found — polling every 3s"
  declare -A seen
  while true; do
    shopt -s nullglob
    for j in "$RESULTS_DIR"/*.json; do
      sig="$(stat -c %Y "$j")"
      [ "${seen[$j]:-}" = "$sig" ] || { seen[$j]="$sig"; one "$j"; }
    done
    shopt -u nullglob
    sleep 3
  done
fi
