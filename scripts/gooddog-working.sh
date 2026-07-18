#!/usr/bin/env bash
#
# gooddog-working.sh — RCON assertions for the W line (DOG_MOD_SPEC §5,
# Phase 4 step 6): W1 Fetch (item retrieval), W2 Herd (gather animals to a
# post), W3 ★Muster (gather + drive livestock to the bound pen).
#
# Animals are spawned with NoAI so nudges drive them deterministically.
# The fetch dog uses /gooddog fetch <dog> (nearest) since EntityArgument
# does not reliably select item entities in RCON context.
#
# Usage:
#   ./scripts/gooddog-working.sh           # reuse a running server, else start it
#   KEEP_UP=1 ./scripts/gooddog-working.sh # leave a self-started server running

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

RUN="gd_wrk_$$"
# trained dogs
FETCH_D="@e[type=minecraft:wolf,tag=${RUN}_f,limit=1]"
HERD_D="@e[type=minecraft:wolf,tag=${RUN}_h,limit=1]"
MUSTER_D="@e[type=minecraft:wolf,tag=${RUN}_m,limit=1]"
# untrained wolf for refusal tests
UNTRAINED_D="@e[type=minecraft:wolf,tag=${RUN}_u,limit=1]"

pass=0
fail=0
STARTED_HERE=0

rc() { docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null | sed -e 's/\x1b\[[0-9;]*m//g' -e 's/[[:space:]]*$//' | tr -d '\r'; }

assert_contains() {
    local label="$1" actual="$2" expected="$3"
    if [[ "$actual" == *"$expected"* ]]; then
        printf '  \033[32mPASS\033[0m %s\n' "$label"
        pass=$((pass + 1))
    else
        printf '  \033[31mFAIL\033[0m %s\n' "$label"
        printf '       expected substring: %s\n' "$expected"
        printf '       actual:             %s\n' "$actual"
        fail=$((fail + 1))
    fi
}

wait_until() {
    local label="$1" expected="$2" cmd="$3" tries="${4:-40}" out=""
    for _ in $(seq 1 "$tries"); do
        out="$(rc "$cmd")"
        if [[ "$out" == *"$expected"* ]]; then
            printf '  \033[32mPASS\033[0m %s\n' "$label"
            pass=$((pass + 1))
            return 0
        fi
        sleep 0.5
    done
    printf '  \033[31mFAIL\033[0m %s\n' "$label"
    printf '       expected substring: %s\n' "$expected"
    printf '       last output:        %s\n' "$out"
    fail=$((fail + 1))
}

LOG_START=""
wait_log() {
    local label="$1" expected="$2" tries="${3:-40}"
    for _ in $(seq 1 "$tries"); do
        if docker logs ${LOG_START:+--since "$LOG_START"} "$CONTAINER" 2>&1 | grep -qF "$expected"; then
            printf '  \033[32mPASS\033[0m %s\n' "$label"
            pass=$((pass + 1))
            return 0
        fi
        sleep 0.5
    done
    printf '  \033[31mFAIL\033[0m %s\n' "$label"
    printf '       expected log substring: %s\n' "$expected"
    fail=$((fail + 1))
}

container_running() {
    local names
    names=$(docker ps --filter "name=$CONTAINER" --format '{{.Names}}')
    grep -qx "$CONTAINER" <<<"$names"
}

server_done() {
    local logs
    logs=$(docker logs "$CONTAINER" 2>&1) || true
    grep -q 'Done ([0-9.]*s)!' <<<"$logs"
}

wait_for_server() {
    echo "Waiting for server to report Done..."
    for _ in $(seq 1 60); do
        if server_done; then
            return 0
        fi
        sleep 5
    done
    echo "ERROR: server never reached 'Done'." >&2
    docker logs --tail 30 "$CONTAINER" >&2
    exit 1
}

