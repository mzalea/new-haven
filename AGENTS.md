# New Haven Agent Guide

> Edit changelog: Agents making substantive edits should add a timestamped note here.
>
> 2026-07-11: Lane 01 seed dashboard — added a translucent outside-the-30k mask to the finalist scale overlay so the proposed world-border square reads clearly while the wider 40k context remains visible.
> 2026-07-11: Lane 01 seed dashboard — refined the player-scale overlay toward cartographic callouts: smaller translucent plaques, shorter local leader lines, and less intrusive label styling while keeping the 30k square border visible.
> 2026-07-11: Lane 01 seed dashboard — tightened player-scale overlay plaques and added dashed leader lines from each label to its corresponding 30k border/radius circle so labels remain compact but readable.
> 2026-07-11: Lane 01 seed dashboard — adjusted player-scale overlay labels back to compact two-line plaques at the same positions: radius on the first line, rough run/horse time on the second.
> 2026-07-11: Lane 01 seed dashboard — cleaned up player-scale overlay readability: labels are now one-line dark plaques (`radius-k, run, horse`) generated from a shared SVG template, with a separate visible 30k square border label and no travel time on the border.
> 2026-07-11: Lane 01 seed dashboard — changed the player-scale overlay from mixed boxes/hex/circle to concentric circles labeled with rough run/horse time from center to edge (`30k world`, `15k settled sea`, `10k ship trip`, `5k spawn waters`).
> 2026-07-11: Lane 01 seed dashboard — expanded measuring mode readout with rough travel-time estimates for sprinting, an average horse, and a boat so point-to-point distances read as player time, not just blocks.
> 2026-07-11: Lane 01 seed dashboard — renamed scale overlay labels to player-facing terms (`30k world`, `15k settled sea`, `10k ship trip`, `5k spawn waters`) and added per-map point-to-point measuring mode with a drawn line and block-distance readout.
> 2026-07-11: Lane 01 seed dashboard — added viewport-centered player-scale overlays to each finalist map: 30k launch box, 15k home box, 10k-wide voyage hex, and 5k-wide local circle, all centered on the currently dragged/locked center so compression can be judged against the saved 40k windows.
> 2026-07-11: Lane 01 seed dashboard — rewrote finalist descriptions around the saved 40k centers as player-world profiles rather than score/ranking blurbs; added locked-window water/edge metrics and reframed each seed's questions around spawn, neighbor scale, first voyages, border feel, and sea-as-home identity.
> 2026-07-11: Lane 01 seed dashboard — fixed saved center restore: `index.html` now fetches `/api/locks` on load, merges `seed-center-locks.json` back into browser locks, and repositions all finalist maps after reload.
> 2026-07-11: Lane 01 seed dashboard — read saved center locks (`89` east/north, `1856` east/north, `36355286185` slight west/south, `424015194276` west/north) and updated finalist opinions: `36355286185` stays safest/frontrunner, `1856` upgraded to primary challenger, `89` becomes a practical expedition benchmark, `424015194276` downgraded to fallback unless BlueMap overperforms.
> 2026-07-11: Lane 01 seed dashboard — replaced the plain static finalist server with a local-only `scripts/finalist-server.py` helper so browser center locks can POST to `/api/locks` and persist as `preview-shots/worldgen-phase-1/finalists/seed-center-locks.json`; `index.html` now auto-saves on lock/reset and keeps copy/download fallbacks.
> 2026-07-11: Hearthfolk — home-pairing lane (`feat/hearthfolk-home-pairing`, residents design §5): nightly reconciliation pairing each resident with the free bed nearest his job site. Pure `BedPairing` core (roster-order greedy sweep, `IMPROVEMENT_THRESHOLD_BLOCKS = 4` anti-thrash bar, converges to a fixed point, exact ties break toward the bell/meeting point), `BedPairingPass` applier (HAS_SPACE home POIs minus rostered beds — ambient claims never evicted; destroyed bed counts as bedless; roster/brain/POI move together), census-adjacent hook in `TheaterDriver`, `/hearthfolk pair` debug window with the mean bed→job metric. 11 JUnit + 5 GameTests; :25900 kill-the-bed smoke green.
> 2026-07-11: Lane 01 seed dashboard — main finalist page now supports per-seed draggable 40k windows over the 80k maps, with independent browser-local lock/reset for each finalist.
> 2026-07-11: Lane 01 seed dashboard — added a client-side center chooser at `preview-shots/worldgen-phase-1/finalists/center.html` for dragging a fixed 40k decision window across planned 80k finalist maps; lock/reset are browser-local only.
> 2026-07-11: Lane 01 seed dashboard — updated `scripts/render-seed-map.py` with optional labeled guide frames and rerendered the 40k finalist maps with 5k/10k/15k/20k player-scale boxes for decision review.
> 2026-07-11: Lane 01 seed dashboard — refreshed the finalist maps under `preview-shots/worldgen-phase-1/finalists/40k/` as 40k-wide renders with a single 30k guide frame and added the edge-water read to the decision page.
> 2026-07-11: Lane 01 seed dashboard — added `preview-shots/worldgen-phase-1/finalists/index.html`, a simple static decision page for the four-seed Phase 2 slate with low-detail maps, audit trail, and BlueMap checklist.
> 2026-07-11: Lane 01 seed staging — broad Phase 1 hunt archived as complete enough (stopped at 1806/3000, 437 rendered keepers, 95 phase-2 passers, 30 AI-reviewed); active work is now BlueMap/feel review of finalists `36355286185`, `89`, `1856` plus bonus `424015194276`. `seed-test/bluemap-queue.txt` staged to match; old keeps stay archived backups.
> 2026-07-10: Hearthfolk — Butcher lane (`feat/hearthfolk-butcher`, spec §5.1): the first stores-consuming producer. `ButcherCook` conversion (raw meat/fish → mid-tier FD dishes, 1:1 via `Village#convertInStores`, conservation property-tested; awake = one dish per hearth cycle, asleep = identical closed form on wake in `TheaterDriver`), headline buy faucet (`ButcherBuy` through the Farmer's `buildBuys` — no fork; vanilla staples + curated Aquaculture subset, no usable fish tag exists), hearth/market/display beats (`ButcherTheater`/`ButcherDriver`, FisherDriver pattern) with §1b fallbacks, `/hearthfolk cook` RCON window. 75 JUnit + 28 GameTests green; live-verified end to end on :25900 (buy stops at exactly the daily cap; cook day → dish offers). Stock tables stay in-code pending feat/hearthfolk-stock-data; tuning calls in hearthfolk/NEEDS-CAPTAIN.md.
> 2026-07-10: Good Dog live-verify lane — re-ran the full Phase 4 sweep against a live test server on merged-main's jar (commit 48eec73, jar sha 2c6c801b…). 26 unit + 237 RCON assertions across 14 suites, 0 failures; recorded the live-sweep stamp in gooddog/STATUS.md and left the :25800 test server running for tomorrow's feel pass. Fixed a `docker logs --since` 1s-granularity false positive in this worktree's scripts/gooddog-ritual.sh (per-dog dedup was correct); main-tree copy still carries the flaky window — drift noted.
> 2026-07-10: Hearthfolk — extracted the Serene Seasons key→Season switch out of `role/farmer/SeasonBridge.current(Level)` into a pure static `fromKey(@Nullable String)`; `current` now delegates to it, behavior unchanged (null/unknown → SPRING, SUMMER/AUTUMN/FALL/WINTER mapped). Made the logger lazy so the class initializes without slf4j on the unit-test classpath. Added SeasonBridgeTest (5 cases: null, spring, known keys, FALL alias, unknown) — 62 JUnit green.
> 2026-07-10: Hearthfolk — implemented the captain's farming ruling (notes/hearthfolk-rulings-2026-07-10.md) on `feat/hearthfolk-harvest-coupling`: survey capacity = planted (not bare hydrated) farmland; awake days bank real harvests via the deposit beat with no closed-form production on top (`Ledger.resolveTheaterDay`); §3.6 honesty rewritten to consistent-from-same-input; posture is now predominantly server-side (supersedes the 2026-07-06 "fully server-side" note below, ruling §2). Vanilla `HarvestFarmland` replant verified as the Farmer spring-replant mechanism. 60 JUnit + 22 GameTests green; fidelity-divergence flags in hearthfolk/NEEDS-CAPTAIN.md. Queued in MERGE-QUEUE after feat/hearthfolk-env-survey.
> 2026-07-10: Lane 01 cleanup — retired the old Tectonic/Terralith/Terratonic launch guidance from active docs; current worldgen path is Still Life + Lithosphere with `zz_new_haven_still_life_tuning` as the only seed-hunt tuning overlay.
> 2026-07-08: Added VillageEconomyTest.java — four named unit tests (plus negativeFoodSoldIsIgnored) verifying withTrade() guards: normal trade, oversell clamp, negative pay ignore, zero-trade identity, negative food-sold ignore. All 28 tests green.
> 2026-07-07: Hearthfolk — fired the overnight Farmer brief on `feat/hearthfolk-farmer`: implemented buy-offers (§3.4/§4.1.1), the WORK deposit beat (FarmPlan-driven, hibernation-gated, §4.1.2), and §4.1 acceptance automation (farmer death / cure round-trip / wake reconcile). Smoke 21/21, 38 JUnit, GameTests compile-clean. Remaining Farmer work: visual theater (real-client pass) and the live on-wake reconcile trigger, both blocked on the unbuilt §3.5 environment survey — see hearthfolk/STATUS.md.
> 2026-07-06: Hearthfolk — promoted a treasury-funded Farmer buy list (wheat/carrots/potatoes/beetroot) into v1 as the early-game emerald faucet (VILLAGE_MOD_IDEA.md §3.4/§4.1.1); buy volume capped by treasury, bought goods become resellable store stock.
> 2026-07-06: Hearthfolk pivot — v1 trades happen on the villager (vanilla trading screen backed by village stores, remaining-uses = stock); the shop-stand block and all claim/placement rules parked on the deferred Farmer's Market branch (VILLAGE_MOD_IDEA.md §3.3/§3.4/§6). v1 is now fully server-side.
> 2026-07-06: Added Good Dog vision-depth spike to DOG_MOD_SPEC.md: Doggy-Talents reference player, named-dog identity preservation, useful working-dog jobs, and New Haven-bounded talent fantasy.
> 2026-07-06: Added Phase 2 seed review (`scripts/phase2-filter.py`): vision-derived hard gates over live keepers (harbor/deep/border/islands/warm-water/spawn-climate/variety; cold water advisory due to top-10 truncation) writing machine-owned `live/seed-reviews.json`, P2 chips + AI rating blocks + `/api/reviews` in the gallery, and an AI batch-review manifest/ingest loop. See REVIEW-PIPELINE.md §Phase 2.
> 2026-07-06: Updated wt description: it now opens a named tmux window per lane (ship refit), not a split pane.
> 2026-07-06: Consolidated the floating multi-lane WIP into themed commits on feat/gooddog-phase-1 (docs, specs, seed tooling, scanner, catalogs, server config, phase-2 preview renders); ignored `.claude/settings.local.json`; per-lane isolation now starts forward via `wt`, not retroactively.
> 2026-07-06: Rebuilt Phase 1 seed scoring to border-scale v2 (playable 15k ring, 2k-10k voyage-band islands, natural border, deep band, continental coasts) per SEA_SPEC/SURVIVAL_SPEC pacing; added `--rerank` + v1/v2 tile version labels to the gallery; fixed hunt-ctl gallery process match; restarted the hunt on the remaining 2717 seeds (keeper bar 85 overnight).
> 2026-07-06: Decided Small Ships recipe lead-swap (rope/string, no lead gate on first ship) and cannon handling (keep, terrain destruction off, optional Sea-of-Thieves fun pending a real use).
> 2026-07-06: Locked the boat travel-pace decision (long voyages viable, ocean preferred over Nether for discovery) and added the post-launch player check-in as SEA_SPEC §11 open question 8.
> 2026-07-06: Expanded RECIPE_BOOK.md from a high-level contract into a planning/balance worksheet with food filters, value bands, launch staple/signature matrices, recipe-data review workflow, and hunger/day-length/server-pressure balance questions.
> 2026-07-06: Started Hearthfolk (villager mod, hearthfolk/): build harness (JUnit + headless GameTest), conserved economy core (ledger/treasury/prosperity/DayClock) with property tests, shop-stand block + protected container + VillageRegistry, Farmer role install/claim + TradeWithVillagerEvent hook. RCON smoke (scripts/hearthfolk-smoke.sh) proves the §4.1 bring-up green; GameTest execution is blocked by a moddev/NFRT asset-fetch stall in this sandbox (see hearthfolk/TESTING.md) — tests are written and compile-clean.
> 2026-07-06: Made `wt` the concrete lane-isolation tool with `lane-<nn>-<slug>` branch naming and tmux windows named after lane branches.
> 2026-07-06: Added Ship Integration section — worktree per lane session, close-out at session end, catalog-refresh before recipe/balance work, decision-propagation rule, cockpit checks before touching managed jobs.
> 2026-07-05: Added edit-log prompt for project-agent workflow changes.
> 2026-07-06: Added scanner grid output and lightweight Phase 1 seed-map renderer.
> 2026-07-06: Cleaned up seed workflow docs around ranked scans and `preview-shots/worldgen-phase-1/` maps.
> 2026-07-06: Added `scripts/hunt-ctl.sh` (start/status/stop/open) — the wrapper REVIEW-PIPELINE.md documented but was missing; status/stop also manage a hand-started run.
> 2026-07-06: Logged seed-cycler BlueMap handoff from `889055962461284` to hunch seed `-2136452624894823129`.
> 2026-07-06: Tightened sea/table catalog classifiers for fish, edible seafood, and non-food false positives; regenerated catch/ingredient catalogs.
> 2026-07-06: Opened workstream Lane 11 Survival Pressure for SURVIVAL_SPEC.md.
> 2026-07-06: Expanded SURVIVAL_SPEC.md into a merge-ready survival-pressure mod container.
> 2026-07-06: Added LANES.md to map lane containers, workspaces, merge targets, and cross-lane contracts.
> 2026-07-06: Codified Lane 02 fish-pool gating and role-based fish roster curation.
> 2026-07-06: Codified Lane 02 ship role as livable cargo hauling, with cannons/naval combat out of launch core.
> 2026-07-06: Broadened Lane 02 ship role from cargo focus to livable sea vessels across travel, fishing, social voyages, modest hauling, and exploration.
> 2026-07-06: Set boat travel pace direction: long sea voyages should stay viable and preferred over Nether portals for first-discovery ocean routes.
> 2026-07-06: Added RARE_INGREDIENTS.md as the Lane 02/03 fish-to-recipe contract and final recipe-book integration checklist.
> 2026-07-06: Promoted the recipe contract to RECIPE_BOOK.md so all cooking, farming, fish, vineyard, and related integrations have one shared artifact.
> 2026-07-05: Wrapped seed cycler in a `systemd --user` unit (`systemd/seed-cycler.service`); dropped `sudo` from `seed-cycler.sh` (michael is in the docker group) and made it skip seeds that already have results, so the unit resumes cleanly after restart/reboot.

Project-specific instructions for agents working in this repo.

New Haven is a cozy ocean-to-plate Minecraft pack: fish the seas, explore the deep, sail real ships, cook what you catch and grow, all on a seasonal clock. Preserve that shape.

## Start Here

For any non-trivial task, read these first:

1. `README.md` — quick repo map
2. `vision.md` — north star and tiebreakers
3. `workstreams.md` — active launch lanes and status board
4. `LANES.md` — lane/container map for overlapping agent work
5. `modlist.md` — current planning index, not a lock file
6. `config.md` — tuning directives
7. `quests.md` — quest and onboarding shape

Use `ports.md` when a task touches porting or deferred mods.

## Working Mode

- Treat `workstreams.md` as the operating board.
- If the user casually names a lane or topic, infer the lane from `workstreams.md` and use that lane's section as the working context.
- Do not require the user to paste the lane template. The template below is for agents to apply automatically.
- Work one lane at a time unless a cross-lane decision blocks you.
- Nothing in `modlist.md` is locked until its workstream says **Locked**.
- Prefer keep / cut / defer decisions over vague commentary.
- Cull before you cram. This is not a kitchen-sink pack.
- NeoForge 1.21.1 is locked.
- Create is cozy settlement infrastructure, not a tech-grind destination.
- Seasons guide, they do not hard-gate.
- The sea is the heart. Fishing should remain useful year-round.

## Ship Integration

This repo runs inside the ship's workflow (`~/.ship/agents.md`). Discover skills
live with `ls ~/.ship/skills` — do not trust hardcoded lists, including this one.
How the stable skills map onto New Haven:

- **Lane session start → `worktree` skill, via `wt`.** Each lane chat gets its
  own worktree/branch: `wt lane-<nn>-<slug>` (e.g. `wt lane-02-fishing`)
  creates `~/worktrees/lane-<nn>-<slug>` and opens a tmux window named after the lane branch; work in
  that tree, and `wt-rm` it when the lane lands. Name the tmux window after
  the lane branch so the tmux layout reads as the lane map. Do not continue
  the old shared-worktree habit; that convention (interleaved commits,
  reconcile at the dump) is retired for new sessions. Exception: if a session
  must touch the live seed-hunt paths, stay in the main tree and respect the
  safety list below.
- **Lane session end → `close-out` skill.** Land commits, add the
  `workstreams.md` changelog line, harvest to `~/workflow-exports/`. A lane
  session that ends without a close-out is the root cause of doc drift here.
- **Before recipe/balance/food work → `catalog-refresh` skill.** RECIPE_BOOK
  planning against stale `table/`/`sea/` catalogs is wasted work; refresh
  whenever the mod set has churned since the catalogs were generated.
- **Before touching managed jobs → `ship-cockpit doctor`.** The seed cycler and
  friends are `systemd --user` units declared in `~/.ship/cockpit.toml`; check
  live status there, never assume from docs.
- **When a lane records a decision → propagate it.** Grep the repo for the old
  wording, fix every hit (`modlist.md`, `config.md`, the lane specs,
  `workstreams.md`), re-grep to verify zero. Name exact settings
  (`speedMethod = MINUTES`), never paraphrases.

## Casual Prompt Handling

When the user says something like:

- "let's work on fishing"
- "I have an idea for the cooking stuff"
- "can we config the Create lane"
- "spin off a side thing like the seed cycler"
- "what should we change for multiplayer"

Do this automatically:

1. Map the topic to the closest lane in `workstreams.md`.
2. Read that lane plus the standard starting docs.
3. State the inferred lane briefly.
4. Help shape the idea into keep / cut / defer, config changes, tests, or a side project.
5. If the idea becomes a new tool, scanner, port, datapack, or experiment, propose a small side-track with clear inputs, outputs, and safety boundaries before editing runtime paths.

Default lane mapping:

| User says | Use lane |
|-----------|----------|
| fishing, ocean, boats, diving, scuba, monuments, Alex's Caves | 02 Fishing & Oceans |
| cooking, farming, seasons, food, winter, crops | 03 Cooking & Seasons |
| Create, trains, mills, automation, power, chunk loaders | 04 Create Infrastructure |
| villages, structures, dungeons, loot, caves | 05 Structures & Loot |
| claims, teams, shops, voice, economy, rules | 06 Multiplayer Economy |
| building, decor, atmosphere, sound, visuals, spawn palette | 07 Building Atmosphere |
| quests, onboarding, intro, server goals | 08 Quests Onboarding |
| client, performance, shaders, DH, settings, maps, JEI | 09 Client Performance |
| server, packwiz, launch, backups, compose, install | 10 Server Packaging |
| seed, worldgen, BlueMap, pregen, spawn region | 01 Worldgen & Seed |

If the topic spans lanes, name the primary lane and list the secondary lane as a dependency. Do not broaden the work unless needed.

## Lane-Focused Chat Pattern

When opening or continuing a focused chat, apply this shape internally. The user does not need to paste it.

```text
We are working on New Haven lane <number/name> from workstreams.md.

Read:
- workstreams.md
- vision.md
- modlist.md
- config.md
- quests.md
- ports.md if relevant

Focus only on this lane unless another lane blocks a decision.

Goal:
Resolve this lane toward launch. Nothing is locked until we explicitly lock it.

Output:
1. Current read of the lane.
2. Keep / cut / defer recommendations.
3. Config changes needed.
4. Dedicated-server risks.
5. Client risks.
6. Smoke-test checklist.
7. Quest/onboarding notes.
8. Questions for me, only if needed.
```

If edits are requested, update only the relevant lane section in `workstreams.md` unless the user explicitly asks for broader changes.

## Side-Track Pattern

Sometimes a lane needs a small side project: a seed cycler, datapack, config experiment, port check, script, or smoke-test harness.

Before building a side-track, define it briefly:

```text
Side-track: <name>
Lane: <primary lane>
Purpose: <what decision this resolves>
Inputs: <files/mods/configs it reads>
Outputs: <files/results it writes>
Safety: <paths not to touch, runtime jobs to avoid>
Done when: <small acceptance test>
```

Prefer side-tracks that answer one launch decision. Do not create a general framework unless the user explicitly asks.

## Workstream Updates

When updating `workstreams.md`:

- Keep it flat; do not split lanes into separate files unless asked.
- Preserve the repeated lane headings: `Scope`, `Questions`, `Decisions`, `Config Needed`, `Smoke Test`, `Quest Notes`, `Notes`.
- Update the Status Board when a lane status changes.
- Update `Current Focus` only when the user changes focus or the active lane is closed/blocked.
- Use the status words already defined in `workstreams.md`.

## Safety Around Active Runtime Paths

Do not move, rename, or restructure active runtime/worldgen paths unless the user explicitly says the running jobs are stopped and asks for it.

Treat these as sensitive:

- `scripts/`
- `compose.seed-test.yml`
- `compose.still-life-seed-test.yml`
- `scanner/`
- `scanner/build/libs/newhaven-scanner-1.0.0.jar`
- `seed-test/`
- `server/datapacks/zz_new_haven_still_life_tuning/`
- `server/data/`
- `server/view_data/`
- `server/still_life_view_data/`
- `preview-shots/`

Read them when needed, but do not reorganize them mid-pipeline.

## Repo Hygiene

- Do not edit `.env` files. Flag needed changes for the human.
- Do not commit runtime data, secrets, server worlds, caches, logs, or generated BlueMap output.
- Keep docs and planning changes small and easy to review.
- Prefer editing existing docs over creating new structure.
- If a task is docs/planning only, do not touch compose files, scripts, server data, scanner output, or runtime folders.

## Output Style For Reviews

For lane reviews, return concise tables when useful:

```text
Mod / Keep-Cut-Defer / Reason / Config Needed / Risk / Test
```

Always separate:

- launch blockers
- nice-to-have polish
- post-launch/deferred ideas

## Launch Bias

Prefer launch-safe over perfect. If a mod, port, or config pass threatens the launch window, recommend **Deferred** unless it is core to the ocean-to-plate loop.
