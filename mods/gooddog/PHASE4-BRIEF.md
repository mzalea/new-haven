# Phase 4 — careers build brief

You are a coding agent building Good Dog Phase 4: the **careers slate**. Design
is `DOG_MOD_SPEC.md` §5 (careers model, locked 2026-07-07, commit 71ea8c2);
resume board is `gooddog/STATUS.md`. Work server-first and prove everything
with RCON — assume the human is NOT in the world.

## Hard constraints (do not violate)
- **Path isolation:** touch only `gooddog/**` and `scripts/gooddog-*.sh`.
- **Branch:** commit on `feat/gooddog-phase-1`, small imperative commits, no
  co-author trailer, **NO push** (Orchard/Forgejo down; local only).
- **Never modify `.env`.** Flag needed changes in STATUS.md instead.
- **Server-authoritative:** every mechanic gets a `/gooddog` debug verb so RCON
  can drive it; the GUI/whistle call the *same* validated path.
- **Client work is build-only** (screens/sounds/particles may be written, but
  reach client handlers via lazy lambdas and verify only that the dedicated
  server boots clean). Feel/rendering goes on `TOMORROW-MANUAL-PASS.md`.
- **Design rules that are code rules:** no damage creep (Alert's single lunge
  is the only chip damage in the mod; Take Hold does zero); all talents work
  in passive mode (G1 warn-only exception); tracking is consent-only (whistle
  or petting bond — dogs never hunt players); no numerical buffs from Pack
  Howl; no chunk loading (Scout stays inside loaded chunks).

## Definition of done per system: RCON-green
Code + `/gooddog` command surface + assertions in a dedicated
`scripts/gooddog-*.sh` + unit tests for pure logic + a passing full sweep.
Update `gooddog/TESTING.md` as layers grow. Commit per system.

## Build order (stop-and-document, don't spin)
Blocked → write blocker + attempts into STATUS.md "Open threads", move on.

1. **Career plumbing (pure logic first).** Rework `LevelCurve` point grants to
   the ~10-points-per-life curve; rework `SkillTree` to the careers registry —
   three 1pt cross-line *commands*, 2pt *job* + 4pt *★story* locked to one
   career per dog, career declared at first 2pt buy. Retraining = Biscuit +
   one night at home: refunds career points only, commands persist, drops the
   old career collar tag as keepsake. Retire the v0.2 proving nodes (Crop
   Warden/Shepherd/Thick Fur) — their goal/attribute patterns live on in
   `SkillGoalManager`. RCON: career lock enforced (buying a second line's 2pt
   refused), command cross-buys allowed, retrain refund/persist split, finished
   dog = exactly 10 points spent.
2. **Bark + posture framework** (data-driven: sound event + pose keyed to a
   signal enum). Both G and C consume it; build it once here. Postures =
   threats, barks = status — never a third channel. RCON: signals fire on
   demand via a debug verb; log shows the right enum per stimulus.
3. **G line — Alert, Intercept, ★Take Hold** (§5 tables; smallest scope,
   strongest tension). Alert: 3 threat postures + one harassing lunge, then
   heel; passive = warn only. Intercept: autonomous bodyblock on cooldown.
   Take Hold: commanded single-target pin, zero damage, released or broken on
   two hits, no bosses. Include the stationed-at-home night watch behavior for
   G-trained home dogs. RCON: spawn threat classes, assert posture/lunge/
   cooldown/pin timings and the passive-mode suppression.
4. **Shared Lead behavior** — trot-ahead guide with lag-wait and look-back;
   built once, invoked by Courier delivery and Lead Home. Server-side pathing
   provable via RCON (guide target reaches waypoint); animation polish is the
   human pass.
5. **C line — Scout, Courier, ★Lead Home.** Scout: heading-sampled leapfrog
   points, perimeter when stationary, tethered, loaded-chunks only, bark
   reports. Courier: 5-slot saddlebag (openable while walking with you — this
   also closes the Phase 3 satchel-drop stub in `Revival`), off-screen travel
   (ETA = distance ÷ speed, spawn ~70 blocks out on the sender bearing, run
   in), underground/offline fallbacks. Lead Home: consent-gated trails (death
   point, own lost dogs, rescue-whistle players) + water-tow. Add the
   **rescue whistle** item here. RCON: courier round-trip with a second fake
   player position, fallback branches, whistle flag set/cleared, consent
   refusals.
6. **W line — Fetch, Herd, ★Muster.** Fetch: raycast point-and-send ~48
   blocks, passive-mode OK, fish flourish last. Herd: radius gather to player
   or marked post, 60s stray-nudge, gate handling. Muster composes Herd
   gathering + Courier path-to-bound-point (build last for exactly that
   reason). RCON: item retrieved across a gap, animals converge on post,
   muster drives tagged livestock to bound pen unattended.
7. **Ritual layer + ★Pack Howl** (alongside whichever line ships first):
   first-job server announcement, career collar tags (tint/tag per line),
   retraining keepsake drop, praise-pet composure trickle (capped/day), Pack
   Howl trigger (2+ ★ dogs in one party; scatter + audiovisual flourish ONLY).

## On finishing (or running out of time)
- `./gooddog/dev.sh deploy` leaves the test server running the final jar on
  :25800, world sane.
- Update `gooddog/STATUS.md` (built+green / stopped / blockers) and
  `gooddog/TOMORROW-MANUAL-PASS.md` (client checklist: postures readable,
  Lead pace feels right, courier run-in lands, howl moment).
- Final commit. Report one screen: systems green, systems blocked, exact next
  resume step.
