# Lane Index

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-06: Added lane/container map for agent navigation without moving active paths.
> 2026-07-06: Added RARE_INGREDIENTS.md to make the Lane 02/03 recipe contract explicit.
> 2026-07-06: Promoted that contract to RECIPE_BOOK.md as the broader cross-lane cooking artifact.
> 2026-07-06: Lane 04 row: workspace `create/` on branch `lane-04-create` (catalog workspace being established).
> 2026-07-12: Lane 05 row: spec `STRUCTURES_SPEC.md` authored (spacing tiers + the loot-pressure contract this lane owns for the Cross-Lane Contracts table).

Navigation map for overlapping lane work. This file is an index, not a second
status board. `workstreams.md` remains the operating board; `modlist.md` remains
the eventual merged pack index.

Do not use symlinks for lane routing. Prefer explicit links and small workspace
READMEs so agents know which file owns which decision.

## How To Use

1. Start with `workstreams.md` for status and current focus.
2. Read the lane's spec/container if one exists.
3. Use the workspace only when the lane needs scraped jars, generated catalogs, or tooling.
4. Update `modlist.md` only when intentionally merging a lane/container into the pack index.
5. Keep cross-lane contracts explicit; do not silently edit another lane's source of truth.

## Lane Map

| Lane | Operating Section | Spec / Container | Workspace | Merge Target | Touches |
|------|-------------------|------------------|-----------|--------------|---------|
| 01 Worldgen & Seed | `workstreams.md` §01 | `archive/notes/worldgen-config.md`, `archive/scanner/README.md` | `archive/scanner/`, `scripts/`, `seed-test/`, `archive/preview-shots/` | `config.md`, final server world setup | 02, 03, 05, 10 |
| 02 Fishing & Oceans | `workstreams.md` §02 | `SEA_SPEC.md` | `sea/` | `modlist.md`, datapack/KubeJS layer | 01, 03, 05, 08, 10 |
| 03 Cooking & Seasons | `workstreams.md` §03 | `TABLE_SPEC.md` | `table/` | `modlist.md`, datapack/KubeJS layer | 01, 02, 06, 08, 10, 11 |
| 04 Create Infrastructure | `workstreams.md` §04 | none yet | `create/` (branch `lane-04-create`) | `modlist.md`, `config.md` | 06, 07, 09, 10, 11 |
| 05 Structures & Loot | `workstreams.md` §05 | `STRUCTURES_SPEC.md` | none yet | `modlist.md`, structure/loot configs | 01, 02, 06, 08, 11 |
| 06 Multiplayer Economy | `workstreams.md` §06 | `docs/specs/HEARTHFOLK_SPEC.md`, Hearthfolk code | `hearthfolk/` | `modlist.md`, server config, Hearthfolk mod | 03, 05, 08, 10 |
| 07 Building Atmosphere | `workstreams.md` §07 | none yet | none yet | `modlist.md`, client/server split | 09, 10 |
| 08 Quests Onboarding | `workstreams.md` §08 | `quests.md` | none yet | FTB Quests files | 02, 03, 05, 06, 10, 11 |
| 09 Client Performance | `workstreams.md` §09 | `config.md` §Performance baseline | none yet | `modlist.md`, client profile | 07, 10 |
| 10 Server Packaging | `workstreams.md` §10 | `README.md`, `AGENTS.md` safety notes | runtime paths only when explicitly needed | packwiz/server launch checklist | all lanes |
| 11 Survival Pressure | `workstreams.md` §11 | `SURVIVAL_SPEC.md` | none yet | `modlist.md`, `config.md`, optional datapack/KubeJS | 03, 04, 05, 08, 09, 10 |

## Cross-Lane Contracts

| Contract | Owner | Consumers | Rule |
|----------|-------|-----------|------|
| Recipe book | 02 + 03 | 04, 05, 06, 08, 09, 11 | [RECIPE_BOOK.md](../docs/specs/RECIPE_BOOK.md) gathers fish, farming, vineyards, staple meals, signature dishes, and integration rules. |
| Winter fairness | 03 | 02, 11 | Harsh winter is only fair if fishing remains productive and survival pressure stays gentle. |
| Day-length pacing | 11 + 03 | 02, 04, 08, 10 | Lane 11 owns workday/night feel; Lane 03 protects Serene Seasons compatibility. |
| Travel hierarchy | 04 + 10 | 02, 11 | Ships and rail are preferred long-distance travel; gliders/elytra are situational, not replacements. |
| Loot pressure | 05 | 02, 03, 06, 11 | Structures, archaeology, crates, and manuscripts must not flood the shop/food economy. |
| Optional survival onboarding | 08 + 11 | 03, 05 | Survival quests teach preparation; they do not gate fishing, cooking, sailing, or building. |
| Client/server split | 09 + 10 | all lanes | Every retained mod needs an explicit side before packaging. |

## Dispatch & Delivery (unattended lanes)

> 2026-07-09: Local delivery path added — bare origin at `~/git/new-haven.git`,
> auto-merge via `scripts/lane-land.sh`, queue in `MERGE-QUEUE.md`.

- **Dispatch:** every lane brief starts from `templates/lane-brief-template.md`
  and must name the milestone it advances — no milestone, no dispatch. Prefer
  lanes that unblock other lanes or close a milestone over new scaffolding.
  Drain `MERGE-QUEUE.md` (or confirm it's blocked-on-captain only) before
  launching new spike lanes.
- **Run:** unattended lanes are `systemd --user` units (`archive/systemd/lane-*.service`),
  one worktree per lane (path mirrors branch name under `~/worktrees/`).
  `scripts/lane-watchdog.sh` (10-min timer) discovers lanes from systemd and
  pings the captain on failure or a 45-min commit stall.
- **Slate chaining (step-away batches):** stage extra pre-approved lanes with
  `scripts/lane-stage.sh archive/systemd/lane-<x>.service` (run order = staging order);
  the watchdog starts the next staged unit whenever all lanes are quiet.
  A failed lane pauses the slate until the captain runs
  `systemctl --user reset-failed`. All judgment happens at staging time —
  stage only units that pass the first-mate launch-autonomy gate.
- **Land:** branches reach `main` only through `scripts/lane-land.sh` —
  fresh-worktree verify, `--no-ff` merge, re-verify merged main, push origin.
  Undo any landing with `git revert -m 1 <merge-commit>`.

## Workspace Rule

Create a workspace folder only when a lane needs one of these:

- copied mod jars for inspection
- generated catalogs or manifests
- lane-specific scripts/tooling
- prototype datapacks/configs that are not ready to merge

For docs-only planning, keep the lane in `workstreams.md` plus a root spec/container.
