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
# NOTE (lane-boulder-fix): the entire granite/diorite/andesite/dirt/gravel ore over-reach is
# REVERTED. The "surface granite" it chased was never ore — it is still_life:stone_cliff, a
# surface rock-texture disk (see the remove_features in §3.9). RCON verification confirmed the
# air-exposure discard was INERT on it (stone_cliff is a `disk`, not a `minecraft:ore`, so
# discard_chance_on_air_exposure never applied), so even the air-exposure override served no
# purpose here — removed too. Deleted:
#   - 3 configured_feature ore_{granite,diorite,andesite} overrides (this datapack)
#   - 5 placed_feature caps ore_{granite,diorite,andesite}_upper + ore_dirt + ore_gravel (this
#     datapack; dead anyway — SL ships its own ore_*_upper that loads after minecraft:)
#   - 6 tuning-overlay caps ore_{granite,diorite,andesite}_{lower,upper}
# Net: vanilla granite/diorite/andesite/dirt/gravel generate naturally (nice underground stone
# variety for building); zero surface blight because stone_cliff is stripped from sandy biomes.
# Only the Create striated cap (§1.6) survives — a real, non-clobbered fix.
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
# 2.5 Meadow salt ore (buried + upper) + limestone ore -> highlands (underground_ores).
#     §C2 (WORLDGEN-ENRICH-MASTER): ore_salt_upper (count 22, Y136->top) was omitted
#     from the original salt bridge and stayed inert (its default targets minecraft:meadow).
#     Added here so the high-altitude salt vein generates. Underground ore, no surface risk.
add_features("meadow_salt_limestone", HIGHLANDS, [
    "meadow:ores/ore_salt_buried",
    "meadow:ores/ore_salt_upper",
    "meadow:ores/ore_limestone",
], step="underground_ores")
# --- Fruit/nut trees: rarer + tighter biomes (vanilla-style, no DT). We OVERRIDE the
#     mod's own placed feature to prepend a rarity_filter (chance 16 ~ 1/16 chunks) and
#     flatten the count to 1 (mod default was a 99:1 weighted 0/1), then scope biomes
#     tight via the add_features biome_modifier. Byte-faithful to the mod feature except
#     the leading count -> rarity_filter+count(1). ---
# Cherry biomes: warm-temperate + mediterranean forests ONLY (no plain temperate/birch).
CHERRY_FOREST = sl(
    "warm_temperate_woodlands", "warm_temperate_clearings", "mediterranean_forest",
)
def _rare_tree_placed(feature, sapling):
    return {
        "feature": feature,
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": 16},
            {"type": "minecraft:count", "count": 1},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
            {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"},
            {"type": "minecraft:biome"},
            {"type": "minecraft:block_predicate_filter",
             "predicate": {"type": "minecraft:would_survive",
                           "state": {"Name": sapling, "Properties": {"stage": "0"}}}},
        ],
    }
# 2.6 Vinery apple -> temperate forests ONLY, rare. Override placed feature (rarity 16)
#     + scope biomes.
wj("data/vinery/worldgen/placed_feature/tree_apple.json",
   _rare_tree_placed("vinery:apple", "vinery:apple_tree_sapling"))
wj("data/vinery/neoforge/biome_modifier/add_apple_tree.json", {
    "type": "neoforge:add_features",
    "biomes": TEMPERATE_FOREST,
    "features": "vinery:tree_apple",
    "step": "vegetal_decoration",
})
# 2.7 Vinery cherry -> warm-temperate + mediterranean forests ONLY, rare.
wj("data/vinery/worldgen/placed_feature/tree_cherry.json",
   _rare_tree_placed("vinery:dark_cherry", "vinery:dark_cherry_sapling"))
