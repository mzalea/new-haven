#!/usr/bin/env python3
"""Generate the New Haven worldgen-finish datapack — the immersion pass that
finalizes the launch world's surface look before the Chunky pregen restarts.

Source of truth: ops/WORLDGEN-FINISH-TODO.md §1-4 (all captain-approved).
Idempotent: re-run to regenerate identical bytes. Model: zz_newhaven_mob_biomes.

Mechanisms:
- §1 Bury exposed stone: same-id vanilla/Create placed_feature overrides that
  cap the height_range max Y. Copied byte-for-byte from the server + Create jar,
  with ONLY the max_inclusive.absolute field lowered. Load-order: this datapack
  sorts after minecraft/create, so the override wins.
- §2 Resurrect dead flora: Still Life replaces the overworld biome source, so a
  feature scoped to a bare vanilla biome id (minecraft:meadow / minecraft:beach /
  vanilla ocean ids) is INERT. We add NEW neoforge:add_features biome_modifiers
  targeting explicit Still Life biomes so the flora bakes into realistic biomes.
  Trees + surface-replacement (Meadow) are deliberately excluded — DT owns trees.
- §3 Fix mis-placed vegetation: same-id override of the mod's biome_modifier
  (retarget biomes / add denied_biomes) or edit the mod's own tag; plus
  neoforge:remove_features to strip vanilla features baked into SL biome files.
- §4 Taste calls (all YES): UA coastal edge plants bridged via overriding UA's
  own has_feature/* tags; Beachparty sandwaves added at reduced count;
  Supplementaries wild_flax capped by defining #supplementaries:has_wild_flax.

Every still_life:* biome id below is grep-verified against the still_life
0.1.1 biome set (see verify: build asserts against sl_biomes at gen time is
manual; the lane report lists the grep check).
"""
import json, pathlib

ROOT = pathlib.Path(__file__).parent
NS = "newhaven_worldgen_finish"

def wj(relpath, obj):
    p = ROOT / relpath
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(obj, indent=2) + "\n")
    print("wrote", relpath)

SL = "still_life:"
def sl(*names):
    return [SL + n for n in names]

