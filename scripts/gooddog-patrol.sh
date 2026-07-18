#!/usr/bin/env bash
#
# gooddog-patrol.sh — in-game test for the G line (DOG_MOD_SPEC §5, Phase 4
# step 3): G1 Alert (three threat postures + the single harassing lunge +
# passive warn-only), G2 Intercept (bodyblock on cooldown, zero damage),
# G3 ★Take Hold (commanded zero-damage pin, breaks after two hits, no
# bosses), and the stationed-at-home night watch.
#
# Test dogs are NoAI (the patrol systems are tick-driven and work without
# mob AI, which keeps positions deterministic); pinned targets keep AI so
# the pin actually has something to freeze.
#
# Usage:
#   ./scripts/gooddog-patrol.sh           # reuse a running server, else start it
#   KEEP_UP=1 ./scripts/gooddog-patrol.sh # leave a self-started server running

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

RUN="gd_pat_$$"
DOG_A="@e[type=minecraft:wolf,tag=${RUN}_a,limit=1]"      # Alert
DOG_P="@e[type=minecraft:wolf,tag=${RUN}_p,limit=1]"      # passive (sitting)
DOG_B="@e[type=minecraft:wolf,tag=${RUN}_b,limit=1]"      # Intercept
DOG_C="@e[type=minecraft:wolf,tag=${RUN}_c,limit=1]"      # Take Hold
DOG_N="@e[type=minecraft:wolf,tag=${RUN}_n,limit=1]"      # night watch
CREEP_A="@e[type=minecraft:creeper,tag=${RUN}_ca,limit=1]"
CREEP_P="@e[type=minecraft:creeper,tag=${RUN}_cp,limit=1]"
ZOM_B="@e[type=minecraft:zombie,tag=${RUN}_zb,limit=1]"
ZOM_C="@e[type=minecraft:zombie,tag=${RUN}_zc,limit=1]"
ZOM_C2="@e[type=minecraft:zombie,tag=${RUN}_zc2,limit=1]"
ZOM_N="@e[type=minecraft:zombie,tag=${RUN}_zn,limit=1]"
PIG="@e[type=minecraft:pig,tag=${RUN}_pig,limit=1]"
WITHER="@e[type=minecraft:wither,tag=${RUN}_w,limit=1]"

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
    rc "kill @e[tag=${RUN}_a]" >/dev/null 2>&1 || true
    for t in a p b c n ca cp zb zc zc2 zn pig w; do
        rc "kill @e[tag=${RUN}_$t]" >/dev/null 2>&1 || true
    done
    rc "time set 1000" >/dev/null 2>&1 || true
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

# --- fixtures -----------------------------------------------------------------
echo "Building the patrol yard (tags ${RUN}_*)..."
rc "forceload add -48 -48 48 48" >/dev/null
rc "fill -48 99 -48 48 99 48 minecraft:stone" >/dev/null
# Night: zombies must not burn, and the night watch needs it dark.
rc "time set 14000" >/dev/null

summon_dog() { # tag x z extraNBT
    rc "summon minecraft:wolf $2 100 $3 {Tags:[\"$1\"],Owner:[I;8,8,8,8],NoAI:1b,PersistenceRequired:1b,Silent:1b$4}" >/dev/null
}
summon_dog "${RUN}_a" 0 0 ",Invulnerable:1b"
summon_dog "${RUN}_p" 32 0 ",Invulnerable:1b,Sitting:1b"
summon_dog "${RUN}_b" -32 0 ",Invulnerable:1b"
summon_dog "${RUN}_c" 0 -32 ""            # must be hittable: pin breaks on hits
summon_dog "${RUN}_n" 32 -32 ",Invulnerable:1b"

ready=0
for _ in $(seq 1 20); do
    if [[ "$(rc "execute if entity $DOG_N run data get entity $DOG_N UUID")" == *"entity data"* ]]; then
        ready=1
        break
    fi
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: test wolves never became query-able." >&2; exit 1; }

