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
- **Trade hook** (`shop/TradeHooks`) — `TradeWithVillagerEvent` (no mixin)
  decrements stores and credits the treasury on every completed trade.
- **Farmer role** (`role/`) — `RoleInstaller` (join hook, never replaces
  makeBrain; lazily discovers the village around the villager), pure `FarmPlan`
  decision fn (no claim step — deposits go straight to stores).
- **Debug commands** (`command/HearthfolkCommands`, op-level 2, server-only) —
  `/hearthfolk stores [add]`, `/hearthfolk simulate <days>`,
  `/hearthfolk offers <villager>`, `/hearthfolk trade <villager> <index>`
  (real `notifyTrade` path). These are the RCON smoke's window into the loop.
- **Tests green** — **33 JUnit tests** (`./dev.sh test`): ledger conservation
  invariants, `VillageStores` item conservation under random op sequences,
  `OfferBuilder` never-oversell + price monotonicity, FarmPlan, DayClock.
- **Verified live** — `scripts/hearthfolk-smoke.sh` (RCON) **10/10**: summon
  farmer → village + empty stores discovered → 5 simulated ledger days stock
  the stores per the stock table → offers rebuild with uses = stock/batch →
  forced trade decrements stores + credits treasury → next rebuild shrinks.
- **Parked (in-tree, compiling, gated off)** — `ShopStandBlock` + BE,
  `ShopClaim`/`StandClaims`, stand GameTests (self-skip while parked), stand
  assets moved to `parked/farmers-market/` so the jar ships no client files.

## Next up (resume here)

**Fire the overnight brief:** [notes/hearthfolk-overnight.md](../notes/hearthfolk-overnight.md)
— its precondition (stores refactor green: JUnit + rewritten RCON smoke) is met.

1. **Farmer buy-offers** — the treasury-funded buy list is a **v1 spec
   commitment** (spec §3.4/§4.1.1, promoted 2026-07-07): buy offers join the
   same interact-time rebuild, remaining uses capped by treasury daily volume,
   bought crops credit the stores as resellable stock. Implementation queued —
   see the overnight brief, item 1.
2. **Live WORK theater** — behaviors executing `FarmPlan` on the brain
   (walk → `TendCrops` → `DepositToStores`, winter `SeekHeat`), layered via
   activities on `EntityJoinLevelEvent`. Land each with a smoke assertion and a
   compile-clean GameTest.
3. **Finish §4.1 acceptance** — winter idle, fast-forward wake reconciliation,
   farmer-death ledger cleanup, zombify round-trip, Tidal Towns compat,
   hibernation profiler check.
4. **Then** Fisher (§4.2, incl. the bobber mixin experiment) → Forester (§4.3),
   sequencing per [notes/hearthfolk-roles.md](../notes/hearthfolk-roles.md).

## Open threads / blockers

- **GameTest execution blocked here** — `runGameTestServer` hangs on moddev/NFRT
  asset fetch (dead IPv6 route to piston-meta; NFRT stalls where `curl -4`
  works). Tests are written + compile-clean; run `./dev.sh gametest` where that
  fetch completes. RCON smoke is the working gate meanwhile.
- **`/hearthfolk simulate` uses a fixed debug survey** (capacity 64 / 1 worker /
  1 mouth) — the real environment survey (§3.5 hydrated-farmland scan) isn't
  built yet; it lands with WORK theater/acceptance.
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
./dev.sh test                 # 33 JUnit tests (economy, stores, offers, FarmPlan)
./dev.sh deploy               # build jar + start test server on :25900
./scripts/hearthfolk-smoke.sh # RCON gate — stores loop, 10 assertions
./dev.sh gametest             # GameTests — needs a network where NFRT asset fetch works
```
