#!/usr/bin/env bash
#
# gooddog-smoke.sh — in-game smoke test for the Good Dog command surface.
#
# Drives the /gooddog debug commands against the throwaway test server
# (archive/compose.gooddog-test.yml, port 25800) over RCON and asserts on the replies.
# This is the integration layer the fast JVM unit tests (mods/gooddog/dev.sh test)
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
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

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

# §5 points curve: level 1 is a no-point level (first point lands at level 2).
assert_contains "config-loaded curve levels up at 25 XP with no point yet" \
    "$(rc "gooddog info $DOG")" "level 1 (0/40 XP), 0 point(s)"

assert_contains "leftover XP carries past a level boundary and grants the first point" \
    "$(rc "gooddog addxp $DOG 45" >/dev/null; rc "gooddog info $DOG")" \
    "level 2 (5/55 XP), 1 point(s)"

assert_contains "unlock spends the point and records the skill" \
    "$(rc "gooddog unlock $DOG gooddog:fetch")" "Unlocked gooddog:fetch"

assert_contains "info reflects the unlocked skill" \
    "$(rc "gooddog info $DOG")" "skills: [gooddog:fetch]"

assert_contains "a 1pt command does not declare a career" \
    "$(rc "gooddog info $DOG")" "career=none"

assert_contains "re-unlocking a known skill is rejected" \
    "$(rc "gooddog unlock $DOG gooddog:fetch")" "already unlocked"

assert_contains "unknown skill id is rejected" \
    "$(rc "gooddog unlock $DOG gooddog:not_a_real_skill")" "Unknown skill"

assert_contains "give-point grants skill points" \
    "$(rc "gooddog give-point $DOG 3")" "Gave 3 skill point(s)"

# 1 from level-ups − 1 spent on fetch + 3 granted = 3.
assert_contains "granted points accumulate" \
    "$(rc "gooddog info $DOG")" "3 point(s)"

assert_contains "an untamed wolf is not a dog" \
    "$(rc "gooddog info $WILD")" "not a tamed wolf"

# Live attachment NBT is the codec's serialized form — this is the write path
# that in-world save/load relies on. Confirm the state we set is serialized.
assert_contains "training data serializes onto the entity (persistence write path)" \
    "$(rc "data get entity $DOG")" "gooddog:training"

# --- unlock-rule matrix (fresh dog, shared SkillTree validator) -------------
# W2 Herd requires W1 Fetch; the fresh dog has neither skill nor points.
assert_contains "unlock without the prerequisite is rejected" \
    "$(rc "gooddog unlock $FRESH gooddog:herd")" "Missing prerequisite"

assert_contains "unlock with no points is rejected" \
    "$(rc "gooddog unlock $FRESH gooddog:fetch")" "Needs 1 point(s), has 0"

assert_contains "a command unlocks once points exist" \
    "$(rc "gooddog give-point $FRESH 1" >/dev/null; rc "gooddog unlock $FRESH gooddog:fetch")" \
    "Unlocked gooddog:fetch"

assert_contains "prereq chain unlocks in order (W1 then W2)" \
    "$(rc "gooddog give-point $FRESH 2" >/dev/null; \
       rc "gooddog unlock $FRESH gooddog:herd")" \
    "Unlocked gooddog:herd"

# The first 2pt (job) buy declares the career (§5) — the deep career matrix
# lives in gooddog-careers.sh; this just smoke-checks the declaration.
assert_contains "first job buy declares the career" \
    "$(rc "gooddog info $FRESH")" "career=working"

# reset (the /gooddog debug god-lever) forgets skills AND the career, refunding
# points to the level baseline. The primary dog is level 2 owning fetch here.
assert_contains "reset clears skills and refunds points to the level baseline" \
    "$(rc "gooddog reset $DOG" >/dev/null; rc "gooddog info $DOG")" \
    "level 2 (5/55 XP), 1 point(s), skills: none"

assert_contains "reset also clears the career" \
    "$(rc "gooddog reset $FRESH" >/dev/null; rc "gooddog info $FRESH")" "career=none"

# --- report ----------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
