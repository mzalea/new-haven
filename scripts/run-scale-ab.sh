#!/usr/bin/env bash
# Runs the fixed-seed Still Life/Lithosphere scale A/B scan.
set -euo pipefail

SEEDS_FILE="${SEEDS_FILE:-scripts/seeds-scale-ab.txt}"
SCAN_RADIUS="${SCAN_RADIUS:-20000}"
SLOTS="${SLOTS:-2}"
SCAN_TIMEOUT="${SCAN_TIMEOUT:-240}"

BASELINE_RESULTS="${BASELINE_RESULTS:-.run/seed-test/scale-ab-baseline}"
TIGHT_OVERLAY="${TIGHT_OVERLAY:-.run/seed-test/scale-ab-tight-overlay}"
TIGHT_RESULTS="${TIGHT_RESULTS:-.run/seed-test/scale-ab-tight}"

echo "[scale-ab] baseline: results=${BASELINE_RESULTS} radius=${SCAN_RADIUS} slots=${SLOTS}"
RESULTS="$BASELINE_RESULTS" SCAN_RADIUS="$SCAN_RADIUS" SLOTS="$SLOTS" SCAN_TIMEOUT="$SCAN_TIMEOUT" \
  bash scripts/seed-cycler-still-life.sh "$SEEDS_FILE"

echo "[scale-ab] tight overlay: overlay=${TIGHT_OVERLAY} results=${TIGHT_RESULTS}"
OVERLAY="$TIGHT_OVERLAY" RESULTS="$TIGHT_RESULTS" SCAN_RADIUS="$SCAN_RADIUS" SLOTS="$SLOTS" SCAN_TIMEOUT="$SCAN_TIMEOUT" \
  bash scripts/seed-cycler-still-life.sh "$SEEDS_FILE"

echo "[scale-ab] complete"
