#!/usr/bin/env bash
#
# gooddog-lead.sh — in-game test for the shared Lead behavior (DOG_MOD_SPEC
# §5, Phase 4 step 4): the trot-ahead guide built once and invoked by both
# Courier delivery and ★Lead Home.
#
# Proves over RCON: the dog trots ahead toward the waypoint, waits when the
# follower lags, resumes when they close back in, and completes when the
# follower reaches the waypoint. The guide dog keeps its AI (it must
# actually pathfind); the follower is an armor stand the test teleports to
# simulate following/lagging.
#
# Usage:
#   ./scripts/gooddog-lead.sh           # reuse a running server, else start it
#   KEEP_UP=1 ./scripts/gooddog-lead.sh # leave a self-started server running

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

RUN="gd_lead_$$"
DOG="@e[type=minecraft:wolf,tag=${RUN}_d,limit=1]"
FOLLOWER="@e[type=minecraft:armor_stand,tag=${RUN}_f,limit=1]"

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

# wait_until <label> <expected-substring> <command...> — polls up to ~15s.
wait_until() {
    local label="$1" expected="$2" cmd="$3" out=""
    for _ in $(seq 1 30); do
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
    rc "kill @e[tag=${RUN}_d]" >/dev/null 2>&1 || true
    rc "kill @e[tag=${RUN}_f]" >/dev/null 2>&1 || true
    rc "forceload remove all" >/dev/null 2>&1 || true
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
echo "Building the trail (tags ${RUN}_*)..."
rc "forceload add -16 -16 48 16" >/dev/null
rc "fill -16 99 -16 48 99 16 minecraft:stone" >/dev/null
# The guide dog needs AI to pathfind; walls aren't needed on a flat run.
rc "summon minecraft:wolf 0 100 0 {Tags:[\"${RUN}_d\"],Owner:[I;6,6,6,6],CustomName:'{\"text\":\"Guide\"}',PersistenceRequired:1b,Silent:1b}" >/dev/null
rc "summon minecraft:armor_stand 2 100 0 {Tags:[\"${RUN}_f\"],CustomName:'{\"text\":\"Lost\"}',NoGravity:1b}" >/dev/null

ready=0
for _ in $(seq 1 20); do
    if [[ "$(rc "execute if entity $DOG run data get entity $DOG UUID")" == *"entity data"* ]]; then
        ready=1
        break
    fi
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: test wolf never became query-able." >&2; exit 1; }

echo "Running assertions..."

assert_contains "an idle dog is not leading" \
    "$(rc "gooddog lead $DOG")" "not leading"

assert_contains "the guide starts on command" \
    "$(rc "gooddog lead $DOG $FOLLOWER 40 100 0")" "leads Lost to (40, 100, 0)"

assert_contains "status shows the trot-ahead" \
    "$(rc "gooddog lead $DOG")" "leading Lost to (40, 100, 0)"

# The follower stays put, so the gap opens past leadLagDistance (10) and the
# dog stops to wait, looking back.
wait_until "the dog waits when the follower lags" \
    "waiting for them" "gooddog lead $DOG"

# Bring the follower back within leadResumeDistance (6) of the dog — it trots on.
dog_x="$(rc "data get entity $DOG Pos[0]" | grep -oE '[-0-9]+\.[0-9]+' | head -1 | cut -d. -f1)"
rc "tp $FOLLOWER ${dog_x:-12} 100 0" >/dev/null
wait_until "the dog trots on when the follower closes in" \
    "trotting ahead" "gooddog lead $DOG"

# Walk the follower to the waypoint: the guide completes when *they* arrive.
rc "tp $FOLLOWER 40 100 0" >/dev/null
wait_until "the guide completes when the follower reaches the waypoint" \
    "not leading" "gooddog lead $DOG"

logs="$(docker logs --tail 300 "$CONTAINER" 2>&1)"
assert_contains "the wait was logged" "$logs" "Guide waits for Lost"
assert_contains "the resume was logged" "$logs" "Guide trots on ahead of Lost"
assert_contains "the arrival was logged" "$logs" "Guide led Lost to the waypoint"

# Stop on command.
rc "gooddog lead $DOG $FOLLOWER 40 100 0" >/dev/null
assert_contains "a guide can be stopped on command" \
    "$(rc "gooddog lead $DOG stop")" "stopped leading"
assert_contains "stopping an idle dog is refused" \
    "$(rc "gooddog lead $DOG stop")" "not leading anyone"

# --- report -----------------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
