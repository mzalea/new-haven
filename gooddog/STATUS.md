# Good Dog — status board

Current-state only. History is in git. Design is `DOG_MOD_SPEC.md` (v0.3).

## Status line
Phases 1 + 2 + 3 built & green. **Phase 4 in progress** (careers slate,
spec §5 locked 2026-07-07 / 71ea8c2): step 1 **career plumbing landed &
green** (e454719) — §5 points curve (9-pt full life), careers registry with
career lock + cross-line commands, retraining ceremony (biscuit + night at
home), v0.2 proving nodes retired. Step 2 **bark + posture framework landed &
green** — the shared signal enum (postures = threats, barks = status) both G
and C consume. Step 3 **G line landed & green** — Alert / Intercept /
★Take Hold + the stationed-at-home night watch. Step 4 **shared Lead landed &
green** — the trot-ahead guide (lag-wait, look-back, follower-arrival finish)
Courier and Lead Home will invoke, plus the `DogWork`/`WorkingDogGoal`
arbitration that makes mod-driven navigation survive vanilla's owner-offline
auto-sit. Next: the C → W lines + ritual layer per `gooddog/PHASE4-BRIEF.md`.

## Built & verified (all green)
Test layers: unit (`dev.sh test`) + eleven RCON scripts. Last full sweep
(173 assertions):
- unit tests — LevelCurve (incl. §5 points curve), DogRegen, CareMath,
  ComposureBand (all pass)
- `gooddog-smoke.sh` — 20 (spine: XP curve, points curve, unlock matrix on the
  careers slate, career declaration, reset)
- `gooddog-careers.sh` — 27 (Phase 4 step 1: full-life 9 points, career lock,
  cross-line commands, finished dog = 0 unspent, retrain refund/persist split,
  night-at-home ceremony)
- `gooddog-signals.sh` — 11 (Phase 4 step 2: every posture/bark fires by enum
  with the right channel + pose key, last-signal tracking, log trace)
- `gooddog-patrol.sh` — 27 (Phase 4 step 3: three threat postures, single
  lunge + cooldown + heel, passive warn-only, intercept bodyblock/cooldown/
  refusals, Take Hold pin/break/boss-refusal, night watch)
- `gooddog-lead.sh` — 11 (Phase 4 step 4: trot-ahead legs, lag-wait, resume,
  follower-arrival completion, stop on command, log trace)
- `gooddog-pack.sh` — 24 (System 1)
- `gooddog-care.sh` — 14 (System 4)
- `gooddog-composure.sh` — 9 (System 5)
- `gooddog-revival.sh` — 17 (System 2)
- `gooddog-regen.sh` — 3 (System 3; fed-window fix 725c7ed)
- `gooddog-persistence.sh` — 10 (restart re-apply incl. composure + career)

### Phase 4 systems
0. **Career plumbing** (`Skills`/`SkillTree`/`Retraining`, §5) — 1/2/4 ladder
   (command/job/★story) across W/G/C lines; commands cross-line, job+story
   career-locked, career declared at the first 2pt buy (`CAREER_LOCKED`
   otherwise). Points curve grants exactly the 9-pt full-life spend
   (`LevelCurve.cumulativePoints`, first point at level 2, ~2 of every 3
   levels). Retraining = biscuit request + one night at home (bonded, not in
   party, day rollover): refunds career points only, commands persist.
   Commands: `retrain <dog> [now]`; `info` now shows `career=` + pending flag.
   `/gooddog reset` stays the full-wipe debug lever.
1. **Bark + posture framework** (`DogSignal`/`DogSignals`, §5) — the one
   legibility language, data-driven: each signal = channel (POSTURE = threats
   / BARK = status) + vanilla sound + repeat rhythm + pitch + client pose key
   (feel pass swaps audio/poses inside the enum table, no code change).
   Postures: THREAT_SNEAK/THREAT_RANGED/THREAT_GROUP; barks: FOUND (two
   sharp), CANNOT_PATH (whine), ARRIVAL (spaced distant barks). Emits log the
   enum per stimulus; transient last-signal per dog. Command:
   `signal <dog> [name]`.
