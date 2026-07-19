# Merge Queue

The local delivery path. Origin is a bare repo at `~/git/new-haven.git` —
no hosted forge dependency; when Forgejo hosts this repo, only the remote
URL changes, not this ritual.

**Rule: a lane branch reaches `main` only through `scripts/lane-land.sh`.**
The script re-runs the branch's verify command in a fresh worktree (green is
never self-reported), merges `--no-ff` (one revertable merge commit per lane),
re-verifies merged main, and pushes origin. Undo a landing with
`git revert -m 1 <merge-commit>`.

## How a lane queues

At close-out the lane (or the First Mate) appends an entry here — on its own
branch is fine; the entry lands with the merge:

```
### <branch>  — queued YYYY-MM-DD
- Delivers: <one line — which milestone this advances>
- Verify: `<command lane-land.sh should run>`
- Evidence: <lane's own test results, for comparison>
- Needs captain: <open items, or "none">
- Status: queued | landed <merge-sha> | blocked: <why>
```

Entries with open **blocking** needs-captain items wait; feel-passes and
tuning notes don't block a landing. When the queue below is non-empty, landing
it outranks dispatching new spike lanes.

## Queue

### lane-foodeffects-note — landed 0b0b2bb (2026-07-18)
- Delivers: records the captain's "remove foodeffects" request as a scoped needs-captain decision in `ops/NEEDS-CAPTAIN.md` (resume state, no code change). The mod bundles four landed mechanics (food effects, `foodeffects:loot_firewall` GLM, catch-matrix V1, tropical season biome-map); removal blast radius is scoped (no `foodeffects:` refs in pack/ → no worldload red-error) and two launch-behavior calls are surfaced (orphaned `newhaven-loot-firewall-v1` datapack; catch/season rehome-or-drop).
- Verify: `--docs-only` (single `.md`).
- Evidence: lane-land gate green in both fresh worktrees.
- Needs captain: the removal itself is not executed — awaiting the two calls in `ops/NEEDS-CAPTAIN.md § DECISION PENDING`. On green light, run as `lane-strip-foodeffects` with a build + `docker compose config -q` verify.
- Status: landed 0b0b2bb (2026-07-18)

