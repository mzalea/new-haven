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
- **Tests green** — **60 JUnit tests** (`./dev.sh test`): ledger conservation
  invariants (incl. `withBuy` food-in/emeralds-out clamp, theater-day
  no-formula-production, live-deposit + theater-day == abstract-day parity),
  `VillageStores` item conservation under random op sequences, `OfferBuilder`
  never-oversell + price monotonicity + buy-payout-never-exceeds-budget,
  FarmPlan, DayClock, FishPlan (all §4.2 decision branches including thunder
  override + year-round anchor), `EnvSurveyTest` (capacity→yield pipeline,
  zero-capacity scarcity, season scaling, survey validation).
- **§4.1 acceptance — automated** (`gametest/RoleGameTests`) — 8 tests: farmer
  death leaves the stores intact and a replacement joins the same village (no
  orphaned state, §4.1.5); cured (zombify round-trip) farmer reinstalls into the
  same village, no duplicate; wake reconciliation fast-forwards the ledger and
  settles `stores.total() == foodStock`; buy-offer faucet works and debits
  treasury; deposit keeps seed reserve. **22/22 GameTests green** including the
  3 Fisher tests and 5 `EnvSurveyGameTests` (planted-farmland scan,
  bare-farmland zero capacity, live reconcile with real survey, awake-day
  banking without formula yield, stale-cache logic). The death→replacement
  path is also in the RCON smoke.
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

## Fisher scaffolding — built (§4.2 basics)

Pure decision core, stock table, deposit executor, role install, GameTests:

- `role/fisher/FisherStock.TABLE` — cod/salmon/cooked variants/tropical fish
- `role/fisher/FishSnapshot` + `FishPlan` — pure decision (§9.1): dawn–midday
  → FISH; AFTERNOON → DEPOSIT_CATCH; DUSK → GO_MEET; NIGHT → REST; thunder →
  go-home; year-round anchor (§4.2.3, no winter idle unlike Farmer)
- `role/fisher/FishWork.deposit` — moves all catch to stores, no seed reserve
- `role/fisher/FisherGoFish` — scaffold placeholder (stagecraft; blocked on
  owner-type bobber mixin spike, §4.2.2, on NEEDS-EYES)
- `RoleInstaller` now installs Fisher on `FISHERMAN` profession join
- `VillageShop` dispatches stock table per role; buy faucet is Farmer-only
  (Fisher is producer-only)

## Butcher — built (§5.1)

The first stores-consuming producer: raw meat and fish in the village stores
convert into Farmer's Delight dishes, `dishYield = min(rawAvailable, cookCap ×
seasonMult)`; no raw input → no dishes.

- **Conversion core** (`role/butcher/ButcherCook` + `Village#convertInStores`)
  — pure, deterministic day planner: each dish declares its honest raw inputs
  (a grilled salmon needs salmon); a day round-robins the dish list consuming
  one raw unit per dish until `cookCap × seasonMult` (spring/summer 100%,
  autumn 120% glut, winter 80% — hardcoded rows like the Fisher's until
  `SeasonOverride` machinery exists) or the raw runs out. Conversion is 1:1
  and stores-atomic, so `stores.total() == foodStock` holds at every instant —
  conservation by construction, property-tested over 500 random stores.
- **Both fidelities, same arithmetic** — awake days convert one dish per
  hearth cycle as the theater performs it (`ButcherWork.cookOne`); on wake,
  `TheaterDriver` settles the hibernation gap with the identical closed form
  (`ButcherWork.resolveAsleepDays`), gated on butchers with a claimed smoker.
- **The headline buy faucet** (`role/butcher/ButcherBuy` via the Farmer's
  `OfferBuilder#buildBuys` machinery, not forked) — vanilla
  cod/salmon/beef/porkchop/mutton/chicken plus a curated Aquaculture
  common-staple subset (no `#aquaculture:fish` tag exists, and
  `MerchantOffer` costs are per-item anyway — verified against
  Aquaculture-1.21.1-2.7.21; full 27-species enumeration would shred the
  daily budget split). Same village-level daily budget as the Farmer's list.
- **Sell table** (`role/butcher/ButcherStock`) — six mid-tier FD dishes
  (fish_stew, baked_cod_stew, grilled_salmon, barbecue_stick, bacon_and_eggs,
  mutton_wrap), ids verified against FarmersDelight-1.21.1-1.3.2. No
  signature/buff dishes (TABLE_SPEC: the cook is a player role).
- **Beats** (`role/butcher/ButcherTheater` + `ButcherDriver`, FisherDriver
  pattern) — dawn `MarketWalk` (to the Fisher, else the Farmer, alternating
  by day parity; else meeting point; else skip and start the hearth early),
  morning/afternoon `HearthLoop` (stand at the claimed smoker: swings, cosy
  smoke, smoker sizzle with per-villager jitter, raw-in/cooked-out held-item
  honesty from what the stores actually hold, one conversion per ~400t
  cycle), midday `MealDisplay` (carry the latest dish to the meeting point,
  else beside the smoker, else skip — displayed, never offered). Deposit is
  implicit: the conversion is stores-atomic, so there is no carry-home leg.
  Degradations per the environment contract: no smoker → no hearth theater
  and no cooking (the generic ambient fallback row is the job-site-beat
  lane's to install when it lands); empty stores → stand at the cold smoker,
  no swings, hand empty.
- **Tests** — 13 new JUnit (conversion invariants + conservation property +
  plan/schedule fallbacks; 75 total green) and 6 new GameTests (role install,
  sell-raw→dishes-in-offers end to end through a real `notifyTrade`, buy
  payout ≤ budget, hearth beat converts with honest held item + clean
  release, empty-stores skip, no-meeting-point display fallback; 28 total
  green). FD/Aquaculture are not on the test classpath, so dish offers assert
  at the registry-free `OfferSpec` layer.
- **Verified live** (2026-07-10, :25900 test server, hearthfolk-only jar) —
  summoned butcher → village discovered (treasury 16, budget 8) → 8 buy
  offers totalling exactly the budget → sold 32 raw over real trades →
  **buy offers rebuilt to zero at exactly 8 emeralds spent** →
  `/hearthfolk cook` day cooked 8 dishes (spring cap), stores total conserved
  at 32 → offers rebuilt with 5 dish sells at scarcity pricing. Stores and
  conversion are string-keyed, so the FD-less server exercises the full chain;
  dish `MerchantOffer`s themselves need the full pack (ids verified against
  the pack's jars). Test server left running for a feel pass.
- **`/hearthfolk cook`** — debug command running one closed-form butcher
  cook-day at the caller's village, the RCON window past the proximity gate.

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
