#!/usr/bin/env bash
#
# gooddog-regen.sh — RCON coverage for care-scaled regen (DOG_MOD_SPEC §3.3).
# Bonds two dogs, sets one to well-tended (high bond) and one to run-down (no
# bond, never fed), wounds both to the same health, lets the server tick, and
# asserts the cared-for dog heals while the neglected one does not.
#
#   ./scripts/gooddog-regen.sh
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

TAG="gd_regen_$$"
HI="@e[type=minecraft:wolf,tag=${TAG}_hi,limit=1]"
LO="@e[type=minecraft:wolf,tag=${TAG}_lo,limit=1]"

pass=0
fail=0
STARTED_HERE=0

rc() { docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null | sed -e 's/\x1b\[[0-9;]*m//g' -e 's/[[:space:]]*$//' | tr -d '\r'; }
health_of() { rc "data get entity $1 Health" | grep -oE '[0-9]+\.[0-9]+' | head -1; }

assert() {
    local label="$1" cond="$2"
    if [[ "$cond" == "1" ]]; then
        printf '  \033[32mPASS\033[0m %s\n' "$label"; pass=$((pass + 1))
    else
        printf '  \033[31mFAIL\033[0m %s\n' "$label"; fail=$((fail + 1))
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
    rc "kill @e[type=minecraft:wolf,tag=${TAG}_hi]" >/dev/null 2>&1 || true
    rc "kill @e[type=minecraft:wolf,tag=${TAG}_lo]" >/dev/null 2>&1 || true
    rc "forceload remove 50 50" >/dev/null 2>&1 || true
    if [[ "$STARTED_HERE" == "1" && "${KEEP_UP:-0}" != "1" ]]; then
        docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" stop >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT

if ! container_running; then
    docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" up -d; STARTED_HERE=1; wait_for_server
elif ! server_done; then wait_for_server; fi

echo "Summoning two bonded dogs (tag=${TAG})..."
rc "forceload add 50 50" >/dev/null
# Mortal + full health; NoAI so they sit still while ticking (regen ticks anyway).
rc "summon minecraft:wolf 50 100 50 {Tags:[\"${TAG}_hi\"],Owner:[I;5,5,5,5],NoAI:1b,NoGravity:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
rc "summon minecraft:wolf 52 100 50 {Tags:[\"${TAG}_lo\"],Owner:[I;5,5,5,5],NoAI:1b,NoGravity:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
ready=0
for _ in $(seq 1 20); do
    [[ "$(rc "execute if entity $LO run data get entity $LO UUID")" == *"entity data"* ]] && { ready=1; break; }
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: dogs never became query-able." >&2; exit 1; }

rc "gooddog bond $HI" >/dev/null
rc "gooddog bond $LO" >/dev/null
rc "gooddog setcare $HI 100 0" >/dev/null   # well-tended: full bond
rc "gooddog setcare $LO 0 0"   >/dev/null   # run-down: no bond, never fed

# Wound both well below max health (summoned wolves have wild max health 8).
rc "data merge entity $HI {Health:3.0f}" >/dev/null
rc "data merge entity $LO {Health:3.0f}" >/dev/null
sleep 1
hi0="$(health_of "$HI")"; lo0="$(health_of "$LO")"
echo "  start health: cared=${hi0}  neglected=${lo0}"

echo "Letting the server tick for ~20s..."
sleep 20
hi1="$(health_of "$HI")"; lo1="$(health_of "$LO")"
echo "  after  health: cared=${hi1}  neglected=${lo1}"

hi_gain="$(awk "BEGIN { print (${hi1:-0} - ${hi0:-0} >= 2.0) ? 1 : 0 }")"
lo_gain="$(awk "BEGIN { print (${lo1:-0} - ${lo0:-0} < 1.0) ? 1 : 0 }")"
diff_ok="$(awk "BEGIN { print (${hi1:-0} - ${lo1:-0} >= 2.0) ? 1 : 0 }")"

assert "well-tended dog healed at least 2 HP over the window" "$hi_gain"
assert "run-down dog healed less than 1 HP (heals slowly / not at all)" "$lo_gain"
assert "cared-for dog ends clearly healthier than the neglected one" "$diff_ok"

echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