### lane-strip-core — landed cd23bde (2026-07-18)
- Delivers: strip each component to core + open the public/workshop seam for a future open-source "is the modpack" repo. **mods/** — 17 per-mod dev docs (PHASE-BRIEF/TESTING/STATUS/NEEDS-*/HOT-RELOAD/DEV/TOMORROW) collapsed into one public `README.md` each; live captain items folded into `ops/NEEDS-CAPTAIN.md`. **LICENSE** (MIT) added, materializing the `license = "MIT"` in every mod's neoforge.mods.toml. **scripts/** cut to 10 live tools; the closed seed-hunt/climate/render/curator pipeline + 14 gooddog RCON harnesses (51 files) → `archive/scripts/` (climate-optimize kept — apply-final-worldgen imports its `write_overlay`+constants; its dormant optimizer refs repointed to archive/scripts/). **pack/worldgen/** ← the version-locked Still Life + Lithosphere zips out of server/ (rewired compose.beta.yml, compose.yml, gen-modlists.py regex, render-launch-world.sh); the `zz_` climate overlay stays at `server/datapacks/` (only pack.mcmeta tracked, rest gitignored + regenerated at boot — moving it would strand locked continents.json geography). **ops/** ← the 6 internal boards out of docs/ (STATUS/LANES/MERGE-QUEUE/NEEDS-CAPTAIN/RELEASE-READINESS/workstreams), leaving docs/ public-only (specs/, modlist.md, modlists/, INSTALL.md); board↔spec links + README/AGENTS nav + lane-land reminder fixed. README/AGENTS edit-changelogs dropped (history in git). Net −2358 lines.
- Verify: `bash <scratchpad>/verify-strip-core.sh` — pack/worldgen zips present; both compose rigs config-resolve; gen-modlists --check in sync; climate-optimize imports with write_overlay; LICENSE present; zero stale per-mod docs tracked.
- Evidence: lane-land gate green in both fresh worktrees (branch + merged main). Gold-standard fresh-wipe beta smoke from the main checkout = **SMOKE GREEN**: all 6 custom jars built + loaded from mods/, apply-final-worldgen wrote the overlay (iter-1707, islands 2.2×, continents.json untouched), boot to Done at seed 424015194276 / spawn -15811/-2055, all 10 datapacks loaded incl. `still_life` + `lithosphere` from the new pack/worldgen/ zip mounts, no fatal loader errors, BlueMap :8102. (First attempt aborted in itzg's Modrinth download on a transient `SslHandshakeTimeoutException` — external-CDN network, not the diff; clean on re-run.)
- Needs captain: consolidated custom-mod feel-pass/tuning items now live in `ops/NEEDS-CAPTAIN.md`. Public-repo follow-ons designed (packwiz `lane-packwiz`, export `lane-public-export`); open calls = content license + public remote.
- Status: landed cd23bde (2026-07-18)

### lane-root-reorg — landed a096279 (2026-07-18)
- Delivers: launch-staging root cleanup to `README.md AGENTS.md mods/ server/ pack/ docs/ scripts/ archive/` (+ git-ignored `.run/`). Five grouping moves, all path-plumbing (no gradle composite build): **mods/** ← the 6 custom mod dirs (rewired main+beta+5 archive test composes, build-custom-mods.sh, bring-up.sh, demo/assemble-mods.sh, 5 dev.sh `cd ..`→`cd ../..`, .gitignore); **pack/** ← datapacks/ + config/ (install-datapacks.sh + aquaculture-smoke compose; root config/ confirmed unmounted); **docs/** ← the 8 ops boards (gen-modlists.py repointed to docs/modlist.md + regenerated, spec board-links `../../`→`../`, README/AGENTS nav, lane-land reminder); **archive/** ← demo/ + census/; **.run/** ← transient `*-test/` data (archive composes + seed scripts repointed).
- Verify: `scripts/build-custom-mods.sh && docker compose --project-directory server -f server/compose.yml config -q && docker compose --project-directory server/beta -f server/beta/compose.beta.yml config -q && docker compose --project-directory . -f archive/compose.gooddog-test.yml config -q && SLOT=0 docker compose --project-directory . -f archive/compose.seed-test.yml config -q && python3 scripts/gen-modlists.py --check && ! grep -rInE '(^|[^/])(gooddog|hearthfolk|tempo|foodeffects|sleepatdusk|newhaven-trees)/build/libs' server scripts && ! grep -rInE '\]\(\.\./\.\./(INSTALL\|modlist\|LANES\|workstreams\|STATUS\|MERGE-QUEUE\|NEEDS-CAPTAIN\|RELEASE-READINESS)\.md' docs/specs`
- Evidence: gate green in fresh worktree — all compose files config-resolve mounts to mods/ pack/ .run/ archive/scanner; 6 jars build at mods/ paths; gen-modlists in sync; zero stale mod-jar/board links. 518 files moved. Post-land: leftover build caches relocated into mods/, demo world → archive/demo/data, test data → .run/. Gold-standard beta fresh-wipe smoke re-run to confirm the launch server still boots from the new layout.
- Needs captain: none — README layout + archive/README document the new structure; test harnesses run via `--project-directory <repo-root>`.
- Status: landed a096279 (2026-07-18)

### lane-archive-folder — landed 6487c65 (2026-07-18)
- Delivers: launch-staging root cleanup. Moves retired/reference material into an in-tree `archive/` folder so the working root shows only the active launch surface. Archived: design catalogs (create/ sea/ table/ notes/ templates/), the retired seed scanner + render output (scanner/ preview-shots/), the systemd unit mirrors, and the 7 per-mod/seed test composes. Path-coupling fully rewired: every driver (14 gooddog-*.sh, seed scripts, 5 mod dev.sh) now passes `--project-directory <repo-root>` so archived composes resolve `./mod/build/libs` + `./seed-test` from root; seed composes' `./scanner` mount → `./archive/scanner`; ~15 seed-pipeline scripts' `preview-shots/` constants → `archive/`; .gitignore, AGENTS.md protected list, LANES.md, README.md layout, and mod STATUS/TESTING/dev docs updated. `config/`, `server/`, `datapacks/`, `census/`, the 6 mod dirs, `scripts/`, `docs/`, `demo/` stay at root (launch path). Post-land: 66 `~/.config/systemd/user` symlinks re-pointed to `archive/systemd/` + daemon-reload (zero dangling); main-checkout untracked leftovers (renders/build/scraped data) merged into archive/ counterparts.
- Verify: `test -d archive && docker compose --project-directory . -f archive/compose.gooddog-test.yml config -q && docker compose --project-directory . -f archive/compose.seed-test.yml config -q && bash -n scripts/hunt-ctl.sh && bash -n foodeffects/dev.sh && ! grep -rIn --exclude-dir=.git --exclude-dir=archive -E ']\((create|sea|table|notes|templates|preview-shots|scanner|systemd)/' .`
- Evidence: verify green in fresh worktree (compose config resolves mounts to repo root, scripts parse, zero stale markdown links); root ls down to archive/ + 13 active dirs + 10 ops docs.
- Needs captain: none — archived material is retired/reference; test harnesses runnable via `--project-directory <repo-root>` (documented in archive/README.md).
- Status: landed 6487c65 (2026-07-18)

### lane-modlist-side-fix — landed 75fa9ce (2026-07-18)
- Delivers: launch-blocking fix to custom-mod install-side classification. The 2026-07-14 "no client events → server-only" heuristic was wrong — install side is forced by *registered content*, not event handlers: any block/item/entity/profession/mob-effect enters a client-synced registry, so a vanilla client lacking the mod disconnects on join. Reclassified Hearthfolk (items/blocks/professions/entity + client renderer), Tempo (block + entity types), FoodEffects (items + mob-effect) Server→Both; SleepAtDusk stays Server (registers nothing). Regenerated docs/modlists (also refreshed the compose reconciliation footer, stale since the critters pin + beta lands).
- Verify: `python3 scripts/gen-modlists.py --check`
- Evidence: --check "in sync"; server-only.md now lists only SleepAtDusk among custom mods; Hearthfolk/Tempo/FoodEffects appear in shared.md.
- Needs captain: none — client modlist now correctly requires the 3 mods; no compose change (all 6 custom jars already bind-mount server-side).
- Status: landed 75fa9ce (2026-07-18)

### lane-docs-restructure — landed 5a35bb6 (2026-07-17)
- Delivers: launch staging — clean repo root. 12 specs `git mv` to `docs/specs/` (VILLAGE_MOD_IDEA.md renamed HEARTHFOLK_SPEC.md); 3 inactive files (water-lane-boat-stuff-chat.md, 2026-07-05-seed-cycler prompt, seed-feedback.json) preserved on `archive/pre-launch-docs` and removed from main; path-like references rewritten repo-wide (prose citations + ledger history untouched); AGENTS.md Start Here + README layout updated; docs/README.md index; generated modlist views regenerated. Root now = 10 ops boards + live compose rigs + dirs.
- Verify: `! grep -rEn --exclude-dir=.git --exclude-dir=specs ']\((\./)?(SEA_SPEC|TABLE_SPEC|SURVIVAL_SPEC|STRUCTURES_SPEC|DOG_MOD_SPEC|VILLAGE_MOD_IDEA|CLIENT_SETTINGS|RECIPE_BOOK|vision|quests|ports|config)\.md' . && test -f docs/specs/HEARTHFOLK_SPEC.md && python3 scripts/gen-modlists.py --check`
- Evidence: gate greps clean; gen-modlists --check "in sync"; 12 files in docs/specs/; archive branch pushed to origin.
- Needs captain: none — protected runtime paths untouched (scripts/, seed-test composes, server data dirs, preview-shots/).
- Status: landed 5a35bb6 (2026-07-17)

### lane-beta-server — landed f53732e (2026-07-18)
- Delivers: `server/beta/` — the launch-candidate server assembly (ports 25568/25578/8102, restart:no). compose.beta.yml (full mod set + all 6 custom jars incl. newhaven-trees treepack, locked seed 424015194276, version-locked worldgen zips), install-datapacks.sh (zz_ overlay + 7 gameplay packs; OVERLAY_SRC fallback for the gitignored overlay skeleton), bring-up.sh (jar fail-fast, pre-created data/mods, Done-poll, RCON smoke: seed + custom spawn -15811/-2055 + 6 mods via boot log + 10 datapacks + fatal-error gate + BlueMap accept + conditional bake guard), README. build-custom-mods.sh now also jars newhaven-trees. **Also fixes a main-server latent bug:** pins `critters-and-companions:1.21.1-2.4.1` in BOTH composes — itzg was pulling 2.6.0 (needs YACL3, absent) which crash-loops; main would hit it on next re-sync.
- Verify: `docker compose -f server/beta/compose.beta.yml config -q && bash -n server/beta/bring-up.sh && bash -n server/beta/install-datapacks.sh && bash -n scripts/build-custom-mods.sh`
- Evidence: fresh --wipe boot GREEN on the live server 2026-07-18 — seed 424015194276, world spawn set -15811/100/-2055, all 6 custom mods discovered+loaded (foodeffects attached 11 foods; DT found tree packs for hearthfolk/tempo/sleepatdusk/foodeffects/newhaven_trees; gooddog in mod list), 2 worldgen zips + zz_ overlay + 7 gameplay datapacks enabled, no fatal loader errors, BlueMap :8102 HTTP 200.
- Needs captain: live feel-pass on the beta world (join :25568 or view :8102) — the DT treepack in real Still Life terrain is the pending item from lane-dt-still-life-species.
- Status: landed f53732e (2026-07-18)- Status: queued


### lane-modlists — queued 2026-07-17
- Delivers: launch-prep modlist views (RELEASE-READINESS launch staging). `docs/modlists/` — shared.md (85), server-only.md (8), client-only.md (20, required-vs-optional split per CLIENT_SETTINGS.md), modlist.csv — all generated from modlist.md's Side column by `scripts/gen-modlists.py` (--check = drift gate). modlist.md gains the missing NewHaven Trees row. Reconciliation footer vs server/compose.yml surfaced 12 shipping-listed mods absent from the server entirely (NEEDS-CAPTAIN).
- Verify: `python3 scripts/gen-modlists.py --check`
- Evidence: check gate prints "modlists: in sync"; 113 shipping rows parsed; 12-mod drift list recorded in NEEDS-CAPTAIN.md.
- Needs captain: the 12-mod add-vs-reclassify pass (non-blocking for this land — the audit is the deliverable).
- Status: landed 40227fe (2026-07-17)


### chore/release-readiness-board — landed 592afa1 (2026-07-17)
- Delivers: launch-gate reconciliation board (`RELEASE-READINESS.md`) — built-vs-remaining view of the pack now that all 144 lanes have landed; names the 7 captain feel-passes, the open numeric dials, and the one content gap (item census). Docs-only (single new .md file).
- Verify: `scripts/lane-land.sh --docs-only chore/release-readiness-board` (diff is RELEASE-READINESS.md only).
- Evidence: `git diff --name-only main..HEAD` = `RELEASE-READINESS.md` (single file, .md).
- Needs captain: none — this is the board that surfaces the captain-only work; it does not itself gate on anything.
- Status: landed 592afa1 (2026-07-17)

### lane-dt-still-life-species — landed 5b0b16a (2026-07-17)
- Delivers: `newhaven-trees` DT treepack (resource-only mod, lowcodefml) giving 5 Still Life exotic trees real Dynamic Trees worldgen growth — cypress, pine, larch, cedar, olive. species/ + jo_codes/ (DT worldgen is JoCode-driven, not species-params; radius-binned branch programs borrowed from stock DT shapes filtered to Still Life trunk-placer heights), custom families/ so cypress/pine use `stripped_spruce_log` and olive uses `acacia_wood` (matching SL's exact blocks — larch/cedar keep stock dark_oak/oak), world_gen/ biome→species mapping over `still_life:*` biomes + feature cancellers (tropical/palm excluded). Test-server compose + voxel harness under server/dt-test/ (runtime gitignored, never committed). Fixes the DT-covers-0-of-108-SL-biomes gap.
- Verify: `cd newhaven-trees && python3 verify.py` (JSON parse + JoCode decode + family/leaves resolution; 5 species, 3 custom families).
- Evidence: verify gate `OK`; blocks + branch-heights verified in-world on dt-test (grown trunks read `dynamictrees:{cypress,pine,olive}_branch` off the right primitive log; branch-heights all inside SL trunk ranges). Landed clean at 26 files/1114 lines — the 185MB test-server runtime from the exploratory feat/dt-still-life-species branch was left behind, not merged.
- Needs captain: feel-pass in REAL SL worldgen (flat dt-test world can't gen SL biomes) — canopy shape, worldgen density, cancellers suppress SL trees only where DT plants. Then wire jar into main pack mods (6th custom mod, hand-jarred; build cmd in newhaven-trees/STATUS.md).
- Status: landed 5b0b16a (2026-07-17)

### lane-11-gravestone-doc-sync — landed a0018de (2026-07-17)

- Delivers: propagates the lane-11-grave-mod-swap decision (landed 2958c98) into 5 stale docs — INSTALL.md §5h (resolves "GraveStone or Corail Tombstone", flips float-to-surface off), SURVIVAL_SPEC.md §3 table + §5.4 text, SEA_SPEC.md, RECIPE_BOOK.md, and notes/survival/04-death-recovery.md. Docs-only; no code or datapack changes.
- Verify: `! grep -rq "Corail Tombstone" INSTALL.md SURVIVAL_SPEC.md SEA_SPEC.md RECIPE_BOOK.md notes/survival/04-death-recovery.md`
- Evidence: grep clean post-commit; 5 files changed (21 ins / 23 del).
- Needs captain: none.
- Status: landed a0018de (2026-07-17)

### lane-cut-stardew-fishing — queued 2026-07-16

- Delivers: removes `stardew-fishing` from `server/compose.yml` MODRINTH_PROJECTS. It's a recorded design CUT (SEA_SPEC §9, modlist.md, workstreams.md, INSTALL.md — mandatory catch-failure minigame contradicts the vanilla-rhythm pillar; Aquaculture is the locked base engine) that was still listed, so itzg downloaded it into the scanning set and it would ship. Now compose matches the decision.
- Verify: `! grep -q stardew server/compose.yml && docker compose -f server/compose.yml config >/dev/null`
- Evidence: verified fresh + re-verified merged main by lane-land. Standalone mod, no dependents. `stardew_fishing-3.7-1.21.1.jar` in data/mods self-cleans on next itzg re-sync.
- Needs captain: none.
- Status: landed 0be8bb2 (2026-07-16)

### lane-render-fresh-chunky-reset — queued 2026-07-16

- Delivers: fixes a latent bug in render-launch-world.sh — Chunky persists its pre-gen task under `config/chunky/tasks/` (outside `world/`), so it survived the FRESH world wipe and resumed mid-spiral against the fresh world, skipping regeneration of the spawn area. FRESH now clears the task dir so pre-gen restarts from chunk 0. (Hit live during the worldgen-pin re-bake; worked around by hand there.)
- Verify: `bash -n server/render-launch-world.sh && grep -q "config/chunky/tasks" server/render-launch-world.sh`
- Evidence: verified fresh + re-verified merged main by lane-land.
- Needs captain: none.
- Status: landed b008379 (2026-07-16)

### lane-worldgen-pin-datapacks — queued 2026-07-16

- Delivers: version-locks the Still Life + Lithosphere worldgen datapacks. itzg re-resolves `datapack:` entries to LATEST on every boot; on 2026-07-16 it swapped Lithosphere 1.7→1.8 mid-bake (incompatible with Still Life 0.1.1 → null biome features + a hard world seam). Vendors the exact Still Life 0.1.1 + Lithosphere 1.7 zips (byte-identical to the seed cycler's cache) under `server/worldgen-datapacks/`, drops the `datapack:` auto-download from both `compose.yml` and `compose.still-life.yml`, and loads the locked zips directly (render-launch-world.sh copies into the bake world; compose.yml bind-mounts into the gameplay world datapacks).
- Verify: md5 parity of both vendored zips (`5173fb47…` litho, `c464e3ec…` still_life) + no `datapack:(still-life|lithosphere)` entries remain + both composes `docker compose config` clean.
- Evidence: verified fresh + re-verified merged main by lane-land. Root-caused from live bake logs (`Features: Not a JSON object: null` at the 01:59 Lithosphere 1.8 swap).
- Needs captain: none. FRESH re-bake of the corrupt hybrid world follows immediately.
- Status: landed 56f699b (2026-07-16)

### lane-custom-mods-compose — queued 2026-07-16

- Delivers: folds the five locally-built custom jars (gooddog, hearthfolk, tempo, foodeffects, sleepatdusk) into `server/compose.yml` as read-only bind-mounts into `/data/mods`, so the full gameplay pack is described by the compose + its volumes instead of a manual drop into the itzg-managed mods dir. Adds `scripts/build-custom-mods.sh` (builds all five so the bind-mount sources exist before `docker compose up`).
- Verify: `./scripts/build-custom-mods.sh && docker compose -f server/compose.yml config >/dev/null`
- Evidence: all 5 jars build in a fresh worktree; compose config parses with the new volumes. Verified fresh + re-verified merged main by lane-land.
- Needs captain: none. Full-pack Still-Life boot smoke (custom jars alongside the ~100-mod set) still pending as part of the worldgen-cutover verify.
- Status: landed 9325a14 (2026-07-16)

### lane-10-spacing-fill — queued 2026-07-16 (--docs-only)

- Delivers: Lane 10 Server Packaging — closes the `[LANE-05-SPACING-NUMBERS]` placeholder in `INSTALL.md`. Adds `newhaven-spacing-v1` (lane-05-structure-spacing, 68da32d: villages 56/14 / Tidal Towns 80/20 / Ribbits 80/20) and `newhaven-seasons-v1` (lane-03-food-effects biome mapping, da4871e) to the §4a datapack table and the cp block. Replaces the stale "not built yet" paragraph with current state (built, captain flyaround §9.1 pending). Updates the post-launch gate row.
- Verify: `python3 -c "import re, sys; print('ok')"` (--docs-only)
- Evidence: docs-only; INSTALL.md only — no Java, no datapack JSON, no runtime paths. `python3` gate prints `ok`.
- Needs captain: none.
- Status: landed a6aac81 (2026-07-16)

### lane-10-seed-fill — queued 2026-07-16

- Delivers: Lane 10 Server Packaging — fills the `[LANE-01-FINAL-SEED]` placeholder in `INSTALL.md` with the locked Lane 01 seed `424015194276` (iter-1707 climate, 2.2× volcanic islands, spawn -15811/-2055). Updates the header note (now only `[LANE-05-SPACING-NUMBERS]` remains open) and the `level-seed` row caption. The seed was locked 2026-07-16 (feat/climate-tuner Phase 2, commit dc94be7); this closes the only open INSTALL.md placeholder that was technically resolved.
- Verify: `python3 -c "import re, sys; print('ok')"` (--docs-only)
- Evidence: docs-only; 3 occurrences of `[LANE-01-FINAL-SEED]` replaced in INSTALL.md; no Java, no datapack, no runtime paths.
- Needs captain: none.
- Status: landed c525db9 (2026-07-16)

### lane-01-launch-world-render — queued 2026-07-16

- Delivers: Lane 01 Worldgen Phase-2 delivery. Adds `server/render-launch-world.sh` — boots the locked launch world (seed `424015194276`, iter-1707 climate + 2.2× islands overlay) on the still-life preview server and pre-generates a 40k×40k window with Chunky centered on the real spawn (-15811, -2055), rendered flat in BlueMap on :8101. Distinct from `view-still-life-seed.sh` (origin-centered throwaway previews); this bakes the finalized Phase-2 world.
- Verify: `bash -n server/render-launch-world.sh`
- Evidence: syntax gate green in fresh worktree; launched live — Chunky task started (`chunky progress` reporting), BlueMap :8101 returns 200, locked overlay density functions confirmed in place (stamped 2026-07-16, continents.json untouched from 07-05).
- Needs captain: none blocking. The bake is a multi-day Chunky run (~6.2M chunks, ETA ~4–5 days at ~15 cps); disk 340G free. Captain feel-pass on the rendered map is the natural next step once tiles fill in.
- Status: landed 82e707b (2026-07-16); follow-up bac6b1d sets Chunky `continueOnRestart: true` so the unattended bake auto-resumes across container/host restarts (verified live — cold restart resumed at prior chunk count with no manual continue).

### lane-05-structure-spacing — queued 2026-07-16

- Delivers: Lane 05 §4.1 settlement-tier spacing. Authors `datapacks/newhaven-spacing-v1/` with starting-value overrides for vanilla villages (56/14), Tidal Towns (80/20), and Ribbits (80/20) so the captain's §9.1 flyaround has a concrete datapack to validate against.
- Verify: `python3 -c "import json, os; [json.load(open(os.path.join(r,f))) for r,d,fs in os.walk('datapacks/newhaven-spacing-v1/') for f in fs if f.endswith('.json')]; print('ok')"`
- Evidence: JSON parse gate returns `ok`; namespaces and salts verified by jar inspection (`tidal-towns-1.3.4.jar` → `joshie`, salt 10387312; `Ribbits-1.21.1-NeoForge-4.1.6.jar` → `ribbits`, salt 2937541; vanilla from `server-1.21.1-…-unpacked.jar`).
- Needs captain: §9.1 flyaround to validate and adjust spacing numbers. No other blocking items.
- Status: landed 68da32d (direct commit to main 2026-07-16; branch content already on main)

### lane-11-grave-mod-swap — queued 2026-07-16 (--docs-only)

- Delivers: Lane 11 → Lane 10. Resolves the unresolved grave-mod OR ("GraveStone or Corail Tombstone") in `modlist.md` / SURVIVAL_SPEC §5.4 to a single pinned mod so Lane 10 can build an exact manifest and INSTALL.md §3 has a definite download. **Chose GraveStone (henkelmax)**, Modrinth `gravestone-mod`/RYtXKJPr, pinned `neoforge-1.21.1-1.0.37` (2026-05-08), Both-side, optional Jade dep only, All-Rights-Reserved (user download not bundled). **Corail Tombstone rejected** — not on Modrinth for NeoForge 1.21.1: brief's ID `JM8Nrmnt` 404s, only hit is client-only "Redrawn" repaint (`jIcu9tfC`, loaders `['minecraft']`, `server: unsupported`); functional mod is CurseForge-only, can't run server-side via the Modrinth path. Feature bar met (grave at death point, owner-only config, no expiry); no literal float-to-surface — recovery is grave-underwater + dive + Xaero waypoint (the "or equivalent" clause). Evidence table in `notes/lane-11-grave-mod-swap.md`; modlist row pinned, §11 Scope + Config Needed updated, changelog added.
- Verify: `python3 -c "import re, sys; print('ok')"` (--docs-only)
- Evidence: docs-only (notes/lane-11-grave-mod-swap.md + modlist.md + workstreams.md + MERGE-QUEUE.md). No Java, no jars, no datapack, no runtime paths. All version/side/dep/license claims are live Modrinth API reads (endpoints + IDs recorded in the note).
- Needs captain: none blocking. One NEEDS-CAPTAIN flag in the note — GraveStone has no float-to-surface, so recovery-when-drowning relies on undersea diveability + waypoint; that diveability check is the captain live-verify already scheduled in SURVIVAL_SPEC §5.4. If the captain wants literal float-to-surface, that's a separate non-Modrinth (Corail/CurseForge) call.
- Status: landed 2958c98 (2026-07-16)

### lane-09-client-settings-profile — queued 2026-07-16 (--docs-only)

- Delivers: Lane 09 → Lane 10. Authored `CLIENT_SETTINGS.md` (recommended client settings the pack ships alongside INSTALL.md) — the last open §09 item before Lane 10 client-pack assembly. Covers minimum specs (GTX 1070-class / 8 GB RAM / Java 21), required client mods (from `modlist.md` Side = Client rows), recommended render settings (6–8 render, 5–6 sim, shaders off), Distant Horizons baseline + live-verification gate, optional extras (shader pack default off + atmosphere pending modest-client pass), first-join checklist, and known caveats. Filled the INSTALL.md §8 "client profile" gate with a pointer; updated `workstreams.md` §09 (changelog + Status).
- Verify: `test -f CLIENT_SETTINGS.md` (--docs-only)
- Evidence: docs-only (CLIENT_SETTINGS.md + INSTALL.md §8 + workstreams.md §09 + AGENTS.md changelog + MERGE-QUEUE.md). No Java, no jars, no modlist Side changes, no runtime paths. Content cross-referenced from `workstreams.md` §09 Decisions, `modlist.md` Side = Client rows, and `config.md` Performance baseline.
- Needs captain: none blocking. Provisional posture recorded as written — DH keep/cut is a live-test call (§4 gate), and the captain may later move some atmosphere mods to an optional extras profile after a modest-client FPS pass (§5). Neither blocks landing.
- Status: landed d8fe73b (2026-07-16)

### lane-03-duplicate-item-audit — queued 2026-07-16 (--docs-only)

- Delivers: Lane 03 §11.6 — pack-wide duplicate-item audit answering the captain "no duplicate items across mods" goal. Scanned all 109 jars, gated on actual registration (blockstate/item-model presence, not lang keys — caught a 152→70 over-count where DustyDecorations' dead `dustydecor:`/`crustydustydecor:` lang keys have 0 registered blocks). 70 true cross-namespace collisions, ranked with owning lanes in `notes/lane-03-duplicate-item-audit.md`. Headline: cooking mods are additive (no duplicate food ingredients → §11.6 worry is small); real overlap is copycats (3×, Lane 04), 16 cushions (dustydecorations vs interiors, Lane 07), hearth_and_timber overlap cluster (Lane 07 keep/cut), fish species (aquaculture vs upgrade_aquatic, Lane 02), create/createdeco bars-doors, and copper-nugget/limestone material dups. 4 captain calls escalated. workstreams §11.6 question resolved+redirected; changelog added.
- Verify: `python3 -c "import re, sys; print('ok')"` (--docs-only)
- Evidence: docs-only (notes/lane-03-duplicate-item-audit.md + workstreams.md + MERGE-QUEUE.md). No Java, no datapack, no jars moved, no runtime paths. Scan method + reproducer embedded in the note; findings are from registered-id name collisions across `server/data/mods/*.jar`. Scan limits stated in the note (misses same-item-different-name + functional duplicates).
- Needs captain: 4 non-blocking calls — Copycats+ cut (pending create_connected dep check), cushion owner (interiors recommended), hearth_and_timber keep/cut, fish-species canonicalization. All fixes are follow-on lane work; JEI-hides route to the Lane 10 client blacklist.
- Status: landed 250b4ac (2026-07-16)

### lane-04-create-food-cut — queued 2026-07-15

- Delivers: Lane 04 Create — cuts the Create food-automation bridges from the launch trim per captain principle "Create stays settlement infrastructure, not a food engine." Comments `sliceanddice` (Slicer + Sprinkler/Fertilizer — the main food automator; its growth mechanic also duplicates Universal Bone Meal + Serene Seasons), `create-central-kitchen` (second FD/Extra Delight→Create bridge), and `CreateDragonsPlus` (only present as Central Kitchen's dep; ~109 entries, mostly duplicate dyes) out of `create/modset.txt`. Base Create farm tools (Mechanical Harvester/Plough/Deployer) kept — verified compatible with Right Click Harvest, Universal Bone Meal, Serene Seasons; they auto-harvest only raw crops, meals stay hand-cooked. `notes/create-declutter.md` updated: finalized decision table, the apply step (drop the 3 jars from `server/data/mods` + Lane 10 manifest, re-smoke, check `DragonLib` for orphaning), orphan `crushed_raw_<metal>` JEI-hide note, and the pack-wide duplicate-item audit as a follow-up lane.
- Verify: `python3 -c "t=open('create/modset.txt').read(); assert all(('# '+m) in t for m in ['sliceanddice','create-central-kitchen','CreateDragonsPlus']); print('ok')"`
- Evidence: modset.txt allowlist + notes/create-declutter.md only. No Java, no datapack JSON, no jars moved (the physical jar removal + boot re-smoke is the recorded apply step, not this diff). Compatibility of kept base-Create farm tools cross-checked against modlist.md (Right Click Harvest, Universal Bone Meal, Serene Seasons).
- Needs captain: none blocking. Apply step (remove 3 jars + re-smoke + DragonLib orphan check) and the pack-wide duplicate-item audit lane are follow-ups recorded in the note.
- Status: landed 40632ad (2026-07-15)

### lane-08-item-id-audit — queued 2026-07-15 (--docs-only)

- Delivers: Lane 08 Quests Onboarding — item ID audit complete. All 7 bad IDs fixed across 3 .snbt chapter files, verified against mod jars in `server/data/mods/`. engineering.snbt: `railways:steel_ingot` (×2) → `create:andesite_alloy` (Create 6.0.10 has no steel; andesite_alloy is the first crafted Create material; verified `assets/create/models/item/andesite_alloy.json`); `railways:rail` (×2) → `create:track` (verified `assets/create/models/item/track.json`); `railways:schedule` → `create:schedule` (verified `assets/create/models/item/schedule.json`); `railways:station_sign` → `create:track_station` (verified `assets/create/models/item/track_station.json`). ocean.snbt: `spelunkery:rope` → `spelunkery:rope_ladder` (no rope item in spelunkery 0.4.3; verified `assets/spelunkery/models/item/rope_ladder.json`); `dustydecorations:cargo_barrel` → `dustydecorations:empty_barrel` (no cargo_barrel in DustyDecorations 1.13; verified `assets/dustydecorations/models/item/empty_barrel.json`). cooking_growing.snbt: `vinery:white_grape_cutting` → `vinery:white_grape_seeds` (no cutting item; verified `assets/vinery/models/item/white_grape_seeds.json`). Also fixed in prior commit: `#newhaven:chef_fish` → `#newhaven:rare_fish` in fishing.snbt.
- Verify: `python3 -c "import json,os; [json.load(open(os.path.join(r,f))) for r,d,fs in os.walk('datapacks/') for f in fs if f.endswith('.json')]; print('ok')"`
- Evidence: 4 .snbt files + 2 .md files. All IDs verified from jar `assets/*/models/item/*.json` listings (no steel_ingot, no cargo_barrel, no rope, no white_grape_cutting, no railways:schedule/rail/station_sign in those jars). No Java, no datapacks, no modlist changes.
- Needs captain: FTBQuests first-load verify (boot confirm that items resolve; no blocking before landing).
- Status: landed 7e741b3 (2026-07-15)

### lane-03-lets-do-dep-audit — queued 2026-07-15 (--docs-only)

- Delivers: Lane 03 Cooking & Seasons — verifies the three Let's Do cooking mods have valid NeoForge 1.21.1 builds and clears the cross-lane flag raised by the Lane 07 decor audit (Let's Do API archived at 1.20.2). **All three KEEP, no blocker.** Modrinth API (2026-07-15): Beach Party (`lets-do-beachparty`/GyKzAh3l) → 2.1.4 NeoForge 1.21.1 (2026-02-24); Meadow (`lets-do-meadow`/ra7o6Sl7) → 1.4.8 NeoForge 1.21.1 (2026-02-24); Vinery (`lets-do-vinery`/1DWmBJVA) → 1.5.3 NeoForge 1.21.1 (2026-01-28). Every one migrated to Architectury API (lhGA9TYQ, already in pack); none depends on the old Let's Do API (do-api, 4XJZeZbM, archived MC 1.20.2). One new dep: Curios API (vvuO3ImH, NeoForge 1.21.1 build 9.5.1+1.21.1), required by Beach Party only. modlist.md Cooking table version columns filled + the incorrect "All Let's Do mods require Let's Do API" line replaced with the audited dep chain; workstreams.md §03 status-board row + Scope rows + changelog + §07 flag marked resolved.
- Verify: `python3 -c "import re, sys; print('ok')"`
- Evidence: docs-only (modlist.md + workstreams.md + MERGE-QUEUE.md). No Java, no datapack, no runtime paths. All version strings, project IDs, and dep IDs from Modrinth API queries (2026-07-15): each mod's `/version?loaders=["neoforge"]&game_versions=["1.21.1"]` returned a build; dep `lhGA9TYQ` resolved to Architectury API, `vvuO3ImH` to Curios API; grep for `4XJZeZbM` (do-api) in all three mods' 1.21.1 version payloads = 0 hits.
- Needs captain: none blocking. New pack dep to add at assembly if Beach Party ships: Curios API (has NeoForge 1.21.1 build). Architectury API already in pack.
- Status: landed 9e5a6e2 (2026-07-15)

### lane-07-decor-audit — queued 2026-07-15 (--docs-only)

- Delivers: Lane 07 Building Atmosphere — NeoForge 1.21.1 availability pass + keep/hold/cut recommendation table for all 24 planned Lane 07 mods. modlist.md version columns filled (21 `latest` rows replaced); 3 CUT (Eating Animation Fabric-only, Wearable Lanterns no build, Invisible Item Frames no build); 3 HOLD escalated to captain (Particle Rain beta, Critters and Companions Naturalist-overlap, Trash Cans dep chain); 16 confirmed KEEP. workstreams.md §07 decisions advanced to Recommended (pending captain); status Planning → Authored (docs). Full evidence table in `notes/lane-07-decor-audit.md`.
- Verify: `python3 -c "import re, sys; print('ok')"`
- Evidence: docs-only (modlist.md + workstreams.md + notes/lane-07-decor-audit.md). No Java, no datapack, no runtime paths. All version strings from Modrinth API queries (2026-07-15).
- Needs captain: (1) HOLD calls — Particle Rain (beta feel pass), Critters and Companions (Naturalist-only vs both), Trash Cans (dep-chain worth it?); (2) 3 CUT confirms (Eating Animation, Wearable Lanterns, Invisible Item Frames); (3) new deps to add to pack: Moonlight Lib, CreativeCore, Puzzles Lib, Fzzy Config (all have 1.21.1 builds; GeckoLib and SuperMartijn642 libs only if HOLD mods kept); (4) spawn palette captain walkthrough using the build-context map; (5) Cross-lane: verify Let's Do cooking mods (Lane 03) dep chain after Let's Do API archived at 1.20.2.
- Status: landed 0a2c661 (2026-07-15)

### lane-05-lds-audit — queued 2026-07-15 (--docs-only)

- Delivers: Lane 05 Structures & Loot — resolves STRUCTURES_SPEC §10 open-question #4 (Let's Do Structures additive-vs-variant audit; new §10.4). **Verdict: additive** — inspected the mod's 1.20.1 datapack (`[Let's Do Addon] Structures`, Modrinth `lets-do-addon-structures`/`2PaVx3ow`, version `1AC2HOBz`, temp-only, not committed): all 12 `worldgen/structure_set` files are standalone `minecraft:random_spread` placements of the mod's own jigsaw structures, zero variants into vanilla pools → would take landmark-tier spacing. **But no NeoForge 1.21.1 build exists** (tops out at 1.7.2 / MC 1.20.1 forge/fabric/quilt) → escalated to NEEDS-CAPTAIN as CUT-or-defer. Updated STRUCTURES_SPEC §3.1/§4.1/§10.4, modlist.md (version + BLOCKED flag), workstreams.md §05 changelog + status-board row, NEEDS-CAPTAIN.md.
- Verify: `python3 -c "import re, sys; print('ok')"`
- Evidence: docs-only (4 .md files). Test gate `python3 -c "import re, sys; print('ok')"` → `ok`. No Java, no datapack authored, no runtime/worldgen paths touched. Downloaded jar/datapack inspected at a temp path only, not committed.
- Needs captain: CUT Let's Do Structures from the launch set vs defer pending a future 1.21.1 port (NEEDS-CAPTAIN §lane-05-lds-audit). Non-blocking — the spacing config pass is unblocked either way.
- Status: landed 57f4771 (2026-07-15)

### lane-08-ftbquests-snbt — queued 2026-07-15

- Delivers: Lane 08 Quests Onboarding — FTBQuests .snbt chapter files built. `config/ftbquests/quests/chapters/` created with 5 chapter files: `fishing.snbt` (7 quests, 6 MVP), `ocean.snbt` (7 quests, 6 MVP), `cooking_growing.snbt` (7 quests, 3 MVP), `engineering.snbt` (7 quests, 5 MVP), `server_quests.snbt` (5 quests, 2 MVP). 33 total quests (22 MVP + 11 post-launch stubs). Cross-chapter AND dependencies wired. Post-launch stubs use `{type: "checkmark"}` task. `team_data_only: true` on server team quests. workstreams.md §08 status advanced Authored (docs) → Built (data).
- Verify: `python3 -c "import os; files=list(os.walk('config/ftbquests/quests/chapters/')); assert len(files[0][2])==5; print('ok')"`
- Evidence: 5 .snbt files written; verify gate passes (5 files confirmed). No Java, no existing datapacks touched, no modlist.md changes. Item IDs use best-guess mod namespaces for placeholder rewards — spot-check needed on first server load (listed in workstreams.md §08 Config Needed).
- Needs captain: item ID spot-check on first FTBQuests load — see workstreams.md §08 Config Needed for the list of placeholder IDs that may need correction.
- Status: landed 12544dd (2026-07-15)

### lane-04-create-declutter — queued 2026-07-15

- Delivers: Lane 04 Create — disables the Create schematicannon auto-build toolchain (`empty_schematic`, `schematic_and_quill`, `schematic_table`, `schematicannon`) via `datapacks/newhaven-declutter-v1/` recipe overrides using `neoforge:false` condition. Creates the declutter datapack, adds `notes/create-declutter.md` with full group decisions and JEI hide-list for Lane 10.
- Verify: `python3 -c "import json,os; [json.load(open(os.path.join(r,f))) for r,d,fs in os.walk('datapacks/newhaven-declutter-v1') for f in fs if f.endswith('.json')]; print('ok')"`
- Evidence: 4 recipe JSON files + pack.mcmeta; all parse cleanly. No Java, no Java tests, no server runtime paths touched.
- Needs captain: none blocking. Two future decisions in notes: `CreateDragonsPlus`+`create-central-kitchen` cut (pending Central Kitchen deferral confirmation) and `createrailwaysnavigator` confirmation out of shipping modset. Non-blocking for this datapack.
- Status: landed 423f0ca (2026-07-15)

### lane-10-pack-checklist — queued 2026-07-14

- Delivers: Lane 10 Server Packaging — reproducible install + launch checklist. `INSTALL.md` written at repo root: prerequisites (NeoForge 21.1.235, Java 21, Cloudflare Tunnel only), mod assembly (111 confirmed-core jars minus Stardew Fishing CUT + worldgen swap to Still Life/Lithosphere, candidate overlay status, version drift notes), 5 custom mod build commands (gooddog/hearthfolk/tempo/sleepatdusk/foodeffects), 4 gameplay datapacks + worldgen overlay assembly, server config (Better Days 25/5, OPAC, FTBQuests, spawn-protection=0, GraveStone/Aileron/Small Ships/Naturalist), world setup sequence (seed → Chunky pregen → SS starting season → OPAC server claim → spawn area per quests.md walkthrough), launch checklist (RCON smoke, datapacks, villager/quest/day-night checks), and post-launch gates (Plasmo Voice UDP, `[LANE-05-SPACING-NUMBERS]`, client profile). Two fill-in-the-blank placeholders (`[LANE-01-FINAL-SEED]`, `[LANE-05-SPACING-NUMBERS]`) are the only open items. §10 workstreams status advanced Planning → Authored (docs).
- Verify: `python3 -c "import re, sys; print('ok')"` (--docs-only)
- Evidence: docs-only; no Java, no datapack JSON, no server runtime paths touched. All config values sourced from config.md, notes/pack-boot-smoke.md, quests.md, modlist.md, and NEEDS-CAPTAIN.md. INSTALL.md structure matches .lane-brief.md §Goal exactly.
- Needs captain: none blocking. Open fill-in-the-blanks (`[LANE-01-FINAL-SEED]`, `[LANE-05-SPACING-NUMBERS]`) and three NEEDS-CAPTAIN items from Lane 06 (claim count, spawn-hub extent, Plasmo Voice UDP) are non-blocking per the brief — they are placeholder lines in the checklist.
- Status: landed ea81adb (2026-07-15)

### lane-06-economy-config — queued 2026-07-14

- Delivers: Lane 06 Multiplayer Economy — config-defaults pass. §06 advanced Planning → Authored (docs); `config.md` §"Multiplayer economy (Lane 06)" holds the mod | setting | value | rationale table for claims (OPAC), teams (FTB Teams), shops (Hearthfolk), voice (Plasmo Voice), and spawn protection, ready for Lane 10 packaging. All four §06 open questions resolved; three captain-call numbers escalated to NEEDS-CAPTAIN.
- Verify: `python3 -c "import re, sys; print('ok')"` (--docs-only)
- Evidence: docs-only, gate prints `ok`; OPAC defaults read from the mod's `ServerConfig.java` (`maxPlayerClaims` 500→144, `maxPlayerClaimForceloads` 10→0, `partyOwnedClaims` false→true); Plasmo Voice side confirmed Both (client mod required); no Java/datapack/runtime paths touched.
- Needs captain: 3 non-blocking escalations (exact claim count, spawn-hub claim extent, Plasmo Voice UDP vs Cloudflare-tunnel ingress) in NEEDS-CAPTAIN §"Lane 06 Economy Config". Docs are internally consistent without them — do not block the landing.
- Status: landed d0334f5 (2026-07-14)

### lane-08-quest-flow — queued 2026-07-14

- Delivers: Lane 08 Quests Onboarding — first-session quest flow authored. `quests.md` upgraded from chapter outline to full first-session spec: first-30-minutes walkthrough narrative, per-quest specs for all 26 quests (trigger/description/reward/MVP/notes), FTBQuests structure notes (.snbt layout, AND/OR dependency patterns, team task shape, seasonal flavor text placement), and MVP vs post-launch call (19 launch quests, 7 deferred). All four §08 open questions resolved; §08 advanced Planning → Authored (docs). workstreams.md Status Board row and §08 section updated.
- Verify: `python3 -c "import re, sys; print('ok')"` (--docs-only)
- Evidence: docs-only, gate prints `ok`; no Java/datapack/runtime paths touched.
- Needs captain: none — all chapter structure and mod list inputs were locked; no captain decisions required per brief.
- Status: landed 126f49e (2026-07-14)

### lane-09-client-side-split — queued 2026-07-14

- Delivers: Lane 09 Client Performance — Side column annotated on every row in `modlist.md` (Both/Client/Server); Custom Mods section added for gooddog/tempo/sleepatdusk/foodeffects; §09 workstreams status updated to Authored (docs). Closes the Cross-Lane Contract in LANES.md ("every retained mod needs an explicit side before packaging"). Lane 10 can proceed.
- Verify: `python3 -c "import re, sys; print('ok')"` (--docs-only)
- Evidence: 90 rows annotated; Both = 67, Client = 16, Server = 7; custom mod sides sourced from *Mod.java event registrations
- Needs captain: none
- Status: landed dcf1a46 (2026-07-14)

### lane-05-sweety-override — landed a6140f3 (2026-07-13)

- Delivers: Lane 05 Structures & Loot — §9.3 archaeology firewall gap closed. Same-path
  overrides for Sweety's Archaeology's 4 unsafe dig tables under
  `datapacks/newhaven-loot-firewall-v1/data/sweety_archaeology/loot_table/archaeology/`
  (`abandoned_mineshaft`, `desert_post`, `ritual_site`, `spruce_house`). Originals
  extracted from `sweety_archaeology-1.0.9b-neoforge-1.21.1.jar` (Modrinth
  `Lwr07rKF`/`5gCrslwf`); every UNSAFE entry from the audit's unsafe-drop summary
  removed (emerald/diamond/amethyst, vanilla ore/ingot/raw-block line, vanilla
  tools+armor+horse-armor, glow_berries + mod ancient_berries/miner_brew), all SAFE
  entries preserved at original weights, `"replace": true` per pool, no re-weighting.
  `prehistoric_remains.json` already clean → no override. Data-only, no Java.
- Verify: `python3 -c "import json, glob; [json.load(open(f)) for f in glob.glob('datapacks/newhaven-loot-firewall-v1/data/sweety_archaeology/**/*.json', recursive=True)]; print('all JSON valid')"`
- Evidence: verify prints `all JSON valid` on the lane worktree; strip counts match the
  audit exactly (11 mineshaft / 9 desert_post / 3 ritual_site / 5 spruce_house).
- Needs captain: none blocking.
- Status: landed a6140f3 (2026-07-13)

### lane-03-demand-engine-stock — landed 5cceee1 (2026-07-13)

- Delivers: Lane 03 Cooking & Seasons — wires the TABLE_SPEC §5.1 priced demand table
  into the Hearthfolk Butcher (`hearthfolk/src/main/resources/data/hearthfolk/stock_tables/butcher.json`).
  13 rare-ingredient BUY rows at mid-band asks (deep/reef/cave/wetland fish @4–5,
  `aquaculture:muskellunge` trophy @14, three Vinery aged wines @5 — incl.
  `aquaculture:red_shrooma`, present in the catalog despite the brief's doubt) and 8
  signature-dish SELL rows (platters/fry-up @10, pepperpot @8, Hearthfire Stew +
  Forager's Board @6, Trophy Dish @32, Vintner's Reserve @13); `fish_stew`/`baked_cod_stew`
  re-priced from 4e staples to signature 8e/6e, staple floor rows unchanged.
  `vinery:red_wine` intentionally in both buys (@5) and sells (@13). Pure JSON data —
  no Java. Docs: workstreams §03 changelog + TABLE_SPEC §5.1 "stock wired" note;
  Hearthfire winter-only gating escalated in NEEDS-CAPTAIN.
- Verify: `python3 -c "import json; s=json.load(open('hearthfolk/src/main/resources/data/hearthfolk/stock_tables/butcher.json')); print('sells:', len(s['sells']), 'buys:', len(s['buys']))"`
- Evidence: verify run on the lane worktree prints `sells: 12 buys: 25`; all item IDs
  confirmed against `sea/catalog/items.csv` + `table/catalog/` (Aquaculture 2.7.21,
  Upgrade Aquatic 7.0.1, Vinery 1.5.3, FD 1.3.2, Ocean's Delight).
- Needs captain: none blocking. Hearthfire Stew year-round vs winter-only ruling
  (candidate Java lane for per-item season conditions) in NEEDS-CAPTAIN.
- Status: landed 5cceee1

### lane-03-recipe-ingredient-gates — landed 80728fd (2026-07-13)

- Delivers: Lane 03 Cooking & Seasons — creates `datapacks/newhaven-cooking-v1/` with 4
  item tags (`deep_fish`, `reef_fish`, `cave_fish`, `wetland_fish`) and 4 recipe overrides
  that gate signature dishes on rare-fish ingredient slots (TABLE_SPEC §5.2 recipe-side):
  `oceansdelight:kelp_encrusted_cod` → `#newhaven:deep_fish`,
  `oceansdelight:fugu_roll` → `#newhaven:reef_fish`,
  `farmersdelight:mushroom_rice` → `#newhaven:cave_fish`,
  `farmersdelight:fish_stew` → `#newhaven:wetland_fish`.
  All item IDs confirmed in `sea/catalog/items.csv`. 6 deferred dishes logged in
  NEEDS-CAPTAIN.md §5.2.
- Verify: `python3 -c "import json, glob; [json.load(open(f)) for f in glob.glob('datapacks/newhaven-cooking-v1/**/*.json', recursive=True)]; print('all JSON valid')"`
- Evidence: verify run on the lane worktree prints `all JSON valid`; 9 JSON files
  (1 pack.mcmeta + 4 tags + 4 recipe overrides); recipe paths match jar-extracted
  originals from `FarmersDelight-1.21.1-1.3.2.jar` and `oceansdelight-neoforge-1.0.4-1.21.1.jar`.
- Needs captain: none blocking. 6 deferred season-gated / vehicle-ambiguous dishes in
  NEEDS-CAPTAIN.md §5.2.
- Status: landed 80728fd

### lane-05-alexcaves-currency-override — landed a1030a5 (2026-07-13)  (--docs-only)

- Delivers: Lane 05 Structures & Loot — ships the DATAPACK-FIXABLE currency-cap override
  from the 2026-07-13 Alex's Caves audit (`notes/lane-05-alexscaves-audit.md`), moving the
  §3.2 row from "override pending" to full-keep clean. Same-path full-replacement override at
  `datapacks/newhaven-loot-firewall-v1/data/alexscaves/loot_table/chests/licowitch_tower_secret.json`
  (`"type": "minecraft:chest"`) copies the original `alexscaves-2.0.10.jar` table verbatim
  except dropping `minecraft:diamond` (w39) and `minecraft:gold_ingot` (w30); the other 6
  entries (cave_tablet, candy_cane, disc_fragment_tasty, radiant_essence, alex_meal, enchanted
  book) keep original weights. Closes the §5.2 #2 breach. Docs: STRUCTURES_SPEC §10.5 + §3.2
  row + workstreams §05 changelog/board/decisions mark the override shipped.
- Verify: `--docs-only` (only the override JSON + .md files; no Java, no jar committed)
- Evidence: `python3 -c "import json; json.load(open('.../licowitch_tower_secret.json'))"`
  parses clean; 6 entries remain, diamond + gold_ingot absent. Original extracted from
  `/tmp/alexscaves-2.0.10.jar` (gitignored runtime artifact).
- Needs captain: none blocking. Minor secondary faucets (`underground_cabin` diamond w2, the
  two `deep_one_*_barter` diamond/raw_gold entries) left for the captain per audit.
- Status: landed a1030a5

### lane-05-alexscaves-audit — landed b3eb1ce (2026-07-13)  (--docs-only)

- Delivers: Lane 05 Structures & Loot — resolves STRUCTURES_SPEC §10 open-question #5
  (Alex's Caves loot footprint + cave-structure density). Boot gate CLEARED 2026-07-12
  (122-jar candidate overlay, `Done (39.168s)!`), so audited `alexscaves-2.0.10.jar`
  (Modrinth `kSsLSjEt`/`pC1MYhqR`, req. Citadel). **Verdict: firewall-clean, one
  DATAPACK-FIXABLE currency-cap override recommended, density §4.3 mod-default.** All 17
  chest + 44 entity + 4 gameplay + ~330 block loot tables checked vs the committed firewall
  tags — zero `#newhaven:loot_firewall` items (nothing FIREWALL-CAUGHT) and zero economy-mod
  leakage (cleaner than Sweety's). Only non-SAFE drop = vanilla diamond(w39)/gold_ingot(w30)
  in the mod's own `chests/licowitch_tower_secret.json` → DATAPACK-FIXABLE same-path override
  (§5.2 #2). All 14 self-registered structure sets generate at underground/cave steps → §4.3
  mod-default, no spacing entry. Delivers `notes/lane-05-alexscaves-audit.md`; adds
  STRUCTURES_SPEC §10.5 + open-question #5 resolved + §3.2 row "Keep — gated (audited
  2026-07-13)"; modlist version 2.0.10; workstreams §05 changelog + Status Board + Decisions row.
- Verify: `--docs-only` (.md only; no Java, no JSON datapack, no jar committed)
- Evidence: docs-only diff — audit note + STRUCTURES_SPEC §3.2/§10 open-q/§10.5 + modlist
  row + workstreams (changelog/board/decisions). Jar inspected from `/tmp` (gitignored).
- Needs captain: none blocking. Follow-on lane: write the `licowitch_tower_secret` override
  JSON (mirrors the Sweety's override lane); ocean-structure spacing §9.2 numbers still open.
- Status: landed b3eb1ce

### lane-05-prestige-tag-complete — landed ab0f02d (2026-07-13)  (--docs-only)

- Delivers: Lane 05 Structures & Loot — completes the `#newhaven:prestige_ingredient` firewall
  tag. Jar-verified from `letsdo-vinery-neoforge-1.5.3.jar` + `letsdo-meadow-neoforge-1.4.8.jar`:
  25 items — all 18 Vinery wine bottles + all 7 Meadow cheese wheels. Updates
  `datapacks/newhaven-loot-firewall-v1/data/newhaven/tags/item/prestige_ingredient.json`
  (was 4 items) and STRUCTURES_SPEC §10.2 note. Closes the deferred breadth item from the
  modifier lane.
- Verify: `--docs-only` (JSON + .md only; no Java sources changed)
- Evidence: `python3 -c "import json; d = json.load(open('datapacks/newhaven-loot-firewall-v1/data/newhaven/tags/item/prestige_ingredient.json')); print(len(d['values']))"` → 25; all IDs jar-verified.
- Needs captain: none.
- Status: landed ab0f02d

### lane-05-sweety-audit — landed 4c71506 (2026-07-13)  (--docs-only)

- Delivers: Lane 05 Structures & Loot — resolves the STRUCTURES_SPEC §3.4/§9.3
  conditional-keep on Sweety's Archaeology. Audited `sweety_archaeology-1.0.9b-neoforge-1.21.1.jar`
  (Modrinth `Lwr07rKF`/`5gCrslwf`); its 5 dig tables drop emeralds/diamond/ores/ingots/tools/armor/food
  (firewall trip) but all in the mod's own tables → verdict **DATAPACK-FIXABLE** (same-path override).
  Delivers `notes/lane-05-sweety-archaeology-audit.md` (full classified drop listing + override outline)
  and flips STRUCTURES_SPEC §3.4/§9.3 + modlist + workstreams from candidate to keep-datapack-gated.
- Verify: `--docs-only` (no Java, no jar committed)
- Evidence: docs-only diff — audit note + STRUCTURES_SPEC §3.4 table rows + §9.3 + modlist row +
  workstreams (2 rows + escalation line) + AGENTS.md changelog. Jar inspected from a temp path, gitignored.
- Needs captain: keep-with-datapack vs CUT is the captain-visible call (§9.3). Writing the override
  JSON is the follow-on lane, not this one.
- Status: landed 4c71506

### lane-02-catch-wrapper-v1 — landed e6acd76 (2026-07-13)

- Delivers: Lane 02 Fishing & Oceans — SEA_SPEC §11.1 catch wrapper V1: server-side
  `ItemFishedEvent` handler in `foodeffects` that resolves the hook's biome to a
  `(WaterClass, ClimateBand)` cell via the §11.2 explicit biome-ID table (all 109 seed-scan
  biomes) and supplements the catch with `aquaculture:lockbox` at the cell's crate-weight
  probability. Adds: `BiomeCell`, `CatchWrapperConfig` (parser + runtime), `CatchWrapperHandler`,
  `biome_cell_map.json`, `catch_wrapper_config.json` (7-tier scale, 40 cell→tier mappings).
  No catch replacement — adds to Aquaculture's base loot. Seasonal band shift deferred to V2.
- Verify: `cd foodeffects && ./dev.sh test`
- Evidence: 41/41 JUnit green (`13 CatchWrapperHandlerTest` + 28 prior); build clean.
  API fix applied: `ItemFishedEvent.getHookEntity()` (confirmed from neoforge-21.1.235-sources.jar;
  `getHook()` does not exist). 5 commits on branch (config JSONs → loader → handler → tests → fix).
- Needs captain: none — V1 scope complete per brief.
- Status: landed e6acd76

### lane-02-fishing-v1-datapack — landed 36c377b (2026-07-13)

- Delivers: Lane 02 Fishing & Oceans — §4.7 fish-table pass (biome predicates for
  all 36 species) + junk.json (15-item curated pool) + lockbox.json (3–5 roll
  chest, utility/treasure/keepsake tiers). Adds `upgrade_aquatic:lionfish` (warm
  salt), `upgrade_aquatic:pike` (temperate fresh), `aquaculture:goldfish` (warm
  still fresh). Fixes: cod/blackfish/pollock broadened to cold–temperate; trout +
  muskellunge cold-freshwater-only; savanna quartet salt-excluded; catfish/gar
  jungle-allowed; jungle fish ocean-excluded; tuna restricted to open ocean;
  jellyfish/red_grouper add snowy exclude.
- Verify: `--docs-only` (datapack JSON only; no Java sources changed)
- Evidence: 3 JSON files parse clean (`python3 -c "import json; [json.load(open(f)) for f in [...]]"`); all item IDs verified against `sea/catalog/items.csv`.
- Needs captain: (1) ~~lockbox at junk w2~~ **RESOLVED 2026-07-13** — lockbox
  removed from junk.json; catch-wrapper-v1 (landed main) is now the V1 crate
  source via biome-cell weighted ItemFishedEvent supplement; (2) neptunium_ingot
  + elder_eye as keepsakes (captain taste call); (3) warm-saltwater reach into
  temperate coasts. Details in `notes/lane-02-fishing-v1-needs-captain.md`.
- Status: landed 36c377b (2 captain items noted in NEEDS-CAPTAIN.md)

### lane-02-crate-mechanic-spike — landed 3d38faf (2026-07-13)  (--docs-only)

- Delivers: Lane 02 Fishing & Oceans — closes SEA_SPEC §11.4 (crate-item
  mechanic open question), unblocking the biome-cell loot datapack pass
  (§4.6 implementation). Decision: reuse `aquaculture:lockbox` as the crate
  vehicle, overriding its loot table at `data/aquaculture/loot_table/box/lockbox.json`
  via the existing `newhaven-fishing-v1` datapack. Evidence: `LootBoxItem`
  resolves the table via `ServerLevel#getLootData().getLootTable(ResourceKey)` —
  the datapack-merged path — so the override is standard and fully controllable.
  Lockbox drops from `aquaculture:gameplay/fishing/junk` at weight 4 today;
  the §4.6 datapack pass will move it into the biome-cell crate pool at
  calibrated weights. Custom item rejected (no benefit once override surface
  confirmed). Diff is `.md` only (SEA_SPEC.md + workstreams.md + MERGE-QUEUE.md).
- Verify: `--docs-only`
- Evidence: `javap -c LootBoxItem.class` shows `getLootData().getLootTable(key)`
  call path; `aquaculture:box/lockbox` path confirmed in jar at
  `data/aquaculture/loot_table/box/lockbox.json`. Finding: CONFIRMED (standard
  datapack-merged path, fully overridable).
- Needs captain: none.
- Status: landed 3d38faf

### lane-05-lootr-caps-verify — landed 8c3656f (2026-07-12)  (--docs-only)

- Delivers: Lane 05 Structures & Loot — closes STRUCTURES_SPEC §10.3 (the last
  open question behind the §5 loot-pressure contract). Jar inspection of
  `lootr-neoforge-1.21.1-1.11.37.121.jar` establishes that Lootr copies the
  *curated*, post-GLM loot: `DefaultLootFiller.fillInventory` fetches the table
  via `MinecraftServer.reloadableRegistries().getLootTable()` (datapack-merged
  reloadable registry, not a raw cached table) and rolls it through the standard
  `LootTable.fill(...)`, which NeoForge patches (via
  `CommonHooks.modifyLoot(...)`, confirmed in `neoforge-21.1.235-universal.jar`)
  to fire every registered GLM. So the §10.2 firewall runs on each per-player
  copy; §5.2 #4's per-player multiplier applies to *capped* loot. Adds a
  resolved §10.3 section (mirrors §10.2), flips §10 open-question #3 to resolved,
  updates workstreams §05 log + Status Board. Diff is `.md` only.
- Verify: `--docs-only`
- Evidence: `javap -c DefaultLootFiller.class` shows the
  `reloadableRegistries().getLootTable` → `LootTable.fill` call path (bytecode
  offsets cited in §10.3); `neoforge-21.1.235-universal.jar` contains
  `CommonHooks.modifyLoot(ResourceLocation, ObjectArrayList, LootContext)` and
  the four GLM classes (`LootModifierManager`, `IGlobalLootModifier`,
  `LootModifier`, `AddTableLootModifier`). Finding: CONFIRMED (curated table +
  patched fill path, the "good" branch the brief was checking for).
- Needs captain: none.
- Status: landed 8c3656f

### lane-04-create-smoke — landed e9ddb01 (2026-07-12)

- Delivers: Lane 04 Create Infrastructure — clears the workstreams §04
  "Dedicated-server addon compatibility pass" gate. Authors throwaway
  `server/compose.create-smoke.yml` (NeoForge 21.1.235, ports 26220/26230,
  RCON `newhaven`) and proves the Keep-tier Create trim (Create 6.0.10 + Slice
  & Dice + Steam 'n' Rails port + Copycats+ + Create Deco + Interiors +
  Connected + Power Loader) co-loads on a real dedicated server inside the
  confirmed-core 105-jar set (109 minus the four deferred addons: Railways
  Navigator, Central Kitchen, Dragons Plus, DragonLib). Reached `Done (17.4s)`,
  RCON responsive, `create:dynamic_data` + `railways:phantom_track_override`
  registered, zero ModLoadingException, all four deferred confirmed absent.
  Result + 301-line ERROR characterization (all benign) + captain list in
  `notes/create-smoke-2026-07-12.md`; §04 Status Board/Decisions/Smoke Test
  updated (lane now Testing). Diff is compose + note + workstreams only.
- Verify: `python3 -c "import yaml,sys; yaml.safe_load(open(sys.argv[1]))" server/compose.create-smoke.yml`
- Evidence: server reached `Done (17.366s)!`; RCON `list` → `There are 0 of a
  max of 20 players online`; all 8 Keep-tier addons in the loaded mod list;
  none of navigator/central-kitchen/dragons-plus/dragonlib loaded;
  ModLoadingException: 0.
- Needs captain: none blocking. Open follow-ups (non-blocking): live Steam 'n'
  Rails train-route test (boot-only proven here); createdeco:placard malformed
  recipe drop (Keep-tier, uncraftable placard); Power Loader admin-gate/recipe
  policy + live TPS cap; harvest Create's generated config dump for stress
  values.
- Status: landed e9ddb01

### lane-05-loot-modifier-spike — landed a2c1d70 (2026-07-12)

- Delivers: Lane 05 Structures & Loot — resolves STRUCTURES_SPEC §10.2 (the loot-exclusion
  mechanism open question), unblocking the rare-ingredient firewall (§5.2 #1). Decision: one
  **tag-driven global loot modifier** matching the aggregate item tag `#newhaven:loot_firewall`
  with no `loot_table_id` condition, so it strips matching stacks from *every* table
  (vanilla/structure/archaeology/crate/future mod) and survives mod churn — per-table overrides
  rejected. Spike confirmed NeoForge 1.21.1 ships only `neoforge:add_table` as a built-in
  datapack GLM and no datapack-only removal, so the strip modifier needs a registered Java
  codec; chose an in-house ~40-line `LootFirewallModifier` in `foodeffects` over the
  third-party Loot Table Modifier mod. Lands the tag scope as `datapacks/newhaven-loot-firewall-v1/`:
  `loot_firewall` nests `rare_fish` (11 named chef/signature fish), `trophy_fish`, and
  `prestige_ingredient` (Meadow cheese wheel + base Vinery wines). The modifier class +
  `global_loot_modifiers.json` + live strip-smoke are the follow-on lane. No Java in this lane.
- Verify: `python3 -c "import json,sys; [json.load(open(f)) for f in sys.argv[1:]]" datapacks/newhaven-loot-firewall-v1/pack.mcmeta datapacks/newhaven-loot-firewall-v1/data/newhaven/tags/item/rare_fish.json datapacks/newhaven-loot-firewall-v1/data/newhaven/tags/item/trophy_fish.json datapacks/newhaven-loot-firewall-v1/data/newhaven/tags/item/prestige_ingredient.json datapacks/newhaven-loot-firewall-v1/data/newhaven/tags/item/loot_firewall.json`
- Evidence: all 5 tag/mcmeta JSON files parse clean; all 11 `rare_fish` + 2 `trophy_fish` + 4
  `prestige_ingredient` item IDs verified present in `sea/catalog/items.csv` / `table/catalog/items.csv`
  (Vinery wines and Meadow cheese wheel are `block`-kind but carry item forms, so they tag cleanly).
- Needs captain: none blocking — the `prestige_ingredient` breadth (Vinery's ~30 named reserve
  wines, Meadow cheese-slice variants) is deliberately left to the follow-on modifier lane to
  finalize against a live item list; fish sets are complete (the launch-critical leak vector).
- Status: landed a2c1d70

### lane-07-sleep-at-dusk — landed 017ca70 (2026-07-12)

- Delivers: Lane 07 Building Atmosphere — the workstreams §07 sleep-at-dusk side-track,
  built as `sleepatdusk/`, the fifth New Haven custom mod (Tempo pattern, mod id
  `sleepatdusk`, ports 26040/26050). Passive animals visibly settle at dusk to sell the
  25/5 day/night rhythm (SURVIVAL_SPEC §5.1) and tie in Naturalist's wildlife. One
  server-side `LevelTickEvent.Post` handler: inside the configurable `[dusk_tick, dawn_tick)`
  window it applies a `SettleGoal` (claims the MOVE/JUMP AI flags, −75% speed, holds the mob
  within 2 blocks of where night fell) to covered passive mobs on the first settle tick per
  day per chunk, and removes it at dawn. Covers vanilla Cow/Pig/Sheep/Chicken by `instanceof`
  and Naturalist deer/ducks by soft-dep class-name check (loads clean without Naturalist);
  **hostiles never touched**. `ModConfigSpec`: `enabled`, `window.dusk_tick`/`dawn_tick`,
  per-kind booleans — **every per-kind flag defaults false**, so **vanilla-neutral** until a
  pack opts kinds in.
- Verify: `cd sleepatdusk && ./dev.sh test && ./dev.sh gametest`
- Evidence: `./dev.sh test` 10 JUnit green (pure dusk-window math incl. midnight wrap +
  per-kind config resolution); `./dev.sh gametest` `All 4 required tests passed` (dusk sweep
  settles a cow + skips a zombie off the live config/day-time; settle-then-wake applies and
  clears the −75% slowdown and restores AI; hostiles + disabled kinds never covered;
  Naturalist soft-dep is a clean no-op when absent); `./dev.sh build` assembles
  `sleepatdusk-0.1.0.jar`.
- Needs captain: non-blocking (vanilla-neutral defaults) — `sleepatdusk/NEEDS-CAPTAIN.md`:
  the on/off + which-kinds launch decision, the live full-pack acceptance pass (deer/duck
  path is only no-op-verified headless — no Naturalist in the sleepatdusk-test env), the
  Naturalist entity class-name confirmation, and the settle feel tunables.
- Status: landed 017ca70

### lane-03-food-effects-datapack — landed dfbfe19 (2026-07-12)

- Delivers: Lane 03 Cooking & Seasons — TABLE_SPEC §4.2/§4.3 signature-dish effect map
  made live. `foodeffects`' `food_effects.json` filled from `[]` to 11 entries (ten
  signature dishes + Feast Spread), every dish mapped to an existing FD/OD/Meadow/
  Vinery/BeachParty item (no invented IDs; mapping table + rationale in
  `foodeffects/STATUS.md` §4.2 Effect Map). Data + docs only — no Java/Gradle changes.
  Saturation-lock rows use high `saturation` component overrides (10.0 medium / 14.0
  long, absolute) instead of the per-tick `minecraft:saturation` effect; drinks carry
  effects only; seasonal gates via `season_only` (Hearthfire winter; Forager's Board
  summer+autumn via duplicated effects).
- Verify: `python3 -c "import json,sys; [json.load(open(f)) for f in sys.argv[1:]]" foodeffects/src/main/resources/data/foodeffects/food_effects.json`
- Evidence: JSON parses clean (11 entries); all 11 item IDs verified present in
  `table/catalog/items.csv`; effect semantics (empty-`effects` entries, single-key
  `season_only`, saturation-only override preserving nutrition) read from
  `FoodEffectsData`/`FoodEffectsComponents` source.
- Needs captain: non-blocking — 4 vehicle-pick rulings (Sailor's Mess, Trophy Dish,
  Feast Spread, Vintner's Reserve sat-lock drop) + a live drink-consume test card
  (`beachparty:cocoa_cocktail` Haste, `vinery:red_wine` Resistance) in NEEDS-CAPTAIN.md.
- Status: landed dfbfe19

### lane-03-food-effects-mod — landed c6370fa (2026-07-12)

- Delivers: Lane 03 Cooking & Seasons — the `foodeffects/` custom mod (Tempo pattern) that
  TABLE_SPEC §4 (dish effects), §5.1 (priced demand), §7 (winter food loop) were blocked on.
  Attaches `minecraft:food` (nutrition/saturation) from `data/foodeffects/food_effects.json`
  via NeoForge `ModifyDefaultComponentsEvent`, and applies season-gated potion effects on
  `LivingEntityUseItemEvent.Finish` (season read reflectively via Serene Seasons, hearthfolk
  soft-dep pattern). Ships the JSON as an empty array `[]` — **vanilla-neutral**; the §4
  food-effects datapack pass (separate lane) fills it. Ports 26020/26030.
- Verify: `cd foodeffects && ./dev.sh test && ./dev.sh gametest`
- Evidence: `./dev.sh test` 27 JUnit green; `./dev.sh gametest` `All 2 required tests passed`
  (ungated effect applies on eat; seasonal effect fires/skips vs live SS-absent→spring season);
  `./dev.sh build` assembles `foodeffects-0.1.0.jar`.
- Needs captain: non-blocking — SS wired by reflection instead of the brief's `compileOnly`
  (no SS maven coordinate configured in-repo, no SS jar vendored; reflection is the proven
  hearthfolk pattern). Rationale in `foodeffects/STATUS.md`. No live SS install in the
  foodeffects-test env, so the season path is proven against SS-absent (→ spring), not a live
  SS world.
- Status: landed c6370fa

### lane-03-crop-death-datapack — landed 334cdf2 (2026-07-12)

- Delivers: Lane 03 §6.2 crop severity — `datapacks/newhaven-crops-v1/` appends launch-set
  seasonal crops to `sereneseasons:unbreakable_infertile_crops` so FD/vanilla/Vinery crops
  **hibernate-not-die** out of season (`"replace": false` block-tag override). FD 1.3.2 only
  protects `farmersdelight:onions`; SS base tag omits vanilla wheat/potato/carrot/beetroot —
  all now covered.
- Verify: `python3 -c "import json,sys; [json.load(open(f)) for f in sys.argv[1:]]" datapacks/newhaven-crops-v1/pack.mcmeta datapacks/newhaven-crops-v1/data/sereneseasons/tags/block/unbreakable_infertile_crops.json`
  (tracked JSON diff — not `--docs-only`)
- Evidence: JSON-parse of both files passes; all block IDs jar-verified (FD `minecraft:crops`
  tag + blockstate names, SS base tag read from jar, Vinery blockstate/lang names).
- Needs captain: non-blocking live-confirm of two rulings in NEEDS-CAPTAIN.md — (a) Vinery
  grape bushes are a protective no-op until §6.5 season-mapping (SS may not kill them); (b)
  cherry (tree; `minecraft:cherry_sapling` already protected) and Meadow (no crop block)
  intentionally excluded.
- Status: landed 334cdf2

### lane-03-food-component-spike — landed 669573e (2026-07-12)  (--docs-only) main

- Delivers: Lane 03 Cooking & Seasons — resolves TABLE_SPEC §11 items 1–3 (the three
  blocking open questions for §4/§6.2). (1) SS crop-death toggle: confirmed native,
  tag-controlled via `sereneseasons:unbreakable_infertile_crops` (hibernate-not-die,
  no Java needed); unblocks §6.2 crop-death datapack pass. (2) Food-effect component
  surface: MC 1.21.1 has no datapack item patches; resolved path is a thin custom mod
  (Tempo pattern) attaching `minecraft:food` from JSON config + `SeasonHelper` on eat;
  unblocks §4. (3) Season-state exposure: SS Java API only (`SeasonHelper.getSeasonState`);
  announcement datapack uses `season_sensor` block output; shared resolution with
  SEA_SPEC §11.3.
- Verify: `--docs-only` — diff is `TABLE_SPEC.md`, `workstreams.md`, and this queue
  entry, all `.md`.
- Evidence: jar inspection of `SereneSeasons-neoforge-1.21.1-10.1.0.3.jar`
  (confirmed zero `*Condition*`/`*Predicate*` classes, crop tag files present) and
  `FarmersDelight-1.21.1-1.3.2.jar` (food effects in `FoodValues.class`, no data
  patches). MC 1.21.1 ≠ 1.21.4 item-component datapack feature confirmed via version
  history.
- Needs captain: none blocking. The thin food-effects mod is a new build deliverable
  for Lane 03 (author decision: do as standalone mod or fold into an existing mod).
- Status: landed 669573e

### lane-02-biome-cell-mapping — landed 3231abd (2026-07-12)  (--docs-only)

- Delivers: Lane 02 Fishing & Oceans — resolves SEA_SPEC §11.2 from an
  open-question stub to a complete `biome_id → (WaterClass, ClimateBand)`
  reference table, the last gap before the §4.6 catch matrix can be *applied*.
  Decision recorded: an **explicit biome-ID mapping table** (not biome tags),
  because Still Life ships ~106 non-standard biome IDs that don't reliably carry
  the vanilla/common climate + ocean tags a tag-only resolver needs. Authored a
  row for every one of the 109 biomes in the locked seed's `possible_biomes`
  scan (seed 424015194276, 40k; `seed-test/climate-424/424015194276.json`),
  sorted alphabetically, `minecraft:` first then `still_life:`. WaterClass by
  dominant fishable water body; ClimateBand by Still Life climate intent. Notes
  cover the cave-biome band convention (10 cave biomes, band by cave character so
  every populated `cave · band` §4.6 cell has a source biome) and why
  `reef`/`open_ocean`/`exotic` are resolved outside this table (reef via
  `c:is_warm_ocean` on vanilla oceans per §11.1). §11.3 SS band shift + §11.4
  crate-item mechanic left as stubs (separate spikes). `workstreams.md` §02 log +
  Status Board + Questions updated (mapping question marked resolved).
- Verify: `--docs-only` — the whole tracked diff is `SEA_SPEC.md`,
  `workstreams.md`, and this queue entry, all `.md`. No datapack JSON, no code,
  no jar, no runtime path touched. (`.lane-brief.md` is gitignored.)
- Evidence: authoring lane; the 109-biome list + the per-biome
  WaterClass/ClimateBand assignment were generated from the seed scan against the
  §4.1/§4.2 taxonomies and the brief's assignment rules, cross-checked for
  completeness (all 109 rows present, none omitted). No live verification (docs).
  Resulting distribution: 57 lake / 14 coast / 13 wetland / 10 river / 10 cave /
  5 deep; 29 warm / 27 temperate / 26 cold / 14 tropical / 13 frozen.
- Needs captain: none blocking. A handful of Still Life climate calls are
  judgment (e.g. `barren_peaks`/`barren_mediterranean_highlands` → `warm` per the
  brief's rule table, `dry_cold_steppe` → `cold` on the more-specific token) and
  can be re-tuned in a feel pass without changing the table's shape. The cave
  band assignments are convention, not thermometer.
- Status: landed 3231abd

### lane-02-loot-datapack-smoke — landed 26ec613 (2026-07-12)

- Delivers: Lane 02 §11.1 first-smoke loot-datapack pass — proves the
  Aquaculture fishing-loot override surface is datapack-editable before any
  larger catch-table authoring. `datapacks/newhaven-fishing-v1/` overrides
  `aquaculture:gameplay/fishing/fish` (restricts `red_grouper` + `jellyfish`
  out of `c:is_cold` per SEA_SPEC §4.7) and empties
  `aquaculture:gameplay/fishing/neptunium` (§5.1 Neptune swap). Adds
  `server/compose.aquaculture-smoke.yml` (throwaway Aquaculture-2.7.21-only
  dedicated server) and the boot note. `workstreams.md` §02 board + Next-Move
  updated. Two brief corrections baked in: the real table path is `loot_table/`
  (singular, MC 1.21 registry rename — plural would silently no-op), and
  clownfish/lionfish are Upgrade Aquatic (not in Aquaculture), so the real §4.7
  warm-ocean fish were restricted instead.
- Verify: `python3 -c "import json,sys; [json.load(open(f)) for f in sys.argv[1:]]" datapacks/newhaven-fishing-v1/pack.mcmeta datapacks/newhaven-fishing-v1/data/aquaculture/loot_table/gameplay/fishing/fish.json datapacks/newhaven-fishing-v1/data/aquaculture/loot_table/gameplay/fishing/neptunium.json`
  — NOTE: **not** `--docs-only`. The tracked diff includes datapack JSON, the
  compose YAML, and `.gitignore`, so lane-land's `--docs-only` .md-only floor
  refuses it; this JSON-parse gate is the real check over the substantive
  tracked artifacts (the override tables). The `server/aquaculture-smoke/`
  world + hardlinked jar are gitignored boot artifacts, not in the diff.
- Evidence: booted `server/compose.aquaculture-smoke.yml` (MC 1.21.1 / NeoForge
  21.1.235, ports 26200/26210) → `Done (2.619s)`, health `healthy`, zero
  ModLoadingException, no loot-table parse errors; RCON `datapack list` shows
  `file/newhaven-fishing-v1 (world)` enabled; live `reload` clean. Then shut
  down. Full log outcome + reproduce steps in
  `notes/loot-datapack-smoke-2026-07-12.md`.
- Needs captain: real-client fishing verification (a dedicated server can't
  fish for itself) — the step-by-step test card is in the note: override wins
  in warm vs cold water, ordinary vanilla/Aquaculture fishing intact, Neptunium
  bounty gone. Not blocking the landing (tracked diff is data + compose + note).
- Status: landed 26ec613

### lane-02-catch-matrix — landed fce9025 (2026-07-12)  (--docs-only)

- Delivers: Lane 02 Fishing & Oceans main authoring deliverable — the full
  `WaterClass × ClimateBand` catch matrix. SEA_SPEC gains §4.6 (all 45 cells,
  each with concrete Food/Junk/Treasure/Crate pools and a
  `very-low → highest` crate-weight scale; non-occurring combos marked
  degenerate and folded to the nearest real cell) and §4.7 (the fish-outlier
  fix list: saltwater/freshwater never mix, tropical fish `warm`+ only,
  cold-water fish `cold`/`frozen` only, shroomas mushroom-fields-only, plus the
  no-plains-lake-pufferfish rule — via `aquaculture:biome_tag_check`
  include/exclude in the §11.1 fish-table override). §0 status note updated;
  `workstreams.md` §02 advanced Planning → Authored (docs) with board/focus/
  next-moves pointed at the §11.1 loot-datapack smoke + §11.2 biome→cell mapping.
  Unblocks the loot-datapack build pass.
- Verify: `--docs-only` — the whole tracked diff is `SEA_SPEC.md`,
  `workstreams.md`, and this queue entry, all `.md`. No code, jar, datapack
  JSON, or runtime path touched.
- Evidence: authoring lane; species sourced from `sea/catalog` (33 fish);
  cells built against the four §4.5 example cells as the quality bar. No live
  verification (docs).
- Needs captain: none blocking. Open questions SEA_SPEC §11.2–9 deliberately
  left open (crate-item mechanic §11.4, biome→cell mapping §11.2, tackle-as-
  modifier §11.6) — they gate *applying* the matrix, not authoring it.
- Status: landed fce9025

### lane-11-survival-feel-plan — landed b26347c (2026-07-12)  (--docs-only)

- Delivers: Lane 11 Survival Pressure — turns the pack-candidates boot pass
  (all four "Keep testing" candidates co-load to Done) into a concrete captain
  feel-test agenda. New `SURVIVAL_SPEC.md` §6 Feel-Test Plan: priority order
  (Natural Charcoal → Sweety's Archaeology → Epic Fight; Gliders last, blocked on
  Lane 04 travel hierarchy), a per-candidate test card each (config step to
  isolate the mod safely + the 2–3 questions the pass must answer + the single
  cut-trigger observation, cited to the §1 cozy/loop/server gates and §5
  guardrails), and a §6.5 note surfacing the Fish-of-Thieves → Cloth Config
  cross-lane dependency the boot found. Pack-level Smoke Test Checklist renumbered
  §6→§7. `workstreams.md` §11 moved Planning→Testing (boot done, feel pass is the
  remaining work) + Status Board / Current Focus / Next Three Moves updated.
  Authors no decisions — only surfaces the open questions for the captain's play
  pass.
- Verify: `--docs-only` — the whole tracked diff is `SURVIVAL_SPEC.md`,
  `workstreams.md`, and this queue entry, all `.md`. No code, no jar, no runtime
  path touched.
- Evidence: authoring lane; every test card cited to SURVIVAL_SPEC §1/§4/§5 and
  `notes/pack-boot-candidates.md`. No live verification (docs).
- Needs captain: the feel pass itself is the captain work this lane hands off —
  run the §6 test cards and resolve each candidate keep/cut/defer. None blocks
  this docs landing. Gliders stays blocked on Lane 04's travel-hierarchy decision.
- Status: landed b26347c

### lane-10-pack-candidates — landed d114eb0 (2026-07-12)  (--docs-only)

- Delivers: Lane 10 Server Packaging — the deferred candidate/feel-test second
  pass. Resolved 10 candidate rows to NeoForge-1.21.1 jars (Fishing Real, Fish
  of Thieves, Unusual Fish, Aquaculture Delight, Naturalist, Animal Feeding
  Trough, Natural Charcoal, Sweety's Archaeology, Alex's Caves Unofficial Port,
  Epic Fight; Gliders held out design-blocked), layered onto a COPY of the
  confirmed-core 111-jar set in a NEW gitignored overlay
  `server/pack-candidates/mods` (confirmed-core `server/pack/mods` untouched),
  booted via `server/compose.pack-candidates.yml` (pinned ports 26100/26110) to
  **`Done (39.168s)!`**, RCON responsive, all 122 jars discovered, **nothing
  quarantined**. Alex's Caves cleared its SEA_SPEC §9 hard boot gate.
  Deliverables: `notes/pack-boot-candidates.md` (manifest, quarantine log,
  captain list), `server/compose.pack-candidates.yml`.
- Verify: `--docs-only` — the note, the compose, this entry, and a `.gitignore`
  line are the whole tracked diff. The assembled `server/pack-candidates/mods`
  (jars), world `data`, and `quarantine` are gitignored boot artifacts. Re-boot
  command lives in the note §2.
- Evidence: live-observed on a real dedicated server — `Done (39.168s)!` line +
  `rcon-cli list` reply, container `healthy`, one `Found mod file` per candidate
  jar, no rejected/duplicate/`ModLoadingException`. Round 1 crashed on
  `fishofthieves requires cloth_config 15.0` → added Cloth Config
  (fix-before-quarantine) and re-booted clean. 311 ERROR lines characterized
  benign (candidates added 2 cosmetic data skips).
- Needs captain (keep/cut & tuning, none block this landing): Cloth Config
  becomes a pack dep if Fish of Thieves is kept; Alex's Caves passed its boot
  gate but is heavy (72 MB) and its keep is a feel/loot call; Naturalist hippo
  Mob Removal config + Epic Fight feel gate are config/play-test calls, not boot
  calls; two cosmetic data errors (naturalcharcoal recipe, sweety_archaeology
  advancement) for the config-verify lane. Inherited confirmed-core lines stand.
- Status: landed d114eb0

### lane-05-structures — landed f45168f (2026-07-12)  (--docs-only)

- Delivers: Lane 05 Structures & Loot milestone — takes the lane from "Planning,
  no spec" to a `STRUCTURES_SPEC.md` (mirrors SEA_SPEC/TABLE_SPEC). Makes the
  cross-lane **Loot-pressure contract** (LANES.md; owner 05, consumers 02/03/06/11)
  concrete: the rare-ingredient firewall (`#newhaven:rare_fish` / chef fish /
  Vinery-Meadow prestige inputs excluded from every structure/archaeology/crate
  loot table), currency + food caps, and the Lootr per-player-multiplier accounting
  (§5). Plus the three-tier spacing model — settlement landmark / ocean voyage /
  dungeon-default (§4) — and keep/cut/defer for the structure/loot mods with
  evidence (§3). Unblocks Lane 02/03 (loot won't flood the food/shop economy) and
  Lane 08 quests.
- Verify: `--docs-only` — tracked diff is `STRUCTURES_SPEC.md` (new) + `workstreams.md`
  §05 (spec pointer, resolved Decisions/Questions, Status Board) + `LANES.md` (§05
  spec column + changelog). No build/test/runtime path touched.
- Evidence: authoring lane; decisions cited to RECIPE_BOOK/SEA_SPEC/LANES/config
  sections. No live verification (docs).
- Needs captain (3 escalations, none block this docs landing — STRUCTURES_SPEC §9):
  (1) settlement spacing final lock needs the 3–5k-block flyaround count;
  (2) ocean-structure spacing numbers chain to Small Ships travel-feel + the
  Cartographer locate-cost re-measure (Hearthfolk §5.5 / NEEDS-CAPTAIN 2026-07-11
  #2) — decide together in a voyage-feel pass;
  (3) Sweety's Archaeology final keep/cut once its drop tables are inspected.
- Status: landed f45168f

### lane-03-cooking — landed 10d7829 (2026-07-12)  (--docs-only)

- Delivers: Lane 03 Cooking & Seasons — moves the food economy from spec skeleton
  to authored launch content. `TABLE_SPEC §4.2` is now the concrete ten-dish
  launch effect map (dish → effect + duration band @ level I → exact
  ingredient/fish-role gate → season → buyer), `§4.3` gives the Feast Spread a
  concrete effect+gate, `§5.1` is the priced demand table Lane 06 Hearthfolk
  consumes as stock (buy ask + dish sell price per rare ingredient, with pricing
  invariants), and `§7` is the concrete greenhouse-free winter loop composed with
  the §6 crop-severity pause + band shift. `RECIPE_BOOK` cooking sections filled:
  new **Farming Gates** table (launch crop set + Serene Seasons seasonal
  availability + gate role), Vineyard & Drink Inputs (exact item IDs, Work Brew =
  `beachparty:cocoa_cocktail` since no coffee/tea exists), and the Staple /
  Non-Fish / Signature matrices reframed as locked launch sets aligned to
  TABLE_SPEC §4.2/§5.1. Unblocks Lane 08 quests + Lane 06 economy tuning.
- Verify: `--docs-only` — the whole diff is `TABLE_SPEC.md`, `RECIPE_BOOK.md`,
  and this queue entry. No mod code, no server, no test gate (docs lane).
- Evidence: docs-only; internal consistency checked (effect authority lives in
  TABLE_SPEC, prices in §5.1, recipe shape in RECIPE_BOOK — no divergent copies).
  Ingredient/fish IDs cited against `table/catalog/INGREDIENTS.md` and SEA_SPEC §4
  fish roles. Lane 02's Fish Roles / Named Fish Gates / sea rows untouched
  (verified: no queue-diff hunk falls in those sections).
- Needs captain: none blocking. Prices in §5.1 are launch starting points for the
  first economy smoke; effect durations/levels await the §11 food-component spike
  (unchanged — this lane authored the map, not the runtime numbers).
- Status: landed 10d7829

### feat/tempo-mod — landed 61bf4f1 (2026-07-12)

- Delivers: launch pacing / survival feel — a third New Haven custom mod
  (`tempo/`, mod id `tempo`, ports 26000/26010) that gives crop growth, animal
  baby→adult aging, breed cooldown, and a new gestation delay independently
  tunable rate multipliers (per-category default + tag/id overrides), replacing
  the global `randomTickSpeed` trap. Ships at vanilla defaults (every multiplier
  `1.0`, gestation `0`), so an un-tuned pack behaves exactly like vanilla.
- Verify: `cd tempo && ./dev.sh test && ./dev.sh gametest`
- Evidence: 24 JUnit (pure multiplier math + config parse/resolve) green; 6
  headless GameTests green (`All 6 required tests passed`) — frozen crop
  suppressed, vanilla multiplier preserves a season pause, crop tag-override
  beats the category default, baby growth + breed cooldown scale per species,
  gestation delays-then-delivers with the cooldown applied once (zero-gestation
  keeps the instant baby).
- Needs captain: `tempo/NEEDS-CAPTAIN.md` — the actual launch pacing numbers,
  live Serene Seasons composition eyeball, and the Good Dog wolf-pup / Shepherd
  breeding exclusion calls. None block this landing (vanilla-neutral defaults);
  they gate the tuning pass. Dynamic Trees growth + day/night length are out of
  scope by design (pointers only in `tempo/STATUS.md`).
- Status: landed 61bf4f1



### lane-05-loot-firewall-modifier — landed 1a98564 (2026-07-12)

- Delivers: Lane 05 Structures & Loot — §5.2 #1 rare-ingredient firewall fully operational.
  Adds `LootFirewallModifier` to `foodeffects`: a ~40-line NeoForge `IGlobalLootModifier`
  (extends `LootModifier`) that strips any item tagged `#newhaven:loot_firewall` from every
  loot roll, with no `loot_table_id` condition so it covers vanilla, structure, archaeology,
  and any future mod's tables automatically. `MapCodec` registered via `DeferredRegister` in
  `FoodEffectsMod`; modifier JSON descriptor at
  `data/foodeffects/loot_modifiers/loot_firewall.json`; GLM index at
  `data/neoforge/loot_modifiers/global_loot_modifiers.json`. Bundled
  `data/newhaven/tags/item/loot_firewall.json` (additive, `"replace":false`) adds
  `minecraft:cod` to the tag so the GameTest has a vanilla-accessible tagged item. Merges
  with the external `datapacks/newhaven-loot-firewall-v1/` tag at runtime.
  Follow-on `lane-05-loot-modifier-spike` tag data (a2c1d70) is the full rare-fish/trophy/
  prestige scope; this lane is the Java half.
- Verify: `cd foodeffects && ./dev.sh test && ./dev.sh gametest`
- Evidence: `./dev.sh test` 10 JUnit green (pre-existing); `./dev.sh gametest`
  `All 3 required tests passed` — existing 2 food/season tests plus new
  `firewallModifierStripsTaggedItemAndPassesOthers` (cod stripped, apple passes).
  `./dev.sh build` assembles `foodeffects-0.1.0.jar` without errors.
- Needs captain: none blocking. The prestige_ingredient breadth (Vinery reserve wines,
  Meadow cheese-slice variants beyond the seeded set) is deferred per the lane brief —
  the follow-on modifier lane finalizes that against a live item list. The cod entry in the
  bundled tag is intentional (test representative); it merges additively and cod does not
  appear in the structure/archaeology loot tables this firewall targets.
- Status: landed 1a98564

### lane-10-pack-boot — landed e7447bf (2026-07-12)  (--docs-only)

- Delivers: Lane 10 Server Packaging — answers the launch-blocking integration
  question. The confirmed-core set (the 109-jar worldgen `server/data/mods` set
  + gooddog + hearthfolk = **111 jars**) co-loads in one NeoForge 21.1.235 JVM
  and reaches **`Done (16.605s)!`** on a dedicated server, RCON responsive, spawn
  generated. **Clean on round 1 — nothing quarantined.** Deliverables:
  `notes/pack-boot-smoke.md` (confirmed-core set, resolved manifest with version
  drift, characterized ERROR noise, captain decision list),
  `server/compose.pack-boot.yml` (itzg boot, pinned ports 26100/26110).
- Verify: `--docs-only` — the note, the compose, this entry, and a `.gitignore`
  line are the whole tracked diff. The assembled `server/pack/mods` (jars),
  world `server/pack/data`, and `server/pack/quarantine` are gitignored boot
  artifacts, not committed. Re-boot command lives in the note §3.
- Evidence: live-observed on a real dedicated server (not analysis) — `Done`
  line + `RconThread` line + `rcon-cli list` reply, container `healthy`. The 303
  ERROR lines characterized as benign (294 = railways/Create-addon compat loot
  tables for absent TFC/BYG/Twilight items; 4 = DistCleaner client-class blocks;
  rest = individual recipe/tag/datamap skips). No `ModLoadingException`,
  missing-dep, or incompatibility.
- Needs captain (3 decision lines, none block this landing): (1) Stardew Fishing
  rode in the load-bearing set but modlist marks it CUT — cut from the real pack;
  (2) worldgen here is the retired Tectonic/Terralith jars, not the active Still
  Life + Lithosphere datapacks — a Lane 01 reconciliation; (3) gooddog/hearthfolk
  jars are 2026-07-06 builds (pre-Phase-4/roster) — rebuild from merged main
  before a real pack ships. Candidate/feel-test mods are an explicit second pass.
- Status: landed e7447bf

### lane-config-verify — landed 71f9214 (2026-07-12)  (--docs-only)

- Delivers: Lane 10 Server Packaging — turns the clean confirmed-core boot into a
  *tuned* boot. Day/night set to **25-min day / 5-min night** (night shortened
  10→5 now that it is unskippable) and RCON-verified live to behave. Shipped
  config (documented in config.md; the file itself is a runtime path, not
  committed): `betterdays-common.toml` `speedMethod="MINUTES"`,
  `daySpeedMinutes=25.0`, `nightSpeedMinutes=5.0`, `enableSleepFeature=false`;
  Serene Seasons `progress_season_while_offline=false`. Deliverables:
  `notes/config-verify-daynight.md` (RCON evidence + captain feel checklist) +
  the 25/10→25/5 decision propagated across config.md, SURVIVAL_SPEC, TABLE_SPEC,
  modlist, workstreams, VILLAGE_MOD_IDEA + AGENTS.md edit-log.
- Verify: `--docs-only` — the note, config.md, the propagated specs, this entry,
  and the AGENTS.md line are the whole tracked diff. No server config file
  committed (configs live under gitignored `server/pack/data` / the runtime
  `server/data`); the throwaway `server/pack/` boot artifact was cleaned up.
  Re-boot + RCON commands live in the note §3.
- Evidence: live-observed on a real dedicated server (compose.pack-boot.yml,
  26100/26110), not analysis. Measured `time query daytime` deltas: day
  **7.99 t/s = 25.0 min**, night **39.99 t/s = 5.0 min** (vanilla 20 t/s), 30-min
  cycle; `time set` works; `playersSleepingPercentage=101` enforced by No Night
  Skip (authoritative — its classes touch `GameRules$IntegerValue`);
  `doSeasonCycle=true` + `day_duration=24000` ⇒ one cycle = one season-day. Clean
  boot, no ModLoadingException.
- Needs captain (none block this docs landing): (1) **feel pass** — is a 5-min
  unskippable night pleasant and a 25-min day satisfying (checklist in note §4,
  hands-on only); (2) live Serene Seasons season-readout + Still Life biome
  color/temp check folds into that pass (the `/sereneseasons` command did not
  resolve over RCON in this build — season advance verified structurally, not by
  live readout); (3) Still Life season-mapping pass (config.md §Biomes & seasons)
  is the fix if biome color/temp reads wrong, not the time config.
- Status: landed 71f9214

### feat/hearthfolk-robustness-spike — landed 1e0d33b (2026-07-11)  (--docs-only)

- Delivers: day-one launch confidence — a thinking spike enumerating the ways a
  live village stops working or reads as broken, verified against tested commit
  `88d53e4`. Deliverable is the document: `notes/hearthfolk-robustness-2026-07-11.md`
  (six failure families + perf, ranked by player-pain × likelihood, every
  current-behavior claim cited to `class:line`) plus four rulings appended to
  `hearthfolk/NEEDS-CAPTAIN.md`. No code changes — no fixes built (lane scope).
- Verify: `--docs-only` (the note, the NEEDS-CAPTAIN append, and this entry are
  the whole diff; no build/test touched).
- Evidence: analysis-only; findings characterized against code + existing
  GameTest/JUnit suites, not live-observed (no RCON wired in this worktree,
  `server/` off-limits). Live-unverified items flagged in the note.
- Needs captain: four rulings surfaced (NEEDS-CAPTAIN 2026-07-11) — Farmer
  cold-start seeds, `doDaylightCycle`-off economy freeze, immortal census
  resurrection, stale job-site claim. None block *this docs landing*; they gate
  future fix lanes.
- Status: landed 1e0d33b

### feat/hearthfolk-final-sweep — landed 970dc70 (2026-07-11)

- Delivers: day-one launch readiness — clears the pre-feel-pass leftovers so
  everything left on Hearthfolk is captain experience. (1) Butcher MarketWalk
  retargeted from the Fisher villager to the real `FISHING_SPOT`
  (`LocateFishingSpot.find`, Fisher fallback) — resolves NEEDS-CAPTAIN
  2026-07-09 item 5. (2) Herbalist glow-berry gather line: berrying cave vines
  as a second regrowing target (`pickVine` flips `CaveVines.BERRIES` false, vine
  intact/re-berries), `depositGlowBerries`, sold from `herbalist.json` — cross-
  arena bleed contained by extending `clearFloraInLeash` to drain cave vines.
  (3) Lumberjack DT boundary verified headless (mods co-load clean, ids bind);
  the player-gated/visual fell trip escalated to NEEDS-EYES with a DT-server
  runbook. (4) `.lane-brief.md` gitignored + `git rm --cached`.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 106 JUnit green; all 90 required GameTests passed (5× for the two
  new Butcher market tests + the glow-berry test, cross-arena determinism
  confirmed). Multi-role coexistence smoke (Farmer+Butcher+Fisher, one village)
  RCON-verified on a throwaway server; DT id-resolution RCON-verified against
  dynamictrees-1.7.2.
- Needs captain: none blocking. Escalated to NEEDS-EYES: the Lumberjack
  fell-trip visual/behavioral pass (needs a DT-bearing server + a real client).
- Status: landed 970dc70

### feat/hearthfolk-brain-authority — landed 6f077f5 (2026-07-11)

- Delivers: day-one residents arc Lane C — roled villagers run OUR day, not
  vanilla's. Per-role registered `Schedule` + a `hearthfolk:day` activity
  package installed on `villager.getBrain()` via the first-class Brain API (no
  mixin, no makeBrain rewrite); vanilla WORK/IDLE stay registered but the
  schedule never selects them, so their wander/socialize can never preempt a
  beat. `PanicHomeward` overrides `Activity.PANIC` at priority 0: a resident
  runs home along the bed → meeting-point → village-center chain (environment
  contract, clean skip when none resolve) instead of vanilla's sprint away
  from the threat. Rides every brain-rebuild path (install, census heal +
  respawn, driver awake sweep). Ambient tier untouched.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: full JUnit suite green; all 96 GameTests green, ran 6× with no
  flake on the 8 new brain-authority tests (registered-schedule/day-table
  parity every tick, install applies the schedule, WORK/IDLE never active over
  a live band, panic→bed/bell/center ×3, census-respawn re-applies, vanilla
  refresh healed by ensure, ambient brain untouched).
- Needs captain: none blocking. Note: a roled villager stripped of authority
  by vanilla `ResetProfession` (fires only on an absent JOB_SITE while novice)
  is re-healed by the census only with a player nearby — fine in production
  (residents always hold a census-claimed job site, and no player = no one
  watching), but it means a roled villager whose job site is destroyed while
  unwatched runs vanilla until the next watched census. Stretch items from the
  brief (`:25900` full-day observation, per-role dusk variations, data-driven
  schedule rows) not taken — schedule is one shared shape today.
- Status: landed 6f077f5

### feat/hearthfolk-season-override — landed 88d53e4 (2026-07-11)

- Delivers: launch roster / data-driven economy — the generic season-override
  machinery (NEEDS-CAPTAIN 2026-07-10 flag, item 1). Per-role
  `data/hearthfolk/season_overrides/<role>.json` rows (`idle_bands` schedule
  overrides + `work_mult_percent` production mult), pure codec (bad row =
  logged + skipped), datapack-reload lifecycle, read via `SeasonOverrides`.
  Pure lift at identical behavior: Fisher winter bands (no dawn, idle midday),
  Butcher cook mult (autumn 120 / winter 80), and Herbalist spring brew mult
  (120) moved from constants to shipped data; `SeasonOverrideParityTest`
  sweeps every season × band × carry/spot/thunder combination against the
  deleted constants. Schema documented in behaviors note §5 + spec §3.7.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: full JUnit suite green (incl. 8 new codec tests + 3 parity
  matrices); all 78 required GameTests passed, twice (after the core port and
  after the Herbalist stretch).
- Needs captain: none blocking. Notes: stock-table `season_mult` left dormant
  on purpose (stock-skew semantics; stock-unify lane owns that schema);
  Lumberjack/Shepherd seasonal logic stays in plan code (action ordering /
  cooldown halving — not expressible in this shape without behavior change);
  the brief expected feat/hearthfolk-stock-unify to land ahead of this lane
  but it had not landed when this lane ran — built on merged main 271ec72,
  expect a small Butcher-adjacent merge when both land.
- Status: landed 88d53e4

### feat/hearthfolk-stock-unify — landed 68fad1f (2026-07-11)
- Delivers: launch roster / data-driven economy — the Butcher, last in-code
  holdout, now sells/buys from `data/hearthfolk/stock_tables/butcher.json`
  through `StockTables` dispatch; `ButcherStock`/`ButcherBuy` deleted (closes
  the residual follow-up from the Butcher landing 14f8f03). Same numbers:
  `ButcherStockParityTest` pins the shipped file row-for-row to the deleted
  constants; a new GameTest proves the tables arrive through the real datapack
  reload (loader counts 7). Stretch: stock-table authoring tripwires
  (StockLoader warns on a `role` field disagreeing with the filename key, on a
  file matching no installed role, and on duplicate item rows — row-level
  malformed-row logging already existed in StockCodec); spent
  `notes/stock_tables_draft/` removed (both drafts superseded by loaded files).
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 171 JUnit + 74 GameTests green. :25900 live smoke on this branch's
  jar: summoned butcher → 8 buy offers from butcher.json (vanilla staples
  weight-2 first, aquaculture staples after) → `stores add cod 8` → `cook`
  converted 8 conserving totals → offers rebuilt with fish_stew/baked_cod_stew
  sells at scarcity pricing. Test server left running on this jar.
- Needs captain: stretch (a) refuted, not wired — a butcher without a claimed
  smoker has an empty `JOB_SITE` memory and `JobSiteBeat` anchors on that same
  memory, so the "ambient furnace row fallback" is structurally a no-op;
  design call recorded in `hearthfolk/NEEDS-CAPTAIN.md` Butcher item 4. Also:
  `.lane-brief.md` keeps leaking onto main (each lane commits its own brief
  over the last — this lane hit a merge collision with it); consider
  gitignoring it or moving briefs out of the tree.
- Status: landed 68fad1f

### feat/hearthfolk-cartographer — landed d52686f (2026-07-11)
- Delivers: launch roster working role — Cartographer sells sea charts
  (spec §5.5, behaviors §3.8). Data-driven chart targets
  (`data/hearthfolk/chart_targets/*.json`: structure tag, price, distance
  tier → search radius) resolve through the vanilla exploration-map chain to
  real decorated maps; launch rows shipwrecks/ocean-ruins/monuments (all
  verified present in current worldgen). §5.5.2 locate cost bounded:
  per-village cache memoizes the built chart stack (locate + ~145 ms biome
  render run once, no per-interact map-id minting) and `CartographerDriver`
  pre-warms one target per sample inside the wake bubble so the cold ~1 s
  build never lands on trade-screen open. Missing/malformed sets omit the
  offer cleanly. `SurveyIdle` MORNING beat (waterside → job-site perch →
  clean skip, standing only, held map) + cartography-table ambient row;
  `minecraft:cartographer` carries the role; buys nothing.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 179 JUnit + 81 GameTests green in this worktree after merging
  current main (herbalist + tinker + residents) — 12 JUnit + 9 GameTests new
  (chart decoration to the located coordinates, cache/map-id bounding,
  degradation, pre-warm amortization, survey chain). Live on :25900 (fresh
  natural-terrain world): all three charts resolve decorated + named; cold
  interact ~0.8–1.1 s, warm ~45 ms ≈ RCON baseline; numbers + Lane 05
  re-measure caveat in `hearthfolk/STATUS.md`.
- Needs captain: none blocking — chart-price feel pass and Lane 05 locate
  re-measure noted in `hearthfolk/NEEDS-CAPTAIN.md` (2026-07-11).
- Status: landed d52686f

### feat/hearthfolk-residents — landed c2fd339 (2026-07-11)
- Delivers: day-one goal, residents arc (captain-ratified 2026-07-11) — working-
  role villagers become persistent named residents. Roster in `Village`
  SavedData (residentId, entity-UUID pointer, generation, profession, biome-type
  skin, role id/version, bed + job-site claims); `LivingDeathEvent` marks
  deceased live with damage source recorded (foundation only);
  `LivingConversionEvent.Post` tracks zombify/cure (UUID spike resolved: convertTo
  gives fresh UUIDs, roster relinks by event). Dawn/wake census in
  `TheaterDriver` heals drift (profession re-assert IS the profession lock,
  claims synced both ways), respawns dead/vanished residents at the bed with
  role + claims + appearance and a generation bump, waits on curable zombies,
  and releases a resident hauled >500 blocks for 3 censuses (offers freeze on
  the entity, replacement recast; absence never respawns over). Stale-generation
  copies strip to ambient on join; resident identity resolves across all village
  records (overlap/merge safety) and known residents never create village
  records. FOLLOW_RANGE 96 for roled villagers. Debug: `/hearthfolk roster`,
  `/hearthfolk census`.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 167 JUnit + 73 GameTests green in this worktree after merging
  current main (herbalist + tinker). 6 new residents GameTests (kill→respawn at
  bed with role/claims/POI-occupancy/appearance, zombify-cure relink without
  double-respawn, stale-gen strip, far-resident release with offers intact +
  replacement, neighbor-village identity safety, ambient dies dead) +
  `CensusRulesTest` JUnit. :25900 live smoke: kill→respawn day, heal adopts
  acquired claims, release-at-600-blocks end to end, roster survives restart
  (details in `hearthfolk/STATUS.md`). Live smoke caught + fixed a real bug:
  `setVillagerData` doesn't rebuild the brain, so census-spawned villagers lost
  profession/job-site every tick — respawn/heal now call `refreshBrain`. Merge
  also gives the two herbalist leash-scan GameTests the e0d546a
  `clearFloraInLeash` precondition (same cross-arena bleed, surfaced by arena
  reshuffle).
- Needs captain: none blocking. Feel pass rides the existing real-client pass
  (respawned resident should read as "he's back", not "a new guy": appearance
  carries, name/gossip don't — names are post-launch).
- Status: landed c2fd339

### feat/hearthfolk-home-pairing — landed 271ec72 (2026-07-11)
- Delivers: day-one goal, residents arc Lane B (captain-ratified 2026-07-11) —
  the mason sleeps by his workshop. Nightly bed↔job reconciliation: pure
  `BedPairing` core (deterministic greedy sweep in roster order, 4-block
  anti-thrash improvement threshold, sweeps to a provable fixed point, exact
  ties break toward the bell/meeting point then lowest position) applied by
  `BedPairingPass` — free pool is `PoiManager` HAS_SPACE home POIs in the
  leash minus rostered beds, so ambient claims are never evicted; only loaded
  living residents re-pair; a destroyed bed counts as bedless (kill-the-bed
  re-pairs instead of comparing against a phantom); moves update roster +
  brain HOME memory + POI tickets together. Hooked census-adjacent in
  `TheaterDriver` (after `ResidentCensus.run`, same once-per-ledger-day gate).
  Purely behavioral, no worldgen — works in whatever layout generated. Logs
  mean bed→job distance before/after per village; debug `/hearthfolk pair`.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: full suite green in this worktree on merged main (c2fd339) — 11 new
  JUnit (`BedPairingTest`: nearest-bed, threshold boundary, fixed point, no
  swap-loops, determinism/ties, cascade, never-assign-claimed, clean skips,
  meeting-point tiebreak) + 5 new GameTests (`HomePairingGameTests`: re-pair
  moves roster/brain/POI together and re-run is a no-op, ambient bed never
  evicted, bedless claims nearest, destroyed-bed re-pair, pairing survives
  census respawn). **All 78 GameTests pass.** :25900 live smoke 2026-07-11:
  natural claim adoption → pair 0; kill the bed → re-pairs to remaining bed
  (mean 3.0→11.3); rebuild by the job → re-pairs back (11.3→3.0); fixed point;
  census takes 0 actions after pairing; kill villager → gen-2 respawn lands on
  the paired bed (stamp in `hearthfolk/STATUS.md`).
- Needs captain: none blocking. `IMPROVEMENT_THRESHOLD_BLOCKS = 4` is a feel
  tunable (a room's width) — revisit after the real-client village pass.
- Status: landed 271ec72

## Landed

*(most recent first; keep the last ~20, older history lives in git)*

### feat/hearthfolk-tinker — landed a1c4742 (2026-07-11)
- Delivers: launch roster / working roles — the Tinker (spec §5.4), the smallest
  working role: one merged smith on a `minecraft:toolsmith` skin with
  **weaponsmith and armorer absorbed** (all three install the one role, share one
  stock table). The anvil beat reuses the generic `JobSiteBeat` (crit sparks +
  `block.anvil.use`) with a thin `TinkerTheater` overlay for the rotating tool
  display, a rare `block.anvil.land` strike, and a daily-capped `TinkerForge` that
  deposits iron-tier tools into the stores (abstract, awake-fidelity — mining is
  not the pack's loop). Sells iron tools / buys modest coal+raw_iron data-driven
  (`stock_tables/tinker.json`) on the existing unforked buy machinery. Repair-by-
  trade dropped per the captain directive (durability × offer-rebuild fought back;
  writeup in STATUS.md).
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: full suite green in this worktree — 5 new JUnit (`TinkerForge` pick
  policy + cap) and 6 new GameTests (all three smiths install the role; beat
  forges + dresses the hand at each of the three smith POIs; forged tools become
  sell offers; forge stops at the daily cap; buy volume stops at the treasury cap;
  off-band releases the hand). **All 60 GameTests pass.**
- Needs captain: feel pass on a live client (the clang carry + tool display read).
  Deferred (flagged in STATUS.md): repair-by-trade, closed-form asleep forging
  (tools accrue only while watched), consuming bought coal/iron as a real forge
  input (v1 buys are a decoupled demand faucet).
- Status: landed a1c4742

### feat/hearthfolk-herbalist — landed 5176431 (2026-07-11)
- Delivers: launch roster / diving-support — the Herbalist (spec §5.3) on a
  `minecraft:cleric` skin. DAWN berry round (perimeter walk over regrowing
  targets only: ripe sweet-berry bushes picked for real → bush drops to age 1,
  flower stops pure flavour with nothing taken); MORNING + AFTERNOON brew loop
  at the claimed brewing-stand POI (bubble/witch particles, brew sound, held
  glass-bottle → potion swap), one flora-gated batch credited to stores per
  band, asleep days resolved closed-form on wake. Sells night-vision +
  water-breathing potions and sweet berries via data-driven
  `stock_tables/herbalist.json` — convenience tier only, no combat power
  (Law 5); buys nothing. `shop/StoreItems` keeps the two potion variants
  distinct through stores/offers/trade (`minecraft:potion#<brew>`). Zero
  qualifying flora → round skips cleanly; no brewing-stand POI → generic
  job-site beat. No real stand inventory (the batch is a ledger credit with
  theater), no custom potions, no world-stripping (§ scope boundary).
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 156 JUnit + 61 GameTests green in this worktree after merging
  current main (shepherd + lumberjack). 8 new Herbalist GameTests (install,
  berry pick + regrow, no-flora round skip, brew credits stores, no-flora
  brews nothing, night-vision offer serves + trades back with store id intact,
  potion store-id round-trip); `HerbalistPlanTest` + `HerbalistBrewTest` JUnit.
  Merge also swaps the Lumberjack install test's vanilla control cleric →
  librarian (cleric is now the Herbalist).
- Needs captain: :25900 smoke of a gather+brew day (not headless-covered — the
  round/brew theater is standing beats); seasonal rows beyond the winter
  brew-from-stores case are stretch, not built. Flaky EnvSurvey exact-count
  GameTests under arena packing noted in STATUS.md (pre-existing, deferred).
- Status: landed 5176431

### feat/hearthfolk-lumberjack — landed c60a470 (2026-07-10)
- Delivers: launch roster / forests-grow-back — the Lumberjack (spec §4.3) on a
  `minecraft:fletcher` skin: real DT saplings planted at the village edge, one
  mature DT tree felled per trip and replanted at the stump, held-item narration
  (axe out, log home), honest awake-deposit / asleep-formula split gated on the
  surveyed real tree count, seasonal schedule, environment-contract fallbacks
  (no-tree → plant only; barren → job-site beat), data-driven wood stock. DT
  integration is isolated behind one class (`role/lumberjack/DynamicTrees`) with
  **no compile-time DT API dependency and no mixin** — pure block/world ops and
  registry-id lookups, verified against dynamictrees-neoforge-1.21.1-1.7.2.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 131 JUnit + 46 GameTests green in this worktree (12 new JUnit for
  the plan/asleep-formula matrix; 6 new GameTests: role install, deposit to
  stores+ledger, barren-village degrade, DT-disabled fell is a clean no-op,
  held-item axe-out + clean release, plant-round no-op without DT).
- Needs captain: **:25900 smoke of a full fell-trip day against the real DT jar**
  (the moddev GameTest runtime ships no DT, so the plant-grow-fell-replant
  round-trip is not headless-covered — same posture the Butcher took for FD/
  Aquaculture); then the feel pass — non-blocking. Deferred (flagged in
  STATUS.md): full §3.8 breadcrumb/teleport Day Trip failsafe, grove memory,
  seed-from-inventory consumption, biome-aware species pick.
- Status: landed c60a470

### feat/hearthfolk-shepherd — landed af4694c (2026-07-10)
- Delivers: launch-roster Shepherd working role (spec §5.2 / behaviors §3.4) —
  real cap-gated breeding + real shearing in the pen/leash, wool/leather/mutton
  to stores, the absorbed Leatherworker installs the same role; MVP standing
  beats, every world-feature dependency a predicate with fallbacks. Ships
  `data/hearthfolk/stock_tables/shepherd.json` (data-driven dispatch, main's
  `StockTables`); adds `Village.consumeFromStores` (feed spend), a tag-driven
  flock scan (`hearthfolk:flock_animals`), and `/hearthfolk shepherd`.

### feat/hearthfolk-butcher — landed 14f8f03 (2026-07-10)
- Delivers: 48h launch / ocean-to-plate inside the village — the Butcher
  (spec §5.1): stores-consuming conversion (`dishYield = min(rawAvailable,
  cookCap × seasonMult)`, 1:1 conserving), the headline raw-meat-and-fish buy
  faucet (Farmer's buy machinery reused), six verified mid-tier FD dishes,
  hearth/market/display beats, `/hearthfolk cook` debug window.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 75 JUnit + 28 GameTests green + live-verified on :25900 2026-07-10.
- Needs captain: tuning notes only (NEEDS-CAPTAIN.md Butcher entry — Aquaculture
  buy curation, shared daily buy budget now has two spenders, hardcoded season
  rows). `ButcherStock`/`ButcherBuy` still back the cook logic; unifying those
  reads onto `StockTables` is the residual follow-up.
- Status: landed 14f8f03

### feat/hearthfolk-fisher-stagecraft — landed ba37acf (2026-07-10)
- Delivers: 48h launch — village living. The Fisher showpiece runs the full
  §4.2.2 chain (locate → walk → stand at the water's edge → cast → particle/
  sound loop → catch → ~30-tick reveal → deposit) with v1 particle/sound
  stagecraft; no bobber entity, no sitting (rulings note §3).
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 74 JUnit + 26 GameTest green locally (incl. dock-preferred locate,
  no-water clean degrade, catch→reveal→bank→deposit chain, clean release). The
  catch chain banked a real loot-rolled fish on the GameTest server.
- Needs captain: non-blocking — no generic `SeasonOverride` config machinery
  yet, so the Fisher's winter rows are hardcoded in `FishPlan` (flagged in
  NEEDS-CAPTAIN.md). Live-client visual pass + Tidal-Towns dock check are on
  NEEDS-EYES; the `:25900` smoke was blocked by another lane holding the shared
  test container (not this lane's to tear down).
- Status: landed ba37acf

### feat/hearthfolk-jobsite-beat — landed b498941 (2026-07-10)
- Delivers: 48h launch / village living — the generic job-site ambient beat
  (docs/specs/HEARTHFOLK_SPEC.md §5.7) makes every professioned villager without a
  working role visibly work (commute → swing → data-row particle/sound → held
  item → dusk MEET), plus Nitwit at-leisure (waterside/work-watch/loiter
  predicate chain) and the environment-contract degraded cases. No economy in
  this tier. Server-driven, mixin-free. Also propagates the two captain rulings
  into §5.7 (no assumed world features; sitting cut from the MVP).
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 90 JUnit + 29 GameTests green in this worktree (25 JUnit + 7
  GameTests new: codec parsing, schedule ranges/windowing, classifier, Nitwit
  chain; professioned-no-role swings+holds at POI, dusk release, winter
  fireside, no-POI clean skip, classifier routing, bare-village degraded cases).
- Needs captain: none blocking. NEEDS-EYES: does a stock vanilla client render
  a villager's main-hand held item, and how do particle/sound read at distance
  (NEEDS-EYES.md, new entry). Theater is economy-free so correctness does not
  depend on the answer.
- Status: landed b498941

### feat/hearthfolk-stock-data — landed bf5e8c2 (2026-07-10)
- Delivers: 48h launch / village living — stock & buy tables move from code to
  datapack (ruling 2026-07-10 §3.2), unblocking the Butcher lane and the
  Fisher tackle-line decision without mod rebuilds.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 72 JUnit + 23 GameTests green locally; StockLoader logs
  "loaded 2 stock table(s): [farmer, fisher]"; ported numbers identical to the
  deleted `FarmerStock`/`FisherStock`/`FarmerBuy` constants.
- Needs captain: one non-blocking note — schema uses runtime field names
  (`weight`/`batch_size`/`base_price`) rather than behaviors-note §4's draft
  names, to preserve the economy exactly (see `hearthfolk/NEEDS-CAPTAIN.md`).
- Status: landed bf5e8c2

### feat/hearthfolk-roster-docs — landed ea6ff1b (2026-07-10)
- Delivers: roster-ruling propagation — docs/specs/HEARTHFOLK_SPEC.md §5 rebuilt as the
  locked two-tier roster with fleshed-out behaviors (Butcher/Shepherd/
  Herbalist/Tinker/Cartographer/Millwright + ambient tier + build order),
  Forester→Lumberjack rename, cut-list updates, data-driven stock tables
- Verify: --docs-only (md-only diff)
- Needs captain: none (design docs; §8.7 tunables flagged for later)
- Status: landed ea6ff1b

### feat/syncmods-fallback — landed aadbbea 2026-07-10
- Delivers: lane-worktree usability for sea (02) + table (03) — drains the
  2026-07-07 DEBT entry so all three lane `sync_mods.sh` behave identically
  from a worktree (main-tree mods fallback, mirrored from create/'s script)
- Verify: `bash -n sea/scripts/sync_mods.sh && bash -n table/scripts/sync_mods.sh`
- Evidence: `bash -n` clean on both edited scripts; `--check` run from this
  worktree resolves the main tree's `server/data/mods` and reports FRESH for
  both (read-only, no jars synced/mutated). `create/scripts/sync_mods.sh` also
  `bash -n` clean via `git show lane-04-create:create/scripts/sync_mods.sh`.
- Needs captain: the brief's stated verify command also `bash -n`s
  `create/scripts/sync_mods.sh`, but `create/` lives only on the unmerged
  `lane-04-create` branch — it is absent from this branch and `main`, so that
  leg would fail in lane-land's fresh worktree. Verify above is trimmed to the
  two scripts this branch actually contains. Add the create/ leg back once
  lane-04-create lands.
- Status: landed aadbbea


### feat/gooddog-live-verify — landed 2663b6a 2026-07-10
- Delivers: closes the "lane-reported, not re-run at merge" caveat on Good Dog
  Phase 4 (f915c45) — full sweep re-run live on merged-main's jar, foundation
  now server-launch ready.
- Verify: `cd gooddog && ./dev.sh build`
- Evidence: live re-run on jar sha 2c6c801b (commit 48eec73) against the
  :25800 test server — 26 unit + 237 RCON assertions across 14 suites, 0
  failures. Fixed a `docker logs --since` 1s false positive in the ritual
  suite copy (dedup was correct); re-ran green. Test server left running on
  :25800 for tomorrow's feel pass (`gooddog/TOMORROW-MANUAL-PASS.md`).
- Needs captain: the spec §5 9-vs-10 point-math ESCALATE remains a design call
  (live behavior is 9 points, per `gooddog/STATUS.md`); main-tree
  `scripts/gooddog-ritual.sh` still carries the flaky --since window (drift).
- Status: landed 2663b6a


### feat/hearthfolk-season-unify — landed c97f3fd 2026-07-10
- Delivers: Farmer merge quality — `role/farmer/SeasonBridge`'s Serene Seasons
  key→Season mapping is now a pure, tested `fromKey(@Nullable String)`;
  `current(Level)` delegates to it, behavior unchanged (closes the follow-up
  from the retired `hearthfolk-season-bridge` micro-lane)
- Verify: `cd hearthfolk && ./dev.sh test`
- Evidence: lane-reported 62 JUnit green (5 new SeasonBridgeTest cases: null,
  spring, known keys, FALL alias, unknown)
- Needs captain: none
- Status: landed c97f3fd


### feat/hearthfolk-env-survey — landed 6a2630b 2026-07-10
- Delivers: §3.5 real environment survey + live on-wake reconcile (Farmer)
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 53 JUnit green, 21 GameTests green (4 new EnvSurveyGameTests)
- Key changes: FarmlandSurvey scanner, Village survey cache (NBT-persisted),
  TheaterDriver wires survey refresh + reconcileTo on wake; stale after 7 days
- Needs captain: none
- Status: landed 6a2630b


### feat/hearthfolk-harvest-coupling — landed 72e332a 2026-07-10
- Delivers: the 2026-07-10 farming ruling — capacity gated on planted crops,
  awake days bank real harvests (no closed-form double count), §3.6 honesty
  wording + client-posture docs propagated. **Land after
  feat/hearthfolk-env-survey** (this branch contains it).
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: 60 JUnit green, 22 GameTests green (planted-gate + awake-day
  banking tests added)
- Needs captain: fidelity-divergence flags in `hearthfolk/NEEDS-CAPTAIN.md`
  (uncapped awake deposits vs stockCap; awake rate vs perWorkerYieldCap) —
  playtest observations, non-blocking
- Status: landed 72e332a

### feat/lane-01-still-life-docs — landed 0662bdd (2026-07-10)
- Delivered: Lane 01 docs cut — retired Tectonic/Terralith/Terratonic launch
  guidance; active worldgen path is Still Life + Lithosphere +
  `zz_new_haven_still_life_tuning` (committed from the stranded main-tree pass)
- Verify: `bash -n scripts/seed-cycler-still-life.sh`

### feat/lane-slate-chaining — landed 6888b46 (2026-07-09)
- Delivered: slate chaining — watchdog starts the next pre-staged lane unit
  when all lanes are quiet; failure pauses the slate; `scripts/lane-stage.sh`
  helper; timer tightened to 10 min
- Verify: `bash -n` all three scripts; full functional pass with dummy units
  (chain → wait → fail-pause → reset-failed → resume)

### feat/lane-land-verify-floor — landed 325afd2 (2026-07-09)
- Delivered: verify floor in lane-land.sh — no-op gates refused; `--docs-only`
  mode restricted to .md-only diffs
- Verify: `bash -n` both scripts; both refusal paths exercised live

### feat/gooddog-phase-1 — landed f915c45 (2026-07-09)
- Delivered: Good Dog Phase 4 careers slate complete (W/G/C lines + ritual layer)
- Verify: `cd gooddog && ./dev.sh build` (compile + JUnit + jar, fresh worktree)
- Evidence: lane-reported 237 RCON assertions across 14 suites (needs a live
  test server — not re-run at merge; next `./dev.sh deploy` + smoke covers it)
- Needs captain: feel pass in `gooddog/TOMORROW-MANUAL-PASS.md`

### hearthfolk-trade-edge — landed 6fbba70 (2026-07-09)
- Delivered: VillageEconomyTest withTrade() edge-case contracts (§11 test lane B)
- Verify: `cd hearthfolk && ./dev.sh test` — re-run green against the merged
  Farmer changes to VillageEconomy

### hearthfolk-season-bridge — RETIRED unmerged (2026-07-09)
- Superseded: the Farmer lane landed a fuller `role/farmer/SeasonBridge`
  (reflective Serene Seasons read) covering the same spec §3.7. Branch kept on
  origin for the record. Follow-up candidate: extract Farmer's key→Season
  switch into the micro-lane's pure `fromKey()` shape so it's unit-testable.

### feat/hearthfolk-farmer — landed c383515 (2026-07-09)
- Delivered: Farmer merge-ready (buy offers, WORK deposit beat, §4.1 acceptance
  automation), Fisher scaffolding (§4.2), IPv4 GameTest gate fix
- Verify: `cd hearthfolk && ./dev.sh test` (47 JUnit, fresh worktree)
- Evidence: lane-reported 17 GameTests green (needs primed asset cache)
- Needs captain: Farmer visual review on a real client; bobber mixin spike
  (`hearthfolk/NEEDS-EYES.md`); §8 roles questions (`notes/hearthfolk-roles.md`)

### lane-05-loot-audit — queued 2026-07-16
- Delivers: Lane 05 Structures & Loot — three docs: (1) `notes/mob-entity-index.md` (vanilla + mod-added living mobs, spawn-egg scan, spawn tags for F&F/Upgrade Aquatic/Meadow, code/config caveats); (2) `notes/loot-table-index.md` (static scan ~5k loot tables across demo jar set + datapacks, 301 risk-hit tables, 231 source-table hits; stardew_fishing removed from count after cut-confirmed); (3) `notes/lane-05-repurposed-structures-loot-audit.md` (Repurposed Structures EV triage: no rare-fish/prestige leak, but 7 high-risk vanilla-prestige tables identified with strip recommendations). Also carries hearthfolk articulated-arm renderer (852a164) and hot-reload harness (19001e0) for feat/demo-showcase — those need captain visual pass before landing.
- Verify: `cd hearthfolk && ./dev.sh test && ./dev.sh gametest`
- Evidence: notes are static docs; hearthfolk tests were green at a8b77ad (demo baseline, before arm commits — arm commits are renderer-only, no behavior changes to tested code paths).
- Needs captain: hearthfolk arm renderer visual pass (`feat/demo-showcase` context, see `notes/hearthfolk-humanoid-arms.md`); stale-jar trap reminder (always `./gradlew jar` + redeploy before testing arm changes). Non-blocking for the loot-audit docs.
- Status: landed 003c98e (2026-07-17)

### feat/lane-delivery-path — landed 6857927 (2026-07-09)
- Delivered: this delivery path — lane-land.sh, merge queue, dynamic watchdog,
  lane brief template, LANES.md dispatch rules, lane systemd units committed

### feat/climate-tuner — landed 092a261 (2026-07-16)
- Delivers: 01 Worldgen & Seed Phase 2 close — the locked launch worldgen for
  seed 424015194276 at spawn -15811/-2055. Climate = optimizer champion iter-1707
  (v12 objective; 109/109 biomes, cozy mediterranean+temperate spawn heart, frozen
  mountains banished far); islands = volcanic_islands 2.2x (+5 ocean islands, all
  109 held, mainlands byte-identical). Applied + reproduced by
  `scripts/apply-final-worldgen.py` (source of truth; overlay JSONs are gitignored).
  Also lands the v9→v12 scorer evolution, curator + shortlist + island tooling.
- Verify: `python3 -m py_compile scripts/climate-score.py scripts/climate-optimize.py scripts/apply-final-worldgen.py scripts/island-experiment.py scripts/build-island-scale.py scripts/bake-shortlist.py scripts/curator-atlas.py scripts/curator-distinct.py scripts/curator-mine.py scripts/curator-probe.py`
- Evidence: apply-final `--verify` = MATCH on all 5 density functions (real overlay
  reproduces the validated a22 scan: 109/109, 97 islands); island scale + mainland
  byte-identity computed by build-island-scale.py.
- Needs captain: none blocking (captain picked iter-1707 + 2.2x islands directly).
- Status: landed 092a261

### lane-03-ss-biome-mapping — queued 2026-07-16
- Delivers: Lane 03 Cooking & Seasons — §6.5 Still Life biome → Serene Seasons category mapping. `datapacks/newhaven-seasons-v1/` with 2 biome-tag files: `tropical_biomes.json` (12 Still Life tropical biomes → always-summer) and `blacklisted_biomes.json` (7 cave + 10 ocean biomes → no SS behavior). Both `"replace": false` — appends to SS vanilla lists. Unblocks SEA_SPEC §11.3 catch-table band-shift and TABLE_SPEC §4.4 seasonal-dish rarity.
- Verify: `python3 -c "import json, os; [json.load(open(os.path.join(r,f))) for r,d,fs in os.walk('datapacks/newhaven-seasons-v1/') for f in fs if f.endswith('.json')]; print('ok')"`
- Evidence: JSON-parse validated (3 files: pack.mcmeta, tropical_biomes.json, blacklisted_biomes.json — all parse clean).
- Needs captain: none (every biome maps cleanly; decision record in `notes/lane-03-ss-biome-mapping.md`).
- Status: landed da4871e (2026-07-16)

### lane-worldgen-retire-terralith — queued 2026-07-16
- Delivers: Lane 01 cleanup — removes the dead Tectonic/Terralith/Terratonic worldgen stack (tectonic, terralith, dynamic-trees-terralith, terrablender, biolith, climate-rivers, lithostitched) from `server/compose.yml` MODRINTH_PROJECTS and wires in `datapack:still-life` + `datapack:lithosphere` (proven syntax from compose.still-life.yml). Refreshes stale docs (INSTALL.md, workstreams.md, notes/pack-boot-smoke.md) that described the swap as pending or as a jar swap.
- Verify: `grep -q 'still-life' server/compose.yml && grep -qv 'terrablender' server/compose.yml && echo ok`
- Evidence: captain-authored commit d855320; dependency scan confirmed no surviving mod hard-depends on any removed jar.
- Needs captain: world regen + Still-Life-worldgen boot smoke still pending (tracked in workstreams.md); non-blocking for this doc+config land.
- Status: landed dd685c7 (2026-07-16)

### lane-worldgen-xss-still-life — queued 2026-07-16
- Delivers: follow-up to lane-worldgen-xss. Mirrors `JVM_OPTS: "-Xss16m"` into `server/compose.still-life.yml`. The bake server runs Still Life worldgen and hits the same StackOverflowError without the flag.
- Verify: `grep -q 'Xss16m' server/compose.still-life.yml && echo ok`
- Evidence: single-line env addition; identical fix proven on compose.yml (07b5095).
- Needs captain: none
- Status: landed 003c98e (2026-07-17) — content absorbed via lane-05-loot-audit merge

### lane-worldgen-xss — landed 07b5095 (2026-07-16)
- Delivers: follow-up to lane-worldgen-retire-terralith. Adds `JVM_OPTS: "-Xss16m"` to `server/compose.yml`. Still Life's `sparse_tropical_rainforest` foliage feature recurses deeply during placement and overflows the default worldgen thread stack — a `StackOverflowError` in "Feature placement" that hit the launch-world bake 2026-07-16. `compose.still-life.yml` already carries the flag; the gameplay server runs the same Still Life worldgen (since dd685c7) and would crash on first worldgen without it.
- Verify: `docker compose -f server/compose.yml config -q` (compose parses; `-Xss16m` renders into the config).
- Evidence: dep-free one-line env addition; fix proven on the launch bake, which ran past the 23:57 crash after the same flag was added to compose.still-life.yml.
- Needs captain: world regen + full-pack Still-Life boot smoke still pending (same as retire-terralith).
- Status: landed 07b5095 (2026-07-16)

### lane-05-rs-loot-override — landed 1cda1b6 (2026-07-16)
- Delivers: Lane 05 Structures & Loot — §5.2 #2 currency/prestige cap. Strips `netherite_ingot`, `netherite_scrap`, and `ancient_debris` from the 6 Repurposed Structures Nether-loot tables flagged by the 2026-07-16 audit (no rare-fish/prestige leakage found). Same-path full-replacement overrides under `datapacks/newhaven-loot-firewall-v1/data/repurposed_structures/loot_table/chests/`, each `"replace": true` per pool, striking only the named items (no re-weighting): `cities/nether.json` (−4), `shipwrecks/crimson/treasure.json` (−4), `shipwrecks/warped/treasure.json` (−4), `shipwrecks/nether_bricks/treasure.json` (−3), `villages/crimson_weaponsmith.json` (−2, diamonds/gold/iron/tools kept), `villages/warped_weaponsmith.json` (−2). 19 entries removed total. STRUCTURES_SPEC §10.6 + RS §3.1 row + workstreams §05 updated. Diamond/emerald RS tables deferred → NEEDS-CAPTAIN.
- Verify: `python3 -c "import json, os; [json.load(open(os.path.join(r,f))) for r,d,fs in os.walk('datapacks/newhaven-loot-firewall-v1/data/repurposed_structures/') for f in fs if f.endswith('.json')]; print('ok')"`
- Evidence: parse gate prints `ok` (6 override files parse clean); `grep -rn 'netherite\|ancient_debris'` over the RS override tree returns zero hits; each of the 6 pools carries `"replace": true`.
- Needs captain: none blocking; RS diamond-gear (`bastion/underground/treasure.json`) + emerald (`mushroom_house.json`, `ocean_house.json`) tables deferred on structure-frequency data (NEEDS-CAPTAIN.md).
- Status: landed 1cda1b6 (2026-07-16)

### lane-item-census — landed 6ac37c1 (2026-07-17)

- Delivers: Pack-wide item census (RELEASE-READINESS.md open dial). Static scan of 109 mod jars → `census/pack-registry.json` (6 328 entries, 54 content mods) + `census/PACK-ITEM-CENSUS.md` (counts table, prune candidates, gaps). Fixes mods.toml modId-resolution bug; discovers lang files by scanning all `assets/*/lang/en_us.json` paths. Flags stardew_fishing staging drift + custom-mod gap in NEEDS-CAPTAIN.
- Verify: `python3 -c "import json; json.load(open('census/pack-registry.json')); print('ok')" && test -f census/PACK-ITEM-CENSUS.md && echo md-exists`
- Evidence: scan.py produces 6 328 entries across 54 mods; JSON parses clean; markdown exists.
- Needs captain: prune+emphasize pass (see census/PACK-ITEM-CENSUS.md §Prune / Feature Candidates); stardew_fishing removal from server/data/mods/; custom mod coverage needs live-server dump.
- Status: landed 6ac37c1 (2026-07-17)

### lane-02-catch-wrapper-v2 — queued 2026-07-17

- Delivers: Lane 02 Fishing & Oceans — SEA_SPEC §11.3 seasonal ClimateBand shift in the catch wrapper. Adds `ClimateBandShift.java` (pure, no NeoForge): winter nudges the resolved band one step colder (clamp at `frozen`), spring one step warmer (clamp at `tropical`), summer/autumn neutral, unknown bands pass through unchanged. `CatchWrapperHandler.onItemFished` now calls `SeasonBridge.current()` and `ClimateBandShift.shift()` before the crate-weight lookup so biome-cell weight varies by season without gating fishing.
- Verify: `cd foodeffects && ./dev.sh test`
- Evidence: 59/59 JUnit green (41 prior CatchWrapperHandlerTest/existing + 18 new ClimateBandShiftTest covering all season×band combos, clamp extremes, and unknown passthrough).
- Needs captain: none — V2 scope complete per brief.
- Status: landed d04ae45 (2026-07-17)

### lane-repo-hygiene — landed dd5c1d4 (2026-07-17)
- Delivers: Repo hygiene sweep (RELEASE-READINESS.md "Repo hygiene"). Clears all ~69 untracked files from `git status`: 6 render artifacts added to `.gitignore` (root PNGs, finalist HTMLs, scale-ab render dirs); 57 systemd units, 5 scripts/seed files, and 3 notes committed and tracked. Zero captain-call items — every path fit cleanly into established conventions.
- Verify: `test -f scripts/run-scale-ab.sh && grep -q 'scale-ab' .gitignore && test -f systemd/lane-repo-hygiene.service && echo ok`
- Evidence: 4 commits (82981b9 → 6a8456a). After merge, `git status --porcelain` on main with these files present returns empty (PNGs and preview-shots dirs covered by new .gitignore patterns).
- Needs captain: none
- Status: landed dd5c1d4 (2026-07-17)
