#!/usr/bin/env bash
#
# gooddog-ritual.sh — RCON assertions for the Ritual layer (Phase 4 step 7):
# first-job server announcement, retraining keepsake drop, and ★Pack Howl.
#
# Tests are designed to run fast: Take Hold fires a first-job announcement
# instantly (no travel/timer), retrainNow skips the overnight ceremony,
# and Pack Howl is triggered by command with pre-staged ★ dogs + a zombie.
#
# Usage:
#   ./scripts/gooddog-ritual.sh           # reuse a running server, else start it
#   KEEP_UP=1 ./scripts/gooddog-ritual.sh # leave a self-started server running

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

RUN="gd_rit_$$"
# Unique owner for each run avoids Pack Howl cooldown carrying across runs.
# The four ints form the UUID; we embed the PID in the last field for uniqueness.
HOWL_OWN="7,7,7,$$"
# G-career dog: Take Hold for first-job + keepsake test
HOLD_D="@e[type=minecraft:wolf,tag=${RUN}_hold,limit=1]"
# Two ★ dogs for Pack Howl (dogs A and B) — owned by the run-unique UUID
HOWL_A="@e[type=minecraft:wolf,tag=${RUN}_ha,limit=1]"
HOWL_B="@e[type=minecraft:wolf,tag=${RUN}_hb,limit=1]"
# Untrained wolf for howl-refusal test
PLAIN_D="@e[type=minecraft:wolf,tag=${RUN}_plain,limit=1]"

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
    for t in hold ha hb plain; do
        rc "kill @e[tag=${RUN}_$t]" >/dev/null 2>&1 || true
    done
    rc "kill @e[type=minecraft:zombie,tag=${RUN}_z]" >/dev/null 2>&1 || true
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
echo "Building the ritual arena (tags ${RUN}_*)..."
rc "forceload add -32 -32 32 32" >/dev/null
rc "fill -32 99 -32 32 99 32 minecraft:stone" >/dev/null

dog() { # tag x z extra
    rc "summon minecraft:wolf $2 100 $3 {Tags:[\"$1\"],Owner:[I;4,4,4,4],PersistenceRequired:1b,Silent:1b$4}" >/dev/null
}
dog "${RUN}_hold"  0   0  ""
# Howl dogs use a run-unique owner so each run starts with a fresh howl cooldown.
rc "summon minecraft:wolf 8 100 0 {Tags:[\"${RUN}_ha\"],Owner:[I;${HOWL_OWN}],PersistenceRequired:1b,Silent:1b}" >/dev/null
rc "summon minecraft:wolf 10 100 0 {Tags:[\"${RUN}_hb\"],Owner:[I;${HOWL_OWN}],PersistenceRequired:1b,Silent:1b}" >/dev/null
dog "${RUN}_plain" -8  0  ""      # untrained, for refusal tests

# Zombie near the howl pack (NoAI so it stays put and can't hurt dogs).
rc "summon minecraft:zombie 9 100 3 {Tags:[\"${RUN}_z\"],NoAI:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null

ready=0
for _ in $(seq 1 20); do
    if [[ "$(rc "execute if entity $HOLD_D run data get entity $HOLD_D UUID")" == *"entity data"* ]]; then
        ready=1; break
    fi
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: test wolves never became query-able." >&2; exit 1; }

# Train dogs.
rc "gooddog setlevel $HOLD_D 15" >/dev/null
rc "gooddog unlock $HOLD_D gooddog:alert" >/dev/null
rc "gooddog unlock $HOLD_D gooddog:intercept" >/dev/null
rc "gooddog unlock $HOLD_D gooddog:take_hold" >/dev/null
rc "gooddog bond $HOLD_D" >/dev/null
rc "gooddog call $HOLD_D" >/dev/null

rc "gooddog setlevel $HOWL_A 15" >/dev/null
rc "gooddog unlock $HOWL_A gooddog:alert" >/dev/null
rc "gooddog unlock $HOWL_A gooddog:intercept" >/dev/null
rc "gooddog unlock $HOWL_A gooddog:take_hold" >/dev/null
rc "gooddog bond $HOWL_A" >/dev/null
rc "gooddog call $HOWL_A" >/dev/null

rc "gooddog setlevel $HOWL_B 15" >/dev/null
rc "gooddog unlock $HOWL_B gooddog:alert" >/dev/null
rc "gooddog unlock $HOWL_B gooddog:intercept" >/dev/null
rc "gooddog unlock $HOWL_B gooddog:take_hold" >/dev/null
rc "gooddog bond $HOWL_B" >/dev/null
rc "gooddog call $HOWL_B" >/dev/null

