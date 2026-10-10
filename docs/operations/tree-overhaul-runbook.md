# Tree overhaul runbook (#351)

What the tree overhaul put on prod, how the world was converted, and how to do it again on another world. The tools
are in `scripts/worldscan/` (list in its README). They run on copies and scratch servers only; nothing in that folder
is mounted on beta or prod. Decisions and evidence are on #351 and the board #362.

## Live on prod
- **Server** (release #366): Dynamic Trees fork `1.7.2-nh3` (`mods-vendored/`, bind-mounted as
  `/data/mods/dynamictrees.jar`), the `newhaven-trees` treepack (35 species from `trials/ship.json`, the census biome
  table with worldgen density calibrated to prod's tree count, pale oak), and in
  `server/config-overrides/dynamictrees-server.toml` `treeGrowthMultiplier = 0.5`, `treeHarvestMultiplier = 0.75`.
  Thirteen species took over names prod already had; old families resolve to `<key>_legacy` and newhaven-core's
  `TreeLogMigration` moves an old tree that kept its stored species onto the new wood.
- **Client pack**: the same fork jar (leaf fringe off by default, a client setting for anyone who wants it), More
  Culling with `leavesCullingMode = "DEPTH"` (`client/config/moreculling.toml`; its default mode culls nothing) and
  Better Leaves, switched on once for existing players by newhaven-core (#365).
- **World**: 1,700,325 unvisited overworld chunks deleted and left to generate again with the new trees; the
  140,971 kept chunks replanted offline, and the 98,803 of them in the 490 regions the replant changed imported;
  132 purged chunks with a player-built cobbled deepslate slab road restored from the pre-purge copy (#369).
  Chunky refills the pregen square (centre -15811 -2055, radius 12,500); ChunkyAutoPause stops it while anyone is on.
  The Distant Horizons overworld database was moved to `world/data/dh-lod-pretrees-20261010/` so it rebuilds.
- **Backups** (VPS `/opt/new-haven/backups`): `new-haven-prod-manual-20261010-004328-0e8d3d88.tar` (before the purge),
  `-191157-a3a99ab4.tar` (before the replant merge), `-195504-9a2427de.tar` (before the restore).

## The rules
**Purge** (`purge_plan.py`, defaults `--minutes 5 --buffer 2`). A chunk is kept when players spent 5 minutes or more
near it (its own `InhabitedTime`), it is claimed (Open Parties and Claims), or it was visited at all and holds a block
players make (`PLAYER_BLOCKS`, any `create:` block) or an entity players leave behind (owned, vehicle, frame, stand,
Small Ships boat). Played and claimed chunks also keep every chunk within 2. Everything else is deleted (region,
entities and poi). On prod: 74,956 played, 34,177 player block, 1 claimed only, the rest buffer; 1,127 regions hold
kept chunks.

Slabs, stairs, walls, cobble and bricks above y=48 in a visited chunk are player work too: a road or a path is mostly
those. `purge_plan.py` counts them (#369; on the pre-purge prod copy that keeps 142,168 chunks, 131 of the 132
restored ones). `partb/purge_audit.py` is the second check: run it **before** the delete, review its list
(`audit.json` names the blocks per chunk), and keep anything real it finds.

**Replant** (`replant.py --zones`, zones from `zones.py --ring 0`):

| Where | What happens |
|---|---|
| Claims | Every tree comes back as the same kind on the same spot; fruit trees (apple, dark cherry, walnut), cherry blossom, azalea and pale oak are not touched |
| An hour or more of play (`InhabitedTime` >= 72,000), outside claims | Standing trees replaced one for one by the biome table's species; spots a player chopped stay empty |
| Every other kept chunk | Standing trees replaced one for one by the species worldgen picks for the biome; half the bare roots get a young tree |
| Mangroves, anywhere | Kept exactly as they are; none planted new |
| Fixed-shape jungle trees and beach palms | Kept exactly as they are; no new tree within 3 blocks of one |
| Other fixed-shape trees (Vinery fruit trees, old-worldgen dark oak, spruce, birch) | Replaced by a Dynamic Trees tree of the same kind on the same spot |
| Bushes (1 to 3 logs under leaves) | Never touched |

Each species has 6 garden copies with full growth histories, and every new tree gets a random copy and a turn (0 to
3). Every new tree wears its own `nh_` leaves, which no old tree wears, so clearing one region never strips the
trees of the next. "Hour of play" is the chunk's `InhabitedTime` (column 2 of `trees.npz` `chunks`), never the
per-tree `inhabited` array.

## Converting a world
Every step works on a copy. Prod is touched only in a stopped window (empty server, save-safe stop, manual backup),
and only to delete or swap files. MCA Selector 2.9 runs headless (`java -jar mcaselector-2.9.jar --mode ...`).

1. **Copy and scan.** A stopped-world pull of prod. `treemap.py` (trees, per-chunk `InhabitedTime`, tree blocks ->
   `trees.npz`), `biomemap.py scan` (`biomes.npz`), `zones.py <claims dir> trees.npz zones.json --ring 0`.
2. **Purge plan and audit.** `purge_plan.py <world> <plan dir>` writes `purge.csv`, `keep.json`, `summary.json`.
   `partb/purge_audit.py <world>/region <plan dir>/purge.csv <audit dir>`; review it, take the real builds out of
   `purge.csv` and add them to `keep.json`.
3. **Purge.** In the stopped window: `--mode delete --world <world> --selection purge.csv`. Count the chunks after:
   on prod MCA Selector skipped two half-generated regions (r.-26.18, r.-26.19, 1,757 chunks) without an error. Move
   the Distant Horizons database aside. Start, then run Chunky over the pregen square.
4. **Garden.** `garden.py --copies 6` on a scratch server with the shipping treepack gives the growth histories the
   planner plants from. Spruce, larch, fir and pine need theirs from sapling up, or every one plants full height.
5. **Replant.** Copy the kept regions to each scratch server and split the region list: one `replant_batch.py` lane
   per server (`--container`, `--port`, `--live-region` for that server) with `--no-verify`. A lane resumes from
   `progress.json`, ends cleanly on a `STOP` file, and stops on the first failed region. When every lane has saved,
   `partb/verify_all.py <work dir> --server NAME=RUN_DIR ...` runs `verify_zones.py` over every region in parallel.
   On prod's copy (five servers): claims 1,393 of 1,393 new trees standing and the same kind; wild 84,709 of 84,913
   standing; played 4,286 of 4,293; 98 kept claim trees changed by a few leaf blocks (97 mangrove clusters).
6. **Merge.** A fresh stopped pull of prod. `partb/merge_plan.py <work dir> <pull>/region <merge dir> --plan <plan
   dir> [--skipped r.X.Z,...]` writes one `import-<server>.csv` per server: kept chunks in replanted regions whose
   `InhabitedTime` still equals the copy's (a chunk a player came near since keeps prod's version; 0 held back on
   prod). Per server: `--mode import --world <pull> --source-world <scratch world> --selection import-<server>.csv
   --source-selection import-<server>.csv --overwrite`; then `--mode delete` with `purge-skipped.csv`. Check that
   every chunk outside the plan is unchanged in content and every imported chunk equals its replanted source, push
   region, entities and poi in a stopped window, start and spot-check.
7. **Restore**, if player work turns up after a delete: the same import from the pre-purge copy with the reviewed
   audit CSV.

## Decisions
- `TreeLogMigration` stays on: it moves any tree whose wood no longer matches its species, costs one soil scan per
  chunk load, skips trees already right, and is what a future family change relies on.
- Worldgen density stays as calibrated. Trees per chunk in fresh chunks against prod's count: savanna 2.58 vs 2.53,
  temperate forest 1.64 vs 2.04, cold taiga 1.65 vs 1.35. The misses go both ways, so it was not changed during the
  refill.
- Kapok skipped for launch (the mega jungle stands in); mega spruce plants full grown (its young stages are bare
  poles); wooded tundra keeps a median of 24 blocks; holm oak is the one wishlist tree.
- Tempo's `[trees]` multiplier does not reach Dynamic Trees (it grows through its own soil ticks); tree growth is set
  by `treeGrowthMultiplier` only.

## Where things are
- `~/backups/new-haven-prod/`: pre-purge copy `live-2026-10-09/`, after purge `after-purge-2026-10-10/`, replant
  work dir `partb-2026-10-10/` (settings, batches, merge outputs, `verify-summary.json`), census copy
  `full-region-2026-09-29/` (`trees.npz`, `biomes.npz`, the tree book).
- `~/.cache/nh-tree-shapes/`: purge plan `purge-final/`, audit and restore CSVs `audit/`, MCA Selector
  `tools/mcaselector-2.9.jar`.
- Brief: claude.ai artifact `3xt8Yn1N1MPqwor1PDgq9n`. Tree catalog: `NVPThYkfUw4SEGM456wcYf`.
