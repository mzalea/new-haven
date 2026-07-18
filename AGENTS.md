# New Haven Agent Guide

> Edit changelog: Agents making substantive edits should add a timestamped note here.
>
> 2026-07-16: Authored `notes/mob-entity-index.md` for the current demo jar set: vanilla 1.21.1 mobs, mod-added living mobs discovered via spawn eggs, exact datapack-backed spawn tags for Friends & Foes / Upgrade Aquatic / Meadow, code/config-driven caveats for Critters and Companions / Aquaculture / Supplementaries / Dusty Decorations / Vinery, notable non-mob gameplay entities, and a separate planned/candidate section for Naturalist, Alex's Caves, and fishing candidates not present in `demo/data/mods`.
>
> 2026-07-16: Authored `notes/loot-table-index.md` for the current demo jar set + committed datapacks. Static scan extracted ~5k loot-table JSONs, found 301 currency/prestige risk-hit tables and 231 non-block/entity source-table hits. Main findings: `repurposed_structures` is the largest unaudited loot-pressure surface (153 risk hits, 130 chest hits), `stardew_fishing` is present despite the cut decision and has high-value treasure tables, Aquaculture lockbox is an intentional but tunable emerald/neptunium fishing faucet, YUNG dungeon/stronghold/jungle tables need cap-awareness after structure-grid review, and no rare/trophy fish or prestige cooking ingredient leaks were found outside expected Aquaculture/Upgrade Aquatic entity/fishing sources. Docs-only; no datapack edits.
>
> 2026-07-16: Handled the actionable loot-index staging drift: removed cut `demo/data/mods/stardew_fishing-3.7-1.21.1.jar` from the demo staging set and refreshed `notes/loot-table-index.md` counts (301→298 total risk-hit tables; 231→228 source-table hits; zero `stardew_fishing` loot tables remaining). Confirmed the retired Tectonic/Terralith worldgen jars are still staged, but left them untouched because boot notes already mark that as a Lane 01 reconciliation call and another prompt is generating a structure/world review from the active staging set.
>
> 2026-07-16: Authored focused Repurposed Structures loot triage at `notes/lane-05-repurposed-structures-loot-audit.md`. Static EV pass over current `repurposed_structures` loot JSONs confirms no rare/trophy fish or prestige cooking ingredient leakage, but vanilla prestige/currency leakage is real: worst tables include `chests/bastions/underground/treasure` (~1.58 diamonds + ~0.87 each diamond armor piece + ~0.24 enchanted golden apples), `chests/cities/nether` (~2.35 netherite scrap + ~0.17 ingot), Nether shipwreck treasures (`crimson`/`warped` ~0.43 netherite ingot + ~0.56 ancient debris; `nether_bricks` ~0.93 ancient debris), and village `crimson`/`warped_weaponsmith` direct netherite. Recommendation captured: keep mod, but after structure-grid context write a targeted datapack pass stripping `netherite_ingot`/`netherite_scrap`/`ancient_debris` from Repurposed Structures source tables first; leave broader diamond/emerald caps until frequency/access is known.
>
> 2026-07-16: Followed up the loot-index Spelunkery risk. Static review found rough diamond/emerald grindstone polishing is a conversion table (rough gem → vanilla gem + XP bottles), not a free gem faucet. The only repeatable watch item is `spelunkery/gameplay/sluice/lava/passive`: `minecraft:netherite_scrap` at weight 1 gated to Nether Wastes/Basalt Deltas, plus a fortress-gated wither-skeleton skull at weight 1. Updated `notes/loot-table-index.md`; no override needed unless live lava-sluice throughput proves too rich.
>
> 2026-07-16: Lane 05 Structures & Loot — authored `datapacks/newhaven-spacing-v1/` (settlement-tier spacing overrides, `lane-05-structure-spacing`). 3 structure-set JSONs: `minecraft:villages` 56/14, `joshie:village_ocean` 80/20, `ribbits:ribbit_village` 80/20. JSON-parse validated. Flyaround-adjust §9.1 pending captain.
>
> 2026-07-16: Lane 09 Client Performance — recommended client settings profile (`lane-09-client-settings-profile`, --docs-only). Authored `CLIENT_SETTINGS.md` at repo root: minimum specs (GTX 1070-class / 8 GB RAM / Java 21), required client mods (from `modlist.md` Side = Client rows), recommended render settings (6–8 render, 5–6 sim, shaders off), Distant Horizons baseline+live-gate guidance, optional extras (shader pack default off), first-join checklist, and known caveats. Filled the INSTALL.md §8 "client profile" gate with a pointer to the new doc and updated `workstreams.md` §09 (changelog + Status). No `modlist.md` Side changes, no DH keep/cut call — provisional posture recorded as written. Closes the last open §09 item before Lane 10 client-pack assembly. Queued in MERGE-QUEUE.
> 2026-07-13: Lane 05 Structures & Loot — Sweety's Archaeology loot audit (`lane-05-sweety-audit`). Resolved the STRUCTURES_SPEC §3.4/§9.3 conditional-keep. Inspected `sweety_archaeology-1.0.9b-neoforge-1.21.1.jar` (Modrinth `Lwr07rKF`/`5gCrslwf`, 1.21.1/neoforge; jar temp-only, not committed). Its **5 dig tables** (`data/sweety_archaeology/loot_table/archaeology/*.json`) are **not** cosmetic-only — they drop emeralds (×4 weight in desert_post + ritual_site), a diamond, amethyst, iron/gold/copper ores + ingots + raw-ore blocks, vanilla tools/armor (iron pickaxe/sword, golden chestplate, iron/golden/diamond horse armor), and food (glow_berries, mod `ancient_berries`/`miner_brew`) → firewall trip. But **every unsafe drop is in the mod's own tables**, so a same-path datapack override strips them cleanly without the §10.2 global modifier → verdict **DATAPACK-FIXABLE**. Recommend keep-with-datapack (4 tables need edits, `prehistoric_remains` already clean); CUT is the fallback — captain call. Maps, podium blocks, and the two `neoforge:add_table` loot modifiers (village-cartographer/mineshaft maps) are all SAFE. Full classified drop listing in `notes/lane-05-sweety-archaeology-audit.md`; STRUCTURES_SPEC §3.4/§9.3 + modlist + workstreams updated (candidate → keep-datapack-gated). Writing the override JSON is the follow-on lane. Docs-only. Queued in MERGE-QUEUE.
> 2026-07-12: Lane 05 Structures & Loot — loot-modifier mechanism spike (`lane-05-loot-modifier-spike`). Resolved STRUCTURES_SPEC §10.2: the rare-ingredient firewall (§5.2 #1) is **one tag-driven global loot modifier** matching the aggregate item tag `#newhaven:loot_firewall` with no `loot_table_id` condition (runs against every table, survives mod churn), rejecting per-table overrides. Spike-confirmed NeoForge 1.21.1 ships only `neoforge:add_table` as a built-in datapack GLM and no datapack-only removal — the strip modifier needs a registered Java codec, so chose a ~40-line in-house `LootFirewallModifier` in `foodeffects` over the third-party Loot Table Modifier mod. Landed the tag scope as `datapacks/newhaven-loot-firewall-v1/` (`loot_firewall` nests `rare_fish`/`trophy_fish`/`prestige_ingredient`); the modifier class + `global_loot_modifiers.json` + live strip-smoke are the follow-on lane. Docs + tag JSON only, no Java. Queued in MERGE-QUEUE.
> 2026-07-12: Lane 07 Building Atmosphere — sleep-at-dusk micro-mod (`lane-07-sleep-at-dusk`). Built `sleepatdusk/`, the fifth New Haven custom mod (Tempo pattern, mod id `sleepatdusk`, MC 1.21.1 / NeoForge 21.1.235, ports 26040/26050) resolving the workstreams §07 sleep-at-dusk side-track. One server-side `LevelTickEvent.Post` handler samples `level.getDayTime()`; inside the configurable `[dusk_tick, dawn_tick)` window (pure `SleepWindow`, unit-tested; may wrap midnight) it settles covered passive mobs on the first settle tick per day per chunk (a per-dimension chunk set cleared at dawn/day-rollover — the brief's "chunk+day" set) and wakes them at dawn. `SettleGoal` (priority 4, below vanilla panic) claims the MOVE/JUMP AI flags, stops navigation, pins a transient −75% `movement_speed` modifier, and holds the mob within 2 blocks of where night fell; `stop()` on removal restores full AI. Covers vanilla Cow/Pig/Sheep/Chicken by `instanceof`; Naturalist deer/ducks by **soft-dep class-name check** (`NaturalistSoftDep` tries both `com.starfish_studios.naturalist.common.entity.*` and the brief's `naturalist.common.entity.*`, guarded by ClassNotFoundException — loads clean with no Naturalist jar); **hostiles never touched** (`Monster` → no `MobKind`). `ModConfigSpec` (`sleepatdusk-common.toml`): `enabled` (default true), `window.dusk_tick`/`dawn_tick` (13000/23000), per-kind booleans — **every per-kind flag defaults false**, so vanilla-neutral until a pack opts kinds in. 10 JUnit + 4 GameTests green (`./dev.sh test && ./dev.sh gametest`), jar assembles. Queued in MERGE-QUEUE; the on/off + which-kinds launch call and the live full-pack acceptance pass (deer/duck path only no-op-verified headless — no Naturalist in the test env) are the non-blocking captain calls in `sleepatdusk/NEEDS-CAPTAIN.md`.
> 2026-07-12: Lane 03 Cooking & Seasons — food-effects mod (`lane-03-food-effects-mod`). Built `foodeffects/`, the fourth New Haven custom mod (Tempo pattern, mod id `foodeffects`, MC 1.21.1 / NeoForge 21.1.235, ports 26020/26030) that TABLE_SPEC §4/§5.1/§7 were blocked on for the `minecraft:food` surface. Data-driven: reads `data/foodeffects/food_effects.json` (list of item → nutrition/saturation + effects, effects gate on optional `season_only`/`season_exclude`), attaches `minecraft:food` via NeoForge `ModifyDefaultComponentsEvent` (the correct post-registration API — the brief's build-time `Item.Properties#food` can't mutate post-hoc), and applies season-gated potion effects on `LivingEntityUseItemEvent.Finish`. Ships the JSON as an empty array `[]` — **vanilla-neutral**; the §4 effect map is the next lane. Serene Seasons wired by **reflection** (proven hearthfolk `SeasonBridge` soft-dep) not `compileOnly` — no SS maven coordinate is configured in-repo and no SS jar is vendored, so reflection is the no-build-risk path that still satisfies "loads cleanly when SS absent"; declared `optional`/`AFTER` in mods.toml (real package is `sereneseasons.api...`, not the brief's `net.sereneseasons...`). 27 JUnit + 2 GameTests green (`./dev.sh test && ./dev.sh gametest`), jar assembles. Queued in MERGE-QUEUE; rationale in `foodeffects/STATUS.md`.
> 2026-07-12: Lane 10 Server Packaging — candidate boot smoke (`lane-10-pack-candidates`, the deferred second pass). Resolved 10 candidate/feel-test/verify-1.21.1 rows to NeoForge-1.21.1 jars (Fishing Real, Fish of Thieves, Unusual Fish, Aquaculture Delight, Naturalist, Animal Feeding Trough, Natural Charcoal, Sweety's Archaeology, Alex's Caves Unofficial Port, Epic Fight; Gliders held out as design-blocked, not build-blocked), layered them onto a COPY of the confirmed-core 111-jar set in a NEW gitignored overlay `server/pack-candidates/mods` (confirmed-core `server/pack/mods` untouched), booted via `server/compose.pack-candidates.yml` (ports 26100/26110). Round 1 crashed on `fishofthieves requires cloth_config 15.0` → added Cloth Config (fix-before-quarantine) and re-booted: `Done (39.168s)!`, RCON healthy, all 122 jars discovered, nothing quarantined. Alex's Caves cleared its SEA_SPEC §9 hard boot gate. 311 ERROR lines all benign (candidates added 2 cosmetic data skips: naturalcharcoal campfire recipe, sweety_archaeology climbing-axe advancement). Note: `notes/pack-boot-candidates.md` (manifest, quarantine log, captain list: Cloth Config becomes a dep if Fish of Thieves kept; Naturalist hippo config + Epic Fight feel gate are config/play calls, not boot calls).
> 2026-07-12: Lane 10 Server Packaging — day/night + season config verify (`lane-config-verify`). Tuned the booting pack's time config and RCON-verified it on `compose.pack-boot.yml` (26100/26110). Decision: **night shortened 10→5 min** (25-min day / 5-min night) since it's now unskippable. `betterdays-common.toml`: `speedMethod="MINUTES"`, `daySpeedMinutes=25.0`, `nightSpeedMinutes=5.0`, `enableSleepFeature=false`. Measured live: day 7.99 t/s (=25.0 min), night 39.99 t/s (=5.0 min); full cycle 30 min. Unskippable night is **No Night Skip authoritative** — it enforces `playersSleepingPercentage=101` at runtime (observed on the fresh world; its classes touch `GameRules$IntegerValue`), so the mod and the vanilla lever are the *same* mechanism — don't hardcode the gamerule too. Serene Seasons: `doSeasonCycle=true` + `day_duration=24000` ⇒ one 25/5 cycle = one season-day (structural pass; live season readout + biome color folded into the captain feel checklist); `progress_season_while_offline=false`. Docs-only diff (config.md + `notes/config-verify-daynight.md` + propagated 25/10→25/5 across specs); throwaway `server/pack/` cleaned up. Captain feel checklist in the note — the "does 5-min unskippable night feel right" judgment is hands-on.
> 2026-07-12: Lane 10 Server Packaging — confirmed-core boot smoke (`lane-10-pack-boot`). Assembled the 111-jar confirmed-core set (the 109-jar worldgen `server/data/mods` set + gooddog + hearthfolk) into a NEW gitignored `server/pack/mods` (existing `server/data/mods` scanning set untouched) and booted it on an itzg dedicated server via `server/compose.pack-boot.yml` (pinned ports 26100/26110). Reached `Done (16.605s)!` on round 1 — RCON responsive, spawn generated, no ModLoadingException/missing-dep/incompatibility; 303 ERROR lines all benign (294 = railways/Create-addon compat loot tables for absent TFC/BYG/Twilight items). Nothing quarantined. Note: `notes/pack-boot-smoke.md` (confirmed-core set, resolved version manifest + drift, 3 captain lines: Stardew Fishing cut, Tectonic/Terralith-vs-Still-Life worldgen is a Lane 01 call, rebuild gooddog/hearthfolk from merged main). Candidate/feel-test mods are an explicit second boot pass.
> 2026-07-11: Hearthfolk — home-pairing lane (`feat/hearthfolk-home-pairing`, residents design §5): nightly reconciliation pairing each resident with the free bed nearest his job site. Pure `BedPairing` core (roster-order greedy sweep, `IMPROVEMENT_THRESHOLD_BLOCKS = 4` anti-thrash bar, converges to a fixed point, exact ties break toward the bell/meeting point), `BedPairingPass` applier (HAS_SPACE home POIs minus rostered beds — ambient claims never evicted; destroyed bed counts as bedless; roster/brain/POI move together), census-adjacent hook in `TheaterDriver`, `/hearthfolk pair` debug window with the mean bed→job metric. 11 JUnit + 5 GameTests; :25900 kill-the-bed smoke green.
> 2026-07-10: Hearthfolk — Butcher lane (`feat/hearthfolk-butcher`, spec §5.1): the first stores-consuming producer. `ButcherCook` conversion (raw meat/fish → mid-tier FD dishes, 1:1 via `Village#convertInStores`, conservation property-tested; awake = one dish per hearth cycle, asleep = identical closed form on wake in `TheaterDriver`), headline buy faucet (`ButcherBuy` through the Farmer's `buildBuys` — no fork; vanilla staples + curated Aquaculture subset, no usable fish tag exists), hearth/market/display beats (`ButcherTheater`/`ButcherDriver`, FisherDriver pattern) with §1b fallbacks, `/hearthfolk cook` RCON window. 75 JUnit + 28 GameTests green; live-verified end to end on :25900 (buy stops at exactly the daily cap; cook day → dish offers). Stock tables stay in-code pending feat/hearthfolk-stock-data; tuning calls in hearthfolk/NEEDS-CAPTAIN.md.
> 2026-07-10: Good Dog live-verify lane — re-ran the full Phase 4 sweep against a live test server on merged-main's jar (commit 48eec73, jar sha 2c6c801b…). 26 unit + 237 RCON assertions across 14 suites, 0 failures; recorded the live-sweep stamp in gooddog/STATUS.md and left the :25800 test server running for tomorrow's feel pass. Fixed a `docker logs --since` 1s-granularity false positive in this worktree's scripts/gooddog-ritual.sh (per-dog dedup was correct); main-tree copy still carries the flaky window — drift noted.
> 2026-07-10: Hearthfolk — extracted the Serene Seasons key→Season switch out of `role/farmer/SeasonBridge.current(Level)` into a pure static `fromKey(@Nullable String)`; `current` now delegates to it, behavior unchanged (null/unknown → SPRING, SUMMER/AUTUMN/FALL/WINTER mapped). Made the logger lazy so the class initializes without slf4j on the unit-test classpath. Added SeasonBridgeTest (5 cases: null, spring, known keys, FALL alias, unknown) — 62 JUnit green.
> 2026-07-10: Hearthfolk — implemented the captain's farming ruling (notes/hearthfolk-rulings-2026-07-10.md) on `feat/hearthfolk-harvest-coupling`: survey capacity = planted (not bare hydrated) farmland; awake days bank real harvests via the deposit beat with no closed-form production on top (`Ledger.resolveTheaterDay`); §3.6 honesty rewritten to consistent-from-same-input; posture is now predominantly server-side (supersedes the 2026-07-06 "fully server-side" note below, ruling §2). Vanilla `HarvestFarmland` replant verified as the Farmer spring-replant mechanism. 60 JUnit + 22 GameTests green; fidelity-divergence flags in hearthfolk/NEEDS-CAPTAIN.md. Queued in MERGE-QUEUE after feat/hearthfolk-env-survey.
> 2026-07-10: Lane 01 cleanup — retired the old Tectonic/Terralith/Terratonic launch guidance from active docs; current worldgen path is Still Life + Lithosphere with `zz_new_haven_still_life_tuning` as the only seed-hunt tuning overlay.
> 2026-07-08: Added VillageEconomyTest.java — four named unit tests (plus negativeFoodSoldIsIgnored) verifying withTrade() guards: normal trade, oversell clamp, negative pay ignore, zero-trade identity, negative food-sold ignore. All 28 tests green.
> 2026-07-07: Hearthfolk — fired the overnight Farmer brief on `feat/hearthfolk-farmer`: implemented buy-offers (§3.4/§4.1.1), the WORK deposit beat (FarmPlan-driven, hibernation-gated, §4.1.2), and §4.1 acceptance automation (farmer death / cure round-trip / wake reconcile). Smoke 21/21, 38 JUnit, GameTests compile-clean. Remaining Farmer work: visual theater (real-client pass) and the live on-wake reconcile trigger, both blocked on the unbuilt §3.5 environment survey — see hearthfolk/STATUS.md.
> 2026-07-06: Hearthfolk — promoted a treasury-funded Farmer buy list (wheat/carrots/potatoes/beetroot) into v1 as the early-game emerald faucet (docs/specs/HEARTHFOLK_SPEC.md §3.4/§4.1.1); buy volume capped by treasury, bought goods become resellable store stock.
> 2026-07-06: Hearthfolk pivot — v1 trades happen on the villager (vanilla trading screen backed by village stores, remaining-uses = stock); the shop-stand block and all claim/placement rules parked on the deferred Farmer's Market branch (docs/specs/HEARTHFOLK_SPEC.md §3.3/§3.4/§6). v1 is now fully server-side.
> 2026-07-06: Added Good Dog vision-depth spike to DOG_MOD_SPEC.md: Doggy-Talents reference player, named-dog identity preservation, useful working-dog jobs, and New Haven-bounded talent fantasy.
> 2026-07-07: Lane 04 Create compatibility spike added a keep/defer risk matrix, Create-addon evidence notes, and launch smoke/config escalations to `workstreams.md` and `config.md`.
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
2. `docs/specs/vision.md` — north star and tiebreakers
3. `docs/workstreams.md` — active launch lanes and status board
4. `docs/LANES.md` — lane/container map for overlapping agent work
5. `docs/modlist.md` — current planning index, not a lock file
6. `docs/specs/config.md` — tuning directives
7. `docs/specs/quests.md` — quest and onboarding shape

Specs live in `docs/specs/` (SEA/TABLE/SURVIVAL/STRUCTURES, HEARTHFOLK,
DOG_MOD, CLIENT_SETTINGS, RECIPE_BOOK). Use `docs/specs/ports.md` when a task
touches porting or deferred mods.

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
- `archive/compose.seed-test.yml`
- `archive/compose.still-life-seed-test.yml`
- `archive/scanner/`
- `archive/scanner/build/libs/newhaven-scanner-1.0.0.jar`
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