LOG_START="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
echo "Running assertions..."

# --- Ritual R1: First-job announcement ----------------------------------------
# Take Hold fires instantly — the G ★ job completes the moment start() returns.
# The zombie is NoAI so it cannot fight back.
assert_contains "the hold dog can pin the zombie" \
    "$(rc "gooddog hold $HOLD_D @e[type=minecraft:zombie,tag=${RUN}_z,limit=1]")" "takes hold"
wait_log "first-job announcement fires in the log" "ritual: ★" 10
rc "gooddog release $HOLD_D" >/dev/null 2>&1 || true

# The announcement does NOT fire again for the same dog. `docker logs --since`
# has 1-second granularity, so LOG_SECOND must be captured a full wall-clock
# second AFTER the first announcement (which lands sub-second earlier) and
# BEFORE the second hold — otherwise --since re-reads the first line and
# false-fails a working per-dog dedup.
sleep 1.5
LOG_SECOND="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
rc "gooddog hold $HOLD_D @e[type=minecraft:zombie,tag=${RUN}_z,limit=1]" >/dev/null
sleep 0.5
rc "gooddog release $HOLD_D" >/dev/null 2>&1 || true
sleep 0.5
# No second "ritual:" line after LOG_SECOND (only one announcement per dog per session).
if docker logs --since "$LOG_SECOND" "$CONTAINER" 2>&1 | grep -qF "ritual: ★"; then
    printf '  \033[31mFAIL\033[0m first-job announcement fires twice for the same dog\n'
    fail=$((fail + 1))
else
    printf '  \033[32mPASS\033[0m first-job announcement fires exactly once per dog\n'
    pass=$((pass + 1))
fi

# --- Ritual R2: Retraining keepsake drop ---------------------------------------
# retireNow uses retrain now path: captures collar while career skills are still
# set, calls SkillTree.retrain, then drops the collar at the dog's feet.
assert_contains "retrain now returns the retired career" \
    "$(rc "gooddog retrain $HOLD_D now")" "retired its patrol career"
wait_log "keepsake collar drop is logged" "collar tag dropped" 10

# --- Ritual R3: Pack Howl validation ------------------------------------------
# Untrained wolf (no ★ skill) is refused.
assert_contains "untrained wolf cannot howl" \
    "$(rc "gooddog howl $PLAIN_D")" "no story-tier skill"

# A ★ dog alone in its owner's party is refused (no pack mate).
# HOWL_A and HOWL_B are both owned by [4,4,4,4] and in party, but plain_D is
# not owned by the same player — test single-dog case by using a freshly-bonded
# dog that owns itself without a mate.
# Use HOLD_D (now without a career, but still has Take Hold) alone test:
# HOLD_D is bonded + in-party but owned by [4,4,4,4] alongside howl_A/B.
# Instead test via a temporary dog with unique owner.
TMP_OWN_D="@e[type=minecraft:wolf,tag=${RUN}_tmp,limit=1]"
rc "summon minecraft:wolf -12 100 0 {Tags:[\"${RUN}_tmp\"],Owner:[I;9,9,9,9],PersistenceRequired:1b,Silent:1b}" >/dev/null
sleep 0.3
rc "gooddog setlevel $TMP_OWN_D 15" >/dev/null
rc "gooddog unlock $TMP_OWN_D gooddog:alert" >/dev/null
rc "gooddog unlock $TMP_OWN_D gooddog:intercept" >/dev/null
rc "gooddog unlock $TMP_OWN_D gooddog:take_hold" >/dev/null
rc "gooddog bond $TMP_OWN_D" >/dev/null
rc "gooddog call $TMP_OWN_D" >/dev/null
assert_contains "a lone ★ dog cannot howl" \
    "$(rc "gooddog howl $TMP_OWN_D")" "2+ ★ dogs"
rc "kill $TMP_OWN_D" >/dev/null 2>&1 || true

# HOWL_A and HOWL_B are both owned by [4,4,4,4], both in party, both have TAKE_HOLD.
# Pack Howl from HOWL_A should succeed and scatter the zombie.
assert_contains "pack howl succeeds with 2+ ★ dogs" \
    "$(rc "gooddog howl $HOWL_A")" "howls — the pack scatters"
wait_log "pack howl fires in the log" "pack howl:" 10
assert_contains "howl signal is emitted on the leading dog" \
    "$(rc "gooddog signal $HOWL_A")" "HOWL"

# Immediate second howl is on cooldown.
assert_contains "pack howl is on cooldown" \
    "$(rc "gooddog howl $HOWL_A")" "on cooldown"

# --- report -------------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
