# Good Dog — status board

Current-state only. History is in git. Design is `DOG_MOD_SPEC.md` (v0.3).

## Status line
Phases 1 + 2 + **3 built & green**. Phase 3 (composure + the pack) landed
server-first over an overnight autonomous run: all five systems are RCON-proven,
unit-tested where there's pure logic, and survive a real restart. Client
rendering/behaviour "feel" is the only thing left — it funnels into
`TOMORROW-MANUAL-PASS.md`. Talent lines (Fetch/Herd/Alert/… + capstones) are
Phase 4 and were left untouched.

## Built & verified (all green)
Test layers: unit (`dev.sh test`) + seven RCON scripts. Last full sweep:
- unit tests — LevelCurve, DogRegen, CareMath, ComposureBand (all pass)
- `gooddog-smoke.sh` — 18 (spine: XP curve, points, unlock matrix, reset, Thick Fur)
- `gooddog-pack.sh` — 24 (System 1)
- `gooddog-care.sh` — 14 (System 4)
- `gooddog-composure.sh` — 9 (System 5)
- `gooddog-revival.sh` — 17 (System 2)
- `gooddog-regen.sh` — 3 (System 3)
- `gooddog-persistence.sh` — 8 (restart re-apply incl. composure)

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
Phase 4 — **the careers slate** (spec §5 careers model, locked 2026-07-07):
career plumbing (~10-pt curve, 1pt cross-line commands, one career/dog),
bark/posture framework, then G → Lead → C → W lines + ritual layer/Pack Howl.
Brief: `gooddog/PHASE4-BRIEF.md`. The v0.2 proving nodes (Crop Warden/Shepherd/
Thick Fur) get retired in step 1. Also (Phase 3.5 / feel pass) give the
composure bands real behaviour now that the framework is proven.

## Resume commands
```
cd ~/projects/new-haven/gooddog
./dev.sh test                        # unit layer
./dev.sh deploy                      # build jar + (re)start test server :25800
cd .. && for s in smoke pack care composure revival regen persistence; do \
  ./scripts/gooddog-$s.sh; done      # full RCON sweep
```

## Pointers
- Design: `DOG_MOD_SPEC.md` · Phase 3 brief: `gooddog/PHASE3-BRIEF.md`
- Manual pass: `gooddog/TOMORROW-MANUAL-PASS.md` · Testing: `gooddog/TESTING.md`
- Harvest: `~/workflow-exports/2026-07-06-gooddog-rcon-server-first.md`
