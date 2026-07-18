# Needs captain — decisions only a human should make

Escalations per the unattended-lane standing rules. Newest first.

## 2026-07-11 — robustness spike: four rulings before the launch playtest

Full analysis and code citations in
`notes/hearthfolk-robustness-2026-07-11.md` (tested commit `88d53e4`). These are
the decisions that spike surfaced; the first two turn a village *dead* rather than
*degraded*.

1. **Farmer cannot cold-start from zero seeds / a bare field.** `FarmWork.snapshot`
   hard-codes `hasHarvestTarget=false` (`FarmWork.java:56`), so all planting is
   vanilla `HarvestFarmland`, which only replants from a seed already in inventory.
   With no crop to harvest and no seed on hand, nothing re-seeds the field — the
   zero is honest but permanent. (The Lumberjack self-provisions saplings —
   `PlantSaplingRounds.java:20-28` — the Farmer has no equivalent.) **Decision:**
   provision seeds like the Lumberjack (recommended), add a first-class PLANT
   action, or accept re-seeding as a player job? *Blocks a self-healing village;
   this is the captain's own headline scenario.*

2. **`doDaylightCycle false` silently freezes the whole economy.** The day counter
   is `level.getDayTime()/TICKS_PER_DAY` (`TheaterDriver.java:81`); freezing the
   daylight cycle freezes `getDayTime`, so census, ledger rollover, survey refresh,
   and offer restock all stop — with a player standing right there. Common builder
   setting. **Decision:** drive the day cadence off `getGameTime()` (recommended),
   detect the gamerule and use a fixed cadence, or document "daylight cycle must be
   on"? *(Unverified live — worth a `/gamerule` probe in a fix lane.)*

3. **The census is an unconditional resurrection engine.** Confirmed-dead residents
   always `RESPAWN` (`CensusRules.java:56`) and the roster never shrinks on death,
   so a whole-village wipe fully repopulates the next dawn a player is present — no
   cap, no generation limit, no abandonment state. This is the captain's open
   question ("does the respawn loop restore a ghost town, and should it?"); the code
   answer is *yes, forever.* **Decision:** keep the immortal cast (status quo), cap
   resurrection after N generations / M simultaneous deaths, or add a
   whole-village abandonment state after K unvisited days?

4. **A destroyed job-site block pins the role to rubble.** When the smoker/​stand/​
   lectern is broken, the census re-asserts the profession but re-claims the
   roster's stored `jobSitePos`, which still names the gone block
   (`ResidentCensus.java:129-140`, `:243-250`) — the role never re-acquires a
   different nearby POI on its own; it stands idle. **Decision:** clear a stale
   `jobSitePos` on census and re-acquire (recommended), or require the player to
   replace the block in place? *(Unverified live.)*

Lower-severity items (respawn-into-unsafe-spot one-death-per-day loop; wake-time
survey scan hitch; farmland-has-no-re-till path) are characterized in the note but
not escalated here — they degrade, they don't break.

## 2026-07-11 — Cartographer lane: tuning calls, none blocking

1. **Chart prices vs. distance.** Launch rows: shipwreck 8em (found at 620
   blocks on the test seed), coastal ruin 14em (604 blocks), monument 22em
   (1680 blocks). Near/mid resolved at similar real distances, so the near/mid
   price split is currently paying for structure kind more than voyage length.
   Data-only tune (`data/hearthfolk/chart_targets/*.json`); suggest deciding in
   the feel pass with Small Ships travel time in hand.
2. **Locate-cost re-measure is chained to Lane 05.** Cold chart building
   measured cheap-enough on vanilla spacing (~1 s once per village per session,
   pre-warm amortized; STATUS.md has numbers). Lane 05's structure-spacing
   density pass will widen ocean-structure spacing — re-measure then; the next
   lever (pre-warm at village load) is noted in STATUS.md.

## 2026-07-10 — Butcher lane: tuning calls, none blocking

1. **Aquaculture buy-list curation.** No `#aquaculture:fish` tag exists
   (verified against Aquaculture-1.21.1-2.7.21; the jar ships
   `#c:foods/raw_fish` with 27 species) and `MerchantOffer` costs are
   per-item, so the buy list enumerates. Full enumeration would split the
   8-emerald daily budget into zero-use offers, so the butcher buy list
   (`stock_tables/butcher.json`) carries the 6
   vanilla staples (weight 2) + 6 curated Aquaculture common staples
   (atlantic_cod, atlantic_herring, rainbow_trout, carp, perch, catfish,
   weight 1). Which species deserve the faucet is a catch-matrix/roster call —
   revisit when Lane 02's fish-pool curation locks, or raise `dailyBuyCap`.
2. **The shared daily buy budget now has two spenders.** Farmer and Butcher
   buy lists both draw on `Village#buyBudgetToday` (dailyBuyCap = 8/day,
   §8.2 placeholder). One village with both roles halves each faucet's
   effective volume. Fine at HAMLET; probably wants a bigger cap or per-role
   budgets once the headline faucet should feel generous. Playtest first.
3. **Butcher season rows** — resolved 2026-07-11: the season-override lane
   built the generic machinery and `ButcherCook.seasonMultPercent` now reads
   `data/hearthfolk/season_overrides/butcher.json` (autumn 120 / winter 80,
   parity-tested identical).
