# Hearthfolk — status board

Where the villager mod stands and what's next. Current-state only (history is in
git). Spec authority is [VILLAGE_MOD_IDEA.md](../VILLAGE_MOD_IDEA.md); dev/test
flow in [DEV.md](DEV.md) + [TESTING.md](TESTING.md). Touches New Haven lanes 05
(Structures & Loot) and 06 (Multiplayer Economy).

## Status: stores model built and verified; the trading screen is the shopfront

v1 players buy from the villager's vanilla trading screen, backed by real
per-village stores — offers rebuilt from stock on interact, remaining uses =
stock/batch, items visibly sell out and restock (RuneScape-shop simple). The
posture is **predominantly server-side** (Law 6, ruling
[notes/hearthfolk-rulings-2026-07-10.md](../notes/hearthfolk-rulings-2026-07-10.md)
§2): v1 registers zero client content, but client-side additions are a
legitimate deliberate spend when a beat earns them. The shop-stand chassis is
parked in-tree behind `FarmersMarket.ENABLED` (always false in v1) for the
Farmer's Market branch (spec §6).

## Built & verified

- **Build harness** — JUnit + headless `gameTestServer`; shared `arena.nbt`
  template (this NeoForge has no `@EmptyTemplate`).
- **Economy core** (`economy/`, `village/DayClock`) — conserved `Ledger`,
  `CapacityCurve`, `ProsperityTier`, `VillageEconomy`.
- **Village layer** (`village/`) — `VillageRegistry` SavedData, `Village`,
  per-item **`VillageStores`** (persisted NBT; `stores.total()` always equals
  the ledger's `foodStock` — settled on reconcile, deposits and trades move
  both), ledger wake reconciliation.
- **Offers from stores** (`shop/`) — pure `OfferBuilder`/`OfferSpec` (uses =
  stock/batch, scarcity pricing vs. the item's fair share of the cap, Town+
  ceiling shave per §4.1.4) + `VillageShop` rebuilding `MerchantOffers` on
  `PlayerInteractEvent.EntityInteract` (lazy, zero tick cost). Sell batches per
  role come from `role/StockTable` (`FarmerStock.TABLE` for v1).
- **Buy-offers** (`shop/OfferBuilder#buildBuys`, `role/farmer/FarmerBuy`) — the
  §3.4/§4.1.1 emerald faucet: the Farmer's buy list (wheat/carrot/potato/beetroot)
  joins the same interact-time rebuild as items-for-emeralds offers. Uses are
  capped by `Village#buyBudgetToday` = min(treasury, `dailyBuyCap` − spent today);
  the budget splits across entries by weight so the summed payout can never
  exceed the treasury (structural exploit kill, enforced in offer uses). Bought
  crops land in the stores as resellable stock; `TradeHooks` branches buy vs.
  sell on whether the offer's result is emeralds. Daily buy spend is tracked
  per-village and resets on ledger day-roll.
- **Trade hook** (`shop/TradeHooks`) — `TradeWithVillagerEvent` (no mixin)
  decrements stores and credits the treasury on a sell; on a buy it stocks the
  crops and debits the treasury.
- **Farmer role** (`role/`) — `RoleInstaller` (join hook, never replaces
  makeBrain; lazily discovers the village around the villager), pure `FarmPlan`
  decision fn (no claim step — deposits go straight to stores).
- **WORK theater — economy beat** (`role/farmer/FarmWork` + `TheaterDriver`) —
  the deposit half of §4.1.2: a `ServerTickEvent.Post` driver (throttled 20t)
  evaluates the tested `FarmPlan` for installed role villagers **only inside the
  §3.6 hibernation bubble** (a player within 128 of village center; unvisited
  villages resolve abstractly through the ledger instead) and runs
  `FarmWork.deposit` — moving carried sellables (past a seed reserve, §3.3) into
  the stores, crediting the ledger. Mixin-free, no `makeBrain` surgery, never
  fights vanilla navigation. Season read through `SeasonBridge` (Serene Seasons
  soft dep, §3.7; spring without it). Schedule bands route through `DayClock`.
  The **visual** walk/tend/fireside beats ride vanilla farmer AI and await the
  real-client morning pass (out of scope overnight).
- **Debug commands** (`command/HearthfolkCommands`, op-level 2, server-only) —
  `/hearthfolk stores [add]`, `/hearthfolk simulate <days>`,
  `/hearthfolk carry <villager> <item> <count>`, `/hearthfolk work <villager>`
  (force one WORK eval past the proximity gate),
  `/hearthfolk offers <villager>`, `/hearthfolk trade <villager> <index>`
  (real `notifyTrade` path). These are the RCON smoke's window into the loop.
