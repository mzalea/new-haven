# Hearthfolk — status board

Where the villager mod stands and what's next. Current-state only (history is in
git). Spec authority is [VILLAGE_MOD_IDEA.md](../VILLAGE_MOD_IDEA.md); dev/test
flow in [DEV.md](DEV.md) + [TESTING.md](TESTING.md). Touches New Haven lanes 05
(Structures & Loot) and 06 (Multiplayer Economy).

## Status: stores model built and verified; the trading screen is the shopfront

v1 players buy from the villager's vanilla trading screen, backed by real
per-village stores — offers rebuilt from stock on interact, remaining uses =
stock/batch, items visibly sell out and restock (RuneScape-shop simple). v1 is
fully server-side: **zero client content registers** (Law 6); the shop-stand
chassis is parked in-tree behind `FarmersMarket.ENABLED` (always false in v1)
for the Farmer's Market branch (spec §6).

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
- **Tests green** — **38 JUnit tests** (`./dev.sh test`): ledger conservation
  invariants (incl. `withBuy` food-in/emeralds-out clamp), `VillageStores` item
  conservation under random op sequences, `OfferBuilder` never-oversell + price
  monotonicity + buy-payout-never-exceeds-budget, FarmPlan, DayClock.
- **§4.1 acceptance — automated** (`gametest/RoleGameTests`) — the checks that
  stand on the current architecture: farmer death leaves the stores intact and a
  replacement joins the same village (no orphaned state, §4.1.5); a cured
  (zombify round-trip) farmer reinstalls its role into the same village, no
  duplicate; wake reconciliation fast-forwards the ledger and settles
  `stores.total() == foodStock`. Compile-clean; the death→replacement path is
  also in the RCON smoke.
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

## Next up (resume here)

The overnight brief's queue (buy-offers → WORK deposit beat → §4.1 acceptance
automation) has landed. What remains needs the human, a real client, or an
unbuilt subsystem:

1. **WORK theater — visual beats** — the walk/tend/fireside pathfinding that
   makes the deposit beat *look* natural currently rides vanilla farmer AI.
   Needs the real-client morning pass to judge whether that reads, and to decide
   whether a `TendCrops`/`SeekHeat` layer is worth adding on top.
2. **Live on-wake reconcile trigger + real environment survey** — the ledger
   fast-forward math is proven (`simulate`, `LedgerTest`, the wake GameTest), but
   the *live* trigger that reconciles a village when a player re-enters the
   bubble is deliberately **not** wired to fake numbers: it's blocked on the real
   §3.5 environment survey (hydrated-farmland scan), still unbuilt. That survey
   is the next real Farmer subsystem — it also unblocks live seasonal yields.
3. **Acceptance needing a client / structure mods / profiler** — farmer visibly
   tends/walks/deposits; winter fields idle + fireside (needs Serene Seasons);
   ~vanilla-only cost with no players (profiler); works in a Tidal Towns / Towns
   and Towers village.
4. **Then** Fisher (§4.2, incl. the bobber mixin experiment) → Forester (§4.3),
   sequencing per [notes/hearthfolk-roles.md](../notes/hearthfolk-roles.md).

## Open threads / blockers

- **GameTest execution blocked here** — `runGameTestServer` hangs on moddev/NFRT
  asset fetch (dead IPv6 route to piston-meta; NFRT stalls where `curl -4`
  works). Tests are written + compile-clean (incl. the four new §4.1 acceptance
  GameTests); run `./dev.sh gametest` where that fetch completes. RCON smoke is
  the working gate meanwhile.
- **Real environment survey (§3.5) is the next Farmer subsystem** — `simulate`
  uses a fixed debug survey (capacity 64 / 1 worker / 1 mouth); the real
  hydrated-farmland scan isn't built. It's the blocker on wiring the **live
  on-wake reconcile trigger** with honest numbers (the `TheaterDriver` runs the
  deposit beat but deliberately does *not* reconcile, to avoid baking fake survey
  numbers into gameplay) and on live seasonal yields.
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
./dev.sh test                 # 38 JUnit tests (economy, stores, offers, buys, FarmPlan)
./dev.sh deploy               # build jar + start test server on :25900
./scripts/hearthfolk-smoke.sh # RCON gate — full Farmer loop, 21 assertions
./dev.sh gametest             # GameTests — needs a network where NFRT asset fetch works
```

Reusable NeoForge/testing findings from this milestone (env gotchas, patterns,
decisions) are harvested to `~/workflow-exports/2026-07-07-hearthfolk-farmer-overnight.md`.
