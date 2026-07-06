# Good Dog — status board

Current-state only. History is in git. Design is `DOG_MOD_SPEC.md` (v0.3).

## Status line
Phase 1 + 2 **built & green** (spine: attachment, XP, level curve, points,
`SkillTree` validator, GUI/payloads, Retraining Biscuit, two effect patterns).
Design re-cut to **v0.3** (committed `794b4e1`). Phase 3 build handed to an
overnight autonomous run — see `PHASE3-BRIEF.md`.

## Built & verified
- Test foundation, all green: 10 unit tests (`dev.sh test`), 18 RCON smoke
  assertions (`scripts/gooddog-smoke.sh`), 6 restart-persistence assertions
  (`scripts/gooddog-persistence.sh`).
- Server-authoritative unlock spine + client training screen (dist-safe).
- `SkillGoalManager.sync()` handles both AI goals and transient attribute mods,
  re-applied on load (proven across a real restart).

## Next up (resume here)
Phase 3, server-first, in this order (all RCON-verifiable without a client):
1. **Pack roster** — bond act, party cap (~3), home/stay, swap. Per-player set.
2. **Death → keepsake collar → revival rule** — keep banked (levels/talents/
   composure), reset in-flight (current-level XP→0, positive states→baseline),
   drop satchel inventory. Highest-value solo-verifiable chunk.
3. **Neglect → regen scaling** (care-driven heal rate).
4. **XP blend + care loop** — meals/activity/time buckets, daily caps,
   active-play gate, balanced-diet (Liebig) level gate, rotating craving, bond.
5. **Composure bands** — level-gated goal sets (Manners→…→Bonded).
Talent-line build-out (Fetch/Herd/Alert/… + capstones) is Phase 4.

## Open threads / blockers
- **Client rendering & behavioral "feel" cannot be verified solo** — funnels into
  one manual pass: `TOMORROW-MANUAL-PASS.md`.
- v0.2 proving nodes (Crop Warden/Shepherd/Thick Fur) get reworked into v0.3
  lines during Phase 4 — leave them functioning until then.
- Shared worktree: gooddog commits interleave with other lanes on this branch;
  path-isolated, reconciled at the Orchard dump. Orchard/Forgejo DOWN → no push.

## Resume commands
```
cd ~/projects/new-haven/gooddog
./dev.sh test                       # fast unit layer
./dev.sh deploy                     # build jar + (re)start test server :25800
cd .. && ./scripts/gooddog-smoke.sh # RCON smoke
./scripts/gooddog-persistence.sh    # restart-persistence
```

## Pointers
- Design: `DOG_MOD_SPEC.md` · Overnight task: `gooddog/PHASE3-BRIEF.md`
- Manual pass: `gooddog/TOMORROW-MANUAL-PASS.md`
- Harvest: `~/workflow-exports/2026-07-06-gooddog-rcon-server-first.md`
