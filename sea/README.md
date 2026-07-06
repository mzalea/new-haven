# sea/ — Lane 02 Fishing & Oceans workspace

Working folder for the fishing/ocean(water) lane. Pairs with the design spec
[SEA_SPEC.md](../SEA_SPEC.md) (the *why*) — this folder holds the *materials*: the
lane's mods and the resources we scrape/author to support them.

## Layout

```
sea/
  mods/        the lane's mod jars (copies from server/data/mods; gitignored)
  catalog/     scraped item catalogs (tracked)
  scripts/     tooling that produces the resources
```

## mods/

Copies of the fishing/ocean mods, pulled read-only from the canonical pack at
`server/data/mods/` (a sensitive, pipeline-owned path — we copy out, never edit it).
Jars are gitignored (they're binaries, not source). Current set:

| Mod | Role |
|-----|------|
| Aquaculture | **base engine** — fish, tackle (hooks/bait/rods), catalog species (SEA_SPEC §3.5) |
| Ocean's Delight | sea-to-plate cooking bridge |
| Small Ships | day-one sailing |
| Upgrade Aquatic | ocean biome/mob content, corals |
| YUNG's Better Ocean Monuments | monument structures (no items — scrapes to 0 entries) |

To refresh the set, re-copy from `server/data/mods/` and re-run the scrape.

**Not yet in the pack (candidates to add for feel-test / gates — see SEA_SPEC §3.5):**
Alex's Caves (+ Citadel; hard boot gate), Fishing Real, Fish of Thieves (verify 1.21.1),
Unusual Fish, Aquaculture Delight. Drop their jars in `mods/` and re-scrape when added.

## catalog/

Basic scrape of every item/block per mod — the raw inventory the catch matrix
(SEA_SPEC §4), reward tiers (§5), and tackle audit (§5.3) draw from.

- `INDEX.md` — one row per mod, item/block counts, source jar.
- `<modid>.md` — per-mod table: kind, id, display name.
- `items.csv` — master list (`modid, kind, id, name, jar`) for filtering/authoring.

Regenerate any time the mod set changes:

```sh
python3 sea/scripts/scrape_items.py
```

Stdlib only, no deps. It reads whatever jars are in `mods/`.

## Findings from the first scrape

- **Tackle roster is rich:** 15 Aquaculture hooks (Diamond, Double, Glowstone, Gold,
  Heavy, Iron, Light, Nether Star, Note, Obsidian, Quartz, Redstone, Soul Sand, …) —
  the direct input for the §5.3 hook-build audit and cut/tone list.
- **"Neptune" attribution to double-check:** the scrape finds no Neptune armor in
  Upgrade Aquatic — the best-in-slot set is **Aquaculture's Neptunium** gear
  (helmet/chestplate/leggings/boots + tools + `neptunes_bounty` block). SEA_SPEC §5.1
  and ports.md describe it as "Neptune's Armor in Upgrade Aquatic loot"; the tone-down
  target looks like Aquaculture Neptunium instead. Verify against actual loot tables
  before authoring the swap.
- **Fillet items exist** (`fish_fillet_raw/cooked` + fillet knives) — the "fish cook
  direct, drop the fillet step" decision (§5.4) has a concrete target.

## Next resources (not yet built)

The catalog is deliberately *basic* — it lists what exists, not what's edible, where it
bites, or how rare it is. Planned follow-on passes, in rough order:

1. **Fish/tag pass** — mark which entries are edible fish, junk, or cooking inputs
   (from food components + tags), turning the item list into the catch-matrix pools.
2. **Hook/tackle audit** — map each hook to a §5.3 build (Provisioner / Treasure-hunter
   / Collector / Tidy / Deep) and flag combat/off-theme hooks to cut or tone.
3. **Reward/rare-item list** — the crate/keepsake pool and the cross-lane contract
   shared with the cooking lane's rare-ingredient gate (TABLE_SPEC §5).
