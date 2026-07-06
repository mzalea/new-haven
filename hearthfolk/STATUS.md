# Hearthfolk — status board

Where the villager mod stands and what's next. Current-state only (history is in
git). Spec authority is [VILLAGE_MOD_IDEA.md](../VILLAGE_MOD_IDEA.md); dev/test
flow in [DEV.md](DEV.md) + [TESTING.md](TESTING.md). Touches New Haven lanes 05
(Structures & Loot) and 06 (Multiplayer Economy).

## Status: Farmer chassis stood up + verified; live WORK theater is next

## Built & verified

- **Build harness** — JUnit + headless `gameTestServer`; shared `arena.nbt`
  template (this NeoForge has no `@EmptyTemplate`).
- **Economy core** (`economy/`, `village/DayClock`) — conserved `Ledger`,
  `CapacityCurve`, `ProsperityTier`, `VillageEconomy`. **23 JUnit tests green**
  (conservation, fixed point, starved floor, full-stand halt, fast-forward).
- **Shop stand** (`shop/`) — `ShopStandBlock` + protected BE (no item-handler
  capability = theft impossible), registry/item/model, break-drops.
- **Village layer** (`village/`) — `VillageRegistry` SavedData, `Village`,
  `ShopClaim`, ledger wake reconciliation.
- **Farmer role** (`role/`) — `RoleInstaller` (join hook, never replaces
  makeBrain), one-shot `ClaimShopStand`, `StandClaims`, pure `FarmPlan`
  decision fn, `TradeHooks` (the resolved trade event).
- **Verified live** — `scripts/hearthfolk-smoke.sh` (RCON) 5/5: a summoned
  farmer claims a hand-placed stand (§4.1 bring-up). Docker scene datapack
  (`hf_test`, in the test world) self-builds a demo + briefs on join.

## Next up (resume here)

1. **Live WORK theater** — behaviors that execute `FarmPlan` on the brain
   (walk → `TendCrops` → `DepositToShop`, winter `SeekHeat`), layered via
   activities on `EntityJoinLevelEvent`. Land each with a GameTest.
2. **Finish §4.1 acceptance** — winter idle, in-world fast-forward wake
   reconciliation, claim adoption on farmer death, zombify round-trip, Tidal
   Towns compat, hibernation profiler check.
3. **Then** Fisher (§4.2, incl. the bobber mixin experiment) → Forester (§4.3).

## Open threads / blockers

- **GameTest execution blocked here** — `runGameTestServer` hangs on moddev/NFRT
  asset fetch (dead IPv6 route to piston-meta; NFRT stalls where `curl -4`
  works). Tests are written + compile-clean; run `./dev.sh gametest` where that
  fetch completes. RCON smoke is the working gate meanwhile.
- **Pending human check** — visual: does the stand render in a modded client?
  (task in-thread; server up on :25900 with the `hf_test` scene). Only the stand
  block needs eyes; bobber/sit poses aren't built.
- **DayClock is now load-bearing** — pack runs a stretched Better Days day
  (25m/10m, §3.7). `DayClock` works in dayTime (0–24000) space so bands are
  unaffected, but all schedule constants must keep routing through it.
- **Ledger numbers are placeholders** (§8.2) — tune once the Farmer loop is
  playable for "steady state without players, growth with them."

## Resume commands

```sh
cd hearthfolk
./dev.sh test                 # 23 JUnit tests (pure economy + FarmPlan)
./dev.sh deploy               # build jar + start test server on :25900
./scripts/hearthfolk-smoke.sh # RCON integration gate (farmer claims stand)
./dev.sh gametest             # GameTests — needs a network where NFRT asset fetch works
```