wj("data/vinery/neoforge/biome_modifier/add_cherry_tree.json", {
    "type": "neoforge:add_features",
    "biomes": CHERRY_FOREST,
    "features": "vinery:tree_cherry",
    "step": "vegetal_decoration",
})
# 2.8 Beachparty palm(->coconut) -> warm beaches
add_features("beachparty_palm", WARM_BEACHES, "beachparty:palm_tree")
# 2.9 Beachparty seashells -> all beaches. BEACH REFINEMENT: mod default is
#     rarity_filter chance 1 (a 32-try seashell patch in EVERY chunk = a carpet). Override
#     the placed feature to chance 8 (~1 in 8 chunks) so shells read as an occasional
#     tasteful accent, not a speckle. Configured feature (patch tries) left as the mod's.
wj("data/beachparty/worldgen/placed_feature/seashells.json", {
    "feature": "beachparty:seashells",
    "placement": [
        {"type": "minecraft:rarity_filter", "chance": 8},
        {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
        {"type": "minecraft:biome"},
    ],
})
add_features("beachparty_seashells", ALL_BEACHES, "beachparty:seashells")
# 2.10 DustyDecorations seastone / chiseled_seastone -> OCEAN FLOOR ONLY (all oceans,
#      shallow + deep). Beach targets removed — they surfaced ugly tan/dark shoreline
#      patches (and bled onto stone shores / swamp edges). step underground_ores.
wj("data/dustydecorations/neoforge/biome_modifier/seastone_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS,
    "features": "dustydecorations:seastone",
    "step": "underground_ores",
})
wj("data/dustydecorations/neoforge/biome_modifier/chiseled_seastone_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS,
    "features": "dustydecorations:chiseled_seastone",
    "step": "underground_ores",
})
# 2.11 DustyDecorations seaglass embedded sand / gravel -> OCEAN FLOOR ONLY (no beaches)
wj("data/dustydecorations/neoforge/biome_modifier/seaglass_embedded_sand_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS,
    "features": "dustydecorations:seaglass_embedded_sand",
    "step": "underground_ores",
})
wj("data/dustydecorations/neoforge/biome_modifier/seaglass_embedded_gravel_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS,
    "features": "dustydecorations:seaglass_embedded_gravel",
    "step": "underground_ores",
})
# 2.12 DustyDecorations embedded / deepslate embedded fish fossil -> OCEAN FLOOR ONLY
#      (fossils in deep ocean; no beaches).
wj("data/dustydecorations/neoforge/biome_modifier/embedded_fish_fossil_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": ALL_OCEANS,
    "features": "dustydecorations:embedded_fish_fossil",
    "step": "underground_ores",
})
wj("data/dustydecorations/neoforge/biome_modifier/deepslate_embedded_fish_fossil_biome_modifier.json", {
    "type": "neoforge:add_features",
    "biomes": DEEP_OCEANS,
    "features": "dustydecorations:deepslate_embedded_fish_fossil",
    "step": "underground_ores",
})
# 2.13 FD wild potatoes -> cool-climate SL band. Same-id override: replace the
#      #minecraft:is_overworld allowed set with an explicit cold/boreal SL list.
#      §C1 (WORLDGEN-ENRICH-MASTER): the prior fix narrowed the biome list to
#      COLD_BOREAL but LEFT min_temp 0.1 / max_temp 0.3 in place. add_features_by_filter
#      ANDs the biome list with the temp window, and every COLD_BOREAL biome sits at
#      temp 0.4-0.7 -> empty intersection -> potatoes generated NOWHERE. Drop the temp
#      window entirely; the COLD_BOREAL biome list alone gates placement now.
wj("data/farmersdelight/neoforge/biome_modifier/wild_potatoes.json", {
    "type": "farmersdelight:add_features_by_filter",
    "allowed_biomes": COLD_BOREAL,
    "denied_biomes": "#c:is_underground",
    "features": "farmersdelight:patch_wild_potatoes",
    "step": "vegetal_decoration",
})

