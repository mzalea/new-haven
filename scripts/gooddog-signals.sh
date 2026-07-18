#!/usr/bin/env bash
#
# gooddog-signals.sh — in-game test for the bark + posture framework
# (DOG_MOD_SPEC §5, Phase 4 step 2).
#
# The framework is the mod's one legibility language: postures = threats,
# barks = status, never a third channel. This drives `/gooddog signal` over
# RCON to fire every signal on demand and asserts the emitter reports the
# right enum + channel, the last-signal query tracks it, and the server log
# carries the enum-per-stimulus trace the line behaviors (G/C) will rely on.
#
# Usage:
#   ./scripts/gooddog-signals.sh           # reuse a running server, else start it
#   KEEP_UP=1 ./scripts/gooddog-signals.sh # leave a self-started server running
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

TAG="gd_sig_$$"
DOG="@e[type=minecraft:wolf,tag=${TAG},limit=1]"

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
    rc "kill @e[tag=${TAG}]" >/dev/null 2>&1 || true
    rc "forceload remove 0 0" >/dev/null 2>&1 || true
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

# --- fixtures ----------------------------------------------------------------
echo "Setting up test dog (tag=${TAG})..."
rc "forceload add 0 0" >/dev/null
rc "summon minecraft:wolf 0 100 0 {Tags:[\"${TAG}\"],Owner:[I;5,5,5,5],CustomName:'{\"text\":\"Sig\"}',NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null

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

assert_contains "a quiet dog reports no last signal" \
    "$(rc "gooddog signal $DOG")" "last signal: none"

# --- postures = threats -------------------------------------------------------
assert_contains "creeper-class posture fires with its pose key" \
    "$(rc "gooddog signal $DOG threat_sneak")" "THREAT_SNEAK (POSTURE, pose crouch)"

assert_contains "ranged posture fires with its pose key" \
    "$(rc "gooddog signal $DOG threat_ranged")" "THREAT_RANGED (POSTURE, pose stiff)"

assert_contains "group posture fires with its pose key" \
    "$(rc "gooddog signal $DOG threat_group")" "THREAT_GROUP (POSTURE, pose forward)"

# --- barks = status -----------------------------------------------------------
assert_contains "'something here' bark fires" \
    "$(rc "gooddog signal $DOG found")" "FOUND (BARK)"

assert_contains "'can't path' whine fires" \
    "$(rc "gooddog signal $DOG cannot_path")" "CANNOT_PATH (BARK)"

assert_contains "courier arrival bark fires" \
    "$(rc "gooddog signal $DOG arrival")" "ARRIVAL (BARK)"

# --- last-signal tracking + log trace ------------------------------------------
assert_contains "last-signal query tracks the most recent emit" \
    "$(rc "gooddog signal $DOG")" "last signal: ARRIVAL (BARK)"

assert_contains "there is no third channel to invent" \
    "$(rc "gooddog signal $DOG not_a_signal")" "Unknown signal"

logs="$(docker logs --tail 200 "$CONTAINER" 2>&1)"
assert_contains "log carries the enum-per-stimulus trace (posture)" \
    "$logs" "Sig signal THREAT_SNEAK (POSTURE) stimulus=debug"
assert_contains "log carries the enum-per-stimulus trace (bark)" \
    "$logs" "Sig signal FOUND (BARK) stimulus=debug"

# --- report --------------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