4. **No-smoker fallback cannot be wired as specified** (verified 2026-07-11,
   stock-unify lane, both prerequisite lanes on main). A butcher without a
   claimed smoker has an empty `JOB_SITE` memory — and the generic
   `JobSiteBeat` anchors its stand/swing/particles on that same `JOB_SITE`
   memory, clean-skipping when it is absent (its own §1b contract). Routing
   the no-smoker butcher through the fallback furnace row is therefore a
   structural no-op: neither theater has an anchor. Making the behaviors
   note's "falls back to ambient furnace row" real would need new anchor
   semantics (e.g. scanning for an unclaimed smoker/furnace block), which is
   a design call, not a wiring follow-up. Until then the honest behavior
   stands: no smoker → vanilla AI, production zero.
5. **Resolved 2026-07-11 (final-sweep lane).** `ButcherTheater.resolveMarketTarget`
   now retargets the Fisher leg of the dawn MarketWalk to the real
   `FISHING_SPOT` located by `LocateFishingSpot.find`, falling back to the
   Fisher himself when no spot qualifies (environment contract — no dock/water,
   walk to the Fisher as before). GameTested both ways
   (`marketWalkTargetsTheFishingSpotNotTheFisher`,
   `marketWalkFallsBackToTheFisherWithoutASpot`).
## 2026-07-10 — no generic SeasonOverride machinery yet (Fisher winter rows hardcoded)

1. **Resolved 2026-07-11 (season-override lane):** the generic machinery
   exists — `data/hearthfolk/season_overrides/<role>.json` (behaviors note §5
   documents the schema), parsed by `SeasonOverrideCodec`, read via
   `SeasonOverrides`, reloaded with the datapack. The Fisher's winter rows
   (no dawn fishing, midday idle) and the Butcher's cook mult were lifted
   into data at identical behavior (`SeasonOverrideParityTest` sweeps the
   full matrix against the deleted constants). New seasonal rows are data
   files plus a `SeasonOverrides` read in the role's plan.
2. **Still open — "midday fire warm-up" has no real beat.** A campfire/fire
   POI is not guaranteed (environment contract), so the warm-up is modeled as
   plain idle, not a heat-seek to a fire. A real fireside beat is shared
   infrastructure (Farmer winter, ambient/nitwit fireside-first also want it)
   — build-it-once when a lane is scoped for it.

Neither blocks launch: the Fisher still reads as the year-round anchor and
production stays honest.
## 2026-07-10 — stock-table JSON field names diverge from behaviors note §4

The data-driven stock-table lane shipped a schema whose row fields are
`{ item, weight, batch_size, base_price }` for both `sells` and `buys` — not
the draft names in `notes/hearthfolk-behaviors-2026-07-10.md` §4
(`sells: {item, price, restock_per_day}`, `buys: {item, price_each, daily_cap}`).

Why: the runtime `StockTable.Entry` is `(itemId, weight, batchSize,
baseBatchPrice)`, and the buy list (`FarmerBuy`) already reused that same
four-field shape. The note's draft names predate looking at the real type and
can't express `weight`/`batch_size`, so using them would have dropped numbers
and changed the economy — which the lane brief forbids ("same numbers", "data
files construct StockTable"). The faithful port therefore mirrors the actual
runtime fields 1:1. `restock_per_day`/`daily_cap`/`price_each` have no runtime
home today (restock is the deposit beat; the daily buy cap is enforced at the
ledger via `buyBudgetToday`, not per item).

`season_mult` is parsed and validated but **not applied** to the economy yet
(applying it would change numbers, out of this lane's scope) — the schema
carries it so future roles can express seasonal skew without a mod rebuild.

No decision blocks anything; flagging because the shipped schema is the one the
Butcher/future lanes will write against, and it differs from the cited note. If
the captain wants the note's names (and a per-item `daily_cap` / `restock`
semantics built to back them), that is a follow-up — say so and it's a small
change to `StockCodec` plus the two data files.

## 2026-07-10 — fidelity divergences under the harvest-coupling ruling

The 2026-07-10 ruling (`notes/hearthfolk-rulings-2026-07-10.md` §1) is
implemented: awake production = real harvests banked by the deposit beat,
asleep = closed-form expected value from planted fields. Two places where the
fidelities can diverge enough to matter, both AFK-near-village vs. absent:

1. **Awake deposits bypass the stock cap.** Abstract days halt production at
   the tier's `stockCap` ("full stock halts production", spec §3.5). Awake,
   `FarmWork.deposit` → `Village.depositToStores` is uncapped, so an
   AFK-near-village player lets the stores grow past the cap indefinitely
   (bounded per day only by real crop regrowth). Cheap fix if wanted: clamp
   the deposit to remaining cap room and leave the surplus in the villager's
   inventory — the theater performance of "production halted" (full pack,
   idle farmer). Not done in this lane: the brief limits changes to the input
   gate and the deposit source, and the clamp is balance-adjacent.

2. **Awake yield rate ≠ formula rate.** The formula caps one farmer at
   `perWorkerYieldCap` (32/day) regardless of field size; awake yield is
   whatever vanilla `HarvestFarmland` actually harvests, which depends on
   crop growth speed, work-activity hours, and pathing. On big fields the
   awake rate is probably *below* 32/day (one crop per work stop), meaning a
   player parked near their village earns the village less than being absent
   would — an anti-AFK incentive, but a strange one ("leave town so the
   farmer works better"). With player help (bone meal) it can also exceed the
   cap. The ruling accepts exact-vs-expected in principle; the open question
   is whether the magnitude needs the awake rate tuned (e.g. faster tend
   cycle) or the formula tuned down. Suggest measuring in the 48h-launch
   playtest before touching §8.2 numbers.

Neither blocks launch: both are bounded by real crop growth, conserve items,
and cannot print emeralds.
