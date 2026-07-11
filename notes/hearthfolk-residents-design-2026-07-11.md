# Hearthfolk residents — design change (captain thread, 2026-07-11)

Condensed from the 2026-07-11 fork discussion ("dusk bell, beds, houses…" →
persistent residents). Extends the day-one goal
(`notes/hearthfolk-day-one-goal-2026-07-11.md`): working-role villagers become
**persistent named residents** of their village — they keep their job, bed,
and (eventually) home, and a death is an event the village recovers from by
morning, not a permanent hole.

## Rulings this rides on

- No vanilla hacks (rulings note §3): everything below is first-class API —
  data attachments, Village SavedData, NeoForge events, PoiManager, brain
  memories. No mixins.
- Environment contract (behaviors note §1b): every world-feature dependency
  is a predicate with fallbacks.
- Economy laws: villagers drop nothing farmable → respawn duplicates nothing;
  a dead resident's production is honestly zero until respawn.

## Decisions

1. **Resident roster** (authoritative, in `Village` SavedData): per
   working-role resident — UUID, generation counter, profession, role
   id/version, claimed bed pos, claimed job-site pos. **Ambient-tier
   villagers stay vanilla-mortal and unrostered** — the nine working roles
   are the named cast; everyone else is crowd.
2. **Events = fast path, census = truth.**
   - `LivingDeathEvent`: mark resident deceased immediately; record damage
     source (foundation for a later consequence layer, not used in v1).
   - Trading (`TradeWithVillagerEvent`) and beat-drift correction are already
     live today; unchanged.
3. **Dawn/wake census** — the synchronization pass. Runs on the DAWN tick for
   awake villages and on the existing `TheaterDriver` wake-reconcile hook:
   - Present → heal drift: re-assert profession (this IS the profession
     lock), role state, bed/job claims.
   - Missing or deceased → **respawn at the bed** (else village center):
     fresh entity, reinstall via `RoleInstaller`, re-claim bed + job site,
     update roster UUID, bump generation.
   - Zombified (same entity converted) → wait: cure reinstalls (GameTested
     for Farmer); if the zombie is gone, respawn at next census.
   - **Released — the stolen-villager rule (captain 2026-07-11):** a
     resident found alive but **> ~500 blocks** from the village center for
     **X consecutive censuses** (default 3 mornings; both tunables §8-style
     constants) is *released*, not respawned over: dropped from the roster,
     role state stripped, but he **keeps his current trade offers** — they
     freeze as ordinary villager offers (offers persist on the entity; we
     simply stop rebuilding them from village stores). The player who hauled
     him home keeps a working trader; the village stops tracking him and the
     census respawns a replacement into the vacant role at the bed.
   - Stale-generation copy chunk-loads later (villager boated away, then
     already replaced) → strip role, becomes ordinary ambient villager.
     Roles, claims, and stores live in the roster/village, never the entity,
     so nothing duplicates.
4. **Pathing:** raise `FOLLOW_RANGE` for roled villagers (the real
   pathfinding cap). Beats already own movement within the leash;
   hibernation means range only ever needs to cover the audience.
5. **Home pairing** (separate lane, after residents): nightly reconciliation
   preferring the free bed nearest each resident's job site; swap claims when
   a strictly better pairing exists. No worldgen involvement — works in any
   generated layout (vanilla, Tidal Towns, Towns and Towers, Villages &
   Pillages). No beds near the job → sleeps wherever, honestly.

## Explicitly deferred (not in these lanes)

- Mourning day / treasury "funeral" debit / murder-hobo consequence layer
  (wants the roster first; design sketched in the fork thread).
- makeBrain rewrite: escalate to captain first, last resort.
- Any worldgen/jigsaw control (profession-matched house pieces): post-launch
  at earliest; per-mod pool forks are fork-and-maintain territory.
- Ribbits settlements: custom entities, not villagers — out of scope forever.

## Verify-in-lane assumptions (early spikes, both have fallbacks)

- UUID persists through zombie conversion (believed true — GameTest it;
  fallback: track via the conversion event instead).
- POI claims can be released/re-claimed programmatically via `PoiManager`
  (fallback: let vanilla re-acquire lazily, census touch-up corrects).

## Lane A — feat/hearthfolk-residents

- **Milestone:** persistent village cast — the roster, live death marking,
  dawn/wake census with respawn preserving profession/role/bed/job,
  generation guard, FOLLOW_RANGE raise.
- **Scope boundary:** no mourning costs, no home pairing, no brain
  schedules, no worldgen, ambient tier untouched, no touching repo-root
  scripts/, scanner/, seed-test/, server/, compose files.
- **Verify:** `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`.
- **Tests:** JUnit roster/census logic pure-core; GameTests — kill a roled
  villager → next dawn he's back at his bed with role+claims; zombify →
  cure reinstalls, no double-respawn; boat-away duplicate stripped to
  ambient; ambient villager dies → stays dead.
- **Stretch order:** (a) :25900 smoke of a kill→respawn day, (b) resident
  appearance carry-over (biome type/skin), (c) census handles village-merge.

## Lane B — feat/hearthfolk-home-pairing (after Lane A)

- **Milestone:** the mason sleeps by his workshop — nightly bed-nearest-job
  claim reconciliation for residents.
- **Scope boundary:** bed claims only; no structure/worldgen edits; clean
  skip when no better pairing exists.
- **Verify:** same test gate. GameTests: pairing converges and is stable
  (no swap thrash), no-free-beds degrades cleanly.

## Lane C — feat/hearthfolk-brain-authority (after Lane A; captain-kept 2026-07-11)

Captain ruling: per-role brain schedules and the panic override stay in
scope — deterministic choreography is part of the day-one bar, not a
contingency.

- **Milestone:** roled villagers run OUR day, not vanilla's — a per-role
  schedule replaces the vanilla WORK/MEET activity blocks so beats are never
  interrupted by vanilla wander/socialize, and panic sends residents home,
  not sprinting into the sea.
- **Mechanism (no mixin):** mutate `villager.getBrain()` on
  `EntityJoinLevelEvent` / role install — register per-role `Schedule` +
  activity packages via the first-class Brain API; suppress only the vanilla
  behaviors a role replaces (keep sleep, bed claim, meet unless role says
  otherwise). Panic: replace the panic activity for residents with
  flee-toward-bed/bell (predicate chain: bed → meeting point → village
  center; environment contract).
- **Scope boundary:** roled villagers only — ambient tier keeps vanilla
  brains + overlay beats. No makeBrain rewrite (escalate if the additive
  Brain API can't express a need). Dusk MEET convergence and sleep stay
  vanilla-shaped unless a role's sheet says otherwise.
- **Verify:** same test gate. GameTests: beat runs uninterrupted through a
  full work band (no vanilla wander preemption), panic path ends at
  bed/bell, cured/respawned resident gets the schedule back, ambient
  villager brain untouched.
- **Stretch order:** (a) :25900 full-day observation of one village with all
  roles on custom schedules, (b) per-role MEET/dusk variations from the
  behaviors-note band table, (c) schedule rows data-driven like ambient
  beats.
