# Hearthfolk — executive brief (2026-07-09)

Sources: docs/specs/HEARTHFOLK_SPEC.md (spec v2) · hearthfolk/STATUS.md · hearthfolk/NEEDS-EYES.md ·
notes/hearthfolk-roles.md · MERGE-QUEUE.md · workstreams.md §06.

## What it is

A custom NeoForge 1.21.1 villager mod for the pack. Villagers do real daily work
(farm, fish, forest) that feeds a per-village stock ledger; players buy from the
villager's vanilla trading screen, backed by that real stock — offers sell out
and restock as villagers work. v1 is fully server-side: zero client content
registers, so the mod updates without touching player clients.

## Built and proven (on main as of today)

- **Economy core** — conserved ledger, capacity curves, prosperity tiers,
  treasury; per-village `VillageStores` persisted as SavedData; wake
  reconciliation fast-forwards elapsed days in closed form.
- **Offers from stores** — `MerchantOffers` rebuilt lazily on interact; uses =
  stock/batch; scarcity pricing; Town+ price-ceiling shave.
- **Farmer role, complete server half** — role install on join (no brain
  replacement), pure `FarmPlan` decision function, WORK deposit beat gated to
  the 128-block hibernation bubble, buy offers (wheat/carrot/potato/beetroot,
  the early-game emerald faucet, hard-capped by treasury so the village can
  never pay out more than players put in), Serene Seasons soft-dep, `DayClock`
  routing for the stretched Better Days day.
- **Evidence:** 47 JUnit tests (conservation invariants, oversell/overpay
  guards, FarmPlan, FishPlan, DayClock); 17/17 GameTests (death→replacement,
  cure round-trip, wake reconcile, buy faucet, seed reserve); RCON smoke 21/21
  live against a running server. Landed via `feat/hearthfolk-farmer` (c383515)
  plus `hearthfolk-trade-edge` (6fbba70), both verified in fresh worktrees.
- **Fisher scaffolding only** — stock table, `FishPlan` decision core (fully
  unit-tested incl. thunder and year-round-anchor branches), deposit executor,
  role install, 3 GameTests. `GoFish` stagecraft (sit/cast/reel) is a
  placeholder, blocked on the bobber owner-type mixin spike.
- **Parked in-tree, gated off** — the shop-stand block chassis (Farmer's
  Market branch, spec §6); its assets live outside the jar.

## In flight tonight

- **`feat/hearthfolk-env-survey`** (4h lane, prepped) — the real §3.5 hydrated-
  farmland scan plus the live on-wake reconcile trigger. This is the current
  blocker: the ledger math is proven but `simulate` runs on a fixed debug
  survey, so the live reconcile is deliberately not wired to avoid baking fake
  capacity numbers into gameplay.
- **`feat/hearthfolk-season-unify`** (1h lane, prepped) — extract Farmer's
  season key→enum switch into a pure, unit-testable `fromKey()` (follow-up
  from the retired `hearthfolk-season-bridge` micro-lane).

## Designed but unbuilt

- **Farmer visual theater** — walk/tend/fireside beats currently ride vanilla
  AI; needs a real-client pass. Same pass covers the store-backed trading
  screen check and Tidal Towns / Towns & Towers compatibility (NEEDS-EYES.md).
- **Fisher stagecraft** (milestone 2) — dock sit, cast, catch flourish;
  villager-owned bobber needs a mixin, client render unknown (high risk,
  fallback particle stagecraft ships regardless — milestone never blocks on it).
- **Forester** (milestone 3) — Day Trips + Dynamic Trees felling; DT API spike
  first, planter-only fallback defined.
- **Later roster** (design brief, notes/hearthfolk-roles.md) — Cook, Rancher,
  At-leisure, Herbalist, Scholar, Tinker, Keeper; villager-to-villager barter
  arrives with Cook (v2). Farmer's Market branch adds physical stands and
  player shops (workstreams §06 "Player shops" points here).
- **Ledger balance numbers are placeholders** (spec §8.2) — tune once the
  Farmer loop is playable end to end.

## Decisions waiting on you (§8 of notes/hearthfolk-roles.md)

1. **Smiths:** absorb Weaponsmith/Armorer into Tinker with one stock table, or
   give each a small stock flavor split?
2. **At-leisure promotion:** OK to ship the Nitwit micro-role alongside Cook,
   or keep strictly one role per milestone?
3. **Sequencing:** Rancher before Scholar ("distance from the plate" ordering)
   vs. the spec's Cook → Scholar?
4. **Keeper:** confirm cutting the block-mending half (nothing decays, so
   mending is fake work) — keep lantern round + prosperity-builder beat only.
5. **Cook buy list:** fish + produce + raw meats, or fish only at first?
6. **Chronicler:** park until grove-memory maps make it cheap, or cut outright?
7. **Herbalist:** restrict gathering to regrowing targets (berries), accepting
   that flower beats become pure flavor?

Also awaiting you (from the Farmer landing): the real-client Farmer visual
review and the bobber render check, both queued in hearthfolk/NEEDS-EYES.md.

## Risks / watch items

- **Bobber client render** — high-risk unknown (prior art fails with an
  invisible hook); fallback exists, but it decides how good the showpiece looks.
- **Survey scan budget** (spec §8.6) — farmland/water/tree counting must stay
  invisible on the target quad-core when many villages wake at once; tonight's
  lane is the first real implementation of it.
- **DayClock is load-bearing** — every schedule constant must route through it
  or bands break under the 25-min Better Days day.
- **Untested on real structure-mod villages** — zero-integration design is
  argued, not yet observed; the client pass proves it.
- **Village rarity dependency** — per-village shops matter most if villages are
  rare; that is HavenGen's job (spec §6b), a separate unstarted mod. Hearthfolk
  core must never depend on it.
