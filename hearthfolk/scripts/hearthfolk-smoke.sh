#!/usr/bin/env bash
#
# Hearthfolk in-game smoke test.
#
# Boots (or reuses) the throwaway NeoForge test server and drives the shop-stand
# + role chassis over RCON with plain vanilla commands, asserting on world state.
# This is the integration layer that the headless GameTests also cover, run here
# against a *real* server so it works even where the moddev GameTest asset
# download is blocked. It proves the §4.1 bring-up acceptance directly:
# hand-place a stand, spawn a farmer, the farmer claims the stand.
#
# Usage:
#   hearthfolk/scripts/hearthfolk-smoke.sh           # reuse a running server, else start it
#   KEEP_UP=1 hearthfolk/scripts/hearthfolk-smoke.sh # leave the server up afterwards
#
# Exit status is 0 only if every assertion passes.

set -euo pipefail

CONTAINER="new-haven-hearthfolk-test"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
COMPOSE_FILE="$REPO_ROOT/compose.hearthfolk-test.yml"

# A flat, forceloaded test plot up in the air so terrain never interferes.
PX=8; PY=100; PZ=8              # platform corner / stand sits at PY+1
STAND="$PX $((PY + 1)) $PZ"
FARMER_X=$PX; FARMER_Y=$((PY + 1)); FARMER_Z=$((PZ + 2))
TAG_FARMER="hf_smoke_farmer"

pass=0
fail=0

rc() { docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null | tr -d '\r' | sed 's/\x1b\[[0-9;]*m//g'; }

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
        printf '       did not want substring: %s\n' "$unexpected"
        printf '       actual:                 %s\n' "$actual"
        fail=$((fail + 1))
    fi
}

container_running() {
    docker ps --filter "name=$CONTAINER" --format '{{.Names}}' | grep -qx "$CONTAINER"
}
server_done() {
    docker logs "$CONTAINER" 2>&1 | grep -q 'Done ([0-9.]*s)!'
}
wait_for_server() {
    echo "Waiting for server to report Done..."
    for _ in $(seq 1 60); do server_done && return 0; sleep 5; done
    echo "ERROR: server never reached 'Done'." >&2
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
rc "kill @e[tag=$TAG_FARMER]" >/dev/null || true
rc "forceload add $PX $PZ" >/dev/null
rc "fill $((PX-2)) $PY $((PZ-2)) $((PX+2)) $PY $((PZ+2)) minecraft:stone" >/dev/null
rc "fill $((PX-2)) $((PY+1)) $((PZ-2)) $((PX+2)) $((PY+3)) $((PZ+2)) minecraft:air" >/dev/null

# --- assertions ------------------------------------------------------------
echo "Running assertions..."

# 1. The mod-shipped block registers and places.
assert_contains "shop_stand block places (registration works)" \
    "$(rc "setblock $STAND hearthfolk:shop_stand")" "Changed the block"

# 2. A fresh stand has a block entity but no owner yet.
stand_fresh="$(rc "data get block $STAND")"
assert_contains "stand has a hearthfolk block entity" "$stand_fresh" "hearthfolk:shop_stand"
assert_not_contains "fresh stand is unclaimed (no owner)" "$stand_fresh" "owner"

# 3. Summon a farmer next to the stand; on join the role installs and it claims.
rc "summon minecraft:villager $FARMER_X $FARMER_Y $FARMER_Z {Tags:[\"$TAG_FARMER\"],NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b,VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:farmer\",level:1}}" >/dev/null

# Give the join event a couple of ticks to run the installer + claim.
claimed=""
for _ in $(seq 1 20); do
    claimed="$(rc "data get block $STAND")"
    [[ "$claimed" == *"owner"* ]] && break
    sleep 0.5
done

assert_contains "farmer claims the nearby stand on spawn (§4.1 bring-up)" \
    "$claimed" "owner"

# 4. Re-reading is stable (claim persisted on the BE).
assert_contains "claim is stored on the stand block entity" \
    "$(rc "data get block $STAND")" "owner"

# --- teardown --------------------------------------------------------------
rc "kill @e[tag=$TAG_FARMER]" >/dev/null || true
rc "setblock $STAND minecraft:air" >/dev/null || true
rc "forceload remove $PX $PZ" >/dev/null || true
if [[ "${KEEP_UP:-0}" != "1" ]] && [[ "${STARTED_HERE:-0}" == "1" ]]; then
    docker compose -f "$COMPOSE_FILE" stop
fi

# --- report ----------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
