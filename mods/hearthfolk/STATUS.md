# Hearthfolk — status board

Where the villager mod stands and what's next. Current-state only (history is in
git). Spec authority is [docs/specs/HEARTHFOLK_SPEC.md](../docs/specs/HEARTHFOLK_SPEC.md); dev/test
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
  role come from the data-driven stock tables (see below), read at interact
  time via `role/StockTables`.
- **Data-driven stock tables** (`role/StockLoader`, `StockCodec`, `StockTables`,
  ruling 2026-07-10 §3.2) — sell/buy tables live in
  `data/hearthfolk/stock_tables/<role>.json`, loaded on server datapack reload
  by a `SimpleJsonResourceReloadListener` (registered on
  `AddReloadListenerEvent`) so pack changes need no mod rebuild. The pure
  `StockCodec` parser validates row shape, id format, and positive numbers; a
  bad row is logged and skipped, never crashing the reload; registry existence
  is still checked at offer-build time. A role with no file gets an empty table
  plus a logged warning — the village still runs, offers just absent. Each JSON
  row maps 1:1 onto `StockTable.Entry` (`item`/`weight`/`batch_size`/`base_price`),
  so the file **is** the runtime table. Ships all seven working-role files
  (farmer, fisher, butcher, shepherd, lumberjack, herbalist, tinker) — no
  in-code stock table remains. Authoring tripwires at load: a `role` field
  disagreeing with the filename key, a file matching no installed role
  (`RoleInstaller.rolePaths()`), and duplicate item rows all warn loudly.
- **Data-driven season overrides** (`role/season/`, behaviors note §5) —
  per-role seasonal rows live in `data/hearthfolk/season_overrides/<role>.json`,
  loaded on the same reload lifecycle as the stock tables. Two expressible
  override kinds: `idle_bands` (schedule — bands the role sits out that season)
  and `work_mult_percent` (production multiplier, positive integer). Pure
  `SeasonOverrideCodec` parser, bad row = logged + skipped; a role with no file
  runs flat with one logged warning; role logic reads via
  `SeasonOverrides.idles(...)` / `workMultPercent(...)`. Ships `fisher.json`
  (winter: no dawn, idle midday), `butcher.json` (autumn 120 / winter 80 cook
  mult), `herbalist.json` (spring 120 brew mult) — all pure lifts of the
  previously hardcoded rows, parity-tested identical
  (`SeasonOverrideParityTest`). Lumberjack/Shepherd seasonal logic stays in
  plan code by design (action ordering / cooldown halving, not this shape).
  The stock-table `season_mult` field remains dormant and separate: it is
  typed for seasonal *stock/economy* skew, and giving it a second production
  meaning would overload one field — the stock-table schema owns that axis.
