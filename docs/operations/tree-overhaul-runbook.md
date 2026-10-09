# Tree overhaul runbook (#351)

How the tree overhaul gets from the scratch server to prod. Each stage ends in a gate; the next stage does not
start until the gate passes. Nothing here runs on beta or prod before Stage 7.

## What ships
- **Dynamic Trees fork** `mzalea/DynamicTrees` branch `nh/1.21.1` (pad crowns, chamfered trunks, buttresses, moss,
  leaf fringe, `bole_taper`, `spreading` growth, `column` leaf kit). Both sides: server and client.
- **Treepack** `mods/newhaven-trees`: 35 species with real-size recipes (holm oak the one wishlist tree), one leaf
  type per family, the new worldgen table, stripped-branch drops and Jade names (#340), pale oak. Built from
  `trials/ship.json` by `trials/build_pack.py` (`NH_PACK_SHIP`); ids are `newhaven:<key>`, or `newhaven:nh_<key>`
  where the key is a stock Dynamic Trees species. Thirteen keys take over a name prod already has (beech, cypress,
  pine and the like): seeds players hold grow the new tree, `TreeLogMigration` moves an old tree that kept its
  stored species onto the new wood, and the old family resolves to `<key>_legacy`.
- **Config**: `treeHarvestMultiplier = 0.75` and `treeGrowthMultiplier = 0.5` in
  `server/config-overrides/dynamictrees-server.toml`.
- **A one-time world replant**, done offline on a copy of prod and swapped in as region files.

## Replant rules (owner decisions)
| Where | What happens |
|---|---|
| Claims | Every tree reset to a new tree of the **same species** on the same spot; fruit trees (apple, dark cherry, walnut), cherry blossom, azalea, pale oak and mangroves are not touched at all (mangrove groves players plant are too tight for new trees to stand in each other's fresh shade) |
| Chunks with an hour or more of play, outside claims | Standing trees replaced one for one by the biome table's species; spots a player chopped stay empty, no extra trees |
| Everywhere else (wild) | Standing trees replaced one for one by the species worldgen picks for the biome; half the bare roots get a young tree ("regen") |
| Fixed-shape jungle trees and beach palms | All kept exactly as on prod, small ones included (92% are giants of 80 to 3,710 logs; the small ones are mostly fragments); no new tree within 3 blocks of one |
| Dynamic Trees mega jungle and mega spruce | Treated like any other species (prod has 268 and 167 standing, the rest are bare roots) |
| Mangroves, anywhere | Every prod mangrove (Dynamic Trees or fixed-shape, claim or wild) stays exactly as it is, and no new mangrove is planted; a draw of one is drawn again from the rest of the biome's row |
| Every other fixed-shape tree (Vinery apple, dark cherry, walnut; old-worldgen dark oak, spruce, birch; river) | Replaced by a Dynamic Trees tree of the same kind at the same spot |
| Bushes (1 to 3 logs under leaves) | Never touched |

A 4+ log `cherry_with_mangrove_leaves` is kept as it is, with the mangroves (2026-10-09; it used to be cut with no kind).

Planner: `scripts/worldscan/replant.py`. "Hour of play" is the chunk's `InhabitedTime` (column 2 of `trees.npz`
`chunks`), never the per-tree `inhabited` array; the two are different lengths and orders.

## Stage 0: decisions (blocking)
Settled 2026-10-06: played chunks replace standing trees only; every fixed-shape jungle tree and palm is kept.
Settled 2026-10-08 (owner): claims keep the same kind on the same spot; played chunks take the biome table's species;
growth multiplier 0.3; holm oak is the one wishlist tree for launch; signature shapes get one round each (oak,
kapok, cypress); the rename happens now; the replant runs region by region with the command replanter on a copy,
no replant mod.
Settled 2026-10-08 (second): growth multiplier 0.5; the 2-chunk ring around claims gets no protection (its chunks
are played or wild by their own play time); in claims, fruit, cherry blossom, azalea and pale oak stay exactly as they
are. Kapok is skipped for launch.
Settled 2026-10-09 (owner asked for final calls):
- Tall end: it was a data gap, not a design. The planner's growth histories held spruce, larch, fir and pine only
  full grown, so every one was planted full height. Their sapling-to-grown histories from the catalog garden run
  (`garden-conifers-cards.json`, added last to the histories list) fix it; mega spruce stays full grown (its young
  stages are bare poles). Measured on the 16 patches: 25 blocks or more 20.6% -> 8.6%, 30 or more 3.2% -> 2.5%,
  median 16, leaves per chunk 382 -> 347. No height cap (one at 26 touched 15 trees).
- Mangroves: every prod mangrove stays as it is, anywhere, and none are planted new (marsh 183 of 183 standing, as
  prod; replanted ones stood 140 of 183 and read as plain leaf blocks).
- Wooded tundra keeps a median of 24 blocks for launch.
- Leaf rendering (owner, 2026-10-09): the fork's leaf fringe is off by default (a client setting stays for anyone who
  wants it); the client pack gains More Culling with `leavesCullingMode = "DEPTH"` (its default mode culls nothing) and
  Better Leaves (MIT resource pack, applies to our leaves as is because they reuse the vanilla leaf models). RTX 3060
  median over 32 cameras: today 829 fps, with all three 984 (+19%). Evidence in `fork-shots/34-leaves` and `35-leafpacks`.
