# Good Dog — executive brief (2026-07-09)

## What it is
Good Dog is a NeoForge 1.21.1 mod that turns tamed vanilla wolves into trained
dogs. No custom entity: training data attaches to the vanilla wolf, so taming,
breeding, collars, and variants keep working. A dog earns XP from meals, shared
activity, and companion time; it levels up to 15, gets calmer automatically
(Composure), and spends points on one of three working-dog careers.

## What is built and proven
All five phases of the spec through Phase 4 are implemented; Phase 4 (careers
slate) landed on main today as `feat/gooddog-phase-1` (f915c45).

- **Spine + GUI (Phases 1–2):** attachment state, XP events, level curve,
  training screen with server-validated point spending, Retraining Biscuit.
- **Composure + pack (Phase 3):** five composure bands attach/detach/reload by
  level; bond/party/home roster (party cap 3, home dogs keep training); death →
  keepsake collar → revival keeps levels/talents; care loop with three XP
  buckets, daily caps, and the balanced-diet level gate; regen scales with care.
- **Careers slate (Phase 4):** the locked model (2026-07-07, 71ea8c2) — 1pt
  commands cross-line, one career per dog declared at the first 2pt buy, ★s =
  Muster / Take Hold / Lead Home. All nine W/G/C nodes work: Fetch/Herd/★Muster,
  Alert/Intercept/★Take Hold (plus night watch), Scout/Courier/★Lead Home with
  saddlebag and rescue whistle. Ritual layer: first-job broadcast, retraining
  keepsake drop, ★Pack Howl (2+ ★ dogs, scatter, no buff).

**Test evidence:** the merge itself was verified by compile + JUnit + jar in a
fresh worktree. The lane reported **237 RCON assertions green across 14
suites** (smoke, careers, signals, patrol, lead, pack, care, composure,
revival, regen, persistence, trail, working, ritual) — **that sweep was not
re-run at merge**; the next `./dev.sh deploy` + smoke on the live test server
covers it. Unit layer (LevelCurve, DogRegen, CareMath, ComposureBand) passes.

## What you do next: the feel pass (`gooddog/TOMORROW-MANUAL-PASS.md`, ~15–20 min)
Everything server-side is RCON-proven; this pass checks what only a human on a
client can — rendering, input, and behavioral feel. Setup is one command
(`./dev.sh deploy`, connect to localhost:25800). It covers:

- **Baseline:** training screen opens/spends correctly; biscuit refund works.
- **Pack roster:** bond 2–3 dogs, party cap, swap; note there is no party/home
  UI yet — commands only.
- **Keepsake collar:** death drop, tooltip, revive; texture is a placeholder;
  decide whether revival should be home-gated.
- **Care loop:** cravings exist only in `/gooddog info` — decide what the
  in-world tell should look like; confirm feed-spam stalls.
- **Careers (new):** career auto-declare and retraining ceremony with keepsake
  drop; first-job broadcast fires once; Pack Howl audio (vanilla wolf ambient
  at low pitch — decide if it reads as a howl) and missing visual flourish;
  Scout/Courier/★Lead Home guiding feel.
- **The decision item:** composure bands attach but are deliberately inert
  (`canUse()==false`) — watch a fresh wolf and decide which vanilla-jank
  behaviors each band should actually tame in Phase 5.

Record ✅/⚠️/❌ per item plus screenshots/logs; the agent turns notes into fixes.

## Phase 5 (after the pass)
Polish + compat: composure behaviors you green-light, remaining XP sources
(true active-play gating, dawn-survival bonus), praise-pet composure trickle,
Farmer's Delight / Aquaculture hooks, config exposure, unspent-point sparkle,
custom audio/art (howl sound, collar textures, career tags), party/craving UI,
lang polish, multiplayer pass.

## Risks / watch items
- **ESCALATE — spec point-math off-by-one:** spec says a finished dog is
  "exactly 10 points"; the locked ladder sums to 9 (3×1pt + 2 + 4).
  Implemented 9 so nothing is wasted. Needs a design call: fix the spec word,
  or make something cost one more point.
- **RCON evidence is lane-reported**, not re-verified on main — re-run the
  sweep on the next live server session before building Phase 5 on top.
- **Composure is a framework only** — a level-15 dog still behaves like level
  1 until Phase 5 goals land; goal-priority fights with vanilla sit/follow are
  the known hazard when they do.
- **Placeholder assets:** keepsake collar uses the lead texture; retrain and
  death collars are the same item; Pack Howl has no custom sound or visuals.
- **Time-bucket "active play" is an owner-online proxy** — AFK players still
  accrue companion time until the Phase 5 movement gate.
- **Night-watch wake path needs a real sleeping player** — only checkable in
  the manual pass.
