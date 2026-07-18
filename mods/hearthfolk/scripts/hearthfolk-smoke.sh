#!/usr/bin/env bash
#
# Hearthfolk in-game smoke test — the stores model (spec §3.3/§3.4).
#
# Boots (or reuses) the throwaway NeoForge test server and drives the village
# stores + offers + trade loop over RCON, asserting on command output. This is
# the integration layer that the headless GameTests also cover, run here against
# a *real* server so it works even where the moddev GameTest asset download is
# blocked. RCON cannot open a trading screen, so the /hearthfolk debug commands
# are the window: they exercise the same OfferBuilder/TradeHooks code paths a
# player does (the forced trade goes through the real notifyTrade →
# TradeWithVillagerEvent chain).
#
# Loop proven: summon farmer → village + stores exist → ledger simulation
# stocks the stores → offers rebuild from stock (uses = stock/batch) → a
# completed trade decrements stores and credits the treasury.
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
# Random location each run: villages persist in SavedData (merge radius 96),
# so a fresh plot guarantees a fresh village even against a reused world.
PX=$(( (RANDOM % 100) * 512 + 1024 )); PY=100; PZ=$(( (RANDOM % 100) * 512 + 1024 ))
FARMER_X=$PX; FARMER_Y=$((PY + 1)); FARMER_Z=$((PZ + 2))
TAG_FARMER="hf_smoke_farmer"
SEL="@e[tag=$TAG_FARMER,limit=1]"
# Village-scoped commands run positioned at the farmer (the village center).
AT_PLOT="execute positioned $FARMER_X $FARMER_Y $FARMER_Z run"

pass=0
fail=0

# One retry on empty output: rcon-cli can transiently return nothing (e.g.
# during an autosave) and an empty string would fail every substring assert.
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

container_running() {
    docker ps --filter "name=$CONTAINER" --format '{{.Names}}' | grep -qx "$CONTAINER"
}
# RCON answering = server fully booted. (Scanning `docker logs` for the boot
# "Done" line breaks once log rotation drops it.)
server_done() {
    docker exec "$CONTAINER" rcon-cli list >/dev/null 2>&1
}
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
rc "kill @e[tag=$TAG_FARMER]" >/dev/null || true
rc "forceload add $PX $PZ" >/dev/null
rc "fill $((PX-2)) $PY $((PZ-2)) $((PX+2)) $PY $((PZ+2)) minecraft:stone" >/dev/null
rc "fill $((PX-2)) $((PY+1)) $((PZ-2)) $((PX+2)) $((PY+3)) $((PZ+2)) minecraft:air" >/dev/null

# --- assertions ------------------------------------------------------------
echo "Running assertions..."

# 1. Summon a farmer: on join the role installs and a village record (stores +
#    ledger, spec §3.1/§3.3) is discovered around it.
rc "summon minecraft:villager $FARMER_X $FARMER_Y $FARMER_Z {Tags:[\"$TAG_FARMER\"],NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b,VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:farmer\",level:1}}" >/dev/null

village=""
for _ in $(seq 1 40); do
    village="$(rc "$AT_PLOT hearthfolk stores")"
    [[ "$village" == *"tier="* ]] && break
    sleep 0.5
done
assert_contains "farmer spawn discovers a village (role install, §3.1)" \
    "$village" "tier=HAMLET"
assert_contains "fresh village stores are empty" "$village" "total=0: (empty)"

# The join event fires before the force-loaded chunk's entity storage finishes
# loading, so @e selectors can lag behind the summon — wait until the farmer is
# actually selectable before the entity-scoped assertions.
selectable=""
for _ in $(seq 1 40); do
    selectable="$(rc "execute if entity $SEL")"
    [[ "$selectable" == *"passed"* ]] && break
    sleep 0.5
done
if [[ "$selectable" != *"passed"* ]]; then
    echo "ERROR: summoned farmer never became selectable." >&2
fi

# 2. The ledger stocks the stores: 5 spring days at the debug survey
#    (production 32/day − consumption 4/day = +28/day → 140, Hamlet cap 192),
#    distributed per the Farmer stock table (weights 4:3:3:2:1).
sim="$(rc "$AT_PLOT hearthfolk simulate 5")"
assert_contains "5 simulated days produce a surplus into stores (§3.5)" \
    "$sim" "stores total=140"
stores="$(rc "$AT_PLOT hearthfolk stores")"
assert_contains "surplus distributed into wheat by the stock table" \
    "$stores" "minecraft:wheat=43"
assert_contains "surplus distributed into carrots by the stock table" \
    "$stores" "minecraft:carrot=32"

# 3. Offers rebuild from actual stock: 5 sell offers (one per stocked item) plus
#    4 treasury-funded buy offers (§3.4/§4.1.1). Wheat 43 / batch 4 = 10 uses.
#    Buy budget = min(treasury 21, dailyBuyCap 8) = 8, split 4 ways → 2 uses each.
offers="$(rc "$AT_PLOT hearthfolk offers $SEL")"
assert_contains "sell + buy offers rebuild from stores (§3.4)" \
    "$offers" "offers rebuilt: 9"
assert_contains "wheat sell offer has remaining uses = stock/batch" \
    "$offers" "sells 4x minecraft:wheat for 1 emerald(s), uses 10"
