#!/usr/bin/env bash
# Batch-render Phase 1 wide geography maps from a seed list.
# Output: archive/preview-shots/worldgen-phase-1/<seed>.png
set -euo pipefail

cd "$(dirname "$0")/.."

SEEDS_FILE="${1:?usage: render-seed-maps.sh <seeds-file>}"
RESULTS="${RESULTS:-.run/seed-test/still-life-scan-results-wide}"
OUT_DIR="${OUT_DIR:-archive/preview-shots/worldgen-phase-1}"
LOG="${LOG:-.run/seed-test/wide-map-watch.log}"
SCAN_RADIUS="${SCAN_RADIUS:-10000}"
SCAN_SHAPE="${SCAN_SHAPE:-square}"
SCALE="${SCALE:-4}"
SCAN_TIMEOUT="${SCAN_TIMEOUT:-600}"

mkdir -p "$RESULTS" "$OUT_DIR" .run/seed-test/wide-map-seeds

while read -r seed; do
  [[ -z "$seed" || "$seed" == \#* ]] && continue

  seed_file=".run/seed-test/wide-map-seeds/${seed}.txt"
  printf '%s\n' "$seed" > "$seed_file"

  printf '[%s] starting %s\n' "$(date -Is)" "$seed" >> "$LOG"
  RESULTS="$RESULTS" SCAN_RADIUS="$SCAN_RADIUS" SCAN_SHAPE="$SCAN_SHAPE" \
    SLOTS=1 SCAN_TIMEOUT="$SCAN_TIMEOUT" \
    bash scripts/seed-cycler-still-life.sh "$seed_file" >> "$LOG" 2>&1

  python3 scripts/render-seed-map.py "$RESULTS/${seed}.json" "$OUT_DIR/${seed}.png" \
    --scale "$SCALE" --guides >> "$LOG" 2>&1

  printf '[%s] generated %s/%s.png\n' "$(date -Is)" "$OUT_DIR" "$seed" >> "$LOG"
  if command -v notify-send >/dev/null 2>&1; then
    notify-send "New Haven seed map" "generated ${seed}.png" >/dev/null 2>&1 || true
  fi
done < "$SEEDS_FILE"

printf '[%s] wide map batch complete\n' "$(date -Is)" >> "$LOG"
