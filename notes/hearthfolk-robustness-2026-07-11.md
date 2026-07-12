# Hearthfolk robustness spike — what breaks a live village, and how it degrades

Tested commit: `88d53e4` (branch `feat/hearthfolk-robustness-spike`, fork of
`main`). This is a thinking spike, not a build lane — no fixes are shipped, only
this brief and the NEEDS-CAPTAIN items it raises.

**Scope note on what's in this tree.** `feat/hearthfolk-brain-authority`
(PanicHomeward home-flee + per-role `Schedule`) and `feat/hearthfolk-final-sweep`
were queued but **not landed on `main`** at fork time, so they are **not in the
code analyzed here**. Where a queued lane already closes a hole, it is called out
inline. Claims about current behavior cite `class:line`.

**Method / honesty.** The `:25900` port has a listener, but this worktree has no
RCON wired and `server/` is off-limits (AGENTS.md "Safety Around Active Runtime
Paths"), so failures below are characterized against the code and the existing
GameTest/JUnit suites, not live-observed. Items marked *(unverified live)* would
benefit from a probe in a lane that owns a test server. This is called out rather
than papered over.

The existing doctrine is the **environment contract** (predicate + fallback chain
+ clean skip, degraded cases GameTested). For each issue below the question is:
does the fallback chain cover it, or is there a hole?

---

## Ranked list (player-visible pain × likelihood on a real server)

| # | Issue | Family | Current state | Pain × likelihood |
|---|-------|--------|---------------|-------------------|
| 1 | Farmer cannot cold-start from zero seeds / bare fields | Resource | **Unhandled** | High × High |
| 2 | `doDaylightCycle false` silently freezes the whole economy | Time | **Unhandled** | High × Medium |
| 3 | Census is an unconditional resurrection engine (ghost-town respawn) | Population | Works — but no ruling | Medium × Medium |
| 4 | Destroyed job-site block pins the role to rubble; no re-acquire | Environment | Partial | Medium × Medium |
| 5 | Walled-in / unreachable villager stalls production **only while watched** | Pathing | Unhandled in tree | Medium × Medium |
| 6 | Farmland destroyed → no re-till path back to producing | Resource/Env | Honest-zero, no recovery | Medium × Medium |
| 7 | Awake deposits bypass the stock cap (already escalated 2026-07-10) | Economy | Known | Low × Medium |
| 8 | Wake-time survey scan hitch when several villages wake at once | Perf | Bounded, unmeasured | Low–Med × Medium |
| 9 | Respawn into an unsafe spot → one-death-per-day loop | Population | Bounded | Low × Low |

Items 1 and 2 are the two that turn a village *dead* rather than *degraded*, and
are the ones I'd want ruled before the 48h launch playtest.

---

## Family 1 — Resource exhaustion

### 1.1 Farmer cold-start from zero — the captain's headline case *(top rank)*

**Failure.** Stores hold no seeds, no crop is planted, and the Farmer holds no
seeds in inventory (fresh village, or a frost/​trample/​player-harvest wiped every
field and the seed reserve ran out).

**Current behavior.** The custom driver never plants. `FarmWork.snapshot`
hard-codes `hasHarvestTarget = false` (`FarmWork.java:56`), so `FarmPlan.next`
can never return `TEND_CROPS` (`FarmPlan.java:66`) — the only economy action the
driver executes is `DEPOSIT_TO_STORES` (`FarmWork.java:65`). **All** tend/harvest/​
replant is delegated to vanilla `HarvestFarmland` (documented at
`FarmWork.java:31-39`), which only *replants air-above-farmland from a seed
already in inventory* and only *acquires* seeds by harvesting a crop. With no
crop to harvest and no seed to plant, vanilla cannot bootstrap the first seed.
`FarmlandSurvey.countPlantedFarmland` then counts 0 (`FarmlandSurvey.java:59-90`)
→ `CapacityCurve.dailyYield` returns 0 (`CapacityCurve.java:25`). The zero is
honest, but **permanent**: no code path plants the first seed.

**Player symptom.** A Farmer stands idle forever; stores never refill; the trade
screen shows empty sell offers indefinitely. Reads as a broken mod, not a lull.

**Note the asymmetry.** The Lumberjack *does* self-provision: `PlantSaplingRounds`
walks surveyed plant spots "holding a seed acorn" and plants saplings so "a
village with no mature tree still gets a Lumberjack who plants its"
(`PlantSaplingRounds.java:20-28`). The Farmer has no equivalent. That's the model
the fix should mirror.

**Candidate fixes.**
- **(a) Seed provisioning on the role (recommended).** Mirror the Lumberjack: when
  the survey shows `plantedFarmland == 0` (or the Farmer's seed reserve is empty)
  and tilled/tillable ground exists, grant the Farmer a small seed stack from the
  stores (or a cosmetic-infinite reserve like the acorn) so vanilla replant can
  re-seed a bare field. Cheapest path to "the Farmer heals a dead field."
- **(b) First-class PLANT action.** Give `FarmPlan` a real `hasPlantTarget`/`PLANT`
  branch backed by a scan (air-above-farmland), so planting stops depending on
  vanilla's replant-only behavior. More work; also fixes the case where farmland
  exists but nothing is planted.
- **(c) Accept + document.** Treat re-seeding as a player responsibility and lean
  on the buy faucet (players sell seeds/crops → stores). Weakest: stores are not
  the Farmer's planting inventory, so this never re-seeds the field on its own.

**Recommendation:** (a). It is the smallest change that makes a village
self-heal, and it matches an existing, shipped pattern.

### 1.2 Farmland trampled or removed → no re-till

**Failure.** All farmland reverts to dirt (trampling with `mobGriefing` on, or a
player mines it).

**Current behavior.** Survey counts only farmland-with-crop, so production drops
to an honest 0. But vanilla villagers **never hoe dirt into farmland** — even with
seeds, the Farmer cannot rebuild the field. Recovery requires a player.

**Symptom.** Same idle Farmer as 1.1, with the added surprise that seeds don't
help.

**Candidate fixes.** (a) accept (player rebuilds the plot); (b) add a re-till beat
(scan dirt adjacent to water, hoe it) — larger; (c) document that farmland is
player-owned infrastructure. **Recommendation:** (a)/(c) for launch — re-tilling
is a bigger behavior than the day-one goal needs; note it in player-facing docs.

### 1.3 Herbalist no-flora — does it stay honest and recover?

**Current behavior.** `HerbalistFlora.scan` returns `capacity 0` and empty stop
lists when no bushes/flowers exist (`HerbalistFlora.java:69-109`); `pickBush`
only credits a berry if the bush is actually ripe when reached
(`HerbalistFlora.java:123-131`). Berries are renewable — a picked bush drops to
`PICKED_AGE = 1` and regrows — so production **recovers on its own** as bushes
regrow, and a genuinely flora-less village stays an honest zero. **Covered.** No
action.

### 1.4 Butcher starved by a dead upstream role (cascade)

**Current behavior.** The Butcher converts raw→dish already in the stores:
`Village.convertInStores` removes raw then adds dish, "no raw input, no dishes"
(`Village.java:257-263`). If the Shepherd/Fisher are dead or stuck, no raw meat
reaches the stores and the Butcher's conversion yields 0 — honest, and the
headline buy faucet still runs. **Covered/honest**, but it's a real cascade: one
dead producer silently zeroes a downstream role. Worth a player-facing note that
roles depend on each other; no code change.

### 1.5 Lumberjack — saplings/obstruction

**Current behavior.** Self-provisions saplings (1.1) and plants on surveyed open
ground; `LocateGrove.plantSpots` is the gated predicate. Replant into an
*obstructed* spot was not deeply verified here *(unverified live)* — the plant
spots come from a survey of open ground, so the predicate should already exclude
blocked spots, but a spot obstructed *between* survey and plant is an untested
edge. Low priority.

---

## Family 2 — Environment destruction

### 2.1 `doDaylightCycle false` freezes the entire economy *(rank 2)*

**Failure.** A player (very commonly, a builder) turns off the daylight cycle.

**Current behavior.** The day counter is `level.getDayTime() / TICKS_PER_DAY`
(`TheaterDriver.java:81`) and all schedule bands come from `getDayTime()`
(`DayClock.bandAt`). `doDaylightCycle false` freezes `getDayTime()`, so
`currentDay` never advances: **no dawn census** (`TheaterDriver.java:158-166`
gate never fires), **no ledger rollover** (`reconcileAwakeTo`/`reconcileTo` see
`behind == 0`), **no survey refresh**, **no offer restock**. The whole simulation
halts silently — with a player standing right there.

**Symptom.** Village never produces, offers never restock, dead residents never
heal — indistinguishable from a hard-broken mod.

**Candidate fixes.**
- **(a) Drive the day counter off `getGameTime()` instead of `getDayTime()`
  (recommended).** `getGameTime()` always advances. Bands still need wall-clock
  time-of-day, but the *day rollover / census / ledger* cadence should not stall
  just because the clock is frozen. Decouples economy cadence from the daylight
  gamerule.
- **(b) Detect the gamerule and fall back to a fixed cadence** (e.g. resolve one
  ledger day per N real minutes when `doDaylightCycle` is off).
- **(c) Document "Hearthfolk needs the daylight cycle on."** Weakest — it's a
  silent, surprising constraint.

**Recommendation:** (a). *(unverified live — worth a `/gamerule doDaylightCycle
false` probe.)*

### 2.2 Job-site block destroyed while claimed → role pinned to rubble

**Failure.** A player breaks the smoker/​brewing stand/​cartography table/​lectern
while the role holds it.

**Current behavior.** Roles gate on `Theater.jobSite(...)` returning present
(the vanilla `JOB_SITE` POI/memory); the ambient beat "cleanly skips" with no POI
(`JobSiteBeat.java` javadoc). Vanilla clears the `JOB_SITE` memory and strips the
profession when the POI is gone; the census re-asserts the profession and rebuilds
the brain (`ResidentCensus.java:116-124`) and re-claims via `syncClaim` →
`claim()` (`ResidentCensus.java:158-168`, `:243-250`). But `claim()` re-points at
the **roster's stored `jobSitePos`**, which still names the destroyed block — the
POI `take` at a spot with no POI is a harmless no-op, and the roster **keeps
pointing at rubble forever**. The role never re-acquires a *different* nearby job
site on its own.

**Symptom.** A professioned villager stands idle next to where its workstation
used to be; offers freeze. Not a crash, but reads as stuck.

**Candidate fixes.** (a) On census, if the stored `jobSitePos` is no longer a
valid job-site block, **clear it** and let vanilla re-acquire a nearby POI, or
re-run the role's locate scan; (b) accept (player replaces the block in place — the
memory then re-validates). **Recommendation:** (a) — clearing a stale claim is
cheap and unblocks re-acquisition. *(unverified live.)*

### 2.3 Bed destroyed repeatedly

**Current behavior.** `BedPairingPass.run` re-pairs nightly to the nearest free
bed (called census-adjacent, `TheaterDriver.java:163`). Respawn falls back to
`bed.above()` else `village.center()` (`ResidentCensus.java:184`). A bedless
village respawns residents at center and they run vanilla homeless behavior.
**Adequately handled** for launch.

### 2.4 Fisher water filled in

**Current behavior.** `LocateFishingSpot.find` re-runs on daily revalidation,
returns empty when no qualifying 2-deep water remains → clean skip, catch honestly
zero, and it **re-upgrades** if the player digs a new pool
(`LocateFishingSpot.java:11-28`). **Covered.**

### 2.5 Farmland hydration removed

**Current behavior.** The survey **deliberately ignores moisture**
(`FarmlandSurvey.java:25-28`) — a dry planted field still counts and grows slowly.
So removing the water source alone does not zero production; it only matters once
the dry farmland tramples back to dirt (→ 2.2 / 1.2). **Honest** by design.

---

## Family 3 — Pathing and stuck states

**Headline:** there is **no custom stuck/panic handling in this tree**. A grep for
`Panic`/`stuck`/`unreachable` finds only `BeatSchedule`, `DayClock`, and a test.
`PanicHomeward` + per-role `Schedule` live on the queued
`feat/hearthfolk-brain-authority` branch (not landed at fork). All pathing is
vanilla here.

### 3.1 Walled-in / unreachable villager — the *watched-only* stall

**Failure.** A player fences a Farmer in, or the job site is across a gap/on an
island the villager can't path to.

**Current behavior — and the subtle part.** Asleep (no player in the 128-block
bubble, `TheaterDriver.java:226-229`), production is **closed-form from the
planted-field survey** and ignores whether any villager can actually reach the
field (`Ledger.resolveDays`). Awake, production is **only** what the deposit beat
banks from real harvests (`Village.java:189-198`, ruling 2026-07-10). So a
walled-in Farmer:
- **while watched** → deposits nothing → stores stall even though the fields are
  fine;
- **while unwatched** → fields still "produce" in closed form.

That inversion ("the village earns *less* when you're standing in it, if a villager
is stuck") is the same anti-AFK shape already flagged in NEEDS-CAPTAIN
2026-07-10 item 2, but sharpened by a hard block.

**Symptom.** A visibly frozen/pathfinding villager, and stores that don't grow
while you watch.

**Candidate fixes.** (a) land `brain-authority`'s `PanicHomeward` (already queued)
— it addresses flee-home but not arbitrary walls; (b) a "can't reach job site for
N days" detector that either relocates the claim or falls back to closed-form
production while awake; (c) accept as a player-caused build error. **Recommendation:**
ship (a) via the queued lane, note (b) as a follow-up, don't over-build for launch.

### 3.2 Villager in a boat / minecart / far away

**Current behavior.** The census releases (stops respawning-over) a resident only
after it is beyond **500 blocks for 3 consecutive censuses** (`CensusRules.java:19-22`,
`:64-71`) — the stolen-villager rule, so a hauled-away trader is preserved rather
than duplicated. A boated villager inside the leash is unaffected. **Covered.**

---

## Family 4 — Population and cascade failures

### 4.1 The census is an unconditional resurrection engine *(rank 3 — needs a ruling)*

**Behavior.** A confirmed-dead resident is **always** `RESPAWN`ed
(`CensusRules.java:56`), and the roster is **never** shrunk on death —
`ResidentRoster.remove` is only called to de-dup a cure (`ResidentEvents.java:91`);
`RELEASE` still recasts the role (`ResidentCensus.java:91-94`). So every
working-role resident is effectively immortal: kill the whole village and, the next
dawn a player is present, **the entire roster respawns at its beds**
(`ResidentCensus.java:179-218`). There is no cap, no generation limit, and no
"village abandoned" state.

**This is the captain's explicit open question** ("does the census respawn loop
restore a ghost town, and should it?"). The code answer is: **yes, fully and
forever.** Whether that's desired is a design call.

**Symptom.** A player who deliberately (or a siege that accidentally) wipes the
village finds it fully repopulated by morning — which can read as "the village
won't die," feel eerie, or be exploitable (a fixed cast of curable/​tradeable
villagers that always comes back).

**Candidate rulings for the captain.**
- **(a) Keep immortal cast (status quo).** Simplest; matches "persistent cast"
  intent. Accept that villages can't be permanently destroyed.
- **(b) Cap resurrection.** After N generations, or after M simultaneous deaths,
  stop respawning that resident and shrink the roster — villages *can* die.
- **(c) Abandonment state.** If the whole roster is dead for K days (or no player
  visits for K days), mark the village abandoned and stop respawning until a
  player re-establishes it.

**Recommendation:** the captain rules. My lean is (a) for launch with (c) noted as
the honest long-term answer — a village nobody visits and everyone died in
shouldn't quietly resurrect forever.

### 4.2 Respawn into an unsafe spot → one-death-per-day loop

**Behavior.** Respawn places a fresh villager at `bed.above()`/`center`
(`ResidentCensus.java:184-186`). If that spot is unsafe (lava, suffocation, an
ongoing siege), the fresh villager dies immediately → marked deceased
(`ResidentEvents.java:37-53`) → respawns again next census. Bounded to **once per
census (daily)**, so it's a slow loop, not a tight one, but it produces repeated
`LivingDeathEvent`s and phantom villagers. **Low priority**; a safe-spot check
before `addFreshEntity` would close it.

### 4.3 Zombie siege / conversion

**Behavior.** Zombification marks the resident and the census `WAIT_FOR_CURE`s
while the zombie is alive; if the zombie despawns/dies it becomes `MISSING` →
`RESPAWN` (`CensusRules.java:59-62`). Cure de-dups a join-enrolled duplicate
(`ResidentEvents.java:85-99`). **Covered.**

### 4.4 Iron golem / friendly-fire death

**Behavior.** Any resident death routes through `onDeath`, records the cause
(unused in v1, `ResidentEvents.java:49`), and respawns. No special handling, but
no breakage — the cause field is the hook for a future consequence layer.

### 4.5 Two residents claiming one job site

**Behavior.** `claim()` takes a POI ticket with capacity 1
(`ResidentCensus.java:246-249`). If the roster ever points two residents at the
same `jobSitePos`, both re-assert each census and can thrash the ticket. Not
observed to happen (enrollment binds one job site per resident), but there's no
guard. **Edge; note only.**

---

## Family 5 — Store / economy pathologies

Mostly **covered by construction** — the ledger is property-tested for
conservation (`Ledger.java:17-24`). Findings:

- **Drained to zero by buying.** `OfferBuilder.build` omits any entry with fewer
  than one batch in stock (`OfferBuilder.java:50-52`) — sold-out items visibly
  disappear and reappear on restock. Offers rebuild from real stock on every
  interact. **Honest.**
- **Treasury exhausted mid-day.** `buyBudgetToday = min(treasury, dailyBuyCap −
  spent)` (`Village.java:299-303`); `applyBuy` clamps the payout to the treasury
  (`Village.java:285`); `buildBuys` sizes offer uses to the budget so "even if a
  player maxes every buy offer in one visit, the village pays out no more than it
  holds" (`OfferBuilder.java:70-99`). At treasury 0 the buy offers vanish; sell
  offers remain. **Structural exploit kill — covered.**
- **Scarcity pricing extremes.** `price` divides by `itemCap = max(1, …)`
  (`OfferBuilder.java:56`, `:135-144`) → no divide-by-zero, floor of 1 emerald.
  `buildBuys` divides by `baseBatchPrice`, which the codec forces positive at load
  (`StockTable.java:29-31`) — a bad datapack fails the reload, not runtime.
  **Covered.**
- **Overflow / stock cap.** Asleep production is clamped to `stockCap`
  (`Ledger.java:75-79`), but **awake deposits bypass the cap** — already escalated
  (NEEDS-CAPTAIN 2026-07-10 item 1). Not re-raising; noting the link.
- **`distribute` into an empty table throws** (`VillageStores.java:88`) — only
  reachable with an empty sells table, which the codec rejects. **Covered.**

---

## Family 6 — Time and lifecycle edges

- **Server restart mid-beat / mid-cook / mid-census.** The `awake` flag is
  deliberately **not persisted** (`Village.java:70-78`): a restart is reconciled
  as a hibernation gap (closed-form), which is the honest reading (no theater ran
  while the server was down). Stores, treasury, buy-spend, roster, and census day
  all persist (`Village.java:336-399`). **Handled well.**
- **`doDaylightCycle false`** — see 2.1 (rank 2).
- **`/time set` backward.** `currentDay` jumps back; the census gate
  `lastCensusDay < currentDay` (`TheaterDriver.java:159`) pauses census until time
  catches up, and `reconcile*` see `behind ≤ 0` and no-op. Self-heals. **Mild.**
- **Chunk unload while a beat runs.** The beat only runs with a player inside the
  128-block bubble; otherwise the village hibernates (`TheaterDriver.java:84-90`).
  No mid-beat unload hazard. **Handled.**
- **Sleeping through the beat window.** Sleep advances `getDayTime` to the next
  dawn → one normal day rollover; only the *visual* dusk/night beats are skipped
  (cosmetic). **Handled.**
- **Season flip mid-work-band.** `SeasonBridge.current` is read once per village
  per tick; the winter swap in `FarmPlan.next` (`FarmPlan.java:43`) simply takes
  effect on the next evaluation — no error, no stuck state. **Handled.**

---

## Extra family — Performance (wake-time survey cost)

Every survey (`FarmlandSurvey`, `HerbalistFlora`, `LocateGrove`,
`LocateFishingSpot`) scans a full cylinder of radius `r` and height 32–33 blocks
**synchronously on the server thread** on village wake and weekly. At the max
radius of 96 (`Village.growToInclude` clamps to 96, `Village.java:159-164`) that
is on the order of 1M+ `getBlockState` reads *per survey type*, and multiple types
run on the same wake tick. It's cached and bounded, but if several villages wake in
the same tick (a player flying across a settled area) the combined scan could
produce a visible tick hitch. **Unmeasured** *(unverified live)*. Candidate: stagger
surveys across ticks, or share one cylinder walk across the survey types.
**Low–medium**; measure before optimizing.

---

## GameTest names a fix lane would need (sketch, not built)

For whichever items get ruled in, these are the degraded-case tests the
environment-contract doctrine would require:

- `farmerReseedsBareFieldFromEmptyStores` — Family 1.1, verify a seeded/​provisioned
  Farmer replants a fully-bare field.
- `farmerHonestZeroWhenNoSeedsAndNoProvision` — the current behavior, pinned.
- `economyAdvancesWithDaylightCycleOff` — Family 2.1, day rollover/​census fire off
  `getGameTime` when `getDayTime` is frozen.
- `roleReacquiresJobSiteAfterBlockBroken` — Family 2.2, stale `jobSitePos` cleared
  and a nearby POI re-claimed.
- `censusRespawnCapAfterNGenerations` / `villageAbandonsAfterKDaysUnvisited` —
  Family 4.1, whichever ruling lands.
- `respawnSkipsUnsafeSpot` — Family 4.2.
- `wakeSurveyStaysUnderTickBudgetForNVillages` — Perf.

---

## Cross-check: Good Dog, same failure families (brief stretch)

The dogs mod shares the respawn/​claim shape only loosely (no census, no stores).
The families that would transfer: **pathing/stuck** (a trained dog walled in or on
an island — same vanilla-pathing dependence) and **owner-death / lifecycle** (does
a dog's career state survive owner death or logout?). Not audited in this lane —
flagged here so a dogs robustness pass has a starting list. No code cited; treat as
a pointer, not a finding.

---

## Decisions this surfaces (mirrored into NEEDS-CAPTAIN)

1. **Farmer cold-start** (1.1) — provision seeds like the Lumberjack, add a PLANT
   action, or accept? *Blocks a self-healing village.*
2. **Daylight-cycle-off economy freeze** (2.1) — decouple the day cadence from
   `getDayTime`, or document the constraint?
3. **Immortal resurrection** (4.1) — keep the immortal cast, cap it, or add an
   abandonment state?
4. **Stale job-site claim** (2.2) — clear a broken `jobSitePos` and re-acquire, or
   require in-place replacement?
</content>
</invoke>
