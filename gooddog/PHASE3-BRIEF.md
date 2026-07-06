# Phase 3 — overnight autonomous build brief

You are an autonomous coding agent building Good Dog Phase 3 unattended overnight.
Design is `DOG_MOD_SPEC.md` (v0.3); resume board is `gooddog/STATUS.md`. Work
server-first and prove everything with RCON — the human is NOT in the world.

## Hard constraints (do not violate)
- **Path isolation:** touch only `gooddog/**` and `scripts/gooddog-*.sh`. Never
  edit other lanes' files (README, ports, quests, vision, sea/, table/, scanner/,
  seed-cycler scripts, etc.). They belong to other lanes on this shared worktree.
- **Branch:** commit on the current branch `feat/gooddog-phase-1`. Small imperative
  commits. **No co-author trailer. NO push** — Orchard/Forgejo is down; local only.
- **Never modify `.env`.** Flag needed changes in STATUS.md instead.
- **Server-authoritative:** every new mechanic gets a `/gooddog` debug command so
  RCON can drive it, and the eventual GUI calls the *same* validated path.
- **Client work is build-only:** you may write/adjust screens, but reach client
  handlers via lazy lambdas (dist-safe) and verify only that the **dedicated
  server boots clean**. Do NOT attempt to verify rendering/input — that's the
  human's morning pass. Leave a checklist item in TOMORROW-MANUAL-PASS.md for
  anything you build that needs eyes.

## Definition of done per system: RCON-green
Each system lands with: the code, a `/gooddog` command surface, new assertions in
`scripts/gooddog-smoke.sh` (or a dedicated script), unit tests for any pure logic,
and a passing run. Update `gooddog/TESTING.md` as layers grow. Commit per system.

## Build order (stop-and-document, don't spin)
Do them in order; each is independently valuable. If one is blocked (NeoForge API
drift, NFRT/asset stall, unclear design), write the blocker + what you tried into
STATUS.md "Open threads" and move to the next independent system rather than
burning the night on it.

1. **Pack roster** — per-player bonded-dog set; bond act (tame≠bond); party cap
   (config, default 3); home/stay with home position; call-to-party + swap
   (send one home if full). RCON: assert cap enforcement, bond/unbond, swap keeps
   training, home dog doesn't earn XP.
2. **Death → keepsake collar → revival** (spec §3.3) — on party-dog death: drop a
   keepsake collar item carrying permanent identity (levels/talents/composure);
   reset current-level XP bar → 0 and positive states → baseline; drop satchel
   inventory. Revive by using the collar at home. RCON: kill dog, assert collar
   holds identity, assert XP-bar/positive reset, assert satchel dropped, revive,
   assert levels/talents/composure intact + "shaken" baseline.
3. **Neglect → regen scaling** (spec §3.3) — heal rate scales with care/recent
   feeding/bond; run-down dog heals slowly or not at all. RCON: manipulate care
   state, sample health over ticks, assert regen rate differs.
4. **XP blend + care loop** (spec §3.1–3.2) — three buckets (meals/activity/time)
   with daily caps + active-play gate; balanced-diet (Liebig) level gate; rotating
   craving state; bond meter + streak (forgiving, no hard reset). RCON: simulate
   feeds/kills/time, assert per-bucket accrual, caps, that feed-spam stalls at the
   gate, craving rotates, bond rises.
5. **Composure bands** (spec §4) — level-gated goal sets via `SkillGoalManager`
   keyed on level (Manners→Heel→Sense→Poise→Bonded), re-applied on load. RCON:
   assert the right goals attach/detach at band boundaries; watch logs for
   goal-priority fights / sit-flicker; audit `Wolf.registerGoals()` slots first.

Talent-line build-out (Fetch/Herd/Alert/Escort/Recall/Pack Carry/capstones) is
**Phase 4** — only start it if all of 1–5 are green and time remains.

## On finishing (or running out of night)
- Ensure `./gooddog/dev.sh deploy` leaves the **test server running on the final
  jar** on :25800, world in a sane state.
- Update `gooddog/STATUS.md` (what's built+green, where you stopped, blockers).
- Update `gooddog/TOMORROW-MANUAL-PASS.md` with a concrete client checklist for
  everything you added that needs human eyes, plus what console logs to capture.
- Final commit. Report a one-screen summary: systems green, systems blocked, and
  the exact next resume step.
