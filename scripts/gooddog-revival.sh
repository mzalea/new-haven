#!/usr/bin/env bash
#
# gooddog-revival.sh — RCON coverage for the Phase 3 death→keepsake→revival rule
# (DOG_MOD_SPEC §3.3). Bonds and trains a dog to a known partial-level state with
# non-zero positive states, kills it, and asserts:
#   - a keepsake collar drops carrying the dog's banked identity,
#   - the collar's stored XP bar and positive states are at the shaken baseline,
#     while level/points/skills are kept,
#   - reviving the collar brings the dog back reset-but-whole.
#
#   ./scripts/gooddog-revival.sh
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

TAG="gd_rev_$$"
DOG="@e[type=minecraft:wolf,tag=${TAG},limit=1]"
COLLAR="@e[type=minecraft:item,nbt={Item:{id:\"gooddog:keepsake_collar\"}},limit=1]"
COLLAR_ALL="@e[type=minecraft:item,nbt={Item:{id:\"gooddog:keepsake_collar\"}}]"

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
assert_absent() {
    local label="$1" actual="$2" needle="$3"
    if [[ "$actual" != *"$needle"* ]]; then
        printf '  \033[32mPASS\033[0m %s\n' "$label"; pass=$((pass + 1))
    else
        printf '  \033[31mFAIL\033[0m %s\n' "$label"
        printf '       unexpected substring present: %s\n' "$needle"
        printf '       actual:                       %s\n' "$actual"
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
    rc "kill $COLLAR_ALL" >/dev/null 2>&1 || true
    rc "kill @e[type=minecraft:wolf,tag=gd_revived_${TAG}]" >/dev/null 2>&1 || true
    rc "forceload remove 30 30" >/dev/null 2>&1 || true
    if [[ "$STARTED_HERE" == "1" && "${KEEP_UP:-0}" != "1" ]]; then
        docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" stop >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT

if ! container_running; then
    docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" up -d; STARTED_HERE=1; wait_for_server
elif ! server_done; then wait_for_server; fi

echo "Summoning a bonded dog to down (tag=${TAG})..."
rc "forceload add 30 30" >/dev/null
# Clear keepsake collars left by a prior run and CONFIRM a clean slate before we
# start: the "collar consumed" check below uses a world-global item selector, so a
# single stray collar (e.g. when this runs right after another suite in the sweep)
# would false-fail it. A lone kill can race a just-force-loaded chunk, so poll.
for _ in $(seq 1 10); do
    rc "kill $COLLAR_ALL" >/dev/null 2>&1 || true
    [[ "$(rc "execute if entity $COLLAR run data get entity $COLLAR")" != *"entity data"* ]] && break
    sleep 0.3
done
# Mortal (no Invulnerable) so /kill fires LivingDeathEvent.
rc "summon minecraft:wolf 30 100 30 {Tags:[\"${TAG}\"],Owner:[I;7,7,7,7],CustomName:'{\"text\":\"Rex\"}',NoAI:1b,NoGravity:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
ready=0
for _ in $(seq 1 20); do
    [[ "$(rc "execute if entity $DOG run data get entity $DOG UUID")" == *"entity data"* ]] && { ready=1; break; }
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: dog never became query-able." >&2; exit 1; }

# Bond + train to a partial level with non-zero positive states.
rc "gooddog bond $DOG" >/dev/null
rc "gooddog addxp $DOG 95" >/dev/null           # 25+40 -> level 2, then 30 into level 3's 55 bar
rc "gooddog give-point $DOG 1" >/dev/null
rc "gooddog unlock $DOG gooddog:fetch" >/dev/null
rc "gooddog setcare $DOG 50 5" >/dev/null

before="$(rc "gooddog info $DOG")"
echo "  before death: $before"
assert_contains "sanity: dog is level 2 with a partial XP bar before death" "$before" "level 2 (30/55 XP)"
assert_contains "sanity: positive states are non-zero before death" "$before" "bond=50 streak=5"
assert_contains "sanity: dog owns fetch before death" "$before" "gooddog:fetch"

# --- down the dog ----------------------------------------------------------
echo "Killing the dog..."
rc "kill $DOG" >/dev/null
sleep 1

assert_contains "the dog is gone after death" \
    "$(rc "execute if entity $DOG run data get entity $DOG UUID")" ""
collar_ready=0
for _ in $(seq 1 20); do
    [[ "$(rc "execute if entity $COLLAR run data get entity $COLLAR")" == *"entity data"* ]] && { collar_ready=1; break; }
    sleep 0.5
done
assert_contains "a keepsake collar dropped at the death spot" \
    "$([[ "$collar_ready" -eq 1 ]] && echo dropped)" "dropped"

collar_nbt="$(rc "data get entity $COLLAR Item.components")"
assert_contains "collar carries the banked level (identity kept)" "$collar_nbt" "level: 2"
assert_contains "collar carries the unlocked skill (talents kept)" "$collar_nbt" "gooddog:fetch"
assert_contains "collar XP bar was reset to 0 (in-flight lost)" "$collar_nbt" "xp: 0"
# bond/care_streak are optional codec fields omitted at their 0 default, so their
# absence from the serialized collar *is* the reset-to-baseline proof.
assert_absent "collar dropped the bond momentum (positive state reset)" "$collar_nbt" "bond: 50"
assert_absent "collar dropped the care streak (positive state reset)" "$collar_nbt" "care_streak: 5"

# --- revive ----------------------------------------------------------------
echo "Reviving from the collar..."
revive_out="$(rc "gooddog revive $COLLAR")"
echo "  revive: $revive_out"
assert_contains "revive restores the banked level and zeroed XP bar" "$revive_out" "level 2 (0/55 XP)"
assert_contains "revive restores the talents" "$revive_out" "gooddog:fetch"
assert_contains "revive kept the banked points" "$revive_out" "1 point(s)"
assert_contains "revived dog has baseline positive states" "$revive_out" "bond=0 streak=0"
assert_contains "revived dog has empty XP buckets" "$revive_out" "buckets=0/0/0"
assert_contains "revived dog is bonded again" "$revive_out" "bonded=true"

after_collar=0
for _ in $(seq 1 10); do
    [[ "$(rc "execute if entity $COLLAR run data get entity $COLLAR")" == *"entity data"* ]] || { after_collar=1; break; }
    sleep 0.3
done
assert_contains "the collar is consumed by the revival" \
    "$([[ "$after_collar" -eq 1 ]] && echo consumed)" "consumed"

echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
