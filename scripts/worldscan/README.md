# worldscan

Tools for asking a copied world "which trees are where, what do they drop, and
what should stand there instead", for replanting a copy on scratch servers, and
for converting a world (purge, replant, merge). Nothing here talks to beta or
prod; every input is a local copy of region files. How prod was converted, and
how to rerun it: `docs/operations/tree-overhaul-runbook.md`. Each script's
docstring has its usage.

```
world copy (read-only):
paths.py         where the world copy, repo checkout, treepack and mod cache live (env overrides)
region.py        .mca reader (NBT, packed palettes)
treemap.py       one row per Dynamic Trees tree + per-chunk visit time + tree blocks per chunk -> trees.npz
biomemap.py      surface biome of every full chunk, census, map, Still Life climate    -> biomes.npz, report
zones.py         claim / ring / played label per chunk, from claims and InhabitedTime  -> zones.json
statictrees.py   fixed-shape (non Dynamic Trees) trees out of a world                 -> shapes.json
area_inputs.py   the replant planner's inputs for any chunk list                       -> <prefix>.json, -old-heights, -static
purge_plan.py    which chunks to delete and which to keep (played, claimed, player blocks, left entities)
density.py       leaf and wood blocks per chunk for each kind of forest (the density budget)
logs.py          every block in #minecraft:logs, read from the mod jars              -> logs.json
coverage.py      what each tree drops under treepack A vs B, played-world pass/fail  -> compare.md, resolved.npz
render.py        before/after maps (whole world + per hub) and per-species density   -> PNGs
preview.py       one interactive HTML map: visits, species, drops, bare roots        -> tree-map.html
compare_gen.py   fresh generation against prod, root by root

biome table:
mix_merge.py     merges the arborist's and geographer's per-biome proposals          -> matrix.json, matrix.html
biomemix.py      the Dynamic Trees worldgen table from the matrix                    -> world_gen/default.json
brief_mix.py     adds the biome-mix column to the tree brief

scratch server (never beta or prod):
ingame-test.sh   boots a throwaway full-pack server with a candidate jar, on copied regions or an empty world
ingame_plan.py   picks regions and sample trees for the scratch server
ingame_check.py  dt gettree + end-crystal felling on each sample, over RCON            -> result.md
droptest.py      plants and fells one tree of every species, plain and stripped: name and drops     -> out.json
garden.py        grows every species from sapling and records its growth histories (--copies)
growth_test.py   how fast trees grow on the live settings, with /tick sprint
replant.py       clears an area's trees and plants the new stand over RCON (--zones for the owner rules)
replace_trees.py re-places planted trees with a species' current settings
replant_batch.py the replant region by region, resumable, one lane per server         -> progress.json
verify_zones.py  checks a zoned replant against the rules from the saved world        -> report.json
mix_measure.py   re-scans replanted wild patches: trees, heights, species, density
fresh-wild.sh    swaps fresh prod copies of the wild-patch regions in and out

screenshots:
shot.py          screenshots through a resident headless client (starts it when needed)
ingame-shot.py   the headless client itself (GPU, private weston; --serve for shot.py)
camfix.py        moves cameras that sit in or look into a block, in every world shot
hab_cameras.py   clearer cameras for habitat patches shot inside the leaves
prod-today.sh    shoots "prod today" frames on prod's jars, then restores the scratch world
spotview.py      one spot from above and from eye height, through the tree viewer

tree book (what the trees actually look like, from the blocks in a world):
update-tree-book.sh   one command; only redoes what changed
treeshapes.py    real trees per species, smallest to largest, plus their terrain  -> shapes.json
textures.py      block models and textures out of the mod jars and a treepack
treeviewer.py    3D viewer page (row, side view, in terrain, eye level)           -> tree-viewer.html
treebook.py      one page per species, PDF, book.md, book.json                    -> tree-book[-name]/
afterbook.py     the book of what the server holds, from the version store         -> tree-book-after/
scalescenes.py   real places to judge tree sizes against                           -> scale-scenes/
tree_versions.py every version of every tree: looks, numbers, why it changed      -> tree-versions/
versionviewer.py the viewer page for the version store
treetargets.py   targets and real-tree reference figures shared by the books
tree-targets.json     what each species should measure; the book marks every row

partb/ (world conversion; run against a work dir, see the runbook):
purge_audit.py   player work (slabs, stairs, walls, rails) in chunks a purge plan deletes -> restore.csv, audit.json
verify_all.py    verify_zones.py over every region of every replant lane, in parallel  -> verify-summary.json
merge_plan.py    which replanted chunks to import, per server; holds back any a player came near since the copy
```