# ---------------------------------------------------------------------------
# Still Life climate families (from .lane-brief.md; ids in the SL 0.1.1 set).
# ---------------------------------------------------------------------------
ALPINE = sl(
    "alpine_plains", "alpine_heathlands", "alpine_tundra", "boreal_alpine_tundra",
    "snowy_boreal_alpine_tundra",
)
# Cold wet highlands / cold highland band for eriophorum + firs
ALPINE_COLD_WET = sl(
    "alpine_plains", "alpine_heathlands", "alpine_tundra", "boreal_alpine_tundra",
    "snowy_boreal_alpine_tundra", "cold_barren_highlands", "taiga_highlands",
)
# Boreal / cool for fir shrubs
BOREAL = sl(
    "cold_taiga", "cold_taiga_clearings", "evergreen_taiga", "larch_woodlands",
    "pine_woods",
)
# Highland family (boulders + salt)
HIGHLANDS = sl(
    "alpine_plains", "alpine_heathlands", "alpine_tundra", "boreal_alpine_tundra",
    "snowy_boreal_alpine_tundra", "mediterranean_highlands",
    "barren_mediterranean_highlands", "mediterranean_wooded_highlands",
    "wooded_highlands", "savanna_highlands", "tropical_highlands",
    "dry_tropical_highlands", "taiga_highlands", "cold_barren_highlands",
)
# Temperate forest (apple)
TEMPERATE_FOREST = sl(
    "temperate_forest", "temperate_mixed_forest", "old_growth_temperate_forest",
    "birch_forest", "mixed_forest_steppe",
)
# Temperate + warm-temperate (cherry)
TEMPERATE_WARM_FOREST = sl(
    "temperate_forest", "temperate_mixed_forest", "old_growth_temperate_forest",
    "birch_forest", "mixed_forest_steppe", "warm_temperate_woodlands",
    "warm_temperate_clearings", "mediterranean_forest",
)
# Mediterranean / warm-temperate wine country
MEDITERRANEAN = sl(
    "mediterranean_forest", "mediterranean_shrubland", "mediterranean_steppe",
    "wooded_mediterranean_steppe", "warm_temperate_woodlands",
    "warm_temperate_clearings",
)
# Savanna
SAVANNA = sl(
    "grassland_savanna", "wooded_savanna", "humid_savanna", "savanna_highlands",
    "flooded_savanna",
)
# Grapes target: mediterranean + warm-temperate + savanna (NOT alpine/boreal/cold)
GRAPE_WARM = MEDITERRANEAN + SAVANNA
# Beaches
ALL_BEACHES = sl(
    "arctic_beach", "tundra_beach", "cold_tundra_beach", "taiga_beach",
    "temperate_beach", "mediterranean_beach", "savanna_beach", "tropical_beach",
    "arid_beach",
)
WARM_BEACHES = sl("tropical_beach", "savanna_beach", "arid_beach")
TEMPERATE_MED_BEACHES = sl("temperate_beach", "mediterranean_beach")
COOL_TEMPERATE_BEACHES = sl(
    "temperate_beach", "taiga_beach", "tundra_beach", "cold_tundra_beach",
)
# Oceans (shallow + deep, all temperature bands)
ALL_OCEANS = sl(
    "arctic_shallow_ocean", "cold_shallow_ocean", "temperate_shallow_ocean",
    "subtropical_shallow_ocean", "tropical_shallow_ocean",
    "arctic_deep_ocean", "cold_deep_ocean", "temperate_deep_ocean",
    "subtropical_deep_ocean", "tropical_deep_ocean",
)
DEEP_OCEANS = sl(
    "arctic_deep_ocean", "cold_deep_ocean", "temperate_deep_ocean",
    "subtropical_deep_ocean", "tropical_deep_ocean",
)
SHALLOW_OCEANS = sl(
    "arctic_shallow_ocean", "cold_shallow_ocean", "temperate_shallow_ocean",
    "subtropical_shallow_ocean", "tropical_shallow_ocean",
)
# Cold / boreal band for FD potatoes (cool-climate)
COLD_BOREAL = sl(
    "cold_taiga", "cold_taiga_clearings", "evergreen_taiga", "larch_woodlands",
    "pine_woods", "snowy_tundra", "lush_tundra", "wooded_tundra", "barren_tundra",
    "cold_steppe", "dry_cold_steppe", "alpine_tundra", "boreal_alpine_tundra",
)
# SL caves — exclude vegetation (FD carrots/onions deny)
CAVES = sl(
    "barren_caves", "frozen_caves", "glowing_caves", "haunted_depths",
    "infested_tunnels", "mushroom_caves", "scorched_caves",
)
# Arctic / cold-tundra to also deny from carrots/onions
ARCTIC_COLD = sl(
    "arctic_desert", "barren_arctic_desert", "arctic_desert_basin",
    "arctic_glacier", "glacial_basin", "snowy_tundra", "barren_tundra",
    "arctic_wetlands",
)
# Grassland / temperate for wild_flax cap
GRASSLAND_TEMPERATE = sl(
    "grassland_savanna", "wooded_savanna", "temperate_forest",
    "temperate_mixed_forest", "birch_forest", "mixed_forest_steppe",
    "cold_steppe", "shrub_steppe",
)

BM = "data/%s/neoforge/biome_modifier/" % NS

# ===========================================================================
# §1 — Bury exposed stone (same-id placed_feature overrides, cap-Y).
#     Byte-faithful copies of the vanilla / Create feature, only max Y lowered.
# ===========================================================================
def height_uniform(min_abs, max_abs):
    return {
        "type": "minecraft:height_range",
        "height": {
            "type": "minecraft:uniform",
            "max_inclusive": {"absolute": max_abs},
            "min_inclusive": {"absolute": min_abs},
        },
    }

