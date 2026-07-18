# Lane: item census — STATUS

## Status: DONE — queued in MERGE-QUEUE.md

## Built and verified

- `census/scan.py` — static jar scanner (Python 3, no external deps)
- `census/pack-registry.json` — machine-readable dump, 6 328 entries
- `census/PACK-ITEM-CENSUS.md` — markdown census (counts, prune candidates, gaps)
- `.gitignore` — `census/.work/` excluded (scratch unzip dir, never committed)
- `NEEDS-CAPTAIN.md` — stardew_fishing drift + custom-mod gap flagged
- `RELEASE-READINESS.md` — item census row marked done

All in commit `cd3f5a9` on branch `lane-item-census`, queued in MERGE-QUEUE.

## Scanner: what it does

Reads all 109 jars from `server/data/mods/`. For each jar:
1. Parses `META-INF/neoforge.mods.toml` (only `[[mods]]` sections — not deps)
   for displayName/version metadata.
2. Discovers all `assets/<modid>/lang/en_us.json` paths by scanning the zip
   file list (not by constructing paths from the toml modId — that was broken).
3. Parses each lang file; categorizes keys by type prefix (`item.`, `block.`,
   `entity.`, `biome.`, `enchantment.`, etc.).
4. Filters tooltip/sub-keys (item name part must have no `.`).
5. Handles painting `.title` suffix and reversed `modid.block.name` format.

Folds in existing `sea/catalog/items.csv` and `table/catalog/items.csv`.

## Coverage numbers

| Coverage | Count |
|----------|------:|
| Jars scanned | 109 |
| Jars with content entries | 53 |
| Infrastructure/lib jars | 56 |
| Total registry entries | 6 328 |
| — Items | 1 529 |
| — Blocks | 4 447 |
| — Entities | 143 |
| — Other (enchantments, paintings, etc.) | 106 |
| Unique mod namespaces | 54 |

## Known gaps (in PACK-ITEM-CENSUS.md §Static Scan Gaps)

1. **Custom New Haven mods not in scan set:** gooddog, hearthfolk, foodeffects,
   tempo, sleepatdusk, newhaven-trees are built from source — not in
   `server/data/mods/`. Need a live-server `/neoforge dump` for full coverage.
2. **stardew_fishing still in server/data/mods:** cut mod, should be removed.
   Captain action item in NEEDS-CAPTAIN.md.
3. Runtime-only registrations, datagen'd IDs, JiJ sub-jars, tag memberships —
   all require a booted server.

## Resume / next up

Captain prune+emphasize pass: read `census/PACK-ITEM-CENSUS.md §Prune / Feature
Candidates` and make cut/keep/emphasize calls per mod. No code changes needed for
the census itself — it's complete.

If deeper coverage is needed: boot server, run `/neoforge dump`, feed output to
a follow-on script that merges with this registry.