- Variety (2026-10-09): 1,850 replanted trees used 170 shapes (every marula one tree) because the garden kept one
  copy's growth per species and the planner never turned a tree. `garden.py` now keeps every copy (`copy_histories`) and
  the planner draws a copy and a turn (0-3, as Dynamic Trees worldgen does) per tree; turns alone make 485 looks.

Gate: answered on #351.

## Trees by biome (2026-10-07)
The species table comes from a census of the live world, not from biome names. `scripts/worldscan/biomemap.py`
scans every full chunk's surface biome (`biomes.npz` beside `trees.npz`; 9.5 min at 3 workers) and reports the
census, the 1 px per chunk map, adjacency and Still Life climate into `~/.cache/nh-tree-shapes/mix/packet/`. Two
expert passes (arborist: communities per climate; geographer: belts, elevation, coasts, borders) each write a
`proposal-<role>.json`; `mix_merge.py` merges them into `mix/matrix.json` (+ `matrix.html` for review), the
editor settles contested rows so no two neighbouring biomes share a signature tree, and `biomemix.py` writes
`world_gen/default.json` with `newhaven:<key>` ids (the Stage 1 rename contract; `--ids` maps to today's trial
ids for a fresh-generation test). The planner (`replant.wild_table`) reads that table as written.
Wishlist species (holm oak, stone pine, sweet chestnut, teak, alder) are noted on their rows with the stand-in
that takes their weight until a recipe exists.

Owner review of the first mix frames (2026-10-07):
- Canopy weights count double against rare ones (`biomemix.CANOPY_X`), so a rare tree is about 1 in 20.
- Regrowth of bare roots: none in open country, a quarter in light woods and broadleaf forest, half in taiga.
- Jungle and mega jungle keep the vanilla look. The pack's `nh_jungle_c` and `nh_mega_jungle_f` are the stock
  Dynamic Trees recipes on the pack's jungle leaves; the stock `dynamictrees:jungle` planted on the fork grows no
  leaves. Stage 1 names them `newhaven:jungle` and `newhaven:mega_jungle`. The pole forms (`nh_jungle_b`,
  `nh_mega_jungle_d`) stay in the trials as the alternative.
- Mangroves are replanted one for one like any tree. The fork's mangrove stands on mud, sand, dirt and in water
  (tested 2026-10-07); the earlier collapse was the planner putting the new root block at the old tree's root
  height, up on its prop roots. A shore tree (mangrove, palm, coconut, river) now takes the live surface height at
  planting (`replant.surface`): the top non-replaceable block, if it is soil, a bare root block turned back to soil.
- No Dynamic Trees palm on beaches where prod's fixed-shape palms stand. Apple grows only in clearings and steppe.

Screenshots: `scripts/worldscan/shot.py <out> --spots <file>` (or `--at NAME X Y Z [YAW PITCH] [--air]` for one look).
The first call boots a throwaway client in a private headless weston that renders on the GPU (nothing on the desktop),
ready in about 27 s; later calls reuse it, and it leaves after 10 idle minutes or at `shot.py --stop`. A frame is kept
once the view has moved, has terrain, and has held still for 1 s: about 2 s a frame, the 38 patch frames in under
2 min. Each batch writes `sheet.png`; `--against <dir>` writes `sheet-vs.png` beside an earlier batch. A scratch
server restart drops the client and the next call boots one with the server's current treepack. `--software` on
`ingame-shot.py` is the old Xvfb path. Every batch also writes `timing.json`: the client's boot phases and each
frame's load, pace, moved, terrain, last-change and kept times.

Before a reshoot, `camfix.py <spots> <out> --world prod=<region dir> --world mix=<region dir>` reads the blocks of
both worlds and moves any camera that sits inside a block, looks into one within a few blocks, or (from the air)
sits below the canopy top in its view. `prod-today.sh <spots> <out>` shoots prod's side on prod's jars. It snapshots
the whole scratch world first, because stock jars strip trial-only blocks from any chunk that loads, then restores
all of it and checks every file's md5 before booting on the fork again. That takes about 4 minutes, two restarts
included, so announce it to peers.

