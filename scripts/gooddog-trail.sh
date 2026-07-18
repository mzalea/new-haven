#!/usr/bin/env bash
#
# gooddog-trail.sh — in-game test for the C line (DOG_MOD_SPEC §5, Phase 4
# step 5): C1 Scout (leapfrog on a heading, bark reports, loaded-chunks
# tether), C2 Courier (5-slot saddlebag, off-screen travel + spawn-in run-in,
# offline fallback, death spill), C3 ★Lead Home (lost-dog trail, consent-only
# rescue via the whistle flag, water-tow) and their refusal matrix.
#
# Scout/courier/trail dogs keep their AI (they must pathfind); NoAI wolves
# stand in as lost dogs and report targets.
#
# Usage:
#   ./scripts/gooddog-trail.sh           # reuse a running server, else start it
#   KEEP_UP=1 ./scripts/gooddog-trail.sh # leave a self-started server running

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

RUN="gd_trl_$$"
SCOUT_D="@e[type=minecraft:wolf,tag=${RUN}_s,limit=1]"
COUR_D="@e[type=minecraft:wolf,tag=${RUN}_c,limit=1]"
COUR2_D="@e[type=minecraft:wolf,tag=${RUN}_c2,limit=1]"
LH_D="@e[type=minecraft:wolf,tag=${RUN}_l,limit=1]"
LOST_D="@e[type=minecraft:wolf,tag=${RUN}_lost,limit=1]"
WILD="@e[type=minecraft:wolf,tag=${RUN}_wild,limit=1]"
STAND="@e[type=minecraft:armor_stand,tag=${RUN}_stand,limit=1]"
STAND_UUID="00000001-0000-0002-0000-000300000005"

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

# wait_until <label> <expected-substring> <rcon-command> [timeout-halves]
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

# LOG_START is recorded just before we start assertions so wait_log doesn't
# match lines from a previous run of this script.
LOG_START=""

# wait_log <label> <expected-substring> [timeout-halves]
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
    for t in s c c2 l lost wild stand zom; do
        rc "kill @e[tag=${RUN}_$t]" >/dev/null 2>&1 || true
    done
    rc "kill @e[type=minecraft:item,distance=..1000]" >/dev/null 2>&1 || true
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

# --- fixtures -------------------------------------------------------------------
echo "Building the trail country (tags ${RUN}_*)..."
rc "forceload add -48 -48 127 31" >/dev/null
rc "fill -48 99 -48 127 99 31 minecraft:stone" >/dev/null
rc "time set 14000" >/dev/null      # night: undead test mobs must not burn

dog() { # tag x z extra
    rc "summon minecraft:wolf $2 100 $3 {Tags:[\"$1\"],Owner:[I;4,4,4,4],PersistenceRequired:1b,Silent:1b$4}" >/dev/null
}
dog "${RUN}_s" 0 0 ""
dog "${RUN}_c" 0 8 ""
dog "${RUN}_c2" -20 8 ""
dog "${RUN}_l" 0 -8 ""
dog "${RUN}_lost" 40 -8 ",NoAI:1b"
rc "summon minecraft:wolf 4 100 -12 {Tags:[\"${RUN}_wild\"],NoAI:1b,PersistenceRequired:1b,Silent:1b,Owner:[I;5,5,5,5]}" >/dev/null

ready=0
for _ in $(seq 1 20); do
    if [[ "$(rc "execute if entity $LOST_D run data get entity $LOST_D UUID")" == *"entity data"* ]]; then
        ready=1
        break
    fi
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: test wolves never became query-able." >&2; exit 1; }

# Train: scout dog = C1 only; courier dogs = C1+C2; lead-home dog = full C line.
rc "gooddog give-point $SCOUT_D 1" >/dev/null
rc "gooddog unlock $SCOUT_D gooddog:scout" >/dev/null
for D in "$COUR_D" "$COUR2_D"; do
    rc "gooddog give-point $D 3" >/dev/null
    rc "gooddog unlock $D gooddog:scout" >/dev/null
    rc "gooddog unlock $D gooddog:courier" >/dev/null
done
rc "gooddog setlevel $LH_D 15" >/dev/null
rc "gooddog unlock $LH_D gooddog:scout" >/dev/null
rc "gooddog unlock $LH_D gooddog:courier" >/dev/null
rc "gooddog unlock $LH_D gooddog:lead_home" >/dev/null

LOG_START="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
echo "Running assertions..."

# --- C1 Scout ----------------------------------------------------------------------
assert_contains "an untrained dog cannot scout" \
    "$(rc "gooddog scout $LOST_D on")" "not learned Scout"

assert_contains "the scout ranges ahead on command" \
    "$(rc "gooddog scout $SCOUT_D on")" "ranges ahead"
assert_contains "scout status reports the mode" \
    "$(rc "gooddog scout $SCOUT_D")" "scouting"
rc "gooddog scout $SCOUT_D heading 1 0" >/dev/null
wait_until "the scout leapfrogs along the heading" \
    "Test passed" "execute positioned 0 100 0 unless entity @e[type=minecraft:wolf,tag=${RUN}_s,distance=..6]" 40

rc "execute at $SCOUT_D run summon minecraft:zombie ~2 ~ ~1 {Tags:[\"${RUN}_zom\"],NoAI:1b,PersistenceRequired:1b}" >/dev/null
wait_until "the scout calls the find — two sharp barks" \
    "FOUND (BARK)" "gooddog signal $SCOUT_D" 30
rc "kill @e[tag=${RUN}_zom]" >/dev/null

