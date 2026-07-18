# New Haven Agent Guide

Project-specific instructions for agents working in this repo.

New Haven is a cozy ocean-to-plate Minecraft pack: fish the seas, explore the deep, sail real ships, cook what you catch and grow, all on a seasonal clock. Preserve that shape.

## Start Here

For any non-trivial task, read these first:

1. `README.md` — quick repo map
2. `docs/specs/vision.md` — north star and tiebreakers
3. `ops/workstreams.md` — active launch lanes and status board
4. `ops/LANES.md` — lane/container map for overlapping agent work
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