assert_contains "buy offer appears, uses capped by the treasury-funded budget (§4.1.1)" \
    "$offers" "buys 4x minecraft:wheat for 1 emerald(s), uses 2"
stores_budget="$(rc "$AT_PLOT hearthfolk stores")"
assert_contains "buy budget = min(treasury, daily cap) (§3.5)" \
    "$stores_budget" "buyBudget=8"

# 4. A completed trade (real notifyTrade → TradeWithVillagerEvent) decrements
#    the stores and credits the treasury (seed 16 + trickle 5 + 1 emerald paid).
trade="$(rc "$AT_PLOT hearthfolk trade $SEL 0")"
assert_contains "forced trade sells one wheat batch from the stores" \
    "$trade" "stores minecraft:wheat=39"
assert_contains "treasury credited with the emeralds paid (§3.5)" \
    "$trade" "treasury=22"

# 5. The next offer rebuild reflects the sale: 39 wheat / batch 4 = 9 uses.
offers2="$(rc "$AT_PLOT hearthfolk offers $SEL")"
assert_contains "offers visibly shrink after the sale (items sell out, §3.4)" \
    "$offers2" "4x minecraft:wheat for 1 emerald(s), uses 9"

# 6. The buy faucet (§3.4/§4.1.1): a completed buy offer (index 5 = the first
#    buy, wheat) puts the player's crops into the stores as resellable stock and
#    pays out one emerald. Treasury 22 − 1 = 21; wheat stores 39 + 4 = 43.
buy="$(rc "$AT_PLOT hearthfolk trade $SEL 5")"
assert_contains "bought crops land in the stores as resellable stock (§4.1.1)" \
    "$buy" "stores minecraft:wheat=43"
assert_contains "the village pays out emeralds from the treasury for a buy (§3.5)" \
    "$buy" "treasury=21"

# 7. Today's buy spend charges against the daily cap: budget 8 − 1 spent = 7,
#    and it stays clamped to the (now lower) treasury on the next rebuild.
after_buy="$(rc "$AT_PLOT hearthfolk stores")"
assert_contains "the daily buy budget shrinks by what was spent (§3.5 volume cap)" \
    "$after_buy" "buyBudget=7"

# 8. WORK theater deposit beat (§4.1.2): a farmer carrying a harvest at a work
#    band runs a DEPOSIT_TO_STORES plan and banks the crops into the stores.
#    Pin the clock to dawn (tick 1000) so the schedule band is deterministic.
rc "time set 1000" >/dev/null
carry="$(rc "$AT_PLOT hearthfolk carry $SEL minecraft:wheat 20")"
assert_contains "farmer carries a harvest in personal inventory (§3.3)" \
    "$carry" "sellables ready to deposit=20"
work="$(rc "$AT_PLOT hearthfolk work $SEL")"
assert_contains "at a work band the plan is a deposit run (§4.1.2)" \
    "$work" "band=DAWN season=SPRING action=DEPOSIT_TO_STORES"
assert_contains "the deposit banks all carried wheat" "$work" "deposited=20"
# Stores wheat was 43 after the buy; +20 deposited = 63.
after_work="$(rc "$AT_PLOT hearthfolk stores")"
assert_contains "deposited crops join the village stores (§3.3)" \
    "$after_work" "minecraft:wheat=63"

# 9. Farmer death → a replacement picks up with no orphaned state (§4.1.5). The
#    village record persists in SavedData independent of any villager; a new
#    farmer joining the same plot discovers the *same* village and its stores.
rc "kill $SEL" >/dev/null
rc "summon minecraft:villager $FARMER_X $FARMER_Y $FARMER_Z {Tags:[\"$TAG_FARMER\"],NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b,VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:farmer\",level:1}}" >/dev/null
replaced=""
for _ in $(seq 1 40); do
    replaced="$(rc "$AT_PLOT hearthfolk stores")"
    [[ "$replaced" == *"tier="* ]] && break
    sleep 0.5
done
assert_contains "the village and its stores survive the farmer's death (§4.1.5)" \
    "$replaced" "minecraft:wheat=63"
# The replacement must be a real role villager: its offers rebuild from the
# inherited stores (63 wheat / batch 4 = 15 uses).
for _ in $(seq 1 40); do
    [[ "$(rc "execute if entity $SEL")" == *"passed"* ]] && break
    sleep 0.5
done
reoffers="$(rc "$AT_PLOT hearthfolk offers $SEL")"
assert_contains "the replacement farmer sells from the inherited stores (§4.1.5)" \
    "$reoffers" "sells 4x minecraft:wheat for 1 emerald(s), uses 15"

# --- teardown --------------------------------------------------------------
rc "time set 6000" >/dev/null || true
rc "kill @e[tag=$TAG_FARMER]" >/dev/null || true
rc "forceload remove $PX $PZ" >/dev/null || true
if [[ "${KEEP_UP:-0}" != "1" ]] && [[ "${STARTED_HERE:-0}" == "1" ]]; then
    docker compose -f "$COMPOSE_FILE" stop
fi

# --- report ----------------------------------------------------------------
echo
echo "Results: $pass passed, $fail failed."
[[ "$fail" -eq 0 ]]
