#!/usr/bin/env bash
#
# gooddog-care.sh — RCON coverage for the XP blend + care loop (DOG_MOD_SPEC
# §3.1–3.2). Drives /gooddog bucket to assert per-bucket accrual, the daily cap,
# the balanced-diet (Liebig) level gate (feed-spam stalls), craving rotation on
# satisfy, and the bond meter rising. Each sub-test uses its own dog, sent home
# afterwards to free a party slot (party cap is 3).
#
#   ./scripts/gooddog-care.sh
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-gooddog-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/archive/compose.gooddog-test.yml"

TAG="gd_care_$$"
d() { echo "@e[type=minecraft:wolf,tag=${TAG}_$1,limit=1]"; }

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
    for n in 1 2 3 4 5; do rc "kill @e[type=minecraft:wolf,tag=${TAG}_$n]" >/dev/null 2>&1 || true; done
    rc "forceload remove 70 70" >/dev/null 2>&1 || true
    if [[ "$STARTED_HERE" == "1" && "${KEEP_UP:-0}" != "1" ]]; then
        docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" stop >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT

if ! container_running; then
    docker compose --project-directory "$REPO_ROOT" -f "$COMPOSE_FILE" up -d; STARTED_HERE=1; wait_for_server
elif ! server_done; then wait_for_server; fi

echo "Summoning care-test dogs (tag prefix=${TAG})..."
rc "forceload add 70 70" >/dev/null
# Clear any dogs left under our owner UUID by an interrupted run.
rc "kill @e[type=minecraft:wolf,nbt={Owner:[I;3,3,3,3]}]" >/dev/null 2>&1 || true
for n in 1 2 3 4 5; do
    rc "summon minecraft:wolf 7$n 100 70 {Tags:[\"${TAG}_$n\"],Owner:[I;3,3,3,3],NoAI:1b,NoGravity:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b}" >/dev/null
done
ready=0
for _ in $(seq 1 20); do
    [[ "$(rc "execute if entity $(d 5) run data get entity $(d 5) UUID")" == *"entity data"* ]] && { ready=1; break; }
    sleep 0.5
done
[[ "$ready" -eq 1 ]] || { echo "ERROR: dogs never became query-able." >&2; exit 1; }

echo "Running assertions..."

# --- 1. per-bucket accrual -------------------------------------------------
D=$(d 1); rc "gooddog bond $D" >/dev/null
rc "gooddog bucket $D meal 30" >/dev/null
rc "gooddog bucket $D activity 20" >/dev/null
rc "gooddog bucket $D time 10" >/dev/null
assert_contains "each source accrues into its own bucket" \
    "$(rc "gooddog info $D")" "buckets=30/20/10"
rc "gooddog home $D" >/dev/null

# --- 2. Liebig gate: feed-spam stalls, balanced diet levels ----------------
D=$(d 2); rc "gooddog bond $D" >/dev/null
rc "gooddog bucket $D meal 100" >/dev/null
assert_contains "pouring one bucket does not level the dog (Liebig gate)" \
    "$(rc "gooddog info $D")" "level 0"
assert_contains "the over-fed bucket still holds its XP" \
    "$(rc "gooddog info $D")" "buckets=100/0/0"
rc "gooddog bucket $D activity 30" >/dev/null
assert_contains "rounding out the neglected buckets finally levels the dog" \
    "$(rc "gooddog bucket $D time 30")" "[LEVEL UP]"
# level 1 cost 25 drained from all three: 100-25 / 30-25 / 30-25.
# Level 1 grants no point on the §5 points curve (first point at level 2).
assert_contains "level-up drains 25 from every bucket" \
    "$(rc "gooddog info $D")" "level 1 (0/40 XP), 0 point(s)"
assert_contains "residual XP stays in the buckets after leveling" \
    "$(rc "gooddog info $D")" "buckets=75/5/5"
rc "gooddog home $D" >/dev/null

# --- 3. daily cap ----------------------------------------------------------
D=$(d 3); rc "gooddog bond $D" >/dev/null
assert_contains "a single grant is capped at the daily limit" \
    "$(rc "gooddog bucket $D meal 200")" "capped at daily limit"
assert_contains "the meal bucket stops at the cap (120)" \
    "$(rc "gooddog info $D")" "buckets=120/0/0"
assert_contains "further meals the same day add nothing" \
    "$(rc "gooddog bucket $D meal 50")" "earned 0 meal XP"
rc "gooddog home $D" >/dev/null

# --- 4. craving rotation + bond rise ---------------------------------------
D=$(d 4); rc "gooddog bond $D" >/dev/null   # opens craving=meal, bond=0
assert_contains "satisfying the current craving pays a bond bonus and rotates it" \
    "$(rc "gooddog bucket $D meal 10")" "[craving satisfied!] — bond=6 craving=work"
assert_contains "a non-matching source still nudges bond but doesn't rotate" \
    "$(rc "gooddog bucket $D meal 10")" "bond=7 craving=work"
assert_contains "satisfying the new craving rotates again to walk" \
    "$(rc "gooddog bucket $D activity 10")" "[craving satisfied!] — bond=13 craving=walk"
rc "gooddog home $D" >/dev/null

# --- 5. streak: forgiving day-over-day return ------------------------------
D=$(d 5); rc "gooddog bond $D" >/dev/null
rc "gooddog setcare $D 0 0" >/dev/null
rc "gooddog bucket $D meal 5" >/dev/null      # establishes today; streak stays 0
assert_contains "first day of care leaves the streak at 0" \
    "$(rc "gooddog info $D")" "streak=0"
rc "time add 24000" >/dev/null                # advance one day
rc "gooddog bucket $D meal 5" >/dev/null      # returning the next day
assert_contains "returning the next day ticks the streak up (forgiving)" \
    "$(rc "gooddog info $D")" "streak=1"
rc "gooddog home $D" >/dev/null

echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
