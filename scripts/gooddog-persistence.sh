#!/usr/bin/env bash
#
# gooddog-persistence.sh — DOG_MOD_SPEC.md §8 "attachment persists across a full
# restart" check. Trains a dog, restarts the whole server, and confirms the
# saved training data (and its re-applied effects) came back.
#
# Heavier than gooddog-smoke.sh (a real server restart, ~30-60s), so it's its
# own script rather than part of the fast loop.
#
#   ./scripts/gooddog-persistence.sh
#
# Exit status is 0 only if the state survived the restart.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/compose.gooddog-test.yml"

TAG="gd_persist_$$"
DOG="@e[type=minecraft:wolf,tag=${TAG},limit=1]"

pass=0
fail=0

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

# Poll RCON itself rather than the log: after `docker restart` the container's
# logs still contain the previous boot's "Done" line, so a log grep would return
# true before the new boot finishes. RCON only answers once the server is up.
wait_for_server() {
    for _ in $(seq 1 60); do
        [[ "$(rc list)" == *"players online"* ]] && return 0
        sleep 3
    done
    echo "ERROR: server RCON never came up." >&2
    exit 1
}

await_dog() {
    for _ in $(seq 1 20); do
        [[ "$(rc "execute if entity $DOG run data get entity $DOG UUID")" == *"entity data"* ]] && return 0
        sleep 0.5
    done
    echo "ERROR: dog $TAG not query-able." >&2
    exit 1
}

cleanup() {
    rc "kill @e[tag=${TAG}]" >/dev/null 2>&1 || true
    rc "forceload remove 0 0" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# --- require a running server ----------------------------------------------
if ! docker ps --filter "name=$CONTAINER" --format '{{.Names}}' | grep -qx "$CONTAINER"; then
    echo "ERROR: $CONTAINER is not running. Start it with ./gooddog/dev.sh deploy" >&2
    exit 1
fi
wait_for_server

# --- train a dog to a known, non-trivial state -----------------------------
echo "Training a dog (tag=${TAG})..."
rc "forceload add 0 0" >/dev/null
rc "summon minecraft:wolf 0 100 0 {Tags:[\"${TAG}\"],Owner:[I;1,2,3,4],NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
await_dog

rc "gooddog bond $DOG" >/dev/null               # trained dog -> earns composure
rc "gooddog addxp $DOG 120" >/dev/null          # 25+40+55 -> level 3, 3 points
rc "gooddog unlock $DOG gooddog:crop_warden" >/dev/null
rc "gooddog unlock $DOG gooddog:thick_fur" >/dev/null

before_info="$(rc "gooddog info $DOG")"
before_composure="$(rc "gooddog composure $DOG")"
assert_contains "sanity: level-3 bonded dog has Manners composure before restart" \
    "$before_composure" "goals attached: [MANNERS]"
health_before="$(rc "attribute $DOG minecraft:generic.max_health get" | grep -oE '[0-9]+\.[0-9]+' | head -1)"
echo "  before: $before_info"
assert_contains "sanity: trained state is set before restart" "$before_info" "level 3 (0/70 XP), 1 point(s)"

# --- persist and restart the whole server ----------------------------------
echo "Flushing save and restarting the server..."
rc "save-all flush" >/dev/null
sleep 2
docker restart "$CONTAINER" >/dev/null
wait_for_server
# forceload is world-saved so the chunk (and our PersistenceRequired dog) comes
# back on its own; re-adding is a harmless belt-and-braces.
rc "forceload add 0 0" >/dev/null
await_dog

# --- verify the attachment and its effects survived ------------------------
echo "Verifying after restart..."
after_info="$(rc "gooddog info $DOG")"
health_after="$(rc "attribute $DOG minecraft:generic.max_health get" | grep -oE '[0-9]+\.[0-9]+' | head -1)"
echo "  after:  $after_info"

assert_contains "level and XP survived the restart" "$after_info" "level 3 (0/70 XP)"
assert_contains "unspent points survived the restart" "$after_info" "1 point(s)"
assert_contains "unlocked skill A1 survived the restart" "$after_info" "gooddog:crop_warden"
assert_contains "unlocked skill C1 survived the restart" "$after_info" "gooddog:thick_fur"

# Equal max health before and after proves SkillGoalManager re-applied Thick
# Fur's transient modifier on entity load (it isn't saved in NBT itself).
delta="$(awk "BEGIN { printf \"%.0f\", ${health_after:-0} - ${health_before:-0} }")"
assert_contains "Thick Fur effect re-applied on load (max health unchanged)" \
    "delta=${delta}" "delta=0"

# Composure bands ride the same SkillGoalManager.sync() re-apply path as skills,
# so the level-gated goal-set must be back after the restart.
assert_contains "composure band re-attached on load" \
    "$(rc "gooddog composure $DOG")" "band MANNERS (level 3), goals attached: [MANNERS]"

echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
