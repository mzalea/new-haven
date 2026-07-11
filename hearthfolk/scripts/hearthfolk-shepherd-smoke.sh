#!/usr/bin/env bash
#
# Hearthfolk Shepherd in-game smoke test — the flock loop (spec §5.2).
#
# Boots (or reuses) the throwaway NeoForge test server and drives a real
# shear + breed + deposit day over RCON, asserting on command output. The
# headless GameTests cover the same effects; this runs them against a *real*
# server (real datapack tag load, real jar) where the moddev GameTest asset
# download may be blocked. RCON has no player entity, so /hearthfolk shepherd
# runs one flock beat past the hibernation gate and the driver cooldowns.
#
# Loop proven: summon shepherd → village discovered → feed stocked → sheep
# summoned → shepherd shears real sheep (wool banked) → deposits wool to the
# stores → breeds a pair under the cap, decrementing feed → the flock grows.
#
# Usage:
#   hearthfolk/scripts/hearthfolk-shepherd-smoke.sh
#   KEEP_UP=1 hearthfolk/scripts/hearthfolk-shepherd-smoke.sh
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-hearthfolk-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/compose.hearthfolk-test.yml"

# A flat, forceloaded test plot up in the air so terrain never interferes.
PX=$(( (RANDOM % 100) * 512 + 1536 )); PY=100; PZ=$(( (RANDOM % 100) * 512 + 1536 ))
SX=$PX; SY=$((PY + 1)); SZ=$((PZ + 2))
TAG_SHEP="hf_smoke_shepherd"
TAG_SHEEP="hf_smoke_sheep"
SEL="@e[tag=$TAG_SHEP,limit=1]"
AT_PLOT="execute positioned $SX $SY $SZ run"

pass=0
fail=0

rc() {
    local out
    out="$(docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null | tr -d '\r' | sed 's/\x1b\[[0-9;]*m//g')"
    if [[ -z "$out" ]]; then
        sleep 1
        out="$(docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null | tr -d '\r' | sed 's/\x1b\[[0-9;]*m//g')"
    fi
    printf '%s' "$out"
}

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

assert_not_contains() {
    local label="$1" actual="$2" unexpected="$3"
    if [[ "$actual" != *"$unexpected"* ]]; then
        printf '  \033[32mPASS\033[0m %s\n' "$label"; pass=$((pass + 1))
    else
        printf '  \033[31mFAIL\033[0m %s\n' "$label"
        printf '       unexpected substring: %s\n' "$unexpected"
        printf '       actual:               %s\n' "$actual"
        fail=$((fail + 1))
    fi
}

container_running() {
    docker ps --filter "name=$CONTAINER" --format '{{.Names}}' | grep -qx "$CONTAINER"
}
server_done() { docker exec "$CONTAINER" rcon-cli list >/dev/null 2>&1; }
wait_for_server() {
    echo "Waiting for server to answer on RCON..."
    for _ in $(seq 1 60); do server_done && return 0; sleep 5; done
    echo "ERROR: server never came up on RCON." >&2
    docker logs --tail 30 "$CONTAINER" >&2; exit 1
}

# --- ensure a server is up -------------------------------------------------
if ! container_running; then
    echo "Container not running; starting via compose..."
    docker compose -f "$COMPOSE_FILE" up -d
    STARTED_HERE=1
    wait_for_server
elif ! server_done; then
    wait_for_server
fi

# --- fixtures --------------------------------------------------------------
echo "Building test plot at $PX $PY $PZ ..."
rc "kill @e[tag=$TAG_SHEP]" >/dev/null || true
rc "kill @e[tag=$TAG_SHEEP]" >/dev/null || true
rc "forceload add $PX $PZ" >/dev/null
rc "fill $((PX-3)) $PY $((PZ-3)) $((PX+3)) $PY $((PZ+3)) minecraft:stone" >/dev/null
rc "fill $((PX-3)) $((PY+1)) $((PZ-3)) $((PX+3)) $((PY+3)) $((PZ+3)) minecraft:air" >/dev/null

echo "Running assertions..."