VPF = "data/minecraft/worldgen/placed_feature/"
# 1.1 ore_granite_upper — cap 128 -> 62
wj(VPF + "ore_granite_upper.json", {
    "feature": "minecraft:ore_granite",
    "placement": [
        {"type": "minecraft:rarity_filter", "chance": 6},
        {"type": "minecraft:in_square"},
        height_uniform(64, 62),
        {"type": "minecraft:biome"},
    ],
})
# 1.2 ore_diorite_upper
wj(VPF + "ore_diorite_upper.json", {
    "feature": "minecraft:ore_diorite",
    "placement": [
        {"type": "minecraft:rarity_filter", "chance": 6},
        {"type": "minecraft:in_square"},
        height_uniform(64, 62),
        {"type": "minecraft:biome"},
    ],
})
# 1.3 ore_andesite_upper
wj(VPF + "ore_andesite_upper.json", {
    "feature": "minecraft:ore_andesite",
    "placement": [
        {"type": "minecraft:rarity_filter", "chance": 6},
        {"type": "minecraft:in_square"},
        height_uniform(64, 62),
        {"type": "minecraft:biome"},
    ],
})
# 1.4 ore_dirt — count 7, cap 160 -> 62 (min stays 0)
wj(VPF + "ore_dirt.json", {
    "feature": "minecraft:ore_dirt",
    "placement": [
        {"type": "minecraft:count", "count": 7},
        {"type": "minecraft:in_square"},
        height_uniform(0, 62),
        {"type": "minecraft:biome"},
    ],
})
# 1.5 ore_gravel — count 14, full column (below_top/above_bottom) -> cap absolute 62.
#     Keep min above_bottom 0, cap max at absolute 62.
wj(VPF + "ore_gravel.json", {
    "feature": "minecraft:ore_gravel",
    "placement": [
        {"type": "minecraft:count", "count": 14},
        {"type": "minecraft:in_square"},
        {
            "type": "minecraft:height_range",
            "height": {
                "type": "minecraft:uniform",
                "max_inclusive": {"absolute": 62},
                "min_inclusive": {"above_bottom": 0},
            },
        },
        {"type": "minecraft:biome"},
    ],
})
# 1.6 Create striated_ores_overworld — cap 70 -> 50, keep create:config_filter.
wj("data/create/worldgen/placed_feature/striated_ores_overworld.json", {
    "feature": "create:striated_ores_overworld",
    "placement": [
        {"type": "minecraft:rarity_filter", "chance": 18},
        {"type": "minecraft:in_square"},
        height_uniform(-30, 50),
        {"type": "create:config_filter"},
    ],
})

# ===========================================================================
# §2 — Resurrect dead flora into realistic SL biomes.
# ===========================================================================
def add_features(name, biomes, features, step="vegetal_decoration"):
    wj(BM + name + ".json", {
        "type": "neoforge:add_features",
        "biomes": biomes,
        "features": features,
        "step": step,
    })