## Stage 1: freeze content
- Rename (done 2026-10-08, `feat/trees-shapes`): species take final ids from `trials/ship.json`; families keep their
  names, since they are block ids and prod's families hold the plain ones. `ship-ids.json` maps planner keys to the
  shipped ids for `biomemix.py --ids`; the planner's stages file carries both (`id` and the `trial` id its garden
  histories grew under). All 35 species and the seven `_legacy` ones plant by id on a scratch server.
- Wishlist (done 2026-10-08): holm oak takes the oak's slot in the four Mediterranean rows and passed a fresh-land
  generation test; chestnut, teak, stone pine and alder stay as trial recipes only.
- Signature shapes, one round each (2026-10-08): oak forest G (crown from a sixth of the height on long leaning
  limbs) and cypress D (fork `column` kit, 3 to 5 wide, 19 to 21 m) ship. Kapok is skipped for launch (owner,
  2026-10-08): in-game shots put A (39 m) inside the canopy of the fixed-shape jungle giants prod keeps, C (47 m)
  reached it but kept an oval crown; a flat umbrella needs new growth logic in the fork. The mega jungle stands in. Larch, marula and beech
  bark ship as they are.
- Build the treepack from `mods/newhaven-trees/trials/` and set the harvest multiplier.
- Regrow the garden from the shipped recipes (`after-stages-ship.json` trial ids) with `garden.py --copies 6`: the wild test
  runs still planted oak forest E and cypress A shapes and no holm oak. That gives the replant its histories, and more
  shapes per species. The fork's `fringe` default goes to false.
- Rebuild the tree catalog from the final names. Its block extract was an inline script; save it as a file first.

Gate: `python3 mods/newhaven-trees/verify.py --shapes` passes.

## Stage 2: fork release
Version `1.7.2-nh2`. `./gradlew :neoforge:build` with the fork's JUnit tests, `./gradlew --stop`. Record SHA-256
and the upstream base commit.

## Stage 3: delivery PR
- Jar in `mods-vendored/`; `PATCHES.md` gets an entry and its "server-only" header is amended: this is the first
  patched jar both sides run.
- Both compose files: drop `dynamictrees:G4uJ0UA0` from `MODRINTH_PROJECTS`, mount the jar as
  `/data/mods/dynamictrees.jar`, add it to `REMOVE_OLD_MODS_EXCLUDE`.
- `scripts/gen-client-pack.sh`: the jar goes in `VENDORED_JARS`. Check the generated pack has no stock
  `dynamictrees.pw.toml` pulled in by Dynamic Trees Plus.
- `newhaven-trees` reaches the VPS: today it is `deploy_prod = false` and nothing rsyncs it to prod. Flip it or
  ship it another way, on purpose.
- `scripts/deploy/snapshot-runtime.sh` must snapshot `mods-vendored`, or a rollback keeps the new jar.
- `scripts/worldscan/paths.py` `dt_jar()` must find the bind-mounted name.

Gate: CI green (`datapack-verify`, `compose-verify`), exactly one Dynamic Trees jar in the client pack.

## Stage 4: replant executor
- No replant mod (owner, 2026-10-08). `replant_batch.py` runs the command replanter over a copy one region at a time:
  inputs built two regions ahead, `save-all flush` and `verify_zones.py` after each region, `progress.json` to
  resume, a `STOP` file to end cleanly, a failed region stops the run for a person to look.
- First 20 regions (2026-10-08, side server, 3 GB heap, 3 CPUs; two treeless picks swapped for the two most-played
  regions outside the bases): 20,384 chunks, 24,560 roots, 17,026 trees planted, 99.0% standing, all 1,040 claim
  and ring trees the same kind. 92 s a region on average, 118 s for dense ones; inputs (up to 109 s) kept ahead.
  Server memory 3.3 to 3.7 GB. Prod's copy has 1,827 regions with full chunks, so about 47 hours on one server;
  two servers on halves of the world, or verifying offline afterwards, bring it to about a day.
- Found by that run and fixed: a server hang. A Dynamic Trees branch rotting during worldgen next to a chunk the
  generator may not write was reported removed while it stayed, rot recursed between two such blocks until the
  worker's stack overflowed, and the server thread waited on that chunk forever. Prod would hit it wherever new
  chunks generate after the cutover; the fork stops the rot when the block is still there (`fix(nh): rot stops
  when a branch could not be removed`). The A/B on the same 20 regions is in `~/.cache/nh-tree-shapes/ab.log`.
