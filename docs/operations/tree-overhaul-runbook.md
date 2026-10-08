# Tree overhaul runbook (#351)

How the tree overhaul gets from the scratch server to prod. Each stage ends in a gate; the next stage does not
start until the gate passes. Nothing here runs on beta or prod before Stage 7.

## What ships
- **Dynamic Trees fork** `mzalea/DynamicTrees` branch `nh/1.21.1` (pad crowns, chamfered trunks, buttresses, moss,
  leaf fringe, `bole_taper`, `spreading` growth). Both sides: server and client.
- **Treepack** `mods/newhaven-trees`: 34 species with real-size recipes, one leaf type per family, the new worldgen
  table, stripped-branch drops and Jade names (#340), pale oak.
- **Config**: `treeHarvestMultiplier = 0.75` in `server/config-overrides/dynamictrees-server.toml`.
- **A one-time world replant**, done offline on a copy of prod and swapped in as region files.

## Replant rules (owner decisions)
| Where | What happens |
|---|---|
| Claims and the 2-chunk ring around them | Every tree reset to a new tree of the **same species** |
| Chunks with an hour or more of play, outside that zone | Standing trees replaced one for one; spots a player chopped stay empty, no extra trees |
| Everywhere else (wild) | Standing trees replaced one for one by the species worldgen picks for the biome; half the bare roots get a young tree ("regen") |
| Fixed-shape jungle trees and beach palms | All kept exactly as on prod, small ones included (92% are giants of 80 to 3,710 logs; the small ones are mostly fragments); no new tree within 3 blocks of one |
| Dynamic Trees mega jungle and mega spruce | Treated like any other species (prod has 268 and 167 standing, the rest are bare roots) |
| Every other fixed-shape tree (Vinery apple, dark cherry, walnut; old-worldgen dark oak, spruce, birch; mangrove, river) | Replaced by a Dynamic Trees tree of the same kind at the same spot |
| Bushes (1 to 3 logs under leaves) | Never touched |

Stage 4 fix: the planner drops a 4+ log `cherry_with_mangrove_leaves` as "unknown kind" but still cuts it; give it a kind or skip the cut.

Planner: `scripts/worldscan/replant.py`. "Hour of play" is the chunk's `InhabitedTime` (column 2 of `trees.npz`
`chunks`), never the per-tree `inhabited` array; the two are different lengths and orders.

## Stage 0: decisions (blocking)
Settled 2026-10-06: played chunks replace standing trees only; every fixed-shape jungle tree and palm is kept.
- Still open: the tall end of wild heights (29% at 25 blocks or more), which waits on the next design change.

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
- Rename the scratch families (`nh_beech2` and the like) to final names. Old families and species stay defined,
  so kept trees and `TreeLogMigration` still resolve. Species ids must match the `newhaven:<key>` names the
  biome table uses.
- Wishlist species: recipe, garden run and card each, then reshoot the patches they stand in.
- Build the treepack from `mods/newhaven-trees/trials/` and set the harvest multiplier.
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
- `mods/newhaven-replant`: an in-process mod that reads the per-region plan and places trees through the Dynamic
  Trees API, drops off, items swept. Never mounted on beta or prod; it runs only on the copy.
- Zones (done 2026-10-07): `zones.py` labels every chunk claim, ring (2 chunks around a claim) or played (its own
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
- Growth (done 2026-10-07, `growth_test.py`, `fork-shots/28-growth`): a fertility-15 start in its home biome, a
  player within 128 blocks, mid-spring with the daylight cycle off (noon light), sprinted with /tick sprint. Median
  trunk height reaches 55 to 75% of full in 4 game days (2 hours of play nearby) and levels off at 70 to 80% by day
  8 to 12: beech 20 of 26, oak forest 18.5 of 24, spruce 19 of 30, jungle 18.5 of 24, black pine 20 of 26, acacia
  8.5 of 10. Tempo's `[trees] 0.25` does not reach this: it scales vanilla sapling growth (BlockGrowFeatureEvent),
  and Dynamic Trees grows through its own soil-block ticks (0.7 multiplier, biome scale 0.5, seasons). Still to
  measure: a night and the colder seasons, and stock prod trees on the same test.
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
