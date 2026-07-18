#!/usr/bin/env bash
#
# gooddog-pack.sh — RCON coverage for the Phase 3 pack roster (DOG_MOD_SPEC §6).
#
# Drives /gooddog bond|unbond|call|home|earn against the throwaway test server
# (archive/compose.gooddog-test.yml, port 25800) and asserts the party cap, the bond
# act, swap-keeps-training, and the party-only XP gate. Four same-owner dogs are
# summoned so the default cap of 3 can actually be hit.
#
#   ./scripts/gooddog-pack.sh
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

# Four dogs sharing one owner UUID, plus tags to address each individually.
OWNER='Owner:[I;9,9,9,9]'
TAG="gd_pack_$$"
d() { echo "@e[type=minecraft:wolf,tag=${TAG}_$1,limit=1]"; }
D1=$(d 1); D2=$(d 2); D3=$(d 3); D4=$(d 4)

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
        server_done && return 0
        sleep 5
    done
    echo "ERROR: server never reached 'Done'." >&2
    docker logs --tail 30 "$CONTAINER" >&2
    exit 1
}

cleanup() {
    rc "kill @e[type=minecraft:wolf,tag=${TAG}_1]" >/dev/null 2>&1 || true
    rc "kill @e[type=minecraft:wolf,tag=${TAG}_2]" >/dev/null 2>&1 || true
    rc "kill @e[type=minecraft:wolf,tag=${TAG}_3]" >/dev/null 2>&1 || true
    rc "kill @e[type=minecraft:wolf,tag=${TAG}_4]" >/dev/null 2>&1 || true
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

echo "Summoning four owned dogs (tag prefix=${TAG})..."
rc "forceload add 0 0" >/dev/null
# Clear any dogs left in this chunk under our owner UUID by an interrupted run,
# so a stale party doesn't inflate the cap count.
rc "kill @e[type=minecraft:wolf,nbt={Owner:[I;9,9,9,9]}]" >/dev/null 2>&1 || true
for n in 1 2 3 4; do
    rc "summon minecraft:wolf $n 100 0 {Tags:[\"${TAG}_$n\"],${OWNER},NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
done

ready=0
for _ in $(seq 1 20); do
    if [[ "$(rc "execute if entity $D4 run data get entity $D4 UUID")" == *"entity data"* ]]; then
        ready=1; break
    fi
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: dogs never became query-able." >&2; exit 1; }

echo "Running assertions..."

# --- bond act (tame != bond) ----------------------------------------------
assert_contains "fresh tamed dog is not bonded" \
    "$(rc "gooddog info $D1")" "bonded=false party=false"

assert_contains "a home/unbonded dog earns no XP (party gate)" \
    "$(rc "gooddog earn $D1 50")" "earned nothing"

assert_contains "unbonded dog stays at level 0 after the blocked earn" \
    "$(rc "gooddog info $D1")" "level 0 (0/25 XP)"

# --- bond fills the party up to the cap (3) --------------------------------
assert_contains "bond D1 joins the party" \
    "$(rc "gooddog bond $D1")" "added to the party"
assert_contains "bond D2 joins the party" \
    "$(rc "gooddog bond $D2")" "added to the party"
assert_contains "bond D3 joins the party" \
    "$(rc "gooddog bond $D3")" "added to the party"

assert_contains "bonded party dog reports bonded=true party=true" \
    "$(rc "gooddog info $D1")" "bonded=true party=true"

assert_contains "bond records a home position" \
    "$(rc "gooddog info $D1")" "home=1,100,0"

# --- party cap enforced ----------------------------------------------------
assert_contains "4th bond exceeds the cap and stays home" \
    "$(rc "gooddog bond $D4")" "party full — staying home"
assert_contains "D4 is bonded but not in the party" \
    "$(rc "gooddog info $D4")" "bonded=true party=false"
assert_contains "calling a full party is rejected" \
    "$(rc "gooddog call $D4")" "Party is full (3/3)"
assert_contains "re-bonding an already-bonded dog is rejected" \
    "$(rc "gooddog bond $D1")" "already bonded"

# --- party-only XP gate ----------------------------------------------------
assert_contains "a party dog earns XP from activity" \
    "$(rc "gooddog earn $D1 50")" "earned 50 XP"
assert_contains "the home dog D4 earns nothing" \
    "$(rc "gooddog earn $D4 50")" "earned nothing"
assert_contains "home dog D4 is still level 0 (never earned)" \
    "$(rc "gooddog info $D4")" "level 0 (0/25 XP)"

# --- swap keeps training ---------------------------------------------------
# Give D4 a known trained state, then swap it in for D1. Its level/points/skills
# must be untouched by the roster move.
rc "gooddog give-point $D4 2" >/dev/null
rc "gooddog unlock $D4 gooddog:fetch" >/dev/null
before="$(rc "gooddog info $D4")"
assert_contains "swap D4 in for D1 (send D1 home to make room)" \
    "$(rc "gooddog call $D4 swap $D1")" "swapped into the party"
assert_contains "D1 was sent home by the swap" \
    "$(rc "gooddog info $D1")" "party=false"
assert_contains "D4 is now a party dog" \
    "$(rc "gooddog info $D4")" "bonded=true party=true"
# Level 0, 1 point (2 granted - 1 spent), fetch owned — unchanged by the swap.
assert_contains "swap kept D4's points" "$(rc "gooddog info $D4")" "1 point(s)"
assert_contains "swap kept D4's skills" "$(rc "gooddog info $D4")" "gooddog:fetch"

# --- send home / unbond ----------------------------------------------------
assert_contains "send a party dog home" \
    "$(rc "gooddog home $D2")" "went home"
assert_contains "sent-home dog reports party=false" \
    "$(rc "gooddog info $D2")" "party=false"
assert_contains "unbond returns a dog to a plain tamed wolf" \
    "$(rc "gooddog unbond $D2")" "training kept"
assert_contains "unbonded dog reports bonded=false" \
    "$(rc "gooddog info $D2")" "bonded=false"

echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
