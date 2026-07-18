# Good Dog — status board

Current-state only. History is in git. Design is `DOG_MOD_SPEC.md` (v0.3).

## Status line
Phases 1 + 2 + 3 built & green. **Phase 4 complete** (careers slate,
spec §5 locked 2026-07-07 / 71ea8c2): all 7 steps landed, 237 RCON
assertions green across 14 suites. Steps 1–4 (career plumbing, bark/posture
framework, G patrol line, shared Lead/DogWork) documented below. Steps 5–7:
C line (Scout/Courier/★Lead Home/Saddlebag/Rescue Whistle), W line
(Fetch/Herd/★Muster), and Ritual layer (first-job broadcast, retraining
keepsake drop, ★Pack Howl) all landed and green. Captain's turn for feel
pass, client rendering, and Phase 5 refinements.

## Built & verified (all green)
**Live-server re-run 2026-07-10** (lane `feat/gooddog-live-verify`): the full
sweep was re-run against a live test server on merged-main's jar — not
lane-reported. Commit `48eec73` (Phase 4 `f915c45` in history); jar sha256
`2c6c801b48486b2ddb9217139e2ecab2994ff6601cc8b2fc3dbc7ea861d34b4e`, deployed to
`archive/compose.gooddog-test.yml` on :25800. **26 unit tests + 237 RCON assertions
across 14 suites, 0 failures.** Per-suite RCON counts below all reproduced
exactly. (One ritual assertion first-failed on a `docker logs --since`
1-second-granularity false positive — the per-dog dedup was working, only one
announcement line emitted; fixed the window timing in this worktree's
`scripts/gooddog-ritual.sh` and re-ran green. That fix is script-only; the
main-tree copy still carries the flaky window — drift noted.)

Test layers: unit (`dev.sh test`) + 14 RCON scripts. Last full sweep
(237 assertions):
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
- `gooddog-trail.sh` — 33 (Phase 4 step 5: C line — Scout leapfrog/CANNOT_PATH,
  Courier ETA/run-in/offline-wait, ★Lead Home three trail types + consent,
  Saddlebag, Rescue Whistle)
- `gooddog-working.sh` — 20 (Phase 4 step 6: W line — Fetch nearest/deliver,
  Herd converge-to-post, ★Muster gather+drive to bound pen)
- `gooddog-ritual.sh` — 11 (Phase 4 step 7: first-job broadcast fires once per
  dog, retraining keepsake collar drops on retire, Pack Howl needs 2+ ★ dogs/
  cooldown/scatter, HOWL signal emitted)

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
   `signal <dog> [name]`. **HOWL** added for Pack Howl (ritual layer).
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

4. **C line — Trail** (`trail/` package, §5 C tables) — *Scout*: leapfrog
   perimeter logic (heading + anchor-tethered, CANNOT_PATH whine, loaded-chunk
   gate), owner-track Deque. *Courier*: off-screen travel (ETA=distance÷speed,
   invisible/invulnerable while away, spawns-in ~70b out and runs in, offline
   recipient wait then home). *Saddlebag*: `SimpleContainer(5)` on the dog,
   spills on death. *★Lead Home*: three trail types (death-point, lost-dog,
   rescue-whistle consent), water-tow mechanic. *Rescue Whistle* item. Commands:
   `scout`, `courier`, `saddlebag`, `leadhome`, `whistle`.
5. **W line — Working** (`working/` package, §5 W tables) — *Fetch*: nearest
   dropped item in radius, `Lead.legTo` pickup, deliver to owner inventory.
   *Herd*: nudge passive animals toward a post, dog flanks behind herd for
   `herdDurationTicks`. *★Muster*: GATHERING (advance + nudge) → DRIVING
   (Lead.legTo pen) two-phase; pen = Courier bound point (elegant reuse). Shared
   `nudgeAnimals` kernel. Commands: `fetch`, `herd`, `muster`.
