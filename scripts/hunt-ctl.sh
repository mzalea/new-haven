#!/usr/bin/env bash
# hunt-ctl.sh — one control surface for the Phase-1 seed-review pipeline.
#
#   start   launch N warm scan slots + keeper watcher + gallery server
#   status  what's running, scanned count, review queue depth
#   stop    kill the three pieces + down the per-slot scan containers
#   open    open the gallery in a browser
#
# The three pieces (all backgrounded by `start`):
#   1. scripts/seed-cycler-warm-parallel.sh  — SLOTS warm scanners, shared RESULTS + backpressure
#   2. scripts/watch-keepers.sh              — scores new <seed>.json, renders standouts into live/
#   3. scripts/gallery-server.py             — serves + drains the review queue at PORT
#
# status/stop match on the process names, so they also manage a run that was
# started by hand (not just via `start`). Config is env-overridable; defaults
# mirror the live hunt and scripts/REVIEW-PIPELINE.md.
set -euo pipefail

cd "$(dirname "$0")/.."

SLOTS="${SLOTS:-4}"
SCAN_RADIUS="${SCAN_RADIUS:-20000}"
SCAN_SHAPE="${SCAN_SHAPE:-square}"
MAX_QUEUE="${MAX_QUEUE:-500}"
KEEPER_MIN="${KEEPER_MIN:-88}"   # border-scale scoring: pass median ~83, so 88 renders standouts only
RESULTS="${RESULTS:-.run/seed-test/hunt-2026-07-05-40k}"
SEEDS="${SEEDS:-scripts/seeds-hunt.txt}"
LIVE_DIR="${LIVE_DIR:-archive/preview-shots/worldgen-phase-1/live}"
PORT="${PORT:-8109}"

PARALLEL_PAT="seed-cycler-warm-parallel.sh"
WARM_PAT="seed-cycler-warm.sh"
KEEPERS_PAT="watch-keepers.sh"
# NB: match loosely — start launches with `--dir ... --port`, so a literal
# "gallery-server.py --port" pattern would never see its own process.
GALLERY_PAT="gallery-server.py"

running() { pgrep -f -- "$1" >/dev/null 2>&1; }

cmd_start() {
  local up=""
  running "$PARALLEL_PAT" && up+="scanner "
  running "$KEEPERS_PAT"  && up+="keeper-watcher "
  running "$GALLERY_PAT"  && up+="gallery "
  if [ -n "$up" ]; then
    echo "already running: ${up}— use 'stop' first, or 'status' to inspect." >&2
    exit 1
  fi

  mkdir -p "$RESULTS" "$LIVE_DIR"
  echo "[hunt] starting: SLOTS=$SLOTS RADIUS=$SCAN_RADIUS MAX_QUEUE=$MAX_QUEUE KEEPER_MIN=$KEEPER_MIN"
  echo "[hunt]   seeds=$SEEDS results=$RESULTS port=$PORT"

  RESULTS="$RESULTS" SCAN_RADIUS="$SCAN_RADIUS" SCAN_SHAPE="$SCAN_SHAPE" \
    MAX_QUEUE="$MAX_QUEUE" LIVE_DIR="$LIVE_DIR" \
    nohup bash scripts/seed-cycler-warm-parallel.sh "$SEEDS" "$SLOTS" \
    > .run/seed-test/warm-parallel.log 2>&1 &
  echo "[hunt]   scanner        pid $! -> .run/seed-test/warm-parallel.log"

  RESULTS_DIR="$RESULTS" KEEPER_MIN="$KEEPER_MIN" LIVE_DIR="$LIVE_DIR" \
    nohup bash scripts/watch-keepers.sh \
    > .run/seed-test/watch-keepers.log 2>&1 &
  echo "[hunt]   keeper-watcher pid $! -> .run/seed-test/watch-keepers.log"

  nohup python3 scripts/gallery-server.py --dir "$LIVE_DIR" --port "$PORT" \
    > .run/seed-test/gallery.log 2>&1 &
  echo "[hunt]   gallery        pid $! -> .run/seed-test/gallery.log"

  echo "[hunt] up. review at http://localhost:${PORT}/"
}

cmd_status() {
  echo "== processes =="
  for pair in "scanner:$PARALLEL_PAT" "warm-slots:$WARM_PAT" "keeper-watcher:$KEEPERS_PAT" "gallery:$GALLERY_PAT"; do
    local label="${pair%%:*}" pat="${pair#*:}"
    if pgrep -f -- "$pat" >/dev/null 2>&1; then
      printf "  %-15s up   (pids: %s)\n" "$label" "$(pgrep -f -- "$pat" | tr '\n' ' ')"
    else
      printf "  %-15s down\n" "$label"
    fi
  done

  echo "== containers =="
  docker ps --filter "name=new-haven-still-life-seed-slot" \
    --format '  {{.Names}}  {{.Status}}' 2>/dev/null || echo "  (docker unavailable)"

  echo "== gallery =="
  if code=$(curl -s -m3 -o /dev/null -w '%{http_code}' "http://localhost:${PORT}/" 2>/dev/null) && [ "$code" = "200" ]; then
    echo "  http://localhost:${PORT}/  (HTTP 200)"
  else
    echo "  not responding on :${PORT}"
  fi

  echo "== progress =="
  local scanned queue
  scanned=$(find "$RESULTS" -maxdepth 1 -name '*.json' 2>/dev/null | wc -l | tr -d ' ')
  queue=$(python3 scripts/queue-depth.py "$LIVE_DIR" 2>/dev/null || echo '?')
  echo "  scanned (this run): $scanned    review queue (unrated tiles): $queue"
  local remaining
  remaining=$(grep -cvE '^\s*(#|$)' "$SEEDS" 2>/dev/null || echo '?')
  echo "  seed list ($SEEDS): $remaining entries"
}

cmd_stop() {
  echo "[hunt] stopping processes..."
  # Kill the parent parallel driver and its per-slot warm children, plus watcher/gallery.
  for pat in "$PARALLEL_PAT" "$WARM_PAT" "$KEEPERS_PAT" "$GALLERY_PAT"; do
    pkill -f -- "$pat" 2>/dev/null || true
  done
  sleep 1

  echo "[hunt] downing scan containers..."
  for i in $(seq 0 $((SLOTS - 1))); do
    SLOT="$i" MC_PORT=$((25700 + i)) RCON_HOST_PORT=$((25710 + i)) SEED=0 \
      docker compose -p "new-haven-still-life-seed-slot${i}" \
      --project-directory . -f archive/compose.still-life-seed-test.yml down >/dev/null 2>&1 || true
    echo "  slot $i down"
  done
  echo "[hunt] stopped. (view container new-haven-still-life-view left running)"
}

cmd_open() {
  local url="http://localhost:${PORT}/"
  if command -v xdg-open >/dev/null 2>&1; then xdg-open "$url" >/dev/null 2>&1 &
  else echo "open $url"; fi
}

case "${1:-}" in
  start)  cmd_start ;;
  status) cmd_status ;;
  stop)   cmd_stop ;;
  open)   cmd_open ;;
  *) echo "usage: hunt-ctl.sh {start|status|stop|open}" >&2; exit 2 ;;
esac
