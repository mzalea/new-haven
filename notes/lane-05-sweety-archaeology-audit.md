# Lane 05 — Sweety's Archaeology loot audit

Resolves the STRUCTURES_SPEC §3.4 / §9.3 conditional-keep on Sweety's Archaeology.
The mod stays iff its drop tables are cosmetic/lore only; economy food, prestige
ingredients, or emeralds present and not cleanly datapack-able → cut.

## Verdict

**DATAPACK-FIXABLE — recommend keep-with-datapack. Captain call (§9.3).**

Sweety's Archaeology is **not** cosmetic/lore-only: its five archaeology dig tables
drop **emeralds, a diamond, iron/gold/copper ores + ingots + raw-ore blocks, and
vanilla tools/armor (iron pickaxe, iron sword, golden chestplate, iron/golden/diamond
horse armor)**. That trips the §3.4 firewall row directly ("Economy food, prestige
ingredients, emeralds → cut/datapack").

It survives on the datapack branch because **every unsafe drop lives in the mod's own
loot tables** at `data/sweety_archaeology/loot_table/archaeology/*.json`. A New Haven
datapack can override those five files at the same resource path (higher-priority pack
wins) and ship cleaned, cosmetic-only versions. No global loot modifier is needed —
these are the mod's tables, not injections into vanilla tables, so a straight file
override is the cleanest fix. This is the "cleanly datapack-able" case, so the firewall
says datapack rather than cut.

If the captain does not want to own five override files, **CUT** is the fallback — the
discovery flavor is nice-to-have, not core to the ocean-to-plate loop.

## Mod version + source

| Field | Value |
|-------|-------|
| Mod | Sweety's Archaeology 1.0.9b |
| Modrinth project | `Lwr07rKF` |
| Version | `5gCrslwf` (`1.0.9b`), released 2025-08-24 |
| Loader / MC | neoforge / 1.21.1 |
| File | `sweety_archaeology-1.0.9b-neoforge-1.21.1.jar` (1.36 MB) |
| Download | `https://cdn.modrinth.com/data/Lwr07rKF/versions/5gCrslwf/sweety_archaeology-1.0.9b-neoforge-1.21.1.jar` |

Jar downloaded to a temp path for inspection only — **not committed** (runtime artifact,
gitignored). This is the same version Lane 10 booted in the candidate pass.

## What loot the mod ships

- **5 archaeology dig tables** — `loot_table/archaeology/{abandoned_mineshaft,
  desert_post, prehistoric_remains, ritual_site, spruce_house}.json`. These are the
  brushable dig-site rewards and hold **all** the unsafe drops. Full listing below.
- **16 tuff-podium block tables** — `loot_table/blocks/*_tuff_podium.json`. Decor blocks
  that drop themselves. **SAFE.**
- **Map tables** — `chests/archaeology_map_in_chest.json`, `gameplay/archaeology_map.json`,
  `blocks/mineshaft_map.json`. Cosmetic treasure maps pointing to dig sites (`minecraft:map`
  / `sweety_archaeology:archaeology_map`). **SAFE.**
- **2 loot modifiers** (`neoforge:add_table`) — `cartographer_map` adds an archaeology map
  to `minecraft:chests/village/village_cartographer`; `mineshaft_map_addition` adds a map
  to `chests/abandoned_mineshaft`. Both add only maps. **SAFE.** (Registered in
  `data/neoforge/loot_modifiers/global_loot_modifiers.json`.)

Only the five dig tables need attention.

## Full dig-table listing (item ID, weight, classification)

Each pool rolls once. **UNSAFE** = emerald / diamond / vanilla ore-line (raw ore, ingot,
raw-ore block) / vanilla tool or armor / food. Everything else is SAFE: pottery sherds,
music discs, mod-native trinkets/tools/idols, decor, and low-value survival filler.

### abandoned_mineshaft.json
| Weight | Item | Class |
|--:|---|---|
| 4 | sweety_archaeology:miner_brew | UNSAFE (mod brew/drink — food surface) |
| 3 | sweety_archaeology:climbing_axe | SAFE (mod tool/trinket) |
| 3 | sweety_archaeology:music_disc_chunk_rascal | SAFE (disc) |
| 3 | minecraft:potion | SAFE (water/awkward filler) |
| 2 | minecraft:raw_iron | **UNSAFE (ore)** |
| 2 | minecraft:raw_copper | **UNSAFE (ore)** |
| 2 | minecraft:raw_gold | **UNSAFE (ore)** |
| 2 | minecraft:torch | SAFE |
| 2 | minecraft:oak_planks | SAFE |
| 2 | minecraft:potion | SAFE |
| 1 | minecraft:iron_pickaxe | **UNSAFE (tool)** |
| 1 | minecraft:coal | **UNSAFE (ore/fuel-economy)** |
| 1 | minecraft:glow_berries | **UNSAFE (food)** |
| 1 | minecraft:raw_iron_block | **UNSAFE (ore block)** |
| 1 | minecraft:raw_gold_block | **UNSAFE (ore block)** |
| 1 | minecraft:iron_ingot | **UNSAFE (ingot)** |
| 1 | minecraft:gold_ingot | **UNSAFE (ingot)** |
| 1 | minecraft:bone | SAFE |
| 1 | minecraft:gunpowder | SAFE |
| 1 | minecraft:rotten_flesh | SAFE |
| 1 | minecraft:minecart | SAFE (utility filler) |
| 1 | minecraft:string | SAFE |
| 1 | minecraft:cobblestone | SAFE |
| 1 | minecraft:rail | SAFE |
| 1 | minecraft:miner_pottery_sherd | SAFE (sherd) |
| 1 | minecraft:bucket | SAFE (utility filler) |

### desert_post.json
| Weight | Item | Class |
|--:|---|---|
| 4 | minecraft:gold_ingot | **UNSAFE (ingot)** |
| 4 | minecraft:emerald | **UNSAFE (currency)** |
| 3 | sweety_archaeology:spider_amulet | SAFE (mod trinket) |
| 3 | sweety_archaeology:golden_cube | SAFE (mod trinket) |
| 3 | minecraft:candle | SAFE (decor) |
| 3 | minecraft:sugar_cane | SAFE |
| 2 | minecraft:dead_bush | SAFE |
| 2 | minecraft:paper | SAFE |
| 2 | minecraft:string | SAFE |
| 2 | minecraft:prize_pottery_sherd | SAFE (sherd) |
| 2 | minecraft:arrow | SAFE |
| 2 | minecraft:bowl | SAFE |
| 2 | minecraft:dune_armor_trim_smithing_template | SAFE (cosmetic trim — mild prestige, see note) |
| 2 | minecraft:gunpowder | SAFE |
| 2 | minecraft:brick | SAFE |
| 1 | minecraft:gold_nugget | **UNSAFE (ingot-line)** |
| 1 | minecraft:golden_chestplate | **UNSAFE (armor)** |
| 1 | minecraft:iron_sword | **UNSAFE (tool)** |
| 1 | minecraft:diamond | **UNSAFE (prestige)** |
| 1 | minecraft:iron_horse_armor | **UNSAFE (armor)** |
| 1 | minecraft:golden_horse_armor | **UNSAFE (armor)** |
| 1 | minecraft:diamond_horse_armor | **UNSAFE (armor)** |
| 1 | minecraft:brewer_pottery_sherd | SAFE (sherd) |
| 1 | minecraft:skull_pottery_sherd | SAFE (sherd) |
| 1 | minecraft:archer_pottery_sherd | SAFE (sherd) |
| 1 | minecraft:bow | SAFE |
| 1 | minecraft:rotten_flesh | SAFE |
| 1 | minecraft:bone | SAFE |
| 1 | minecraft:clay_ball | SAFE |

### prehistoric_remains.json
All SAFE — no ores, ingots, emeralds, or diamonds.
| Weight | Item | Class |
|--:|---|---|
| 5 | minecraft:bone | SAFE |
| 3 | minecraft:flint | SAFE |
| 3 | minecraft:charcoal | SAFE |
| 3 | minecraft:arrow | SAFE |
| 2 | minecraft:nautilus_shell | SAFE (trinket) |
| 2 | sweety_archaeology:fossilised_egg | SAFE (mod lore item) |
| 2 | minecraft:bone_block | SAFE |
| 2 | minecraft:leather | SAFE |
| 2 | minecraft:bow | SAFE |
| 2 | minecraft:bowl | SAFE |
| 2 | minecraft:archer_pottery_sherd | SAFE (sherd) |
| 1 | sweety_archaeology:silex_pickaxe / axe / sword / shovel / hoe | SAFE (mod flint-tier tools) |
| 1 | minecraft:bone_meal | SAFE |
| 1 | minecraft:skeleton_skull | SAFE (decor) |
| 1 | minecraft:torchflower_seeds | SAFE (vanilla archaeology seed) |
| 1 | minecraft:pitcher_pod | SAFE (vanilla archaeology seed) |
| 1 | minecraft:stick / string / rotten_flesh / hanging_roots / dead_bush | SAFE |
| 1 | minecraft:burn_pottery_sherd | SAFE (sherd) |

### ritual_site.json
| Weight | Item | Class |
|--:|---|---|
| 4 | minecraft:emerald | **UNSAFE (currency)** |
| 2 | sweety_archaeology:weather_idol_sun / rain / thunder | SAFE (mod trinkets) |
| 2 | sweety_archaeology:ancient_berries | **UNSAFE (food)** |
| 2 | minecraft:bone | SAFE |
| 2 | sweety_archaeology:silex_axe | SAFE (mod tool) |
| 1 | minecraft:amethyst_shard | **UNSAFE (economy gem)** |
| 1 | minecraft:cobblestone | SAFE |
| 1 | minecraft:skeleton_skull | SAFE |
| 1 | minecraft:goat_horn | SAFE |
| 1 | minecraft:hanging_roots | SAFE |
| 1 | sweety_archaeology:silex_sword | SAFE (mod tool) |
| 1 | minecraft:stick | SAFE |
| 1 | minecraft:flint | SAFE |
| 1 | sweety_archaeology:fossilised_egg | SAFE (mod lore item) |

### spruce_house.json
| Weight | Item | Class |
|--:|---|---|
| 3 | minecraft:raw_gold | **UNSAFE (ore)** |
| 2 | minecraft:lantern | SAFE (decor) |
| 2 | sweety_archaeology:broken_clock | SAFE (mod trinket) |
| 2 | minecraft:gold_ingot | **UNSAFE (ingot)** |
| 2 | minecraft:raw_gold_block | **UNSAFE (ore block)** |
| 2 | minecraft:howl_pottery_sherd | SAFE (sherd) |
| 2 | minecraft:music_disc_chirp | SAFE (disc) |
| 1 | minecraft:iron_ingot | **UNSAFE (ingot)** |
| 1 | minecraft:gold_nugget | **UNSAFE (ingot-line)** |
| 1 | minecraft:spruce_hanging_sign / spruce_sapling / spruce_planks | SAFE (decor) |
| 1 | minecraft:red_mushroom / brown_mushroom / red_mushroom_block | SAFE |
| 1 | minecraft:bone | SAFE |
| 1 | minecraft:brick | SAFE |
| 1 | minecraft:glass_bottle | SAFE |
| 1 | minecraft:music_disc_mall / far / strad | SAFE (discs) |

## Unsafe-drop summary (firewall trips)

| Item | Tables | Firewall category |
|---|---|---|
| minecraft:emerald | desert_post (4), ritual_site (4) | Emeralds / currency |
| minecraft:diamond | desert_post (1) | Prestige / vanilla survival |
| minecraft:amethyst_shard | ritual_site (1) | Economy gem |
| minecraft:raw_iron / raw_copper / raw_gold | mineshaft, spruce_house | Vanilla ore |
| minecraft:raw_iron_block / raw_gold_block | mineshaft, spruce_house | Vanilla ore block |
| minecraft:iron_ingot / gold_ingot / gold_nugget / coal | mineshaft, desert_post, spruce_house | Vanilla economy metal |
| minecraft:iron_pickaxe / iron_sword / golden_chestplate | mineshaft, desert_post | Vanilla tool/armor |
| minecraft:iron/golden/diamond_horse_armor | desert_post | Vanilla armor |
| minecraft:glow_berries | mineshaft (1) | Food |
| sweety_archaeology:ancient_berries | ritual_site (2) | Food (mod) |
| sweety_archaeology:miner_brew | mineshaft (4) | Drink/brew (mod food surface) |

**Borderline noted, kept SAFE for now:** `dune_armor_trim_smithing_template` (cosmetic
trim, only mild prestige); `minecart` / `bucket` / `rail` (utility filler, not economy
metal — though they embed iron, they're not the ore/ingot faucet the firewall targets);
vanilla `potion` (water/filler). The captain can pull the smithing template into the
strip list if trims count as prestige.

## If DATAPACK-FIXABLE — the override

Ship a New Haven datapack overriding the five dig tables at the **mod's own** paths (note
the 1.21 singular `loot_table` directory, matching the jar):

```
data/sweety_archaeology/loot_table/archaeology/abandoned_mineshaft.json
data/sweety_archaeology/loot_table/archaeology/desert_post.json
data/sweety_archaeology/loot_table/archaeology/prehistoric_remains.json   (already clean — override optional)
data/sweety_archaeology/loot_table/archaeology/ritual_site.json
data/sweety_archaeology/loot_table/archaeology/spruce_house.json
```

Each override = a copy of the original table with the UNSAFE entries in the summary above
removed from the pool (and, optionally, re-weighting the survivors so the pool doesn't
feel thin). `prehistoric_remains.json` is already cosmetic/lore-only and needs no override.
The maps, podium blocks, and the two `add_table` loot modifiers are untouched — all SAFE.

Why override, not the §10.2 global loot-firewall modifier: the firewall modifier strips
items tagged `#newhaven:loot_firewall` from *every* table and is aimed at rare-fish /
prestige-ingredient leakage into third-party tables. Here the offending items are plain
vanilla ores/emeralds/diamonds sitting in the *mod's own* five tables, so a direct
same-path override is simpler, self-documenting, and avoids tagging vanilla staples
globally. Writing the actual override JSON is the follow-on lane (out of scope here per
the brief).