# The tether's hard rule: never into unloaded chunks. Park the scout at the
# loaded edge (restart so the anchor is there, not at origin), aim east into
# the unloaded zone, and it whines instead of pathing.
sleep 11    # let the report re-warn window lapse so the whine isn't swallowed
rc "gooddog scout $SCOUT_D off" >/dev/null
rc "tp $SCOUT_D 120 100 8" >/dev/null
rc "gooddog scout $SCOUT_D on" >/dev/null
rc "gooddog scout $SCOUT_D heading 1 0" >/dev/null
wait_until "unloaded chunks ahead draw the can't-path whine" \
    "CANNOT_PATH (BARK)" "gooddog signal $SCOUT_D" 40
assert_contains "the scout falls back in on command" \
    "$(rc "gooddog scout $SCOUT_D off")" "falls back in"

# --- C2 saddlebag ---------------------------------------------------------------------
assert_contains "the saddlebag packs a stack" \
    "$(rc "gooddog saddlebag $COUR_D add minecraft:cooked_cod 3")" "Packed 3x"
for i in 2 3 4 5; do rc "gooddog saddlebag $COUR_D add minecraft:bone 1" >/dev/null; done
assert_contains "the sixth stack finds the bag full (5 slots)" \
    "$(rc "gooddog saddlebag $COUR_D add minecraft:string 1")" "saddlebag is full"
assert_contains "the bag lists its cargo" \
    "$(rc "gooddog saddlebag $COUR_D")" "saddlebag (5/5)"
assert_contains "the saddlebag serializes onto the dog" \
    "$(rc "data get entity $COUR_D")" "gooddog:saddlebag"

# --- C2 Courier: the round trip --------------------------------------------------------
assert_contains "an unbound courier has nowhere to go" \
    "$(rc "gooddog courier $COUR_D send")" "Nothing bound"
assert_contains "an untrained dog cannot courier" \
    "$(rc "gooddog courier $SCOUT_D send")" "not learned Courier"

rc "gooddog courier $COUR_D bind 100 100 8" >/dev/null
assert_contains "the courier departs on its run" \
    "$(rc "gooddog courier $COUR_D send")" "departs"
assert_contains "a dog already out is not sent twice" \
    "$(rc "gooddog courier $COUR_D send")" "already out"
assert_contains "status shows the off-screen travel" \
    "$(rc "gooddog courier $COUR_D")" "traveling"
wait_log "the ETA lands and the dog spawns in on the sender bearing" \
    "courier spawns in" 60
wait_until "the run-in is announced in bark language" \
    "ARRIVAL (BARK)" "gooddog signal $COUR_D" 20
wait_log "the courier delivers at the bound point" \
    "courier delivered at (100, 100, 8)" 120
assert_contains "the courier is home free (idle)" \
    "$(rc "gooddog courier $COUR_D")" "idle"

# --- C2 Courier: offline fallback + death spill ------------------------------------------
rc "gooddog bond $COUR2_D" >/dev/null
rc "gooddog home $COUR2_D" >/dev/null      # bonded-at-home: sets the home point
rc "gooddog courier $COUR2_D bindplayer 00000009-0000-0009-0000-000900000009" >/dev/null
assert_contains "an offline recipient starts the wait" \
    "$(rc "gooddog courier $COUR2_D send")" "waits"
wait_log "the recipient never shows and the dog heads home" \
    "recipient never showed, went home" 40

rc "gooddog saddlebag $COUR2_D add minecraft:cooked_beef 2" >/dev/null
rc "kill $COUR2_D" >/dev/null
sleep 1
assert_contains "a downed courier spills its saddlebag (Phase 3 stub closed)" \
    "$(rc "execute positioned -20 100 8 if entity @e[type=minecraft:item,distance=..8,nbt={Item:{id:\"minecraft:cooked_beef\"}}]")" \
    "Test passed"

# --- C3 ★Lead Home ------------------------------------------------------------------------
assert_contains "an untrained dog cannot run trails" \
    "$(rc "gooddog leadhome $SCOUT_D death")" "not learned Lead Home"
assert_contains "no owner present, no death trail" \
    "$(rc "gooddog leadhome $LH_D death")" "owner isn't here"
assert_contains "a stranger's wolf is refused" \
    "$(rc "gooddog leadhome $LH_D dog $WILD")" "not one of the owner's dogs"
assert_contains "a dog at your side isn't lost" \
    "$(rc "gooddog leadhome $LH_D dog $LH_D")" "isn't lost"

assert_contains "the lost-dog trail starts" \
    "$(rc "gooddog leadhome $LH_D dog $LOST_D")" "runs the trail"
wait_log "the trail ends at the lost dog with the find bark" \
    "finished the lost dog trail" 90

# Consent is the whole rule: no whistle, no rescue — ever.
assert_contains "rescue without a whistle is refused (consent-only)" \
    "$(rc "gooddog leadhome $LH_D rescue 00000007-0000-0007-0000-000700000007")" \
    "tracking is consent-only, dogs never hunt players"

# A blown whistle (debug verb = the item's path) + a swimmer to tow.
rc "fill 58 99 -12 64 99 -4 minecraft:water" >/dev/null
rc "summon minecraft:armor_stand 61 100 -8 {UUID:[I;1,2,3,5],Tags:[\"${RUN}_stand\"],CustomName:'{\"text\":\"Swimmer\"}'}" >/dev/null
rc "gooddog whistle $STAND_UUID 61 100 -8" >/dev/null
assert_contains "the whistle consents to the rescue trail" \
    "$(rc "gooddog leadhome $LH_D rescue $STAND_UUID")" "runs the trail"
wait_log "the dog finds the swimmer and begins the water-tow" \
    "begins the water-tow" 90
wait_log "the swimmer is towed to shore" \
    "towed Swimmer to shore" 90

# --- report ---------------------------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