# 1. Summon a shepherd: on join the role installs and a village record is
#    discovered around it (spec §3.1, §5.2).
rc "summon minecraft:villager $SX $SY $SZ {Tags:[\"$TAG_SHEP\"],NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b,VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:shepherd\",level:1}}" >/dev/null

village=""
for _ in $(seq 1 40); do
    village="$(rc "$AT_PLOT hearthfolk stores")"
    [[ "$village" == *"tier="* ]] && break
    sleep 0.5
done
assert_contains "shepherd spawn discovers a village (role install, §3.1)" "$village" "tier="
assert_contains "fresh village stores are empty" "$village" "total=0: (empty)"

for _ in $(seq 1 40); do
    [[ "$(rc "execute if entity $SEL")" == *"passed"* ]] && break
    sleep 0.5
done

# 2. The shepherd is a producer with a small wheat-feed buy faucet (§5.2).
offers="$(rc "$AT_PLOT hearthfolk offers $SEL")"
assert_contains "shepherd buys wheat as feed (§5.2 buy faucet)" \
    "$offers" "buys 4x minecraft:wheat"

# 3. Stock feed and summon two white sheep beside the shepherd (the flock).
rc "$AT_PLOT hearthfolk stores add minecraft:wheat 4" >/dev/null
rc "summon minecraft:sheep $((SX+1)) $SY $SZ {Tags:[\"$TAG_SHEEP\"],NoAI:1b,PersistenceRequired:1b,Color:0b}" >/dev/null
rc "summon minecraft:sheep $((SX-1)) $SY $SZ {Tags:[\"$TAG_SHEEP\"],NoAI:1b,PersistenceRequired:1b,Color:0b}" >/dev/null
sleep 1

# 4. Morning band: the shepherd shears a real, ready sheep — wool is banked.
rc "time set 3000" >/dev/null
shear1="$(rc "$AT_PLOT hearthfolk shepherd $SEL")"
assert_contains "morning beat with a flock is a shear (§5.2 ShearFlock)" \
    "$shear1" "action=SHEAR_FLOCK"
assert_contains "the flock scan finds both sheep" "$shear1" "flock=2"
assert_not_contains "shearing actually banked wool" "$shear1" "sheared wool=0"
rc "$AT_PLOT hearthfolk shepherd $SEL" >/dev/null   # shear the second sheep

# 5. Midday band: the shepherd deposits the banked wool into the stores.
rc "time set 7000" >/dev/null
deposit="$(rc "$AT_PLOT hearthfolk shepherd $SEL")"
assert_contains "midday beat with carried wool is a deposit (§5.2 Deposit)" \
    "$deposit" "action=DEPOSIT"
assert_not_contains "the deposit banked some wool" "$deposit" "deposited=0"
stores="$(rc "$AT_PLOT hearthfolk stores")"
assert_contains "sheared wool lands in the village stores" "$stores" "minecraft:white_wool="

# 6. Morning band, sheep already sheared: the beat tends and breeds a pair
#    under the cap, decrementing the wheat feed (§5.2 TendFlock, cap-gated).
rc "time set 3200" >/dev/null
breed="$(rc "$AT_PLOT hearthfolk shepherd $SEL")"
assert_contains "with both sheep sheared the beat tends the flock" \
    "$breed" "action=TEND_FLOCK"
assert_contains "a fed pair under the cap breeds a lamb (§5.2)" "$breed" "bred=true"
assert_contains "breeding decrements the wheat feed by two" "$breed" "feed=2"

# 7. The flock has grown — the next scan sees the new lamb.
sleep 1
grown="$(rc "$AT_PLOT hearthfolk shepherd $SEL")"
assert_contains "the bred lamb joins the flock (population grew)" "$grown" "flock=3"

# --- teardown --------------------------------------------------------------
rc "time set 6000" >/dev/null || true
rc "kill @e[tag=$TAG_SHEP]" >/dev/null || true
rc "kill @e[tag=$TAG_SHEEP]" >/dev/null || true
rc "forceload remove $PX $PZ" >/dev/null || true
if [[ "${KEEP_UP:-0}" != "1" ]] && [[ "${STARTED_HERE:-0}" == "1" ]]; then
    docker compose -f "$COMPOSE_FILE" stop
fi

echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