# 2.1 Meadow alpine flowers -> alpine/heathland
add_features("meadow_flowers", ALPINE, "meadow:flower_field_patch_placed")
# 2.2 Meadow eriophorum (cotton-grass) -> alpine + cold wet highlands
add_features("meadow_eriophorum", ALPINE_COLD_WET, "meadow:eriophorum_field_patch_placed")
# 2.3 Meadow small firs -> alpine + boreal (flora only; trees/surface excluded)
add_features("meadow_small_firs", ALPINE + BOREAL, "meadow:small_fir_patch_placed")
# 2.4 Meadow limestone boulders (+ slab) -> highlands, density cut 128 -> 6.
#     Override the placed_feature count, then add to SL highlands.
wj("data/meadow/worldgen/placed_feature/terrain/limestone_boulder_placed.json", {
    "feature": "meadow:terrain/limestone_boulder",
    "placement": [
        {"type": "minecraft:count", "count": 6},
        {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR_WG"},
        {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": 0},
        {"type": "minecraft:biome"},
    ],
})
add_features("meadow_boulders", HIGHLANDS, [
    "meadow:terrain/limestone_boulder_placed",
    "meadow:terrain/limestone_slab_placed",
], step="surface_structures")
# 2.5 Meadow salt ore (buried) + limestone ore -> highlands (underground_ores step)
add_features("meadow_salt_limestone", HIGHLANDS, [
    "meadow:ores/ore_salt_buried",
    "meadow:ores/ore_limestone",
], step="underground_ores")
# 2.6 Vinery apple -> temperate forests. Same-id override of vinery's modifier,
#     repointing biomes from the (inert) #vinery:spawns_cherry_tree tag.
wj("data/vinery/neoforge/biome_modifier/add_apple_tree.json", {
    "type": "neoforge:add_features",
    "biomes": TEMPERATE_FOREST,
    "features": "vinery:tree_apple",
    "step": "vegetal_decoration",
})
# 2.7 Vinery cherry -> temperate + warm-temperate forests.
wj("data/vinery/neoforge/biome_modifier/add_cherry_tree.json", {
    "type": "neoforge:add_features",
    "biomes": TEMPERATE_WARM_FOREST,
    "features": "vinery:tree_cherry",
    "step": "vegetal_decoration",
})
# 2.8 Beachparty palm(->coconut) -> warm beaches
add_features("beachparty_palm", WARM_BEACHES, "beachparty:palm_tree")
# 2.9 Beachparty seashells -> all beaches
add_features("beachparty_seashells", ALL_BEACHES, "beachparty:seashells")
# 2.10 DustyDecorations seastone / chiseled_seastone -> oceans + deep_ocean + beach.
#      Same-id overrides (mod scopes to inert vanilla ids). step underground_ores.
wj("data/dustydecorations/neoforge/biome_modifier/seastone_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS + ALL_BEACHES,
    "features": "dustydecorations:seastone",
    "step": "underground_ores",
})
wj("data/dustydecorations/neoforge/biome_modifier/chiseled_seastone_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": DEEP_OCEANS + SHALLOW_OCEANS,
    "features": "dustydecorations:chiseled_seastone",
    "step": "underground_ores",
})
# 2.11 DustyDecorations seaglass embedded sand / gravel -> ocean + beach
wj("data/dustydecorations/neoforge/biome_modifier/seaglass_embedded_sand_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS + ALL_BEACHES,
    "features": "dustydecorations:seaglass_embedded_sand",
    "step": "underground_ores",
})
wj("data/dustydecorations/neoforge/biome_modifier/seaglass_embedded_gravel_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS + ALL_BEACHES,
    "features": "dustydecorations:seaglass_embedded_gravel",
    "step": "underground_ores",
})
# 2.12 DustyDecorations embedded / deepslate embedded fish fossil -> ocean/deep_ocean/beach
wj("data/dustydecorations/neoforge/biome_modifier/embedded_fish_fossil_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS + ALL_BEACHES,
    "features": "dustydecorations:embedded_fish_fossil",
    "step": "underground_ores",
})
wj("data/dustydecorations/neoforge/biome_modifier/deepslate_embedded_fish_fossil_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": DEEP_OCEANS + ALL_BEACHES,
    "features": "dustydecorations:deepslate_embedded_fish_fossil",
    "step": "underground_ores",
})
# 2.13 FD wild potatoes -> cool-climate SL band. Same-id override: replace the
#      #minecraft:is_overworld allowed set with an explicit cold/boreal SL list.
#      Keep FD's add_features_by_filter type + temperature window (cold band).
wj("data/farmersdelight/neoforge/biome_modifier/wild_potatoes.json", {
    "type": "farmersdelight:add_features_by_filter",
    "allowed_biomes": COLD_BOREAL,
    "denied_biomes": "#c:is_underground",
    "features": "farmersdelight:patch_wild_potatoes",
    "max_temperature": 0.3,
    "min_temperature": 0.1,
    "step": "vegetal_decoration",
})

