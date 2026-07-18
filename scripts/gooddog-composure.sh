#!/usr/bin/env bash
#
# gooddog-composure.sh — RCON coverage for the Composure ladder (DOG_MOD_SPEC §4).
# Uses /gooddog setlevel + /gooddog composure to assert the cumulative band
# goal-set attaches and detaches at the level boundaries 1/4/7/10/13, and that
# only bonded (trained) dogs earn composure. The band goals are inert markers
# (canUse=false) attached at priority 20, so they can never fight vanilla's
# follow/sit slots — verify the server log stays clean.
#
#   ./scripts/gooddog-composure.sh
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

TAG="gd_comp_$$"
DOG="@e[type=minecraft:wolf,tag=${TAG},limit=1]"

pass=0
fail=0
STARTED_HERE=0

rc() { docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null | sed -e 's/\x1b\[[0-9;]*m//g' -e 's/[[:space:]]*$//' | tr -d '\r'; }

assert_contains() {
    local label="$1" actual="$2" expected="$3"
    if [[ "$actual" == *"$expected"* ]]; then
        printf '  \033[32mPASS\033[0m %s\n' "$label"; pass=$((pass + 1))
    else
        printf '  \033[31mFAIL\033[0m %s\n' "$label"
        printf '       expected substring: %s\n' "$expected"
        printf '       actual:             %s\n' "$actual"
        fail=$((fail + 1))
    fi
}

container_running() {
    local names; names=$(docker ps --filter "name=$CONTAINER" --format '{{.Names}}')
    grep -qx "$CONTAINER" <<<"$names"
}
server_done() {
    local logs; logs=$(docker logs "$CONTAINER" 2>&1) || true
    grep -q 'Done ([0-9.]*s)!' <<<"$logs"
}
wait_for_server() {
    echo "Waiting for server to report Done..."
    for _ in $(seq 1 60); do server_done && return 0; sleep 5; done
    echo "ERROR: server never reached 'Done'." >&2; exit 1
}

cleanup() {
    rc "kill @e[tag=${TAG}]" >/dev/null 2>&1 || true
    rc "forceload remove 90 90" >/dev/null 2>&1 || true
    if [[ "$STARTED_HERE" == "1" && "${KEEP_UP:-0}" != "1" ]]; then
        docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" stop >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT

if ! container_running; then
    docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" up -d; STARTED_HERE=1; wait_for_server
elif ! server_done; then wait_for_server; fi

echo "Summoning a bonded dog (tag=${TAG})..."
rc "forceload add 90 90" >/dev/null
rc "summon minecraft:wolf 90 100 90 {Tags:[\"${TAG}\"],Owner:[I;4,4,4,4],NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
ready=0
for _ in $(seq 1 20); do
    [[ "$(rc "execute if entity $DOG run data get entity $DOG UUID")" == *"entity data"* ]] && { ready=1; break; }
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: dog never became query-able." >&2; exit 1; }

echo "Running assertions..."
rc "gooddog bond $DOG" >/dev/null

# --- bands attach cumulatively as the dog climbs ---------------------------
rc "gooddog setlevel $DOG 3" >/dev/null
assert_contains "levels 1-3 attach Manners only" \
    "$(rc "gooddog composure $DOG")" "band MANNERS (level 3), goals attached: [MANNERS]"

rc "gooddog setlevel $DOG 4" >/dev/null
assert_contains "level 4 adds Heel on top of Manners" \
    "$(rc "gooddog composure $DOG")" "band HEEL (level 4), goals attached: [MANNERS, HEEL]"

rc "gooddog setlevel $DOG 7" >/dev/null
assert_contains "level 7 adds Sense" \
    "$(rc "gooddog composure $DOG")" "band SENSE (level 7), goals attached: [MANNERS, HEEL, SENSE]"

rc "gooddog setlevel $DOG 10" >/dev/null
assert_contains "level 10 adds Poise" \
    "$(rc "gooddog composure $DOG")" "goals attached: [MANNERS, HEEL, SENSE, POISE]"

rc "gooddog setlevel $DOG 15" >/dev/null
assert_contains "a maxed dog holds all five bands" \
    "$(rc "gooddog composure $DOG")" "band BONDED (level 15), goals attached: [MANNERS, HEEL, SENSE, POISE, BONDED]"

# --- bands detach when the level drops below the boundary ------------------
rc "gooddog setlevel $DOG 2" >/dev/null
assert_contains "dropping to level 2 detaches every band above Manners" \
    "$(rc "gooddog composure $DOG")" "band MANNERS (level 2), goals attached: [MANNERS]"

rc "gooddog setlevel $DOG 0" >/dev/null
assert_contains "a level-0 dog has no composure goals" \
    "$(rc "gooddog composure $DOG")" "band NONE (level 0), goals attached: []"

# --- only bonded dogs earn composure ---------------------------------------
rc "gooddog setlevel $DOG 8" >/dev/null
assert_contains "a bonded level-8 dog has Sense-band goals" \
    "$(rc "gooddog composure $DOG")" "goals attached: [MANNERS, HEEL, SENSE]"
rc "gooddog unbond $DOG" >/dev/null   # re-sync drops composure for a plain wolf
assert_contains "unbonding strips composure even though the level is unchanged" \
    "$(rc "gooddog composure $DOG")" "band SENSE (level 8), goals attached: []"

echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
