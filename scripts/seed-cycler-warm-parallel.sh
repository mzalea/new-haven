#!/usr/bin/env bash
# Run N warm scanner slots in parallel. Each boots one server (~once) and scans a
# round-robin share of the seed list, all writing to the shared RESULTS dir and
# gated by the same MAX_QUEUE backpressure (via LIVE_DIR tile count). ~N x throughput.
set -euo pipefail

cd "$(dirname "$0")/.."

SEEDS_FILE="${1:?usage: seed-cycler-warm-parallel.sh <seeds-file> [slots]}"
SLOTS="${2:-4}"
RESULTS="${RESULTS:-.run/seed-test/still-life-scan-results}"
SCAN_RADIUS="${SCAN_RADIUS:-20000}"
SCAN_SHAPE="${SCAN_SHAPE:-square}"
MAX_QUEUE="${MAX_QUEUE:-500}"
LIVE_DIR="${LIVE_DIR:-archive/preview-shots/worldgen-phase-1/live}"

TMPD="$(mktemp -d)"
trap 'rm -rf "$TMPD"' EXIT

# Round-robin split so every slot advances through the whole seed space evenly.
grep -vE '^\s*(#|$)' "$SEEDS_FILE" | awk -v n="$SLOTS" -v d="$TMPD" '{print > (d "/part." (NR % n))}'

pids=()
for i in $(seq 0 $((SLOTS - 1))); do
  RESULTS="$RESULTS" SCAN_RADIUS="$SCAN_RADIUS" SCAN_SHAPE="$SCAN_SHAPE" \
    MAX_QUEUE="$MAX_QUEUE" LIVE_DIR="$LIVE_DIR" SLOT="$i" \
    bash scripts/seed-cycler-warm.sh "$TMPD/part.$i" > ".run/seed-test/warm-slot${i}.log" 2>&1 &
  pids+=($!)
  echo "[parallel] launched slot ${i} (pid $!)"
  sleep 5   # stagger boots so N servers don't hammer disk/CPU at the same instant
done

wait "${pids[@]}"
echo "[parallel] all ${SLOTS} slots complete"
