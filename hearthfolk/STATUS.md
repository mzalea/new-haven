# Hearthfolk — status board

Where the villager mod stands and what's next. Current-state only (history is in
git). Spec authority is [VILLAGE_MOD_IDEA.md](../VILLAGE_MOD_IDEA.md); dev/test
flow in [DEV.md](DEV.md) + [TESTING.md](TESTING.md). Touches New Haven lanes 05
(Structures & Loot) and 06 (Multiplayer Economy).

## Status: pivoted to trade-on-the-villager (stores model); stand parked for the Farmer's Market branch

**The pivot (2026-07-06):** v1 players buy from the villager's vanilla trading
screen, backed by real per-village stores — offers rebuilt from stock, remaining
uses = stock, items visibly sell out and restock (RuneScape-shop simple). The
shop-stand block (the only client component) is parked, not deleted, on the
deferred **Farmer's Market** branch (spec §6). v1 is fully server-side.

## Built & verified

- **Build harness** — JUnit + headless `gameTestServer`; shared `arena.nbt`
  template (this NeoForge has no `@EmptyTemplate`).
- **Economy core** (`economy/`, `village/DayClock`) — conserved `Ledger`,
  `CapacityCurve`, `ProsperityTier`, `VillageEconomy`. **23 JUnit tests green**
  (conservation, fixed point, starved floor, full-stock halt, fast-forward).
- **Village layer** (`village/`) — `VillageRegistry` SavedData, `Village`,
  ledger wake reconciliation.
- **Farmer role** (`role/`) — `RoleInstaller` (join hook, never replaces
  makeBrain), pure `FarmPlan` decision fn, `TradeHooks`
  (`TradeWithVillagerEvent`, resolved — no mixin).
- **Parked (built, unused in v1)** — `ShopStandBlock` + protected BE,
  `ShopClaim`/`StandClaims`, one-shot `ClaimShopStand`. Wakes up with the
  Farmer's Market branch.
- **Verified live** — `scripts/hearthfolk-smoke.sh` (RCON) 5/5 against the
  pre-pivot stand-claim bring-up. Docker scene datapack (`hf_test`) self-builds
  a demo + briefs on join. **Smoke test needs a rewrite for the stores model.**

## Next up (resume here)

1. **Stores + offers refactor** — village stores in `VillageRegistry`
   (spec §3.3); rebuild `MerchantOffers` from stores on interact with
   remaining-uses = stock (§3.4); `TradeHooks` decrements stores. Rewrite
   `hearthfolk-smoke.sh` to prove: summon farmer → stock stores → trade screen
   shows stock → buy → stock drops.
2. **Live WORK theater** — behaviors executing `FarmPlan` on the brain
   (walk → `TendCrops` → `DepositToStores`, winter `SeekHeat`), layered via
   activities on `EntityJoinLevelEvent`. Land each with a GameTest.
3. **Finish §4.1 acceptance** — winter idle, fast-forward wake reconciliation,
   farmer-death ledger cleanup, zombify round-trip, Tidal Towns compat,
   hibernation profiler check.
4. **Then** Fisher (§4.2, incl. the bobber mixin experiment) → Forester (§4.3).

## Open threads / blockers

- **GameTest execution blocked here** — `runGameTestServer` hangs on moddev/NFRT
  asset fetch (dead IPv6 route to piston-meta; NFRT stalls where `curl -4`
  works). Tests are written + compile-clean; run `./dev.sh gametest` where that
  fetch completes. RCON smoke is the working gate meanwhile. Stand-claim
  GameTests park with the stand.
- **Stand visual check no longer blocks v1** — the modded-client render question
  moves to the Farmer's Market branch.
- **DayClock is now load-bearing** — pack runs a stretched Better Days day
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
./dev.sh test                 # 23 JUnit tests (pure economy + FarmPlan)
./dev.sh deploy               # build jar + start test server on :25900
./scripts/hearthfolk-smoke.sh # RCON gate — needs rewrite for the stores model
./dev.sh gametest             # GameTests — needs a network where NFRT asset fetch works
```