# Train the yard: A = Alert only; P/B = Alert+Intercept; C = the full G line.
rc "gooddog give-point $DOG_A 1" >/dev/null
rc "gooddog unlock $DOG_A gooddog:alert" >/dev/null
for D in "$DOG_P" "$DOG_B"; do
    rc "gooddog give-point $D 3" >/dev/null
    rc "gooddog unlock $D gooddog:alert" >/dev/null
    rc "gooddog unlock $D gooddog:intercept" >/dev/null
done
rc "gooddog setlevel $DOG_C 15" >/dev/null
rc "gooddog unlock $DOG_C gooddog:alert" >/dev/null
rc "gooddog unlock $DOG_C gooddog:intercept" >/dev/null
rc "gooddog unlock $DOG_C gooddog:take_hold" >/dev/null

echo "Running assertions..."

# --- G1 Alert: three postures ---------------------------------------------------
rc "summon minecraft:creeper 0 100 6 {Tags:[\"${RUN}_ca\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
sleep 1.5
assert_contains "a creeper draws the crouch-growl posture" \
    "$(rc "gooddog signal $DOG_A")" "THREAT_SNEAK (POSTURE)"

rc "summon minecraft:skeleton 4 100 6 {Tags:[\"${RUN}_ca_sk\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null 2>&1
rc "summon minecraft:zombie 2 100 7 {Tags:[\"${RUN}_ca_z1\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
sleep 1.5
assert_contains "three threats at once read as the group forward stance" \
    "$(rc "gooddog signal $DOG_A")" "THREAT_GROUP (POSTURE)"
rc "kill @e[tag=${RUN}_ca_sk]" >/dev/null
rc "kill @e[tag=${RUN}_ca_z1]" >/dev/null

# Ranged posture on a clean dog (A already warned SNEAK recently): use P.
rc "summon minecraft:skeleton 32 100 8 {Tags:[\"${RUN}_cp_sk\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
sleep 1.5
assert_contains "a ranged threat draws the stiff-ears posture" \
    "$(rc "gooddog signal $DOG_P")" "THREAT_RANGED (POSTURE)"
rc "kill @e[tag=${RUN}_cp_sk]" >/dev/null

# --- G1 Alert: the single harassing lunge --------------------------------------
rc "tp $CREEP_A 0 100 3" >/dev/null
sleep 1.5
assert_contains "a closing warned threat takes the lunge's chip damage" \
    "$(rc "data get entity $CREEP_A Health")" "19.0f"
sleep 2
assert_contains "the lunge is single — cooldown holds while the threat stays close" \
    "$(rc "data get entity $CREEP_A Health")" "19.0f"
logs="$(docker logs --tail 400 "$CONTAINER" 2>&1)"
assert_contains "the lunge logs its fall-back-to-heel" "$logs" "alert lunge at"

# --- G1 passive mode: warn only --------------------------------------------------
rc "summon minecraft:creeper 32 100 3 {Tags:[\"${RUN}_cp\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
sleep 1.5
assert_contains "a sitting dog still warns" \
    "$(rc "gooddog signal $DOG_P")" "POSTURE"
assert_contains "a sitting dog never lunges (passive = warn only)" \
    "$(rc "data get entity $CREEP_P Health")" "20.0f"

# --- G2 Intercept -----------------------------------------------------------------
# z+7: inside the intercept radius (12) but outside Alert's lunge distance (4),
# so DOG_B's own Alert never chips it and the zero-damage assert stays pure.
rc "summon minecraft:zombie -32 100 7 {Tags:[\"${RUN}_zb\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
sleep 1
assert_contains "intercept bodyblocks the threat" \
    "$(rc "gooddog intercept $DOG_B $ZOM_B")" "intercepted"
assert_contains "intercept does zero damage (control, not DPS)" \
    "$(rc "data get entity $ZOM_B Health")" "20.0f"