6. **Ritual layer** (`RitualLayer`, §5 step 7) — *First-job broadcast*: server-
   wide chat message the first time a dog completes a career job (once per dog
   per session; fired from HoldManager.start, Muster complete, Courier delivered).
   *Retraining keepsake drop*: `Retraining.retireNow` captures the collar before
   clearing career skills, drops it at the dog's feet. *★Pack Howl*: 2+ TAKE_HOLD
   / MUSTER / LEAD_HOME dogs in the same owner's party → scatter nearby weak
   hostiles (maxHealth ≤ 24, non-boss) with horizontal knockback + upward impulse,
   HOWL signal emitted on all ★ party dogs, 30 s owner-wide cooldown. Command:
   `howl <dog>`.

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

## Open threads / captain's pass
- **ESCALATE — spec §5 point-math off-by-one.** The spec says a finished dog
  is "exactly 10 points at max level", but the locked ladder sums to 9
  (three 1pt commands + 2pt job + 4pt story; "a career costs 7 (1+2+4)" +
  the other two commands = 9). Implemented **9** so the §2.1 contract holds
  (nothing wasted, direction always completable) — the "~10" and
  two-of-three-levels rhythm survive almost intact. If 10 is really wanted,
  something must cost one more point; that's a design call. Spec text needs
  the one-word fix either way.
- **Client rendering & behaviour feel — manual pass required.** Everything
  server-side is RCON-proven. See `TOMORROW-MANUAL-PASS.md` for the full
  checklist: career collar tint/tag rendering, Pack Howl audiovisual,
  praise-pet animation (Phase 5), composure behaviour goals (bands attach
  but ComposureGoal.canUse()==false pending client tuning).
- **Composure Phase 3 = framework only.** Five bands attach/detach/reload
  correctly, but no band drives the dog yet (deliberate: heel/follow/sit
  goals need client testing to avoid goal-priority fights with vanilla).
- **Praise-pet composure trickle deferred to Phase 5.** The PHASE4-BRIEF
  includes it but it requires tracking "job just finished" timestamp and
  player crouch-interaction timing — a feel-pass concern, not a basic.
- **Pack Howl sounds are vanilla wolf ambient at low pitch** — custom audio
  is a feel-pass swap inside the DogSignal table, no code change needed.
- **`addxp` is a debug god-lever** on the legacy single XP pool (used by
  smoke/pack/revival/persistence). Real earning is bucket-based via `DogCare`.
- **Time bucket active-play gate is an owner-online proxy**, not true movement
  gating (Phase 5 refinement) — noted in `TimeTicker`.

## Next up (captain's feel pass)
Phase 4 is complete and RCON-green. The captain's pass (`TOMORROW-MANUAL-PASS.md`):
1. Boot the pack with the new jar, bond 2–3 dogs, run each career to completion.
2. Verify career collar item/tooltip renders; keepsake drop on death still works.
3. Pack Howl: 2 bonded ★ dogs in party, `/gooddog howl` — check the audiovisual.
4. Retraining ceremony: feed biscuit, sleep the night, confirm collar drops.
5. Composure bands: check heel/sit feel in-game, decide what to implement in Phase 5.

## Resume commands
```
cd ~/worktrees/feat/gooddog-phase-1/gooddog
./dev.sh test                             # unit layer
./dev.sh deploy                           # build jar + (re)start test server :25800
cd .. && for s in smoke careers signals patrol lead pack care composure revival \
  regen persistence trail working ritual; do \
  KEEP_UP=1 ./scripts/gooddog-$s.sh; done  # full RCON sweep (237 assertions)
```

## Pointers
- Design: `DOG_MOD_SPEC.md` · Phase 3 brief: `gooddog/PHASE3-BRIEF.md`
- Manual pass: `gooddog/TOMORROW-MANUAL-PASS.md` · Testing: `gooddog/TESTING.md`
- Harvest: `~/workflow-exports/2026-07-06-gooddog-rcon-server-first.md`