# ===========================================================================
# §3 — Fix mis-placed vegetation.
# ===========================================================================
# 3.1 Vinery base grapes -> mediterranean + warm-temperate + savanna.
#     Edit the mod's own #vinery:spawns_grape tag (replace:true = full override).
wj("data/vinery/tags/worldgen/biome/spawns_grape.json", {
    "replace": True,
    "values": GRAPE_WARM,
})
# 3.2 Vinery taiga grape -> trim mountain overlap: keep taiga family only.
wj("data/vinery/tags/worldgen/biome/spawns_taiga_grape.json", {
    "replace": True,
    "values": BOREAL + sl("taiga_highlands"),
})
# 3.3 FD wild carrots -> exclude caves + arctic/cold tundra. Same-id override
#     adds the SL caves + arctic biomes to denied_biomes (keep temp window).
wj("data/farmersdelight/neoforge/biome_modifier/wild_carrots.json", {
    "type": "farmersdelight:add_features_by_filter",
    "allowed_biomes": "#minecraft:is_overworld",
    "denied_biomes": ["minecraft:lush_caves", "minecraft:mushroom_fields"]
        + CAVES + ARCTIC_COLD,
    "features": "farmersdelight:patch_wild_carrots",
    "max_temperature": 0.9,
    "min_temperature": 0.4,
    "step": "vegetal_decoration",
})
# 3.4 FD wild onions -> same as carrots.
wj("data/farmersdelight/neoforge/biome_modifier/wild_onions.json", {
    "type": "farmersdelight:add_features_by_filter",
    "allowed_biomes": "#minecraft:is_overworld",
    "denied_biomes": ["minecraft:lush_caves", "minecraft:mushroom_fields"]
        + CAVES + ARCTIC_COLD,
    "features": "farmersdelight:patch_wild_onions",
    "max_temperature": 0.9,
    "min_temperature": 0.4,
    "step": "vegetal_decoration",
})
# 3.5 FD wild beetroots -> temperate/mediterranean beaches only (off all-9).
wj("data/farmersdelight/neoforge/biome_modifier/wild_beetroots.json", {
    "type": "farmersdelight:add_features_by_filter",
    "allowed_biomes": TEMPERATE_MED_BEACHES,
    "features": "farmersdelight:patch_wild_beetroots",
    "step": "vegetal_decoration",
})
# 3.6 FD wild cabbages -> cool/temperate beaches only.
wj("data/farmersdelight/neoforge/biome_modifier/wild_cabbages.json", {
    "type": "farmersdelight:add_features_by_filter",
    "allowed_biomes": COOL_TEMPERATE_BEACHES,
    "features": "farmersdelight:patch_wild_cabbages",
    "step": "vegetal_decoration",
})
# 3.7 vanilla sugar cane -> remove from 4 rainless deserts (baked into SL biome files).
wj(BM + "remove_sugar_cane_deserts.json", {
    "type": "neoforge:remove_features",
    "biomes": sl("arid_highlands", "xeric_shrubland", "semiarid_desert",
                 "wooded_semiarid_desert"),
    "features": "minecraft:patch_sugar_cane",
    "steps": "vegetal_decoration",
})
# 3.8 vanilla dead bush -> remove from mangrove_marsh.
wj(BM + "remove_dead_bush_mangrove.json", {
    "type": "neoforge:remove_features",
    "biomes": sl("mangrove_marsh"),
    "features": "minecraft:patch_dead_bush",
    "steps": "vegetal_decoration",
})

# ===========================================================================
# §4 — Taste calls (all YES).
# ===========================================================================
# 4.1 UA coastal edge plants -> bridge to SL beaches / rivers. Override UA's own
#     has_feature/* tags (replace:true) with SL is_beach / is_river families.
wj("data/upgrade_aquatic/tags/worldgen/biome/has_feature/beachgrass.json", {
    "replace": True,
    "values": ["#minecraft:is_beach", "#minecraft:is_river"],
})
wj("data/upgrade_aquatic/tags/worldgen/biome/has_feature/searocket.json", {
    "replace": True,
    "values": ["#minecraft:is_beach"],
})
wj("data/upgrade_aquatic/tags/worldgen/biome/has_feature/flowering_rush.json", {
    "replace": True,
    "values": ["#minecraft:is_river"],
})
wj("data/upgrade_aquatic/tags/worldgen/biome/has_feature/pickerelweed.json", {
    "replace": True,
    "values": ["#minecraft:is_river", "#c:is_swamp"],
})
# 4.2 Beachparty sandwaves -> SL beaches, count cut 50 -> 20.
#     Override the placed_feature count, then add to SL beaches.
wj("data/beachparty/worldgen/placed_feature/sandwaves.json", {
    "feature": "beachparty:sandwaves",
    "placement": [
        {"type": "minecraft:count", "count": 20},
        {"type": "minecraft:in_square"},
        {"type": "minecraft:height_range", "height": {"absolute": 60}},
        {"type": "minecraft:block_predicate_filter",
         "predicate": {"type": "minecraft:matching_fluids",
                       "fluids": "minecraft:water"}},
        {"type": "minecraft:biome"},
    ],
})
add_features("beachparty_sandwaves", ALL_BEACHES, "beachparty:sandwaves")
# 4.3 Supplementaries wild_flax -> cap to grassland/temperate. Define the
#     (otherwise-unpopulated) #supplementaries:has_wild_flax tag with the SL set.
wj("data/supplementaries/tags/worldgen/biome/has_wild_flax.json", {
    "replace": True,
    "values": GRASSLAND_TEMPERATE,
})

print("done")