- **Buy-offers** (`shop/OfferBuilder#buildBuys`, buy list in `farmer.json`) — the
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
- **Tests green** — **106 JUnit tests** (`./dev.sh test`): the `StockCodec`
  parser (malformed JSON, invalid id, negative/zero numbers, mistyped fields,
  season_mult validation), ledger conservation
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
  treasury; deposit keeps seed reserve; a village serves offers from the
  data-driven table (Fisher cod offer at the file's batch size, wheat absent
  from the file never offered). **34/34 GameTests green** including 7
  Fisher tests (role install, deposit-all-catch, producer-only offers, dock
  preferred over shoreline, no-water clean degrade, catch→reveal→bank→deposit
  chain, release restores empty hand), 7 `AmbientBeatGameTests` (see the
  ambient tier below), and 5 `EnvSurveyGameTests` (planted-farmland scan,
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

## Fisher — built (§4.2 full behavior chain, v1 particle/sound stagecraft)

The showpiece runs end-to-end: locate → walk → stand at the water's edge → cast
→ particle/sound loop → catch → reveal → bank → deposit. **v1 is particles +
sound; no bobber entity, no sitting** (captain rulings 2026-07-10 §3 — the old
owner-type bobber mixin spike is retired; a first-class `VillagerBobberEntity` +
renderer is a separate follow-up lane).

- `data/hearthfolk/stock_tables/fisher.json` — cod/salmon/cooked variants/tropical fish.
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
- `RoleInstaller` installs Fisher on `FISHERMAN` join; `VillageShop` reads each
  role's stock table from `StockTables` by role path; the buy faucet runs for
  any role whose data file carries a `buys` list — only `farmer.json` does, so
  the Fisher stays producer-only.
- Debug: `/hearthfolk fish <villager>` — locate + roll one catch into inventory
  past the proximity gate (RCON window; RCON can't watch the particle beat).

The catch→reveal→bank→deposit chain is verified on a real GameTest server (it
banked an actual loot-rolled fish). The `:25900` natural-terrain RCON smoke and
the live-client visual pass are **deferred to NEEDS-EYES** — the shared
`new-haven-hearthfolk-test` container was in use by another lane
(`hearthfolk-farmer`) and is not this lane's to tear down.

The winter Fisher rows ride the season-override data
(`data/hearthfolk/season_overrides/fisher.json`, see the season-overrides
entry under Built & verified). The "midday fire warm-up" is modeled as idle
(no fire POI is guaranteed — environment contract); a real heat-seek awaits a
shared fireside beat (still flagged in NEEDS-CAPTAIN).

## Ambient tier — built (§5.7 generic job-site beat)

The cheapest whole-village win: one behavior makes every professioned villager
without a working role visibly work. No economy anywhere in this tier (roster
ruling 2026-07-10). Server-driven theater overlaid on vanilla AI — mixin-free,
no `makeBrain` surgery, same means `FarmWork` uses.

- **`role/ambient/JobSiteBeat`** — the beat: during the daytime work bands,
  face the villager's vanilla `JOB_SITE` POI (the one guaranteed world feature),
  swing every 60–100 ticks, a data-row particle every 2–3 swings, the data-row
  positional sound on its interval with per-villager ±25% jitter, the row's
  held item carried through the band, hand released at dusk. Winter drops the
  AFTERNOON band to the shared fireside idle. **Standing beat — sitting cut
  (ruling §3).** No `JOB_SITE` claimed → clean skip, vanilla still runs (§1b).
- **`role/ambient/BeatSchedule`** — pure per-villager timing (swing cadence,
  particle cadence, jittered sound interval); a windowed-boundary API so the
  10-tick-throttled driver never misses a swing between samples.
- **`role/ambient/AmbientBeatRegistry` + `AmbientBeatCodec`** — datapack rows
  at `data/hearthfolk/ambient_beats/<profession>.json`, loaded on reload, keyed
  by profession, bad rows logged+skipped. Ships `librarian` + `mason`;
  `AmbientBeatRow.FALLBACK` (furnace crackle, no item) is code-guaranteed so no
  villager — including modded professions — is ever inert.
- **`role/ambient/NitwitLeisure` (+ pure `NitwitPlan`)** — the no-job-block
  case: waterside idle (stand within 3 blocks of surface water, look at it),
  work-watch (walk near a working neighbour, look at them), or loiter near the
  meeting point, ending at a plain wander. Every target a self-tested predicate
  (§1b); waterside/work-watch weighted 60/40. Standing loiter, no seat.
- **`role/ambient/AmbientBeats`** — the installer wiring: classifies each
  villager (unemployed untouched, nitwit → leisure, working role → economy,
  else → job-site beat) against `RoleInstaller.isWorkingRoleProfession`.
- **`role/ambient/AmbientDriver`** — throttled `ServerTickEvent.Post`, scans
  villagers within 48 blocks of a player (proximity is the right gate — the
  output is only particles/sound) and runs the beat. Independent of the village
  registry: a hamlet of only librarians/nitwits has no ledger.
- **Tests** — 25 JUnit (codec parsing, schedule ranges/windowing, classifier,
  Nitwit chain) + 7 GameTests (professioned-no-role swings+holds at its POI,
  dusk release, winter fireside, no-POI clean skip, classifier routing, and the
  §1b degraded cases: bare village runs every beat, no error, unemployed
  untouched).
- **NEEDS-EYES:** whether a stock vanilla client renders a villager's main-hand
  held item, and how the particle/sound reads at distance, is unverified — see
  NEEDS-EYES.md. The economy-free theater is correct regardless; only the
  visual payoff needs a real client.

## Butcher — built (§5.1)

The first stores-consuming producer: raw meat and fish in the village stores
convert into Farmer's Delight dishes, `dishYield = min(rawAvailable, cookCap ×
seasonMult)`; no raw input → no dishes.

- **Conversion core** (`role/butcher/ButcherCook` + `Village#convertInStores`)
  — pure, deterministic day planner: each dish declares its honest raw inputs
  (a grilled salmon needs salmon); a day round-robins the dish list consuming
  one raw unit per dish until `cookCap × seasonMult` (spring/summer 100%,
  autumn 120% glut, winter 80% — rows ride
  `data/hearthfolk/season_overrides/butcher.json`) or the raw runs out. Conversion is 1:1
  and stores-atomic, so `stores.total() == foodStock` holds at every instant —
  conservation by construction, property-tested over 500 random stores.
- **Both fidelities, same arithmetic** — awake days convert one dish per
  hearth cycle as the theater performs it (`ButcherWork.cookOne`); on wake,
  `TheaterDriver` settles the hibernation gap with the identical closed form
  (`ButcherWork.resolveAsleepDays`), gated on butchers with a claimed smoker.
- **The headline buy faucet** (`stock_tables/butcher.json` buys, served via the
  Farmer's `OfferBuilder#buildBuys` machinery, not forked) — vanilla
  cod/salmon/beef/porkchop/mutton/chicken plus a curated Aquaculture
  common-staple subset (no `#aquaculture:fish` tag exists, and
  `MerchantOffer` costs are per-item anyway — verified against
  Aquaculture-1.21.1-2.7.21; full 27-species enumeration would shred the
  daily budget split). Same village-level daily budget as the Farmer's list.
- **Sell table** (`stock_tables/butcher.json` sells) — six mid-tier FD dishes
  (fish_stew, baked_cod_stew, grilled_salmon, barbecue_stick, bacon_and_eggs,
  mutton_wrap), ids verified against FarmersDelight-1.21.1-1.3.2. No
  signature/buff dishes (TABLE_SPEC: the cook is a player role). Both tables
  are data-driven like every other stocked role: `ButcherStockParityTest`
  pins the file's rows to the ported numbers, and a GameTest proves the
  tables arrive through the real datapack reload.
- **Beats** (`role/butcher/ButcherTheater` + `ButcherDriver`, FisherDriver
  pattern) — dawn `MarketWalk` (to the Fisher's real `FISHING_SPOT`, falling
  back to the Fisher himself when no spot qualifies; else the Farmer,
  alternating by day parity; else meeting point; else skip and start the hearth
  early),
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

## Lumberjack — built (§4.3, Dynamic Trees)

The forests-grow-back role on a `minecraft:fletcher` skin: plants real DT
saplings at the village edge and fells one mature DT tree per trip, replanting
at the stump. Proves the Day Trip chassis and DT integration.

- **DT integration behind one class** (`role/lumberjack/DynamicTrees`) —
  **no compile-time DT dependency, no mixin, no soft-dep** (lane brief §4). DT
  ships per-species blocks/items under `dynamictrees`/`dynamictreesplus`
  (`oak_sapling` block, `oak_branch` trunk block, `oak_seed` item); we resolve
  them by registry id and mutate the world directly. Planting places the
  `<species>_sapling` block (DT's own random tick grows it); felling flood-fills
  the connected DT branch/leaf blocks from a mature trunk (radius state property
  read by name), removes them, and credits a **computed** §8.2-placeholder log
  yield (`logYield`, capped at 6 — one tree never floods the store) — we never
  touch DT's loot path. Verified against
  **dynamictrees-neoforge-1.21.1-1.7.2** (the jar in the pack's mods folder).
- **Behaviors** — `PlantSaplingRounds` (walk the perimeter ring, plant spaced
  saplings, daily cap 3 / spring 6 / winter 0), `GroveTrip` (walk to the nearest
  mature trunk carrying an `iron_axe`, fell one tree, replant, **swap axe→log**
  at the fell midpoint and carry the log home — the held-item narration, lane
  brief §2), `LumberWork.deposit` (bank felled wood, no reserve). Driven by
  `LumberjackDriver` (FisherDriver pattern, throttled 20t): daily
  `LocateGrove` survey → pure `LumberjackPlan` → execute.
- **Seasonal schedule** (`LumberjackPlan`, §4.3.3) — spring plants first, autumn
  fells first, summer splits morning-fell/afternoon-plant, winter plants nothing
  and only rare fells. Stays in plan code even now that the season-override
  data machinery exists: this is action ordering, not the idle-band/multiplier
  shape the data deliberately limits itself to.
- **Honest awake/asleep split** (farming ruling §1) — awake deposits bank
  exactly the logs the real fell trip put in inventory; the asleep gap resolves
  closed-form in `TheaterDriver` (`LumberWork.resolveAsleepDays`), gated on the
  surveyed real mature-tree count (`LocateGrove.matureTrees`) — survey what
  exists, not what might, same shape as the planted-crop predicate.
- **Environment contract** (§1b) — no fellable tree → fell trips skip, planting
  rounds still run (the recovery path: he plants his own future stock); nowhere
  plantable either → the generic `JobSiteBeat` at the fletching table (`iron_axe`
  in hand, `crit`/`axe.strip`), wood honestly zero. Survey revalidates daily.
- **Stock** (`stock_tables/lumberjack.json`) — sells raw logs of local species +
  sticks (processed wood stays with a future Sawmill carpenter, §4.3.1). Buys
  nothing (producer). Loaded data-driven, no new loader.
- **Tests** — 12 new JUnit (`LumberjackPlan` full season×band×environment matrix;
  `LumberWork.perDayLogs` asleep gating on surveyed trees, one-tree-per-crew
  restraint, season scaling) + 6 new GameTests (role install on fletcher, deposit
  to stores+ledger, barren-village survey degrades, **DT-disabled fell is a clean
  no-op on a vanilla log** — the §4.3.4 fallback acceptance, held-item axe-out +
  clean release, plant round no-op without DT). All 46 GameTests green.
- **DT verification boundary** — the moddev GameTest runtime ships **no DT**, so
  the headless tests cover everything DT-independent (above). Against the real
  DT jar, verified headless on a throwaway server (2026-07-11): the three mods
  co-load clean and the ids `DynamicTrees.java` binds resolve
  (`dynamictrees:oak_sapling`/`_branch`/`oak_seed`), so the integration binds.
  The live plant-grow-fell-replant round-trip and the axe→log in-hand swap are
  player-gated and visual — escalated to NEEDS-EYES (runbook there), pending a
  DT-bearing server + a real client. Adding modded content jars to the moddev
  runtime stays out of scope. Same posture the Butcher took for FD/Aquaculture
  dish ids.
- **Pack generates DT trees, not vanilla** (verified in
  `server/data/config/dynamictrees-server.toml` + `-common.toml`):
  `worldGen = true` (worldgen produces Dynamic Trees instead of vanilla) and
  `cancelVanillaVillageTrees = true` (vanilla village trees are cancelled). So a
  village's standing trees ARE DT trees — DT-only felling is the correct and
  complete target for this pack, and the "vanilla-generated trees but no DT
  trees" fallback the lane brief floated as a stretch is **moot** (no vanilla
  trees to fall back to). Felling a stray vanilla log is still a clean no-op
  (GameTested) so a player-placed vanilla log is never mistaken for a tree.
- **Deferred (flagged, not built)** — full Day Trip §3.8 breadcrumb/teleport
  failsafe (trip travel is vanilla navigation bounded to the leash); grove memory
  / discovered-sites (§6); seed-from-inventory consumption (planting places the
  sapling directly — self-sustaining, matches the recovery-path ruling);
  biome-aware species pick (oak-first baseline).

## Shepherd role — built (§5.2, behaviors §3.4)

The first husbandry role, with mechanically real vanilla effects (MVP standing
beats, mixin-free, predominantly server-side):

- `data/hearthfolk/stock_tables/shepherd.json` — data-driven (main's
  `StockTables` dispatch): sells wool (+dyed by fleece colour, banked live),
  leather, modest mutton; buys a little wheat as feed.
- `role/shepherd/ShepherdSnapshot` + `ShepherdPlan` — pure decision: dawn/dusk
  pen-commute, morning shear-then-tend, midday deposit, afternoon tend; **no
  flock degrades every work band to the generic job-site beat** (honest zero);
  **winter shelter** suppresses shearing (sells stored).
- `role/shepherd/ShepherdBreeding` — the load-bearing cap gate: never breed at
  or above the pen population cap, only with wheat feed surplus, never in winter.
  Property-tested over 50k randomized states.
- `role/shepherd/ShepherdWork` — the live effects: real shear (vanilla shear
  state, `poof` + `entity.sheep.shear`, wool banked to inventory by colour),
  real vanilla breeding via `spawnChildFromBreeding` under the cap with feed
  decremented from the stores, deposit of wool/leather/mutton.
- `role/shepherd/FlockSurvey` — the pen predicate: a bounded fence flood-fill
  detects an enclosure (cached per shepherd, revalidated daily), else the flock
  is the animals within the leash radius; **tag-driven scan**
  (`hearthfolk:flock_animals`) so Lane 07 / modded animals join via data.
- `role/shepherd/ShepherdDriver` — throttled `ServerTickEvent` inside the §3.6
  hibernation bubble; one shepherd effect per beat with shear/breed cooldowns.
  Autumn halves the shear cadence (shearing rush), spring the breed cadence.
- `RoleInstaller` installs the role on `minecraft:shepherd` and the **absorbed
  `minecraft:leatherworker`** (roster ruling); `VillageShop` dispatches the
  stock table and the wheat-feed buy faucet; `Village.consumeFromStores` drains
  feed while keeping `stores.total() == foodStock`.
- Tests: 135 JUnit + 48 GameTests green after merging current main (8 new
  Shepherd GameTests: install +
  absorbed leatherworker, real shear, breed-under-cap, breed-refused-at-cap,
  mixed sheep+cow same-species breed, no-animals degrade, deposit, fence-pen
  detect/fallback). `/hearthfolk shepherd <villager>` is the RCON window into
  the flock loop; `scripts/hearthfolk-shepherd-smoke.sh` is written but unrun
  (shared test server contention — see MERGE-QUEUE.md).

## Tinker — built (§5.4, the smallest working role)

One merged smith on a `minecraft:toolsmith` skin — the theater alone earns the
slot: the anvil clang carries 20+ blocks. **Weaponsmith and armorer are
absorbed** (roster ruling 2026-07-10): all three install the one Tinker role and
share one stock table, so a structure village's extra smiths read as one working
smith at whichever workstation (smithing table / grindstone / blast furnace)
anchors the beat.

- **Anvil beat = generic `JobSiteBeat` + a thin overlay** (behaviors §3.7, least
  code wins). `TinkerDriver` (ambient-driver pattern: near-player scan, throttled
  10t, `(from,to]` window) feeds the shared beat an in-code `ANVIL_ROW` — `crit`
  sparks + `block.anvil.use` on a ~160t ±25% jittered interval — for the swing +
  spark + clang. The Tinker is a working role, so `AmbientBeats` deliberately
  skips it; this driver runs the same job-site behavior for it directly (reuse
  over a parallel implementation).
- **`TinkerTheater` overlay** — the smith's own three beats on top of the clang:
  `ToolDisplay` rotates the tool "being worked" (iron pickaxe→axe→shovel→shears,
  ~1200t), a rare heavy `block.anvil.land` strike (~640t, jittered), and the
  daily forge. Its "working now" predicate **is** `JobSiteBeat`'s (same work
  bands, same winter-fireside drop of the afternoon band, same claimed-POI and
  at-POI gates via the shared public helpers) so display/strike/forge start and
  stop in lockstep with the clang. No claimed smith POI → clean skip (§1b);
  `release` restores an empty hand every non-work tick / unload / death, so a
  tool is never orphaned in a saved Tinker's hand.
- **Forge production** (`role/tinker/TinkerForge`) — the smith forges a small
  daily-capped trickle of iron tools into the stores so the shopfront has tools
  to sell. Mining is not the pack's loop (captain), so there is no harvested
  input: forging is abstract like the Fisher's catch, deposited straight to the
  stores via `depositToStores`, bounded by `DAILY_FORGE_CAP` (6, §8.2). The pick
  policy restocks the line furthest below its fair share (`stock/weight`), so the
  shelf stays broad. **Awake-fidelity only** — tools accrue while a player is
  watching (the whole point of the role is the watched clang); there is no
  closed-form asleep resolution, so an unvisited Tinker's shelf simply starts the
  day empty and fills as it works. Deliberate scope call, not an oversight.
- **Stock** (`stock_tables/tinker.json`, data-driven) — **sells** iron-tier
  convenience tools (pickaxe/axe/shovel/hoe/shears — never enchanted, never
  diamond, Law 5); **buys** modest coal/raw_iron on the shared village buy faucet
  (§5.4.1 "keep tiny or skip"), a decoupled demand line, not a production input
  in v1. Buy volume rides the existing `buildBuys` machinery unchanged, so the
  village-level daily cap holds.
- **Repair-by-trade: dropped for v1** (captain directive, watch-scoped). Timeboxed
  investigation: repair offers are where the "simple role" hides real work. A
  repair trade would take a damaged tool as the cost slot and return a
  less-damaged one — but the stores-driven offer model is item-and-count only
  (`StockTable.Entry` has no durability axis), `MerchantOffer`/`ItemCost` matches
  on item + components, and a repaired result's damage value must be computed per
  incoming stack at interact time, outside the pure `OfferBuilder` path. That is
  a durability-math × offer-rebuild interaction the directive explicitly said to
  drop if it fought back; it does. Deferred to a post-launch pass — the anvil
  clang + tool stock is the shipped role.
- **Tests** — 5 JUnit (`TinkerForge` pick policy: empty→first, thinnest-first,
  weight-scaled threshold, round-robins the whole shelf, empty-table no-op) + 6
  GameTests (all three smiths install the one role; the beat forges + dresses the
  hand at each of the three smith POIs; forged tools become real sell offers;
  forge stops exactly at the daily cap; buy volume stops at the treasury cap;
  off-band releases the hand). Full gate green: **all 60 GameTests pass**.

## Herbalist role — built (§5.3, behaviors §3.6)

The diving-support role (Cleric skin) — comfort brews sold from stores,
convenience tier only, **never combat power** (Law 5). MVP standing beats,
mixin-free, predominantly server-side:

- `data/hearthfolk/stock_tables/herbalist.json` — data-driven: sells
  night-vision + water-breathing potions (the named launch dive rewards),
  `minecraft:sweet_berries`, and `minecraft:glow_berries` (the cave-vine
  gather). Buys nothing (pure producer).
- `role/herbalist/HerbalistFlora` — the world scan (mirror of `FarmlandSurvey` /
  `LocateFishingSpot`): pickable sweet-berry bushes (age ≥ 2), berrying cave
  vines (`CaveVines.BERRIES`, the cave-pack second regrowing target), and
  `minecraft:flowers` stops, plus a capped capacity count for the §3.5 asleep
  survey. A village with no flora scans empty → production honestly zero.
  `pickBush` drops a ripe bush to age 1 and `pickVine` flips `BERRIES` false
  (both leave the plant intact to regrow), each crediting only when it was still
  ripe on arrival.
- `role/herbalist/HerbalistPlan` + `HerbalistWork` — pure decision + math:
  DAWN berry round (3–5 stops), MORNING + AFTERNOON brew bands, one
  flora-gated batch credited per work band; `resolveAsleepDays` is the
  closed-form the awake stand would have brewed.
- `role/herbalist/HerbalistBrew` — the two brew variants (`BREWS`), keyed by
  potion id; `brewCapacity` caps batch yield well below the flora scan cap.
- `role/herbalist/HerbalistTheater` + `HerbalistDriver` — the live beats: the
  DAWN perimeter walk (`happy_villager` poof at each stop, berries actually
  picked at bushes, nothing taken at flowers — the world is never stripped);
  the brew stand beat at the claimed brewing-stand POI (`bubble` + occasional
  `witch` particles, `block.brewing_stand.brew` sound, held `glass_bottle`
  swapping to the potion late in the band). No brewing-stand POI → generic
  job-site beat fallback; zero qualifying flora → the round skips cleanly and
  the brew loop credits nothing (honest zero).
- `shop/StoreItems` — the boundary helper encoding potion variants as
  `minecraft:potion#<brew>` so two brews stay distinct through
  stores/offers/trade; `VillageShop` + `TradeHooks` route potion sells through
  it, and `StockCodec` accepts the id suffix.
- `RoleInstaller` installs the role on `minecraft:cleric` (the brewing-stand POI
  stays vanilla); `TheaterDriver` resolves the Herbalist's asleep brewing on
  wake alongside the Butcher/Lumberjack closed forms.
- Tests: JUnit (`HerbalistPlanTest` schedule, `HerbalistBrewTest` batch math) +
  GameTests (role install, berry round picks + bush regrows, no-flora round
  skip, brew credits stores, no-flora brews nothing, night-vision offer serves
  and trades back with the store id intact, potion store-id round-trip). Full
  suite green: 61 GameTests after merging current main.
- **Glow-berry gather line — built (2026-07-11).** The second regrowing target
  for this cave-heavy pack (Alex's Caves, Spelunkery), behaviors §3.6: berrying
  cave vines join the dawn round as a `Stop.Kind.VINE`, `HerbalistFlora.pickVine`
  flips `CaveVines.BERRIES` false (vine intact, re-berries on its own tick),
  `HerbalistWork.depositGlowBerries` banks `minecraft:glow_berries` — a clean
  mirror of the sweet-berry path. The cross-arena bleed was contained by
  extending the test's `clearFloraInLeash` precondition (residents merge
  pattern) to also drain cave vines, so the exact-zero `noFloraBrewsNothing`
  assertion stays honest. GameTested (`berryRoundPicksGlowBerriesAndVineStays`).

## Residents — built (persistent village cast, residents design §1–§4)

- **Roster** (`resident/Resident`, `ResidentRoster`, in `Village` SavedData) —
  per working-role resident: stable `residentId`, entity-UUID pointer,
  generation counter, profession, role id/version, claimed bed + job-site pos,
  deceased/zombified marks, absent streak. Enrolled at role install
  (`RoleInstaller`); ambient tier never enrolled, stays vanilla-mortal.
- **Event fast path** (`resident/ResidentEvents`) — `LivingDeathEvent` marks
  deceased + records the damage source (foundation only, no consequence layer);
  `LivingConversionEvent.Post` tracks zombify and relinks on cure. The UUID
  spike resolved to the event fallback: `Mob#convertTo` gives the converted
  mob a **fresh UUID**, so the roster follows the entity by relinking, not by
  trusting UUID persistence.
- **Dawn/wake census** (`resident/CensusRules` pure matrix +
  `ResidentCensus`) — runs on the DAWN band once per ledger day for awake
  villages and on the `TheaterDriver` wake reconcile. Present → heal drift
  (profession re-assert IS the profession lock; bed/job claims synced both
  ways, live brain memory wins). Deceased/vanished-zombie → respawn at the bed
  (else village center), role reinstalled, claims re-taken via `PoiManager`,
  generation bumped. Zombified with the zombie alive → wait for the cure.
  **Stolen-villager rule:** alive-but->500-blocks or unloaded counts an absent
  streak; 3 consecutive censuses → released (role stripped, trade offers
  freeze as-is on the entity), replacement recast into the vacant role —
  absence never respawns over a hauled-away trader. Stale-generation copy
  chunk-loading later strips to ambient in the join installer.
- **FOLLOW_RANGE raise** — roled villagers get base 96 (vanilla 48 is the real
  pathfinding cap; covers the village leash).
- **Brain-rebuild gotcha (live-verified fix)** — `Villager#setVillagerData`
  does **not** refresh the brain server-side, so a profession set on a fresh
  or healed entity leaves profession-NONE brain packages running; their
  `ValidateNearbyPoi` erases the re-asserted job-site memory and vanilla's
  `ResetProfession` then strips the profession every tick. Census respawn and
  heal call `refreshBrain` after any profession change. Single-tick GameTests
  cannot see this class of bug — it needs the live server.
- **Verified** — 6 JUnit (decision matrix, release boundary) + 5 GameTests
  (kill→respawn at bed with role/claims/POI occupancy, zombify-cure relink
  without double-respawn, stale-generation strip, release with offers intact +
  replacement, ambient dies dead). **:25900 smoke (2026-07-11):** enroll →
  kill → `/hearthfolk census` → gen-2 respawn; pen with composter+bed → heal
  adopts acquired claims into roster; kill → respawn at the bed, farmer
  profession + HOME/JOB_SITE memories stable 15 s later; roster (gen, claims)
  survives a server restart. **Release smoke (final jar):** villager hauled
  600 blocks → three censuses count streak 1, 2, release → replacement recast
  at the home bed (profession stable), the hauled villager keeps his farmer
  profession where he stands, and no village record appears at the far end.
  Debug windows: `/hearthfolk roster`, `/hearthfolk census`.
- **Village overlap/merge safety** — resident identity resolves across ALL
  village records, never just the geometrically nearest, so a resident beside
  a neighboring/overlapping village is not mistaken for a stale duplicate of
  himself; and known residents never create village records, so a hauled-away
  trader chunk-loading at a player's base spawns no bogus village there.
- **Not this lane** — mourning/treasury consequences, home pairing (Lane B),
  brain schedules/panic (Lane C).

## Cartographer — built (§5.5, sea charts — giving boats destinations)

- **Role** — `minecraft:cartographer` carries it (`RoleInstaller`); one job:
  sell sea charts. Buys nothing, produces nothing into stores — `VillageShop`
  skips the stock-table path and builds chart offers live at interact.
- **Chart targets are data** (`role/cartographer/ChartTarget`, `…Codec`,
  `…Loader`, `…Targets`; `data/hearthfolk/chart_targets/*.json`) — structure
  tag, emerald price, distance tier (`near`/`mid`/`far` → 50/100/150-chunk
  default search radius, per-row override), decoration id, name key. Same
  reload-listener doctrine as the stock tables. Launch rows: shipwrecks (8em,
  near), coastal ocean ruins (14em, mid), ocean monuments (22em, far) — all
  vanilla structure sets, present in the current worldgen.
- **Offers** (`SeaChartOffers`) — vanilla exploration-map chain
  (`findNearestMapStructure` → `MapItem.create` → `renderBiomePreviewMap` →
  target decoration + name), so charts are real player-usable maps. Malformed
  tag or nothing-in-range omits the offer cleanly — never an error.
- **§5.5.2 locate cost — measured on :25900** (fresh natural-terrain world,
  hearthfolk-only jar, vanilla structure spacing; RCON round-trip baseline
  ~50 ms included in all numbers):
  - Cold interact (3 locates + 3 map renders, synchronous): **~0.8–1.1 s** on
    the server thread — locates ~100–200 ms each on first touch of an area,
    map biome render ~145 ms per chart.
  - Repeat locates after structure-start data caches: **~0 ms** over baseline.
  - Warm interact: **~45 ms ≈ baseline** (zero measurable server cost).
  - Consequences built in: `ChartLocateCache` memoizes the **built chart
    stack** per village per target (found *and* not-found) — locate and render
    run once, repeat interacts resell copies of the one cached map (no map-id
    minting into world storage per interact). The remaining one-time cold cost
    is amortized by `CartographerDriver`: one target pre-warmed per 10-tick
    sample while a player is inside the wake bubble, so the trade screen never
    pays it all at once. Pre-warm is GameTested (RCON has no nearby player, so
    the live smoke exercises the interact-time fallback instead).
  - **Caveat:** the pack's widened structure spacing is Lane 05's density
    pass, which hasn't landed — these numbers are vanilla spacing. Re-measure
    cold locate when Lane 05 lands; if it degrades badly the next lever is
    pre-warming at village load instead of wake.
- **Far-islands target set — verified, deferred** — current worldgen ships no
  island-adjacent structure set beyond the ocean-ruin rows (the pack's
  structure mods are Lane 05 plans, not landed data). Chart targets are data,
  so adding the set later is a datapack row, no mod rebuild.
- **`SurveyIdle` (MORNING)** — predicate chain (behaviors §1b): waterside
  standing spot (Fisher's shape, no depth gate) → highest claimed job-site
  perch → clean skip. Holds `minecraft:map`, horizon LookTarget, standing
  only; spot cached per day per villager; winter reroutes to the job-site
  beat. MIDDAY/AFTERNOON ride the shared ambient `JobSiteBeat` at the
  cartography table (`ambient_beats/cartographer.json`: sparse `crit`,
  `ui.cartography_table.take_result` — id verified in 1.21.1 registries).
- **Verified** — 12 JUnit (codec shape + tier defaults, cache bounding) +
  9 GameTests (role install, offer decorates a located structure with the
  row's icon at the structure's coordinates, cache bounds repeat locates and
  keeps one map id, missing/malformed set omits cleanly, pre-warm amortizes
  one target per call, survey chain a/b/c + held-map hygiene). Live on
  :25900: all three charts resolve on a fresh world (shipwreck 620 blocks,
  ruin 604, monument 1680), decorated + named, cold/warm numbers above.
  The two dry-village survey GameTests build a small direct `Village` so the
  waterside scan stays inside the arena (cross-arena bleed, see Open threads).

## Home pairing — built (residents design §5, Lane B)

- **Pure core** (`resident/BedPairing`) — deterministic greedy sweep in roster
  order: each resident with a job site takes the free bed nearest it, moving
  only when the new bed is ≥ `IMPROVEMENT_THRESHOLD_BLOCKS` (4) closer than
  his own — the anti-thrash bar. Vacated beds return to the pool mid-pass so
  improvements cascade; the sweep repeats until quiescent and provably
  terminates (every move beds a bedless sleeper once or shortens a bed→job
  distance by ≥ the threshold). Exact ties (integer squared distances) break
  toward the meeting point (bell POI, else village center), then lowest bed
  position. Same input, same pairing; re-running plans nothing.
- **Applier** (`resident/BedPairingPass`) — free pool = `PoiManager` HOME POIs
  with `HAS_SPACE` in the leash, minus rostered beds: an ambient villager's
  ticketed bed is never in the pool, so ambient claims are never evicted. Only
  loaded, living residents re-pair (absent/zombified would be healed backwards
  by the census). A rostered bed whose home POI is gone counts as bedless —
  the kill-the-bed case re-pairs instead of comparing against a phantom. Moves
  update roster + brain HOME memory + POI tickets together (old ticket
  released, new one taken). Logs mean bed→job distance before/after per
  village — the pairing quality metric.
- **Hook** — census-adjacent in `TheaterDriver`, right after
  `ResidentCensus.run` under the same once-per-ledger-day DAWN/wake gate, so
  the census heals claims first and the pairing reconciles on healed truth.
  Debug window: `/hearthfolk pair` (reports re-pair count + mean distances).
- **Environment contract** — purely behavioral, no worldgen or structure
  edits; works in whatever layout generated. No free beds or none meaningfully
  closer → clean skip, sleeps where he already does.
- **Verified** — 11 JUnit (nearest-bed, threshold boundary, convergence /
  fixed point, no swap-loops, determinism + tie order, cascade, never-assign
  claimed beds, clean skips, meeting-point tiebreak) + 5 GameTests (re-pair
  moves roster/brain/POI together and is a fixed point, ambient bed never
  evicted, bedless claims nearest, destroyed bed re-pairs to remaining bed,
  pairing survives census respawn). **:25900 smoke (2026-07-11, fresh jar):**
  natural claim adoption → baseline pair 0 re-paired (mean 3.0); bed
  destroyed → re-pairs to remaining bed (3.0 → 11.3); bed rebuilt by the job
  → re-pairs back (11.3 → 3.0); second pass 0 (fixed point); census after
  pairing takes 0 corrective actions; kill → gen-2 respawn lands on the
  paired bed.
- **Not this lane** — house/structure concept, brain schedules (Lane C),
  consequence layer.

## Multi-role coexistence smoke — verified (2026-07-11)

Farmer + Butcher + Fisher summoned into one village on a throwaway server
(hearthfolk jar; RCON): a single village record (HAMLET, one treasury 16, one
shared `buyBudget` 8) enrolled all three as residents. The Butcher cook day
converted 16 cod → 8 dishes at the spring cap with `stores.total()` conserved at
16 (8 cod + 4 baked_cod_stew + 4 fish_stew); offers rebuilt from stores (cod
sell at scarcity price — the FD dish items don't render as offers on an FD-less
jar, exactly as documented). The Fisher degraded honestly (no water in the test
pocket → catch zero). Census healed a mis-placed (suffocated) farmer to gen-2.
The three roles' economies coexist on one ledger without interference.

## Brain authority — built (residents design §Lane C)

Roled villagers run OUR day, not vanilla's — deterministic choreography, part
of the day-one bar. Mixin-free, first-class Brain API, no makeBrain rewrite.

- **Per-role schedules** (`brain/RoleSchedule`, `HearthfolkBrains`) — one
  registered `Schedule` per working role, built from the pure day table
  (DAY from wake, vanilla-shaped MEET at dusk, REST at night). `RoleScheduleTest`
  pins the table; a GameTest re-checks the registered schedule against it tick
  for tick across the whole day. All eight working roles share one shape today
  (the Cartographer is scheduled too though he has no stock table — his beats
  need the same protection); per-role dusk variation and data-driven rows are
  the flagged stretch.
- **`brain/BrainAuthority.ensure`** — idempotent (schedule-reference compare):
  `setSchedule(ours)` + `addActivity(hearthfolk:day, …)` + the panic override,
  then snaps to the schedule's current slot. Vanilla WORK/IDLE stay registered
  but the schedule never selects them, so their wander/socialize can never
  preempt a beat; CORE + vanilla-shaped MEET/REST are untouched. The
  `hearthfolk:day` package's own walk writers are absent-gated so a beat's walk
  target is never overwritten, and the Farmer additionally carries vanilla's
  real `HarvestFarmland`/`WorkAtComposter` (ruling §1: his harvest IS the
  mechanism). Rides every brain-rebuild path: role install (join/cure/census
  heal), census respawn (whose refreshBrain runs after install), and the
  theater driver's awake sweep. A released villager is never touched.
- **`brain/PanicHomeward`** — replaces panic for residents: added to
  `Activity.PANIC` at priority 0, ahead of vanilla's absent-gated away-setters
  and stroll. Enters on the walk target being REGISTERED and *owns* it for the
  panic — re-points a drifted/erased `WALK_TARGET` home every tick, so the
  away-setters never find the absent gap they need. Destination chain
  bed(HOME) → meeting-point → rostered village center (identity resolved across
  all village records); no link resolves → clean vanilla panic (§1b). Stands
  down within the arrival zone so a threat that chased him home hands local
  dodging back to vanilla.
- **Tests** — `RoleScheduleTest` (JUnit, the day table) + 8 GameTests
  (`BrainAuthorityGameTests`): schedule↔table parity every tick, install puts
  the villager on our schedule, WORK/IDLE never activate over a live 100-tick
  band (also the free-willed regression guard for the ResetProfession strip
  below), panic runs to bed / falls back to bell / falls back to village center
  (husk placed between villager and home, so arriving home is the override's
  signature not luck), census respawn re-applies the schedule, a vanilla
  refreshBrain is healed by `ensure`, and the ambient tier keeps its vanilla
  brain. Full gate green, 6× no flake.
- **Brain-rebuild / ResetProfession bound (verified in-lane)** — vanilla's CORE
  `ResetProfession` strips a villager's profession to NONE and rebuilds the
  brain whenever `JOB_SITE` is absent on a novice (XP 0, level ≤ 1); that wipes
  the schedule + panic override with no event to catch. Production residents
  always hold a census-claimed job site, so it never fires for them, and the
  driver's awake sweep re-heals within a second when a player is near. The
  hole: a roled villager whose job site is destroyed **while unwatched** runs
  vanilla until the next watched census — acceptable (no player = no one
  watching), matching the hibernation-is-abstract philosophy. GameTests have no
  player (so no sweep), which is why the tests must claim a real job site and
  refreshBrain after a programmatic profession change, exactly as the
  census/heal path does.
- **Not this lane** — mourning/consequence layer, per-role dusk MEET variations,
  data-driven schedule rows, `:25900` full-day observation (brief stretch).

## Next up (resume here)

1. **Lumberjack fell trip — DT boundary verified headless, fell trip → NEEDS-EYES
   (2026-07-11).** On a throwaway DT server (hearthfolk + dynamictrees-1.7.2 +
   DynamicTreesPlus-1.3.2, NeoForge 21.1.235) the three mods co-load clean and
   the exact ids `DynamicTrees.java` binds all resolve
   (`dynamictrees:oak_sapling`/`_branch`/`oak_seed`) — the integration binds, not
   a silent no-op. The plant→grow→fell→replant round-trip and the axe→log
   in-hand swap are player-gated (`LumberjackDriver` needs a client within 128,
   no RCON force command) and visual, so they're escalated to NEEDS-EYES with the
   DT-server runbook. Then the captain feel pass.
2. **WORK theater — visual beats** (Farmer) — walk/tend/fireside pathfinding.
   Needs real-client morning pass; currently rides vanilla farmer AI.
3. **Acceptance needing a client** — farmer visibly tends/walks/deposits; works
   in a Tidal Towns / Towns and Towers village; profiler.
4. **Fisher stagecraft** (§4.2.2) — bobber mixin spike unblocks GoFish, then
   sit/cast/reel cycle. Client render unknown on NEEDS-EYES.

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
- **GameTest cross-arena bleed (latent flakiness)** — role surveys scan the
  full village radius (48) via `AABB.inflate` / block sweep, which reaches into
  neighbouring GameTest arenas placed within range. Exact-count assertions in
  `EnvSurveyGameTests` (`wakeReconcile…`, `awakeDayBanks…`) can intermittently
  see a neighbour's planted farmland or villager and go red; a re-run passes.
  Not introduced here — adding roles just packs more arenas together and raises
  the odds. Real fix is a test-only smaller leash or per-file GameTest batches;
  deferred (touches every role's tests, out of this lane's scope).
- **Village rarity pairs with this** — controlled village count in the 40k×40k
  world is HavenGen's job (spec §6b: spacing + site-quality filter); rare
  villages make per-village shops matter. Village arrival title cards
  (Traveler's Titles-style flavor) noted in §6 deferred.

## Resume commands

```sh
cd hearthfolk
./dev.sh test                 # JUnit (StockCodec, economy, stores, offers, buys, Farm/Fish/ButcherPlan, EnvSurvey, ShepherdPlan/Breeding, LumberjackPlan, LumberWork, TinkerForge)
./dev.sh gametest             # GameTests (Harness + Role + Fisher + EnvSurvey + Ambient + Butcher + Shepherd + Lumberjack + Tinker + Residents + HomePairing)
./dev.sh deploy               # build jar + start test server on :25900
./scripts/hearthfolk-smoke.sh # RCON gate — full Farmer loop, 21 assertions
```

Reusable NeoForge/testing findings from this milestone (env gotchas, patterns,
decisions) are harvested to `~/workflow-exports/2026-07-07-hearthfolk-farmer-overnight.md`.
