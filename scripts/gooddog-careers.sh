#!/usr/bin/env bash
#
# gooddog-careers.sh — in-game test for the Phase 4 careers slate plumbing
# (DOG_MOD_SPEC §5, locked 2026-07-07).
#
# Proves over RCON: the §5 points curve (a finished life grants exactly the
# full-life spend), one-career-per-dog (career declared at the first 2pt buy,
# other lines' jobs/stories refused), cross-line 1pt commands, and the
# retraining ceremony split (career points refunded, commands persist) via
# both the night-at-home path and the debug force path.
#
# Usage:
#   ./scripts/gooddog-careers.sh           # reuse a running server, else start it
#   KEEP_UP=1 ./scripts/gooddog-careers.sh # leave a self-started server running
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

# Unique per run so concurrent/re-run invocations never collide on entities.
T1="gd_car1_$$"; T2="gd_car2_$$"; T3="gd_car3_$$"
D1="@e[type=minecraft:wolf,tag=${T1},limit=1]"
D2="@e[type=minecraft:wolf,tag=${T2},limit=1]"
D3="@e[type=minecraft:wolf,tag=${T3},limit=1]"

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

assert_absent() {
    local label="$1" actual="$2" needle="$3"
    if [[ "$actual" != *"$needle"* ]]; then
        printf '  \033[32mPASS\033[0m %s\n' "$label"
        pass=$((pass + 1))
    else
        printf '  \033[31mFAIL\033[0m %s\n' "$label"
        printf '       must not contain: %s\n' "$needle"
        printf '       actual:           %s\n' "$actual"
        fail=$((fail + 1))
    fi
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
    rc "kill @e[tag=${T1}]" >/dev/null 2>&1 || true
    rc "kill @e[tag=${T2}]" >/dev/null 2>&1 || true
    rc "kill @e[tag=${T3}]" >/dev/null 2>&1 || true
    rc "forceload remove 0 0" >/dev/null 2>&1 || true
    if [[ "$STARTED_HERE" == "1" && "${KEEP_UP:-0}" != "1" ]]; then
        docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" stop >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT

# --- ensure a server is up -------------------------------------------------
if ! container_running; then
    echo "Container not running; starting it via compose..."
    docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" up -d
    STARTED_HERE=1
    wait_for_server
elif ! server_done; then
    wait_for_server
fi

# --- fixtures ---------------------------------------------------------------
echo "Setting up test dogs..."
rc "forceload add 0 0" >/dev/null
for spec in "${T1}:0" "${T2}:2" "${T3}:4"; do
    tag="${spec%%:*}"; z="${spec##*:}"
    rc "summon minecraft:wolf 0 100 $z {Tags:[\"${tag}\"],Owner:[I;9,9,9,9],NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
done

ready=0
for _ in $(seq 1 20); do
    if [[ "$(rc "execute if entity $D3 run data get entity $D3 UUID")" == *"entity data"* ]]; then
        ready=1
        break
    fi
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: test wolves never became query-able." >&2; exit 1; }

echo "Running assertions..."

# --- the points curve: a full life grants exactly the slate spend -----------
rc "gooddog setlevel $D1 15" >/dev/null
assert_contains "a max-level life grants exactly 9 points (§5 point math)" \
    "$(rc "gooddog info $D1")" "9 point(s)"

# --- a finished dog: career (1+2+4) + the other two commands = all 9 --------
rc "gooddog unlock $D1 gooddog:alert" >/dev/null    # cross-line command (G)
rc "gooddog unlock $D1 gooddog:scout" >/dev/null    # cross-line command (C)
rc "gooddog unlock $D1 gooddog:fetch" >/dev/null    # own-line command (W)
assert_contains "commands from all three lines coexist on one dog" \
    "$(rc "gooddog info $D1")" "career=none"

assert_contains "the first 2pt job buy declares the career" \
    "$(rc "gooddog unlock $D1 gooddog:herd" >/dev/null; rc "gooddog info $D1")" \
    "career=working"

assert_contains "the 4pt story unlocks inside the declared career" \
    "$(rc "gooddog unlock $D1 gooddog:muster")" "Unlocked gooddog:muster"

finished="$(rc "gooddog info $D1")"
assert_contains "a finished dog has spent every point (nothing wasted)" \
    "$finished" "0 point(s)"

# --- one career per dog: the other lines' jobs/stories are refused ----------
assert_contains "a second line's 2pt job is refused (career lock)" \
    "$(rc "gooddog unlock $D1 gooddog:intercept")" "Career locked"

assert_contains "a second line's 4pt story is refused before its prereq" \
    "$(rc "gooddog unlock $D1 gooddog:lead_home")" "Missing prerequisite"

# --- D2: patrol career, then the debug force-retrain path -------------------
rc "gooddog setlevel $D2 15" >/dev/null
rc "gooddog unlock $D2 gooddog:alert" >/dev/null
rc "gooddog unlock $D2 gooddog:intercept" >/dev/null
rc "gooddog unlock $D2 gooddog:take_hold" >/dev/null
rc "gooddog unlock $D2 gooddog:fetch" >/dev/null
rc "gooddog unlock $D2 gooddog:scout" >/dev/null
assert_contains "sanity: D2 is a finished patrol dog" \
    "$(rc "gooddog info $D2")" "career=patrol"

assert_contains "cross-line jobs stay refused for the patrol dog" \
    "$(rc "gooddog unlock $D2 gooddog:courier")" "Career locked"

retrain_out="$(rc "gooddog retrain $D2 now")"
assert_contains "force retrain retires the career" "$retrain_out" "retired its patrol career"
d2_after="$(rc "gooddog info $D2")"
assert_contains "retrain refunds exactly the career (2+4) points" "$d2_after" "6 point(s)"
assert_contains "retrain clears the career" "$d2_after" "career=none"
assert_contains "learned commands persist through retraining (alert)" "$d2_after" "gooddog:alert"
assert_contains "learned commands persist through retraining (fetch)" "$d2_after" "gooddog:fetch"
assert_absent "the old job is forgotten" "$d2_after" "gooddog:intercept"
assert_absent "the old story is forgotten" "$d2_after" "gooddog:take_hold"

assert_contains "a retrained dog can declare a new career" \
    "$(rc "gooddog unlock $D2 gooddog:courier" >/dev/null; rc "gooddog info $D2")" \
    "career=trail"

# --- the retraining ceremony: biscuit + one night at home --------------------
# D1 (career=working) goes home bonded, requests retraining, and completes it
# only after a day rollover. The /gooddog retrain request is the same validated
# path the Retraining Biscuit item drives.
rc "gooddog bond $D1" >/dev/null
rc "gooddog home $D1" >/dev/null
assert_contains "retrain with no career is refused" \
    "$(rc "gooddog retrain $D3")" "no career to retrain"

assert_contains "retrain request is acknowledged" \
    "$(rc "gooddog retrain $D1")" "will retrain after a night at home"
assert_contains "a pending retraining shows on info" \
    "$(rc "gooddog info $D1")" "(retraining)"
assert_contains "a second request while pending is refused" \
    "$(rc "gooddog retrain $D1")" "already retraining"
assert_contains "the career holds until the night passes" \
    "$(rc "gooddog info $D1")" "career=working"

echo "Advancing one day for the night at home..."
rc "time add 24000" >/dev/null
sleep 7   # completion ticker runs every 100 ticks

d1_after="$(rc "gooddog info $D1")"
assert_contains "the night at home completes the retraining" "$d1_after" "career=none"
assert_contains "career points came back" "$d1_after" "6 point(s)"
assert_contains "commands persisted through the ceremony" "$d1_after" "gooddog:scout"
assert_absent "pending flag cleared after completion" "$d1_after" "(retraining)"
assert_absent "the story did not survive the ceremony" "$d1_after" "gooddog:muster"

# --- report ------------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