## Tree book

```
./update-tree-book.sh                                   # the prod copy with the repo's treepack
./update-tree-book.sh <name> <region dir> [pack src]    # any world, e.g. a fresh-generation test
```

Full rebuild about a minute, an unchanged run about a second. Each page has six real
trees at true scale with a player for size, the same trees without leaves, the tree
in its real terrain, a player's eye view, measured numbers against the target, and
an approximate real tree for comparison. Needs headless Firefox; the viewer page
loads three.js from a CDN.

```
python3 afterbook.py [out dir]                          # default <world copy>/tree-book-after
```

The book of what the server will hold: every Dynamic Trees species in the version
that ships (the "After" tab of `tree-viewer.html`, from the version store that
`tree_versions.py` keeps). It opens with an introduction and a roster written for a
reader who does not know the game, such as an arborist reviewing the shapes. About
25 seconds in full, 3 seconds when nothing changed.

```
python3 scalescenes.py [out dir] [--rescan]             # default <world copy>/scale-scenes
```

Real places to judge tree sizes against: the most-built spot near each hub
(`baseline/hubs.json`), a rock face, a shoreline, flat woodland and the tallest trees
standing today. Each page has a side view on a 5 m grid beside the redesigned trees
at the same scale, plus the place from above and from eye height. No coordinates or
names go into the pictures (`scenes.json` beside them does hold coordinates). The
first run scans the chunks around the hubs (about a minute, cached in `chunks.json`);
after that about 30 seconds. `afterbook.py` puts these pages after its roster. The
titles are written by hand in `TEXT`, keyed by place, so re-read them if the picks move.

## Run

```
W=~/backups/new-haven-prod/full-region-2026-09-29          # a region copy
NH_WORKERS=3 python3 treemap.py $W/region $W/trees.npz      # ~10 min for 4,700 regions
python3 logs.py $W/logs.json <vanilla extra jar> <neoforge universal jar> <mods dir> mods-vendored mods/newhaven-trees/build/libs
python3 coverage.py $W/trees.npz $W/logs.json <dynamictrees jar> mods/newhaven-trees/src <candidate src> $W/out
python3 render.py $W/trees.npz $W/out/resolved.npz $W/out/hubs.json $W/out/maps
./ingame-test.sh <candidate src> $W/out/resolved.npz $W/region all
```

`coverage.py` exits 1 when an in-scope log has no source in the played world
(chunks with at least one minute of player time). In scope: blocks ending in
`_log`, not stripped, not Nether.

## How drops are predicted

Dynamic Trees 1.7.2 resolves the species of a tree when it is chopped:

1. the root block entity's species, if its family matches the trunk;
2. else the first species of the trunk's family whose `common_override` biome
   pattern matches the biome at the trunk;
3. else the family's common species.

Then the loot table `<family ns>:trees/branches/<family>/<species ns>/<species>`
if it exists, else `<family ns>:trees/branches/<family>`. Both rules were
confirmed on the scratch server (`dt gettree` on existing trees, drops from
felling). So a treepack can change what an existing tree drops without
touching any block in the world.

## Scratch server

`ingame-test.sh <pack src|committed> <resolved.npz|none> <region dir|none> up`
copies the chosen regions plus beta's `level.dat` into the scratch dir
(`NH_TREES_TEST_DIR`, default `~/.cache/nh-trees-check/run`, wiped on every
`up`), zips the candidate `src/` into a jar, and mounts it over
`/data/mods/newhaven-trees.jar` in a compose generated by
`scripts/ci/cljoin-compose.py` (container `nh-dev-trees-b`, loopback ports
25596/25696). `none none` starts an empty world for fresh generation:
`forceload add` a block of chunks and scan the result. Configs are copied and
patched for the scratch run only: newhaven-core hibernation off and ServerCore
activation range off, because with no player online neither lets entities
tick, and a felled tree is an entity until it lands. `down` stops save-safe
and keeps the world for an after-census. rcon-cli needs `--` before a command
with negative coordinates.