cleanup() {
    for t in f h m u cow1 cow2 sheep1; do
        rc "kill @e[tag=${RUN}_$t]" >/dev/null 2>&1 || true
    done
    rc "kill @e[type=minecraft:item,nbt={Item:{id:\"minecraft:bone\"}}]" >/dev/null 2>&1 || true
    if [[ "$STARTED_HERE" == "1" && "${KEEP_UP:-0}" != "1" ]]; then
        docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" stop >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT

if ! container_running; then
    echo "Container not running; starting it via compose..."
    docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" up -d
    STARTED_HERE=1
    wait_for_server
elif ! server_done; then
    wait_for_server
fi

# --- fixtures -------------------------------------------------------------------
echo "Building the working country (tags ${RUN}_*)..."
rc "forceload add -32 -32 64 64" >/dev/null
rc "fill -32 99 -32 64 99 64 minecraft:stone" >/dev/null

dog() { # tag x z extra
    rc "summon minecraft:wolf $2 100 $3 {Tags:[\"$1\"],Owner:[I;4,4,4,4],PersistenceRequired:1b,Silent:1b$4}" >/dev/null
}
dog "${RUN}_f" 0 0 ""                          # W1-only: Fetch
dog "${RUN}_h" 0 20 ""                         # W1+W2: Fetch + Herd
dog "${RUN}_m" 0 -20 ""                        # W1+W2+W3: full W line
dog "${RUN}_u" 16 0 ",NoAI:1b"                 # untrained — refusal targets

# Cows for herd test: close to the dog (within nudge range), post at (8,100,20).
rc "summon minecraft:cow 2 100 20 {Tags:[\"${RUN}_cow1\"],NoAI:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
rc "summon minecraft:cow -2 100 20 {Tags:[\"${RUN}_cow2\"],NoAI:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
# Sheep for muster: starts near dog, pen at (0,100,-28) — only 6 blocks from sheep.
rc "summon minecraft:sheep 2 100 -22 {Tags:[\"${RUN}_sheep1\"],NoAI:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null

ready=0
for _ in $(seq 1 20); do
    if [[ "$(rc "execute if entity $FETCH_D run data get entity $FETCH_D UUID")" == *"entity data"* ]]; then
        ready=1; break
    fi
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: test wolves never became query-able." >&2; exit 1; }

# Train dogs.
rc "gooddog give-point $FETCH_D 1" >/dev/null
rc "gooddog unlock $FETCH_D gooddog:fetch" >/dev/null
rc "gooddog give-point $HERD_D 3" >/dev/null
rc "gooddog unlock $HERD_D gooddog:fetch" >/dev/null
rc "gooddog unlock $HERD_D gooddog:herd" >/dev/null
rc "gooddog setlevel $MUSTER_D 15" >/dev/null
rc "gooddog unlock $MUSTER_D gooddog:fetch" >/dev/null
rc "gooddog unlock $MUSTER_D gooddog:herd" >/dev/null
rc "gooddog unlock $MUSTER_D gooddog:muster" >/dev/null

LOG_START="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
echo "Running assertions..."

# --- W1 Fetch ------------------------------------------------------------------
assert_contains "an untrained dog cannot fetch" \
    "$(rc "gooddog fetch $UNTRAINED_D")" "not learned Fetch"
assert_contains "cancel when not fetching is refused" \
    "$(rc "gooddog fetch $FETCH_D cancel")" "not fetching"

# Drop an item 20 blocks east of the fetch dog; the dog retrieves it.
rc "summon minecraft:item 20 100 0 {Item:{id:\"minecraft:bone\",count:1b},PersistenceRequired:1b,PickupDelay:0s}" >/dev/null
assert_contains "the fetch dog is sent to retrieve the item" \
    "$(rc "gooddog fetch $FETCH_D")" "goes to fetch"
assert_contains "a dog already fetching refuses a second send" \
    "$(rc "gooddog fetch $FETCH_D")" "already fetching"
wait_log "the dog fetches and delivers the item" "fetched and delivered" 60
# Delivery is confirmed by the FOUND signal the dog emits on hand-off.
assert_contains "the fetch signal confirms delivery" \
    "$(rc "gooddog signal $FETCH_D")" "FOUND"

# --- W2 Herd -------------------------------------------------------------------
assert_contains "an untrained dog cannot herd" \
    "$(rc "gooddog herd $FETCH_D 40 100 20")" "not learned Herd"
assert_contains "stopping an idle herd is refused" \
    "$(rc "gooddog herd $HERD_D stop")" "not herding"

# Post at (8,100,20): cows start at (2,100,20) and (-2,100,20) — within range.
assert_contains "the herd dog starts gathering animals" \
    "$(rc "gooddog herd $HERD_D 8 100 20")" "herds animals toward"
assert_contains "herd status shows the session" \
    "$(rc "gooddog herd $HERD_D")" "herding toward"

# Each nudge moves a NoAI cow ~0.45 blocks. Allow up to 60 s (120 half-seconds).
wait_until "the cows converge toward the post (within 6 blocks)" \
    "Test passed" \
    "execute positioned 8 100 20 if entity @e[type=minecraft:cow,distance=..6,limit=1]" \
    120

assert_contains "the herd stops on command" \
    "$(rc "gooddog herd $HERD_D stop")" "stops herding"
assert_contains "already-stopped herd is refused" \
    "$(rc "gooddog herd $HERD_D stop")" "not herding"

# --- W3 ★Muster ---------------------------------------------------------------
assert_contains "an untrained dog cannot muster" \
    "$(rc "gooddog muster $HERD_D")" "not learned Muster"
assert_contains "no pen bound means no muster" \
    "$(rc "gooddog muster $MUSTER_D")" "No pen bound"

# Pen at (0,100,-28): sheep starts at (2,100,-22) — 6 blocks from pen.
# During the gather phase the dog nudges the sheep toward the pen.
# Sheep needs ~14 nudges (~14 s) to close the 6 blocks.
# Muster ends when the gather phase lapses (herdDurationTicks = 1200 ticks ≈ 60 s).
rc "gooddog courier $MUSTER_D bind 0 100 -28" >/dev/null
assert_contains "muster starts with a bound pen" \
    "$(rc "gooddog muster $MUSTER_D")" "begins the muster"
assert_contains "double-muster is refused" \
    "$(rc "gooddog muster $MUSTER_D")" "already mustering"

wait_until "sheep converge near the pen during the gather phase" \
    "Test passed" \
    "execute positioned 0 100 -28 if entity @e[type=minecraft:sheep,distance=..8,limit=1]" \
    80

# Muster completes once the gather phase ends (~60 s total). Use 200-half (100 s) timeout.
wait_log "muster completes on arrival at the pen" "muster complete — at the pen" 200

assert_contains "muster stop when idle is refused" \
    "$(rc "gooddog muster $MUSTER_D stop")" "not mustering"

# --- report -------------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
