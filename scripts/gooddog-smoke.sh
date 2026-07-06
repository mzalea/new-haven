#!/usr/bin/env bash
#
# gooddog-smoke.sh — in-game smoke test for the Good Dog command surface.
#
# Drives the /gooddog debug commands against the throwaway test server
# (compose.gooddog-test.yml, port 25800) over RCON and asserts on the replies.
# This is the integration layer the fast JVM unit tests (gooddog/dev.sh test)
# can't reach: real brigadier dispatch, the config-loaded XP curve, and the
# live data-attachment serialization that persistence depends on.
#
# Usage:
#   ./scripts/gooddog-smoke.sh           # reuse a running server, else start it
#   KEEP_UP=1 ./scripts/gooddog-smoke.sh # leave a self-started server running
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/compose.gooddog-test.yml"

# Unique per run so concurrent/re-run invocations never collide on entities.
TAG="gd_smoke_$$"
WILD_TAG="gd_wild_$$"
FRESH_TAG="gd_fresh_$$"
DOG="@e[type=minecraft:wolf,tag=${TAG},limit=1]"
WILD="@e[type=minecraft:wolf,tag=${WILD_TAG},limit=1]"
FRESH="@e[type=minecraft:wolf,tag=${FRESH_TAG},limit=1]"

pass=0
fail=0
STARTED_HERE=0

# rcon-cli by container name, ANSI + trailing whitespace stripped.
rc() { docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null | sed -e 's/\x1b\[[0-9;]*m//g' -e 's/[[:space:]]*$//' | tr -d '\r'; }

# assert_contains <label> <actual> <expected-substring>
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

# Grep a full capture, never a live pipe: `grep -q` exits on first match and
# would SIGPIPE the producer, which under `pipefail` reads as pipeline failure.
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
    rc "kill @e[tag=${WILD_TAG}]" >/dev/null 2>&1 || true
    rc "kill @e[tag=${FRESH_TAG}]" >/dev/null 2>&1 || true
    rc "forceload remove 0 0" >/dev/null 2>&1 || true
    if [[ "$STARTED_HERE" == "1" && "${KEEP_UP:-0}" != "1" ]]; then
        docker compose -f "$COMPOSE_FILE" stop >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT

# --- ensure a server is up -------------------------------------------------
if ! container_running; then
    echo "Container not running; starting it via compose..."
    docker compose -f "$COMPOSE_FILE" up -d
    STARTED_HERE=1
    wait_for_server
elif ! server_done; then
    wait_for_server
fi

# --- fixtures --------------------------------------------------------------
echo "Setting up test dogs (tag=${TAG})..."
rc "forceload add 0 0" >/dev/null

# A tamed wolf (has an Owner => Wolf.isTame()) and a wild wolf (no Owner) to
# exercise both the happy path and the "not a tamed wolf" rejection.
rc "summon minecraft:wolf 0 100 0 {Tags:[\"${TAG}\"],Owner:[I;1,2,3,4],NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
rc "summon minecraft:wolf 0 100 2 {Tags:[\"${WILD_TAG}\"],NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
# A second tamed dog with a known-clean slate for the unlock-rule matrix.
rc "summon minecraft:wolf 0 100 4 {Tags:[\"${FRESH_TAG}\"],Owner:[I;1,2,3,4],NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null

# Newly force-loaded entities take a tick to become query-able; poll for it.
ready=0
for _ in $(seq 1 20); do
    if [[ "$(rc "execute if entity $DOG run data get entity $DOG UUID")" == *"entity data"* ]]; then
        ready=1
        break
    fi
    sleep 0.5
done
if [[ "$ready" -ne 1 ]]; then
    echo "ERROR: test wolf never became query-able." >&2
    exit 1
fi

# --- assertions ------------------------------------------------------------
echo "Running assertions..."

assert_contains "fresh dog starts at level 0 with no skills" \
    "$(rc "gooddog info $DOG")" "level 0 (0/25 XP), 0 point(s), skills: none"

assert_contains "addxp acknowledges the grant" \
    "$(rc "gooddog addxp $DOG 25")" "Gave 25 XP"

