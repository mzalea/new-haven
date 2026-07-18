#!/usr/bin/env bash
# Scan and render large finalist maps for the draggable center chooser.
set -euo pipefail

cd "$(dirname "$0")/.."

SEEDS_FILE="${SEEDS_FILE:-.run/seed-test/bluemap-queue.txt}"
RESULTS="${RESULTS:-.run/seed-test/finalists-80k}"
OUT_DIR="${OUT_DIR:-archive/preview-shots/worldgen-phase-1/finalists/80k}"
SCAN_RADIUS="${SCAN_RADIUS:-40000}"
SCALE="${SCALE:-2}"
SLOTS="${SLOTS:-1}"
SCAN_TIMEOUT="${SCAN_TIMEOUT:-1200}"
LOG="${LOG:-.run/seed-test/finalists-80k.log}"

mkdir -p "$RESULTS" "$OUT_DIR" ".run/seed-test/finalist-center-seeds" "$(dirname "$LOG")"

while read -r seed; do
  [[ -z "$seed" || "$seed" == \#* ]] && continue

  json="$RESULTS/${seed}.json"
  png="$OUT_DIR/${seed}.png"
  seed_file=".run/seed-test/finalist-center-seeds/${seed}.txt"
  printf '%s\n' "$seed" > "$seed_file"

  if [[ ! -f "$json" ]]; then
    printf '[%s] scan start seed=%s radius=%s\n' "$(date -Is)" "$seed" "$SCAN_RADIUS" | tee -a "$LOG"
    RESULTS="$RESULTS" SCAN_RADIUS="$SCAN_RADIUS" SCAN_SHAPE=square \
      SLOTS="$SLOTS" SCAN_TIMEOUT="$SCAN_TIMEOUT" \
      bash scripts/seed-cycler-still-life.sh "$seed_file" 2>&1 | tee -a "$LOG"
  else
    printf '[%s] scan skip seed=%s existing=%s\n' "$(date -Is)" "$seed" "$json" | tee -a "$LOG"
  fi

  if [[ ! -f "$json" ]]; then
    printf '[%s] missing result seed=%s json=%s\n' "$(date -Is)" "$seed" "$json" | tee -a "$LOG"
    exit 1
  fi

  printf '[%s] render seed=%s out=%s\n' "$(date -Is)" "$seed" "$png" | tee -a "$LOG"
  python3 scripts/render-seed-map.py "$json" "$png" --scale "$SCALE" 2>&1 | tee -a "$LOG"
done < "$SEEDS_FILE"

printf '[%s] finalist center maps complete\n' "$(date -Is)" | tee -a "$LOG"