- **Real environment survey** (`role/farmer/FarmlandSurvey`) — scans
  **planted** farmland blocks (a `minecraft:crops`-tagged crop on the
  farmland; moisture irrelevant, ruling 2026-07-10 §1) within the village
  radius (server-side, sync, never per-tick). A tilled-but-empty field is
  worth zero capacity. `Village` caches the result with a `lastSurveyDay`
  field (persisted to NBT); `isSurveyStale()` triggers on first wake and
  every 7 days. `TheaterDriver` refreshes the survey on wake and reconciles
  the ledger with the live numbers (§3.5/§3.6).
- **Harvest-fed awake days** (ruling 2026-07-10 §1) — while a village is at
  theater fidelity, production is what the tend beat actually harvested: the
  deposit beat banks real inventory into the stores, and day rollovers settle
  through `Ledger.resolveTheaterDay` / `Village.reconcileAwakeTo` (trickle,
  consumption, imports, caps — **no closed-form production term**, which
  would double-count the live deposits). `TheaterDriver` tracks the
  fidelity with a non-persisted `Village.awake` flag: waking from hibernation
  fast-forwards the gap in closed form, then switches to theater settling;
  restarts reconcile downtime as hibernation (honest — no theater ran).
  Awake is exact, asleep is expected value, both fed by the same planted
  fields — the §3.6 honesty guarantee.
- **Tests green** — **74 JUnit tests** (`./dev.sh test`): ledger conservation
  invariants (incl. `withBuy` food-in/emeralds-out clamp, theater-day
  no-formula-production, live-deposit + theater-day == abstract-day parity),
  `VillageStores` item conservation under random op sequences, `OfferBuilder`
  never-oversell + price monotonicity + buy-payout-never-exceeds-budget,
  FarmPlan, DayClock, FishPlan (all §4.2 decision branches including thunder
  override, year-round anchor, and the winter shorter-hours rows), `FishTuning`
  (rain shortens the catch interval), `FishSpotScore` (spot predicate: depth
  gate, stand gate, dock-over-shore preference), `EnvSurveyTest`
  (capacity→yield pipeline, zero-capacity scarcity, season scaling, survey
  validation).
- **§4.1 acceptance — automated** (`gametest/RoleGameTests`) — 8 tests: farmer
  death leaves the stores intact and a replacement joins the same village (no
  orphaned state, §4.1.5); cured (zombify round-trip) farmer reinstalls into the
  same village, no duplicate; wake reconciliation fast-forwards the ledger and
  settles `stores.total() == foodStock`; buy-offer faucet works and debits
  treasury; deposit keeps seed reserve. **26/26 GameTests green** including 7
  Fisher tests (role install, deposit-all-catch, producer-only offers, dock
  preferred over shoreline, no-water clean degrade, catch→reveal→bank→deposit
  chain, release restores empty hand) and 5 `EnvSurveyGameTests`
  (planted-farmland scan, bare-farmland zero capacity, live reconcile with real
  survey, awake-day banking without formula yield, stale-cache logic). The
  death→replacement path is also in the RCON smoke.
- **Verified live** — `scripts/hearthfolk-smoke.sh` (RCON) **21/21**: summon
  farmer → village + empty stores discovered → 5 simulated ledger days stock
  the stores per the stock table → sell+buy offers rebuild (uses = stock/batch;
  buy uses capped by min(treasury, daily cap)) → forced sell decrements stores +
  credits treasury → forced buy stocks crops + debits treasury → buy budget
  shrinks by the spend → a farmer carrying a harvest at a work band deposits it
  into the stores (WORK beat) → farmer death, replacement inherits the village +
  stores and sells from them.
- **Parked (in-tree, compiling, gated off)** — `ShopStandBlock` + BE,
  `ShopClaim`/`StandClaims`, stand GameTests (self-skip while parked), stand
  assets moved to `parked/farmers-market/` so the jar ships no client files.

## Fisher — built (§4.2 full behavior chain, v1 particle/sound stagecraft)

The showpiece runs end-to-end: locate → walk → stand at the water's edge → cast
→ particle/sound loop → catch → reveal → bank → deposit. **v1 is particles +
sound; no bobber entity, no sitting** (captain rulings 2026-07-10 §3 — the old
owner-type bobber mixin spike is retired; a first-class `VillagerBobberEntity` +
renderer is a separate follow-up lane).

- `role/fisher/FisherStock.TABLE` — cod/salmon/cooked variants/tropical fish.
- `role/fisher/FishSnapshot` + `FishPlan` — pure decision (§9.1): dawn–midday →
  FISH; AFTERNOON → DEPOSIT_CATCH; DUSK → GO_MEET; NIGHT → REST; thunder →
  go-home; year-round anchor. **Winter override (§4.2.3)**: no dawn fishing
  (late start) + midday fire warm-up (idle), still fishes morning + afternoon.