# ---------------------------------------------------------------------------
# §D (WORLDGEN-ENRICH-MASTER) — Ecologics latent worldgen. Every Ecologics block/
# flora feature targets a bare vanilla biome id -> 100% inert under SL. Same-id
# overrides of the mod's neoforge:add_features biome_modifiers repoint them at the
# right SL families. Captain: D1/D2/D3 = ENRICH; D4 coconut/seashell + D5 azalea/moss
# = leave dead (coconut dups Beachparty's palm; SL lush caves cover moss) — untouched.
# ---------------------------------------------------------------------------
# Arid family for prickly pear (SL deserts, ground/sand).
ARID = sl(
    "arid_desert", "arid_highlands", "arid_beach", "semiarid_desert",
    "wooded_semiarid_desert", "xeric_shrubland", "cold_desert", "cold_semi_desert",
)
# Arctic coast/shallow band for thin ice (pairs with the bridged penguins).
ARCTIC_COAST = sl(
    "arctic_beach", "cold_tundra_beach", "tundra_beach", "arctic_shallow_ocean",
    "arctic_river", "arctic_glacier", "glacial_basin", "arctic_wetlands",
)
# D1 walnut tree -> SL temperate forests ONLY, rare (mod default: minecraft:plains,
#     inert). Override the mod's placed feature (mod default was a 19:1 weighted 0/1) to
#     a rarity_filter chance 16 + flat count 1, then scope biomes. Byte-faithful to the
#     mod feature except the leading count -> rarity_filter+count(1).
wj("data/ecologics/worldgen/placed_feature/walnut.json", {
    "feature": "ecologics:walnut_tree",
    "placement": [
        {"type": "minecraft:rarity_filter", "chance": 16},
        {"type": "minecraft:count", "count": 1},
        {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"},
        {"type": "minecraft:block_predicate_filter",
         "predicate": {"type": "minecraft:would_survive",
                       "state": {"Name": "minecraft:oak_sapling",
                                 "Properties": {"stage": "0"}}}},
        {"type": "minecraft:biome"},
    ],
})
wj("data/ecologics/neoforge/biome_modifier/add_walnut_tree.json", {
    "type": "neoforge:add_features",
    "biomes": TEMPERATE_FOREST,
    "features": "ecologics:walnut",
    "step": "vegetal_decoration",
})
# D2 prickly pear -> SL arid biomes (mod default: minecraft:desert, inert). The
# ecologics:prickly_pear placed feature carries its own survival predicate.
wj("data/ecologics/neoforge/biome_modifier/add_prickly_pear.json", {
    "type": "neoforge:add_features",
    "biomes": ARID,
    "features": "ecologics:prickly_pear",
    "step": "vegetal_decoration",
})
# D3 thin ice -> SL arctic coasts / shallow (mod default: frozen_ocean/river/
# snowy_plains, all inert). Keep the mod's top_layer_modification step.
wj("data/ecologics/neoforge/biome_modifier/add_thin_ice_patch.json", {
    "type": "neoforge:add_features",
    "biomes": ARCTIC_COAST,
    "features": "ecologics:thin_ice_patch",
    "step": "top_layer_modification",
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
# 3.9 THE surface-granite FIX (lane-boulder-fix, RCON-verified + predicate-verified). The
#     pure-granite lump the captain chased on sandy shores is a SINGLE Still Life feature:
#     still_life:stone_cliff — a dual_noise "cliff rock" disk (count 110/chunk) placed on
#     WORLD_SURFACE_WG at the raw_generation step. Its inner block_predicate_filter is an
#     any_of of cliff-edge tests that fire where the surface block (SAND INCLUDED) has air/
#     water at diagonal offsets — i.e. exactly the sand->water waterline and steep sandy dune
#     faces — where it replaces sand with granite/tuff/andesite (noise picks the locally-
#     dominant colour, so it reads as a granite blob). NOT ore (the §1 air-exposure discard is
#     inert on a disk feature) and NOT the boulder feature. Strip it from the SANDY biomes ONLY
#     (all 9 beaches + the sandy deserts) via neoforge:remove_features at raw_generation. KEEP
#     stone_cliff on grass/stone/forest/highland biomes — there the cliff rock is intended
#     natural texture.
#
#     NOT touched (verified inert / not the culprit, so left as SL intends):
#     - still_life:pf_other/ground/boulders_beach (the mixed-stone `boulder` CF): its placement
#       predicate requires the block BELOW to be grass/mud/dirt/gravel/podzol/etc — SAND IS
#       EXCLUDED — so it never fires on real sand beaches; it only textures beaches that back
#       onto dirt/grass. Left in place.
#     - still_life:steep_slope_beach: places minecraft:packed_mud on sandy waterline/slope faces
#       (same placement niche as stone_cliff). NOT granite, but the captain flagged the brown mud
#       blotches on the sand beaches (RCON: packed_mud caps + full-depth mud blobs, e.g.
#       -14966/-2865) as blights. STRIPPED from the 9 beaches too (see the second remove below).
#       The sandy DESERTS' steep_slope_steppe/steep_slope_cold place coarse_dirt (natural arid
#       ground, not flagged) — left in place.
BEACHES_9 = sl(
    "arctic_beach", "arid_beach", "cold_tundra_beach", "mediterranean_beach",
    "savanna_beach", "taiga_beach", "temperate_beach", "tropical_beach", "tundra_beach",
)
# Sandy deserts (all carry stone_cliff). arid_desert included — it has stone_cliff (surface
# granite on its dune faces) even though it lists no boulder feature.
SANDY_ALL = BEACHES_9 + sl(
    "arid_highlands", "arctic_desert_basin", "semiarid_desert", "wooded_semiarid_desert",
    "xeric_shrubland", "cold_desert", "cold_semi_desert", "arctic_desert",
    "barren_arctic_desert", "arid_desert",
)
wj(BM + "remove_stone_cliff_sandy.json", {
    "type": "neoforge:remove_features",
    "biomes": SANDY_ALL,
    "features": "still_life:stone_cliff",
    "steps": "raw_generation",
})
# Also strip the packed_mud slope feature from the 9 sand beaches only (deserts use
# steep_slope_steppe/cold = coarse_dirt, left as natural arid ground). Beaches -> pure sand.
wj(BM + "remove_steep_slope_beach.json", {
    "type": "neoforge:remove_features",
    "biomes": BEACHES_9,
    "features": "still_life:steep_slope_beach",
    "steps": "raw_generation",
})

# ===========================================================================
# §4 — Taste calls (all YES).
# ===========================================================================
# 4.1 UA coastal edge plants. BEACH REFINEMENT (captain: beaches too "wild"): pull the
#     scattered plant clutter OFF beaches. beachgrass -> RIVERS ONLY (dropped from beach);
#     searocket -> EMPTIED (its only target was beaches). flowering_rush + pickerelweed
#     were river/swamp only already -> unchanged. Beaches now carry no UA edge plants.
wj("data/upgrade_aquatic/tags/worldgen/biome/has_feature/beachgrass.json", {
    "replace": True,
    "values": ["#minecraft:is_river"],
})
wj("data/upgrade_aquatic/tags/worldgen/biome/has_feature/searocket.json", {
    "replace": True,
    "values": [],
})
wj("data/upgrade_aquatic/tags/worldgen/biome/has_feature/flowering_rush.json", {
    "replace": True,
    "values": ["#minecraft:is_river"],
})
wj("data/upgrade_aquatic/tags/worldgen/biome/has_feature/pickerelweed.json", {
    "replace": True,
    "values": ["#minecraft:is_river", "#c:is_swamp"],
})
# 4.2 Beachparty sandwaves. BEACH REFINEMENT: mod default count 50, prior trim 20 -> now
#     RARE. Replace the per-chunk count with a rarity_filter chance 12 + count 1 (a lone
#     sand-ripple disk ~1 in 12 chunks, not a per-chunk field).
wj("data/beachparty/worldgen/placed_feature/sandwaves.json", {
    "feature": "beachparty:sandwaves",
    "placement": [
        {"type": "minecraft:rarity_filter", "chance": 12},
        {"type": "minecraft:count", "count": 1},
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

# ===========================================================================
# §E (WORLDGEN-ENRICH-MASTER + FLOWER-SURVEY) — native-realistic per-biome flower
# palette. Additive on top of Still Life (never strip SL's own flowers). One
# add_features biome_modifier per (family, flower) placing mostly free/unused vanilla
# blocks, scoped to explicit still_life:* lists. Density matched to SL's own sparse
# scale (tries 4-32) so additions blend. All new configured/placed features live in
# this datapack's own namespace.
#
# E1 (Meadow-5 alpine flowers + UA emergents) is ALREADY done above (§2.1 meadow_flowers
# -> ALPINE; §4.1 UA has_feature tag overrides). NOT re-added here (no-dup rule).
# E2 = this vanilla palette. E3 = Wilder Flowers blocks folded in by climate (below).
# ===========================================================================
CF = "data/%s/worldgen/configured_feature/flora/" % NS
PF = "data/%s/worldgen/placed_feature/flora/" % NS
FEAT = NS + ":flora/"

# Ground blocks a flower can sit on (matches SL's cornflower/allium predicate set).
_GROUND = ["minecraft:grass_block", "minecraft:podzol", "minecraft:moss_block",
           "minecraft:mycelium", "minecraft:dirt", "minecraft:coarse_dirt"]

def _flower_cf(block, tries):
    """random_patch configured feature placing one vanilla 1-high flower on ground.
    (1-high blocks only — 2-high flowers need a dedicated tall_flower feature and are
    intentionally excluded to avoid broken half-blocks.)"""
    place = [{
        "type": "minecraft:block_predicate_filter",
        "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
            {"type": "minecraft:matching_blocks", "blocks": _GROUND, "offset": [0, -1, 0]},
        ]},
    }]
    inner = {"type": "minecraft:simple_block",
             "config": {"to_place": {"type": "minecraft:simple_state_provider",
                                     "state": {"Name": block}}}}
    return {"type": "minecraft:random_patch", "config": {
        "feature": {"feature": inner, "placement": place},
        "tries": tries, "xz_spread": 7, "y_spread": 3,
    }}

def _flower_pf(name):
    return {"feature": FEAT + name, "placement": [
        {"type": "minecraft:rarity_filter", "chance": 3},
        {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
        {"type": "minecraft:biome"},
    ]}

# --- flower registry: flower-name -> (block, tries) ---
_FLOWERS = {
    "allium":            ("minecraft:allium", 20),
    "oxeye_daisy":       ("minecraft:oxeye_daisy", 16),
    "cornflower":        ("minecraft:cornflower", 16),
    "dandelion":         ("minecraft:dandelion", 16),
    "blue_orchid":       ("minecraft:blue_orchid", 20),
    "pink_petals":       ("minecraft:pink_petals", 12),
    "spore_blossom":     ("minecraft:spore_blossom", 4),
    "lily_of_the_valley":("minecraft:lily_of_the_valley", 12),
    "azure_bluet":       ("minecraft:azure_bluet", 12),
}

def flora(tag, biomes, *flowers):
    """Add a per-family flower palette. Each (family, flower) gets its OWN configured
    + placed feature (named flora/<family>_<flower>) so no single feature id is shared
    across biomes with conflicting SL feature orders — this is what avoids NeoForge's
    "Feature order cycle" (a shared feature placed into biomes whose existing SL feature
    orders disagree forces an unsatisfiable global order). Same block/density as the
    palette intends; only the feature-id namespacing changed."""
    feats = []
    for f in flowers:
        block, tries = _FLOWERS[f]
        name = "%s_%s" % (tag, f)
        wj(CF + name + ".json", _flower_cf(block, tries))
        wj(PF + name + ".json", _flower_pf(name))
        feats.append(FEAT + name)
    wj(BM + "flora_" + tag + ".json", {
        "type": "neoforge:add_features",
        "biomes": biomes,
        "features": feats,
        "step": "vegetal_decoration",
    })

# --- FLOWER-SURVEY STEP 3 palette, by SL family (vanilla blocks) ---------------
# Mediterranean: lavender-read allium signature + sparse oxeye + cornflower.
flora("mediterranean", MEDITERRANEAN, "allium", "oxeye_daisy", "cornflower")
# Temperate forest: pink_petals carpet + blue_orchid in wettest old-growth.
flora("temperate_forest", TEMPERATE_FOREST, "pink_petals", "blue_orchid")
# Alpine/highland: oxeye + azure_bluet heath (Meadow-5 already added via §2.1).
flora("alpine", ALPINE, "oxeye_daisy", "azure_bluet", "pink_petals")
# Savanna/grassland (was near-empty): dandelion signature + sparse oxeye. (SL already
# places sunflower on mixed_forest_steppe; 2-high flowers excluded here.)
flora("savanna", SAVANNA, "dandelion", "oxeye_daisy")
# Tropical (was FLOWERLESS — biggest win): blue_orchid + spore_blossom + pink_petals.
TROPICAL = sl("tropical_rainforest", "old_growth_tropical_rainforest",
              "monsoon_forest", "tropical_dry_forest", "tropical_highlands",
              "dry_tropical_highlands", "tropical_wetlands")
flora("tropical", TROPICAL, "blue_orchid", "spore_blossom", "pink_petals")
# Wetland/marsh: blue_orchid + sparse lily_of_the_valley (UA emergents via §4.1).
WETLAND = sl("bog", "fen", "mire", "temperate_marsh", "mediterranean_marsh",
             "mangrove_marsh", "temperate_swamp", "mediterranean_swamp",
             "desert_wetlands", "flooded_grasslands")
flora("wetland", WETLAND, "blue_orchid", "lily_of_the_valley")
# Boreal/taiga: lily_of_the_valley + sparse cornflower + dandelion (low density).
flora("boreal", BOREAL, "lily_of_the_valley", "cornflower", "dandelion")
# Arid: only very sparse dandelion on wooded/semiarid edges; true desert stays bare.
flora("arid_edge", sl("wooded_semiarid_desert", "xeric_shrubland"), "dandelion")
# Cold/arctic: sparse allium on lush_tundra only; barren/arctic stay bare.
flora("cold_lush", sl("lush_tundra"), "allium")
# Steppe: cornflower + dandelion atop SL's existing tulips/poppy.
STEPPE = sl("cold_steppe", "dry_cold_steppe", "mediterranean_steppe",
            "shrub_steppe", "mixed_forest_steppe")
flora("steppe", STEPPE, "cornflower", "dandelion")

# ===========================================================================
# §E3 — Wilder Flowers (mod, added to MODRINTH_PROJECTS in both composes). Its
# flowers are INERT under SL like everything else (its biome tags default to vanilla
# flower_forest/meadow/plains). Fold its blocks into the palette by climate by
# OVERRIDING its own biome tags (replace:true) with explicit SL biome families —
# reusing WF's own placed features + biome_modifiers. Colours (from the jar textures):
#   cheery  = yellow/orange/gold -> warm : savanna + mediterranean + temperate
#   hopeful = pink/white pastel  -> soft : temperate forest + mediterranean
#   playful = bright red/magenta -> warm : temperate + mediterranean
#   moody   = purple/blue/dark   -> cool : alpine/highland + boreal
#   clovers = green groundcover        : temperate + meadow/savanna + boreal + wetland edges
# The dense / garland / medium WF tags default to flower_forest (inert) and are
# EMPTIED (replace:true, no values) so nothing over-spawns off a stray vanilla member.
WFT = "data/wilderflowers/tags/worldgen/biome/"
def wf(tag, biomes):
    wj(WFT + tag + ".json", {"replace": True, "values": biomes})

wf("cheery_wildflowers_biomes", SAVANNA + MEDITERRANEAN + TEMPERATE_FOREST)
wf("hopeful_wildflowers_biomes", TEMPERATE_FOREST + MEDITERRANEAN)
wf("playful_wildflowers_biomes", TEMPERATE_FOREST + MEDITERRANEAN)
wf("moody_wildflowers_biomes", ALPINE + BOREAL + HIGHLANDS)
wf("clovers_biomes", TEMPERATE_FOREST + SAVANNA + BOREAL + WETLAND)
# Empty the dense / medium / garland variants (default to inert flower_forest; keep
# the base single-density placements only for a sparse, cozy read).
for _empty in ("dense_cheery_wildflowers_biomes", "dense_clovers_biomes",
               "dense_moody_wildflowers_biomes", "dense_playful_wildflowers_biomes",
               "medium_clovers_biomes",
               "cheery_garlands", "hopeful_garlands", "moody_garlands",
               "playful_garlands", "frequent_garlands", "infrequent_garlands"):
    wf(_empty, [])

# ===========================================================================
# §G (captain add-on, baked) — inject vanilla underground content into Still Life's
# cave biomes. SL's 7 cave biomes ship NO dripstone / lush / sculk features (verified
# against the SL zip), so vanilla's cave atmosphere is entirely absent underground.
#
# CYCLE-SAFETY (critical): the vanilla cave biomes minecraft:dripstone_caves / lush_caves
# / deep_dark ALSO generate in the SL dimension and already carry these exact vanilla
# feature ids. Injecting the SAME id (e.g. minecraft:dripstone_cluster) into an SL cave
# makes that SL cave share a feature with dripstone_caves whose OTHER features sit in a
# conflicting order -> NeoForge "Feature order cycle" crash (hit on the first §G boot).
# Fix: wrap EVERY injected feature in a pack-LOCAL placed feature (unique id in this
# datapack's namespace) that references the vanilla CONFIGURED feature. The ids we inject
# are then never shared with any vanilla cave biome, so no cross-biome order constraint
# exists — the same "unique feature id" rule that fixed the §E flower cycle. Counts are
# also dropped below vanilla's (vanilla tunes them to carpet the all-lush/all-sculk
# biomes; ordinary caves want atmospheric traces). Configured-feature ids + placements
# are grep-verified against the 1.21.1 client jar.
# ===========================================================================
SL_CAVES = sl("barren_caves", "glowing_caves", "frozen_caves", "haunted_depths",
              "infested_tunnels", "scorched_caves", "mushroom_caves")

GPF = "data/%s/worldgen/placed_feature/caves/" % NS   # pack-local wrapped placed features
GFEAT = NS + ":caves/"

# Placement primitives (mirrors of vanilla, so the wrapped features behave identically).
def _full_col_height():
    return {"type": "minecraft:height_range",
            "height": {"type": "minecraft:uniform",
                       "min_inclusive": {"above_bottom": 0},
                       "max_inclusive": {"absolute": 256}}}
def _scan(direction, target):
    return {"type": "minecraft:environment_scan",
            "allowed_search_condition": {"type": "minecraft:matching_blocks",
                                         "blocks": "minecraft:air"},
            "direction_of_search": direction, "max_steps": 12,
            "target_condition": target}
_SOLID = {"type": "minecraft:solid"}

def _wrap(name, configured_feature, placement):
    """Emit a pack-local placed feature wrapping a vanilla configured feature."""
    wj(GPF + name + ".json", {"feature": configured_feature, "placement": placement})
    return GFEAT + name

def _count(c):
    return {"type": "minecraft:count", "count": c}

# --- G1 DRIPSTONE — configured features large_dripstone / dripstone_cluster /
#     pointed_dripstone. large_dripstone at local_modifications; the other two at
#     underground_decoration (the vanilla steps). Counts trimmed ~2-3x below vanilla.
g_large_drip = _wrap("large_dripstone", "minecraft:large_dripstone",
    [_count({"type": "minecraft:uniform", "min_inclusive": 4, "max_inclusive": 20}),
     {"type": "minecraft:in_square"}, _full_col_height(), {"type": "minecraft:biome"}])
g_drip_cluster = _wrap("dripstone_cluster", "minecraft:dripstone_cluster",
    [_count({"type": "minecraft:uniform", "min_inclusive": 16, "max_inclusive": 48}),
     {"type": "minecraft:in_square"}, _full_col_height(), {"type": "minecraft:biome"}])
g_pointed = _wrap("pointed_dripstone", "minecraft:pointed_dripstone",
    [_count({"type": "minecraft:uniform", "min_inclusive": 64, "max_inclusive": 128}),
     {"type": "minecraft:in_square"}, _full_col_height(),
     _count({"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 5}),
     {"type": "minecraft:random_offset",
      "xz_spread": {"type": "minecraft:clamped_normal", "deviation": 3.0,
                    "max_inclusive": 10, "mean": 0.0, "min_inclusive": -10},
      "y_spread": {"type": "minecraft:clamped_normal", "deviation": 0.6,
                   "max_inclusive": 2, "mean": 0.0, "min_inclusive": -2}},
     {"type": "minecraft:biome"}])
add_features("caves_large_dripstone", SL_CAVES, [g_large_drip], step="local_modifications")
add_features("caves_dripstone", SL_CAVES, [g_drip_cluster, g_pointed],
             step="underground_decoration")

# --- G2 LUSH CAVES content — configured features cave_vine / moss_patch (floor veg) /
#     moss_patch_ceiling / rooted_azalea_tree / spore_blossom, at vegetal_decoration
#     (the vanilla lush step). Counts trimmed so it's cozy variety, not a lush carpet.
g_cave_vine = _wrap("cave_vines", "minecraft:cave_vine",
    [_count(40), {"type": "minecraft:in_square"}, _full_col_height(),
     _scan("up", {"type": "minecraft:has_sturdy_face", "direction": "down"}),
     {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1},
     {"type": "minecraft:biome"}])
g_moss = _wrap("moss_patch", "minecraft:moss_patch",
    [_count(30), {"type": "minecraft:in_square"}, _full_col_height(),
     _scan("down", _SOLID),
     {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": 1},
     {"type": "minecraft:biome"}])
g_moss_ceil = _wrap("moss_patch_ceiling", "minecraft:moss_patch_ceiling",
    [_count(20), {"type": "minecraft:in_square"}, _full_col_height(),
     _scan("up", _SOLID),
     {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1},
     {"type": "minecraft:biome"}])
# rooted_azalea_tree — super-rare lush-cave surface marker. count:1 (~1/chunk, even on
# ice) replaced with a rarity_filter chance 50 (~1 in 50 chunks).
g_azalea = _wrap("rooted_azalea_tree", "minecraft:rooted_azalea_tree",
    [{"type": "minecraft:rarity_filter", "chance": 50},
     {"type": "minecraft:in_square"}, _full_col_height(),
     _scan("up", _SOLID),
     {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1},
     {"type": "minecraft:biome"}])
g_spore = _wrap("spore_blossom", "minecraft:spore_blossom",
    [_count(8), {"type": "minecraft:in_square"}, _full_col_height(),
     _scan("up", _SOLID),
     {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1},
     {"type": "minecraft:biome"}])
add_features("caves_lush", SL_CAVES,
             [g_moss_ceil, g_cave_vine, g_moss, g_azalea, g_spore],
             step="vegetal_decoration")

# --- G3 SCULK / DEEP-DARK spread. VERDICT (verified): minecraft:deep_dark IS in the SL
#     dimension biome source (depth 0.915-1.1) and minecraft:ancient_city generates via
#     its vanilla builtin has_structure tag (NOT emptied by zz_newhaven_vanilla_off) — so
#     ancient cities + the Warden ALREADY generate in this pack. This add is purely
#     ADDITIVE sculk spread into the DEEP layer (y<0) of SL's ordinary cave biomes,
#     matching vanilla deep_dark's underground_decoration step. sculk_patch_deep_dark
#     places shriekers (which summon the Warden), so this delivers sculk + Warden
#     atmosphere in deep caves too, without touching the noise source. Sparse counts +
#     y<0 gate so it reads as "deep, corrupted", not a blanket.
g_sculk_vein = _wrap("sculk_vein", "minecraft:sculk_vein",
    [_count(10), {"type": "minecraft:in_square"},
     {"type": "minecraft:height_range",
      "height": {"type": "minecraft:uniform",
                 "min_inclusive": {"above_bottom": 0},
                 "max_inclusive": {"absolute": 0}}},
     {"type": "minecraft:biome"}])
g_sculk_patch = _wrap("sculk_patch", "minecraft:sculk_patch_deep_dark",
    [_count(6), {"type": "minecraft:in_square"},
     {"type": "minecraft:height_range",
      "height": {"type": "minecraft:uniform",
                 "min_inclusive": {"above_bottom": 0},
                 "max_inclusive": {"absolute": 0}}},
     {"type": "minecraft:biome"}])
add_features("caves_deep_sculk", SL_CAVES, [g_sculk_vein, g_sculk_patch],
             step="underground_decoration")

print("done")