assert_contains "config-loaded curve levels up at 25 XP and grants a point" \
    "$(rc "gooddog info $DOG")" "level 1 (0/40 XP), 1 point(s)"

assert_contains "leftover XP carries past a level boundary" \
    "$(rc "gooddog addxp $DOG 45" >/dev/null; rc "gooddog info $DOG")" \
    "level 2 (5/55 XP)"

assert_contains "unlock spends the point and records the skill" \
    "$(rc "gooddog unlock $DOG gooddog:crop_warden")" "Unlocked gooddog:crop_warden"

assert_contains "info reflects the unlocked skill" \
    "$(rc "gooddog info $DOG")" "skills: [gooddog:crop_warden]"

assert_contains "re-unlocking a known skill is rejected" \
    "$(rc "gooddog unlock $DOG gooddog:crop_warden")" "already unlocked"

assert_contains "unknown skill id is rejected" \
    "$(rc "gooddog unlock $DOG gooddog:not_a_real_skill")" "Unknown skill"

assert_contains "give-point grants skill points" \
    "$(rc "gooddog give-point $DOG 3")" "Gave 3 skill point(s)"

# 2 from level-ups − 1 spent on crop_warden + 3 granted = 4.
assert_contains "granted points accumulate" \
    "$(rc "gooddog info $DOG")" "4 point(s)"

assert_contains "an untamed wolf is not a dog" \
    "$(rc "gooddog info $WILD")" "not a tamed wolf"

# Live attachment NBT is the codec's serialized form — this is the write path
# that in-world save/load relies on. Confirm the state we set is serialized.
assert_contains "training data serializes onto the entity (persistence write path)" \
    "$(rc "data get entity $DOG")" "gooddog:training"

# --- unlock-rule matrix (fresh dog, shared SkillTree validator) -------------
# A2 Shepherd requires A1 Crop Warden; the fresh dog has neither skill nor points.
assert_contains "unlock without the prerequisite is rejected" \
    "$(rc "gooddog unlock $FRESH gooddog:shepherd")" "Missing prerequisite"

assert_contains "unlock with no points is rejected" \
    "$(rc "gooddog unlock $FRESH gooddog:thick_fur")" "Needs 1 point(s), has 0"

assert_contains "an independent node unlocks once points exist" \
    "$(rc "gooddog give-point $FRESH 1" >/dev/null; rc "gooddog unlock $FRESH gooddog:thick_fur")" \
    "Unlocked gooddog:thick_fur"

assert_contains "prereq chain unlocks in order (A1 then A2)" \
    "$(rc "gooddog give-point $FRESH 2" >/dev/null; \
       rc "gooddog unlock $FRESH gooddog:crop_warden" >/dev/null; \
       rc "gooddog unlock $FRESH gooddog:shepherd")" \
    "Unlocked gooddog:shepherd"

# reset (Retraining Biscuit's logic) forgets skills and refunds points to the
# level baseline. The primary dog is level 2 owning crop_warden here.
assert_contains "reset clears skills and refunds points to the level baseline" \
    "$(rc "gooddog reset $DOG" >/dev/null; rc "gooddog info $DOG")" \
    "level 2 (5/55 XP), 2 point(s), skills: none"

# Thick Fur (C1) is an attribute effect, not an AI goal: unlocking it must raise
# the dog's max health by 4. The dog has 2 points and no skills after the reset.
health_before=$(rc "attribute $DOG minecraft:generic.max_health get" | grep -oE '[0-9]+\.[0-9]+' | head -1)
rc "gooddog unlock $DOG gooddog:thick_fur" >/dev/null
health_after=$(rc "attribute $DOG minecraft:generic.max_health get" | grep -oE '[0-9]+\.[0-9]+' | head -1)
health_delta=$(awk "BEGIN { printf \"%.0f\", ${health_after:-0} - ${health_before:-0} }")
assert_contains "Thick Fur raises max health by 4 (attribute effect applies)" \
    "delta=${health_delta}" "delta=4"

# --- report ----------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
