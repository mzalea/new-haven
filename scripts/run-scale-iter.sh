#!/usr/bin/env bash
# Runs a small 30k-centered Still Life/Lithosphere tuning iteration.
set -euo pipefail

SEEDS_FILE="${SEEDS_FILE:-scripts/seeds-scale-iter.txt}"
SCAN_RADIUS="${SCAN_RADIUS:-15000}"
SLOTS="${SLOTS:-2}"
SCAN_TIMEOUT="${SCAN_TIMEOUT:-240}"

run_pass() {
  local label="$1" overlay="$2" results="$3"
  echo "[scale-iter] ${label}: overlay=${overlay:-default} results=${results} radius=${SCAN_RADIUS} slots=${SLOTS}"
  if [ -n "$overlay" ]; then
    OVERLAY="$overlay" RESULTS="$results" SCAN_RADIUS="$SCAN_RADIUS" SLOTS="$SLOTS" SCAN_TIMEOUT="$SCAN_TIMEOUT" \
      bash scripts/seed-cycler-still-life.sh "$SEEDS_FILE"
  else
    RESULTS="$results" SCAN_RADIUS="$SCAN_RADIUS" SLOTS="$SLOTS" SCAN_TIMEOUT="$SCAN_TIMEOUT" \
      bash scripts/seed-cycler-still-life.sh "$SEEDS_FILE"
  fi
}

run_pass baseline "" ".run/seed-test/scale-iter-baseline-30k"
run_pass mild-region ".run/seed-test/scale-iter/mild-region" ".run/seed-test/scale-iter-mild-region-30k"
run_pass center-strong ".run/seed-test/scale-iter/center-strong" ".run/seed-test/scale-iter-center-strong-30k"

echo "[scale-iter] complete"