assert_contains "a second intercept inside the cooldown is refused" \
    "$(rc "gooddog intercept $DOG_B $ZOM_B")" "on cooldown"
assert_contains "an untrained dog cannot intercept" \
    "$(rc "gooddog intercept $DOG_A $ZOM_B")" "not learned Intercept"
assert_contains "a sitting dog will not engage" \
    "$(rc "gooddog intercept $DOG_P $CREEP_P")" "sitting (passive)"

# --- G3 ★Take Hold ------------------------------------------------------------------
rc "summon minecraft:wither 0 140 -32 {Tags:[\"${RUN}_w\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
assert_contains "no bosses, ever" \
    "$(rc "gooddog hold $DOG_C $WITHER")" "no bosses"
rc "kill $WITHER" >/dev/null

rc "summon minecraft:pig 4 100 -32 {Tags:[\"${RUN}_pig\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
assert_contains "only hostiles can be pinned" \
    "$(rc "gooddog hold $DOG_C $PIG")" "hostile mobs only"

assert_contains "an untrained dog cannot take hold" \
    "$(rc "gooddog hold $DOG_A $CREEP_A")" "not learned Take Hold"

# The pinned zombie keeps its AI so the pin has something to freeze.
rc "summon minecraft:zombie 6 100 -32 {Tags:[\"${RUN}_zc\"],PersistenceRequired:1b}" >/dev/null
sleep 1
assert_contains "the commanded pin takes hold" \
    "$(rc "gooddog hold $DOG_C $ZOM_C")" "takes hold"
assert_contains "hold status reports the pin" \
    "$(rc "gooddog hold $DOG_C")" "hits taken 0"
assert_contains "one hold at a time" \
    "$(rc "gooddog hold $DOG_C $CREEP_A")" "already holding"
sleep 3
assert_contains "the pinned mob cannot move (anchored after 3s)" \
    "$(rc "execute positioned 6 100 -32 if entity @e[tag=${RUN}_zc,distance=..1.5]")" "Test passed"
assert_contains "the pin does zero damage" \
    "$(rc "data get entity $ZOM_C Health")" "20.0f"

rc "damage $DOG_C 1 minecraft:generic" >/dev/null
sleep 0.5
assert_contains "one hit on the dog doesn't break the pin" \
    "$(rc "gooddog hold $DOG_C")" "hits taken 1"
rc "damage $DOG_C 1 minecraft:generic" >/dev/null
sleep 0.5
assert_contains "two hits on the dog break the pin" \
    "$(rc "gooddog hold $DOG_C")" "holding nothing"

rc "summon minecraft:zombie 6 100 -30 {Tags:[\"${RUN}_zc2\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
sleep 0.5
rc "gooddog hold $DOG_C $ZOM_C2" >/dev/null
assert_contains "release lets go on command" \
    "$(rc "gooddog release $DOG_C")" "released its hold"
assert_contains "releasing an empty jaw is refused" \
    "$(rc "gooddog release $DOG_C")" "not holding anything"

# --- night watch ----------------------------------------------------------------------
rc "gooddog give-point $DOG_N 3" >/dev/null
rc "gooddog unlock $DOG_N gooddog:alert" >/dev/null
rc "gooddog unlock $DOG_N gooddog:intercept" >/dev/null   # career=patrol
rc "gooddog bond $DOG_N" >/dev/null
rc "gooddog home $DOG_N" >/dev/null
assert_contains "sanity: the watch dog is a patrol dog stationed at home" \
    "$(rc "gooddog info $DOG_N")" "career=patrol"

rc "summon minecraft:zombie 34 100 -30 {Tags:[\"${RUN}_zn\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
sleep 2.5
logs="$(docker logs --tail 300 "$CONTAINER" 2>&1)"
assert_contains "the night watch calls the intruder in the posture language" \
    "$logs" "night watch intruder"

# --- report --------------------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