- Zones (2026-10-08: built with `--ring 0`, so the ring is gone): `zones.py` labels every chunk claim, ring (2 chunks around a claim) or played (its own
  InhabitedTime >= 72,000 ticks; never the per-tree array) from the Open Parties and Claims files and `trees.npz`.
  `replant.py --zones` brings claim and ring trees back as the same kind on the same spot (no cousins, no water
  step-back, no spacing drops, about the old size) and leaves bare roots bare outside the wild. `area_inputs.py`
  builds the planner's inputs for any chunk list; `verify_zones.py` checks the result against the saved world.
  Scratch rerun of the four bases plus their 1,240 claim and ring chunks: 5,306 trees, the 990 claim and ring trees
  all the same kind, 966 of them standing (the misses are mangroves whose spot another new mangrove's roots took).
- A checker that every chunk outside the plan is byte-identical before and after.

Gate: gametest, and a scratch rerun of the hub areas (`hubs2.json`) treating played chunks per the rule.

## Stage 5: measure on shipped settings
Put the scratch server back on prod config first: seasonal growth and fruit on, `scaleBiomeGrowthRate = 0.5`,
harvest 0.75, and the garden overrides removed from `run/data/config`.
- Client frame rate (done 2026-10-07, `shot.py --fps-hold`, MangoHud, 1280x720, render distance 12, 32 patch
  cameras, median; `fork-shots/25-fps`): RTX 3060 today 1,078 fps, after 764 (895 fringe off); Sildur's 335 to 258.
  Integrated Radeon (2 CU, a weak-laptop stand-in, `--gpu amd`): today 292, after 195 (245 fringe off); worst
  camera's 1% low 107. Fringe costs about 15 to 20%.
- Server tick cost with spark: at most +2 ms at 5 players against today's forest (prod is already tight, #317).
- Growth (2026-10-08, `growth_test.py`, `fork-shots/29-growth-live`): a fertility-15 start in its home biome, a
  player within 128 blocks, sprinted with /tick sprint, on the live settings (the 2026-10-07 run in `28-growth` had
  seasonal growth off and biome scaling 1.0 left behind by `garden.py`, which now puts them back). Median trunk
  height, beech: 0.7 mid-spring 16 blocks at day 4; 0.3 mid-spring 9, 11, 14, 16, 17 at days 4, 8, 16, 24, 32;
  0.3 late winter 3.5, 5, 6 at days 4, 8, 16. Spruce at 0.3 mid-spring reaches 14.5 by day 24. The multiplier counts
  twice, so 0.3 is about 6x slower than 0.7; a game day is 30 minutes of play near the tree. Tempo's `[trees] 0.25`
  does not reach this: it scales vanilla sapling growth (BlockGrowFeatureEvent), and Dynamic Trees grows through
  its own soil-block ticks. The 0.3 change is on `feat/trees-growth-slow`.
- Chop time and yield from real felling, light under a closed stand.

Gate: all within budget.

## Stage 6: full-copy rehearsal (Arcturus)
Stopped-world prod backup, beta paused for RAM, one heavy process at a time.

Gate: zero executor failures; chunks outside the plan byte-identical; no orphans and no bare roots beyond the plan;
run time measured; the backup passes `python3 scripts/verify-delivery.py restore-proof`.

## Stage 7: beta
Merge the delivery PR (deploy-beta runs `full`), put the rehearsal's migrated regions on beta, real-client feel
test, join smoke.

Gate: owner feel pass.

## Stage 8: prod cutover
Empty window only. `python3 scripts/verify-delivery.py contract --candidate <sha>`, then
`scripts/promote-when-empty.sh <sha>`. In the same stopped window:
1. Save-safe stop (`scripts/deploy/lib-safe-restart.sh`); manual backup
   (`NH_BACKUP_CLASS=manual bash /opt/new-haven/scripts/deploy/backup-prod.sh backup`).
2. md5 every region file against the rehearsal's starting copy. Unchanged regions take the pre-migrated files;
   changed ones are re-run through the executor.
3. Swap `region`, `entities` and `poi` for each region together.
4. Remove the server's `DistantHorizons.sqlite` so its data rebuilds.
5. Start, wait healthy, join smoke, RCON spot checks (`dt gettree` at known trees, one claim).

Anything said to players is the owner's call.

Gate: 48 h of spark, tick p95 at or under 50 ms.
Rollback: stop, restore the backup's region files and the previous jar.

## Stage 9: after
New chunks already use the new worldgen table. Retire `TreeLogMigration` once a scan finds no old families left.
Close #351.

## Where things are
- Prod copy: `~/backups/new-haven-prod/full-region-2026-09-29/` (`trees.npz`, the brief, the tree book).
- Scratch server and planner inputs: `~/.cache/nh-tree-shapes/` (`run/`, `*-static.json`, `*-old-heights.json`).
- Brief: claude.ai artifact `3xt8Yn1N1MPqwor1PDgq9n`. Tree catalog: `NVPThYkfUw4SEGM456wcYf`.