2. **G line — Patrol** (`patrol/` package, §5 G tables) — tick systems, not AI
   goals (warnings must run while sitting; avoids the goal-priority fights the
   spec flags; works on NoAI test dogs). *Alert*: three-class posture heuristic
   (creeper/ranged/group; lone melee reads as forward stance until the deferred
   per-mob registry), re-warn window, single harassing lunge (config
   `alertChipDamage`, the only damage in the mod) on a closing warned threat,
   persisted `alert_lunge` cooldown, heel after; passive = `isOrderedToSit()`,
   warn-only. *Intercept*: autonomous bodyblock of a mob targeting the owner;
   `interceptNow()` is the one validated path (scan + `/gooddog intercept`
   debug verb), knockback zero damage, persisted cooldown. *★Take Hold*:
   commanded pin via `HoldManager` — anchored, disengaged, zero damage, one
   hold/dog, no bosses (NeoForge bosses tag), breaks after `holdBreakHits`
   hits on the dog. *Night watch*: patrol-career dog home at night patrols the
   camp edge, warns in posture language, wakes sleepers (wake path needs a
   real player → manual pass). Commands: `hold <dog> [target]`, `release`,
   `intercept <dog> <target>`.
3. **Shared Lead** (`trail/Lead`, §5) — trot-ahead guide built once for
   Courier delivery + ★Lead Home: ~12-block legs toward the destination (a
   wolf's pathfinder only reaches its follow range), waits past
   `leadLagDistance`, look-back beats, resumes inside `leadResumeDistance`,
   completes when the *follower* reaches the waypoint. Command:
   `lead <dog> [<follower> <x y z>|stop]`.
   **`DogWork` + `WorkingDogGoal` (priority 1, MOVE+JUMP)**: vanilla
   `SitWhenOrderedToGoal.canUse()` returns true whenever a tamed mob's owner
   is null — an offline owner's dog auto-sits and `navigation.stop()`s every
   restart, killing mod-driven pathing (exactly when night watch/courier
   run). Every system that drives navigation registers work; the goal holds
   the legs so vanilla sit can't.

### Phase 3 systems
1. **Pack roster** (`PackRoster`, §6) — bond act (tame ≠ bond), party cap
   (config `partyCap`, default 3), home/stay w/ home position, call-to-party +
   swap (send one home if full). Party-only XP gate: `DogXp.earn` /
   `DogCare.earn` refuse a home or unbonded dog. Commands: `bond`, `unbond`,
   `call [swap <dog>]`, `home`, `earn`.
2. **Death → keepsake → revival** (`Revival`, `KeepsakeCollarItem`,
   `KeepsakeEvents`, §3.3) — a downed bonded dog drops a keepsake collar carrying
   its banked identity (a `gooddog:keepsake` data component) reduced to the
   shaken baseline (level/points/skills kept; XP bar + positive states zeroed).
   `/gooddog revive <collar>` (and collar right-click) brings it back
   reset-but-whole. Satchel-drop hook is stubbed until Pack Carry (Phase 4).
3. **Neglect → regen scaling** (`DogRegen` pure + `DogRegenTicker`, §3.3) — a
   bonded dog heals per `regenIntervalTicks` at a rate scaled by bond + recent
   feeding; a run-down dog heals slowly or not at all. Plain wolves keep vanilla.
4. **XP blend + care loop** (`CareMath` pure + `DogCare`, §3.1–3.2) — three
   buckets (meal/activity/time), per-day caps, balanced-diet Liebig level gate
   (feed-spam stalls on the neglected bucket), rotating craving w/ bond bonus on
   satisfy, forgiving day-over-day streak. Feed→MEAL, kills→ACTIVITY,
   `TimeTicker`→TIME (owner-online proxy for active play). Command:
   `bucket <dog> <meal|activity|time> <amount>`; helpers `setcare`, `setlevel`.
5. **Composure bands** (`ComposureBand` pure + `ComposureGoal`,
   `SkillGoalManager`, §4) — cumulative level-gated goal-set
   (Manners→Heel→Sense→Poise→Bonded) attached at priority 20 via the same
   `sync()` path as skills, re-applied on load, gated on `bonded`. Command:
   `composure <dog>`.

## Open threads / blockers
- **ESCALATE — spec §5 point-math off-by-one.** The spec says a finished dog
  is "exactly 10 points at max level", but the locked ladder sums to 9
  (three 1pt commands + 2pt job + 4pt story; "a career costs 7 (1+2+4)" +
  the other two commands = 9). Implemented **9** so the §2.1 contract holds
  (nothing wasted, direction always completable) — the "~10" and
  two-of-three-levels rhythm survive almost intact. If 10 is really wanted,
  something must cost one more point; that's a design call. Spec text needs
  the one-word fix either way.
- **Retraining keepsake tag drop deferred to step 7** (ritual layer), where
  career collar tags are built — there's no tag item to drop yet. The refund/
  persist logic is done and proven.
- **Client rendering & behavioural "feel" cannot be verified solo.** Everything
  server-side is RCON-proven; the morning pass in `TOMORROW-MANUAL-PASS.md`
  confirms the keepsake-collar item/tooltip renders, revive-on-use feels right,
  and (the big one) that composure **behaviours** are worth writing. See next.
- **Composure Phase 3 = framework only.** The five bands attach/detach/reload
  correctly, but `ComposureGoal.canUse()==false` — no band drives the dog yet.
  This was deliberate: real follow-distance/heel/auto-sit/hazard-sense goals
  touch the exact vanilla slots (follow slot 6, sit slot 2) the spec flags for
  sit-flicker/goal-priority fights, and can't be tuned without a client. Drop
  real behaviour into each `ComposureBand` case in a future pass with the
  attachment path already proven; watch the log for goal churn then.
- **`addxp` is a debug god-lever** on the legacy single XP pool (used by
  smoke/pack/revival/persistence). Real earning is bucket-based via `DogCare`.
  They both move `level` but via different pools by design; don't mix them in
  one dog when reasoning about state.
- **Time bucket active-play gate is an owner-online proxy**, not true movement
  gating (Phase 5 refinement) — noted in `TimeTicker`.
- No `.env` changes were needed. Shared worktree: gooddog commits interleave
  with other lanes on `feat/gooddog-phase-1`; path-isolated. Orchard/Forgejo
  DOWN → committed locally, not pushed.

## Next up (resume here)
Phase 4 step 5 — **C line: Scout, Courier, ★Lead Home + rescue whistle**
(Courier also closes the Phase 3 satchel-drop stub in `Revival`), then the
W line + ritual layer/Pack Howl per `gooddog/PHASE4-BRIEF.md`.
Also still queued (Phase 3.5 / feel pass): give the composure bands real
behaviour now that the framework is proven.

## Resume commands
```
cd ~/worktrees/feat/gooddog-phase-1/gooddog
./dev.sh test                        # unit layer
./dev.sh deploy                      # build jar + (re)start test server :25800
cd .. && for s in smoke careers signals patrol lead pack care composure revival regen persistence; do \
  ./scripts/gooddog-$s.sh; done      # full RCON sweep
```

## Pointers
- Design: `DOG_MOD_SPEC.md` · Phase 3 brief: `gooddog/PHASE3-BRIEF.md`
- Manual pass: `gooddog/TOMORROW-MANUAL-PASS.md` · Testing: `gooddog/TESTING.md`
- Harvest: `~/workflow-exports/2026-07-06-gooddog-rcon-server-first.md`
