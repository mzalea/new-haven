# Hearthfolk — testing

Three layers, fast to slow, mirroring the spec's §9 strategy. The
ledger/theater boundary is also the testability boundary: pure economy math is
JUnit, world behavior is GameTests, vanilla-client visuals are the human
checklist ([NEEDS-EYES.md](NEEDS-EYES.md)).

## 1. Pure core — JUnit, no Minecraft (`./dev.sh test`)

`src/test/java`, JUnit 5, sub-second on a warm daemon. The conserved ledger,
capacity curve, prosperity tiers, and DayClock live here as unit **and property**
tests — the §9.1 invariants made executable:

- `LedgerTest` — emerald + item conservation under randomized operation
  sequences, the self-sufficient-village fixed point, the starved-village floor
  (never negative, never decays), full-stock production halt, and the
  hibernation fast-forward matching day-by-day simulation.
- `VillageStoresTest` — per-item stores: weighted distribution is exact and
  deterministic, drains/removes never go negative, item conservation under
  randomized operation sequences.
- `OfferBuilderTest` — offers can never oversell their stock (uses =
  stock/batch), sold-out items vanish, scarcity pricing is monotonic and Town+
  shaves its ceiling (§4.1.4).
- `CurveAndTierTest` — yield monotonicity, per-worker caps, tier thresholds.
- `FarmPlanTest` — the Farmer's pure schedule/deposit decisions, winter swap.
- `DayClockTest` — band partition and day-boundary normalization.

Keep this layer Minecraft-free. Anything needing a live entity, the attachment,
or a loaded world belongs in layer 2.

## 2. Integration — GameTests, headless server (`./dev.sh gametest`)

`runGameTestServer` boots a NeoForge server, builds the shared flat
`hearthfolk:arena` structure (`data/hearthfolk/structure/arena.nbt`), and runs
every `@GameTest` in the `hearthfolk` namespace, exiting non-zero on any failure.
This is the CI gate for world behavior: role install + village discovery,
offers rebuilt from stores (uses = stock/batch), trade-hook store decrement +
treasury credit, and later wake reconciliation, zombification round-trip, leash
assertion (spec §9.2). The stand GameTests are parked with the stand: they
self-skip while `FarmersMarket.ENABLED` is false and wake up with that branch.

Tests build their own content at runtime (`helper.setBlock`, `helper.spawn`), so
there's one arena template to maintain, not one per scenario.

> **Known environment snag:** `runGameTestServer` depends on moddev's
> `downloadAssets`, whose NFRT asset fetch hangs on some networks (the IPv6 route
> to `piston-meta.mojang.com` is dead here and NFRT's HTTP client stalls where
> `curl -4` succeeds). The GameTests (`HarnessGameTests`, `StandGameTests`,
> `RoleGameTests`) are written and compile-clean; run `./dev.sh gametest` from a
> network where that fetch completes. Until then, the RCON smoke below exercises
> the same chassis on a real server and is the working CI-able integration gate.

## 3. In-game smoke — RCON against the test server (`scripts/`)

`archive/compose.hearthfolk-test.yml` (port 25900, RCON 25910) runs a NeoForge server
with only the hearthfolk jar mounted — and, unlike the GameTest run, it downloads
via `maven.neoforged.net`, so it comes up cleanly here.

`scripts/hearthfolk-smoke.sh` drives the stores trading loop over RCON,
asserting on command output (10 assertions). RCON cannot open a trading screen,
so the op-level `/hearthfolk` debug commands are the window — they exercise the
same `OfferBuilder`/`TradeHooks` code paths a player does (the forced trade goes
through the real `notifyTrade` → `TradeWithVillagerEvent` chain). Loop proven:
summon farmer → village + stores discovered → `/hearthfolk simulate` stocks the
stores through the real ledger → offers rebuild with uses = stock/batch → a
completed trade decrements stores and credits the treasury → the next rebuild
visibly shrinks. Each run uses a fresh random plot (villages persist in
SavedData), so reruns stay green against a reused world. Exit 0 means every
assertion passed.

```
./dev.sh deploy                        # build jar + (re)start the server on :25900
./scripts/hearthfolk-smoke.sh          # run the smoke assertions (KEEP_UP=1 to leave it up)
```

Future RCON scenarios (WORK theater beats, wake reconciliation, buy-offers)
extend this script as they land — every behavior lands with a smoke assertion.

## Not automatable — vanilla-client visuals

The irreducible ~15–20%: sitting pose, bobber line rendering, the trading
screen's sell-out rhythm, "does it look natural." These need a **stock unmodded client** joined
to the test server (the dev `runClient` proves nothing — it has the mod loaded).
Tracked with exact repro steps in [NEEDS-EYES.md](NEEDS-EYES.md).