- `role/fisher/FishSpotScore` (pure) + `LocateFishingSpot` (world scan) —
  `LocateFishingSpot` (§4.2.2): solid block adjacent to water ≥2 deep within the
  leash, **plank/fence docks preferred, never required** — structure-mod docks
  qualify for free. No qualifying water → empty → the Fisher degrades cleanly,
  catch honestly zero, spot search re-runs daily (a player-dug pool upgrades him
  for real).
- `role/fisher/FisherGoFish` — the `GoFish` stagecraft state machine: rod in
  main hand, cast swing, splash/bubble particles + vanilla fishing ambience at
  the bob point, periodic catch (rolls `gameplay/fishing/fish`), **~30-tick
  catch reveal** (fish held in hand before banking), clean `release` restoring
  an empty hand (rod drop chance 0 → never litters on death).
- `role/fisher/FisherDriver` — `ServerTickEvent.Post` driver (throttled 4t,
  inside the §3.6 hibernation bubble): `FishPlan` dispatch, rain shortens the
  catch interval, thunder sends home, `EntityLeaveLevelEvent` releases the
  stance on chunk-unload/death. `TheaterDriver` now runs the farm beat for the
  FARMER role only; the Fisher drives itself.
- `role/fisher/FishWork.deposit` — moves all catch to stores, no seed reserve;
  feeds the awake-day ledger honestly (same shape as the Farmer's harvest
  deposits, via `reconcileAwakeTo`).
- `RoleInstaller` installs Fisher on `FISHERMAN` join; `VillageShop` dispatches
  the stock table per role; buy faucet is Farmer-only (Fisher is producer-only).
- Debug: `/hearthfolk fish <villager>` — locate + roll one catch into inventory
  past the proximity gate (RCON window; RCON can't watch the particle beat).

The catch→reveal→bank→deposit chain is verified on a real GameTest server (it
banked an actual loot-rolled fish). The `:25900` natural-terrain RCON smoke and
the live-client visual pass are **deferred to NEEDS-EYES** — the shared
`new-haven-hearthfolk-test` container was in use by another lane
(`hearthfolk-farmer`) and is not this lane's to tear down.

**Flagged (NEEDS-CAPTAIN):** the generic `SeasonOverride` config machinery
(behaviors note §5) does not exist yet — the winter Fisher rows are hardcoded in
`FishPlan` for now, to lift into data when that machinery lands. The "midday
fire warm-up" is modeled as idle (no fire POI is guaranteed — environment
contract); a real heat-seek awaits a shared fireside beat.

## Next up (resume here)

1. **WORK theater — visual beats** (Farmer) — walk/tend/fireside pathfinding.
   Needs real-client morning pass; currently rides vanilla farmer AI.
2. **Acceptance needing a client** — farmer visibly tends/walks/deposits; works
   in a Tidal Towns / Towns and Towers village; profiler.
3. **Fisher stagecraft** (§4.2.2) — bobber mixin spike unblocks GoFish, then
   sit/cast/reel cycle. Client render unknown on NEEDS-EYES.
4. **Forester** (§4.3) after Fisher stagecraft.

## Open threads / blockers

- **GameTest gate now unblocked** — `gradle.properties` adds
  `-Djava.net.preferIPv4Stack=true`; asset fetch succeeds, 17/17 GameTests
  green. Structure files are named per NeoForge's class-prefix convention
  (`<classname_lowercase>.<template>.nbt`).
- **`/hearthfolk simulate` uses `DEBUG_SURVEY`** (capacity 64 / 1 worker / 1
  mouth) — intentional: the debug command needs predictable numbers for RCON
  smoke assertions. Live play uses the real survey via `TheaterDriver`.
- **DayClock is load-bearing** — pack runs a stretched Better Days day
  (25m/10m, §3.7). `DayClock` works in dayTime (0–24000) space so bands are
  unaffected, but all schedule constants must keep routing through it.
- **Ledger numbers are placeholders** (§8.2) — tune once the Farmer loop is
  playable for "steady state without players, growth with them."
- **Village rarity pairs with this** — controlled village count in the 40k×40k
  world is HavenGen's job (spec §6b: spacing + site-quality filter); rare
  villages make per-village shops matter. Village arrival title cards
  (Traveler's Titles-style flavor) noted in §6 deferred.

## Resume commands

```sh
cd hearthfolk
./dev.sh test                 # 60 JUnit tests (economy, stores, offers, buys, FarmPlan, FishPlan, EnvSurvey)
./dev.sh gametest             # 22 GameTests (Harness + RoleGameTests + FisherGameTests + EnvSurveyGameTests)
./dev.sh deploy               # build jar + start test server on :25900
./scripts/hearthfolk-smoke.sh # RCON gate — full Farmer loop, 21 assertions
```

Reusable NeoForge/testing findings from this milestone (env gotchas, patterns,
decisions) are harvested to `~/workflow-exports/2026-07-07-hearthfolk-farmer-overnight.md`.
