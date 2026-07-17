#!/usr/bin/env python3
"""Generate the Naturalist + Ecologics + Route-1-livestock curation for the
New Haven mob-biomes datapack.

Idempotent: writes the tag additions and neoforge biome_modifier JSON under
data/. Re-run after a mod bump to regenerate. See the lane report for the
full animal->biome mapping table.

Design:
- Naturalist places every animal via a per-animal `naturalist:has_<animal>`
  biome tag (verified in NaturalistSpawns.class). Those tags already reference
  `#minecraft:is_*` and `#c:is_*`, which Still Life biomes populate (directly
  for forest/savanna/ocean/beach/taiga/jungle/river/mountain, and via this
  pack's existing `#c:` bridges for swamp/desert/plains/etc.). So most
  Naturalist routing is already covered. We only fill the gaps: animals whose
  `has_*` tag targets vanilla-only ids (mammoth, capybara, hedgehog, turkey,
  komodo_dragon, tiger) and the `#c:` bridges Naturalist references that this
  pack lacked (is_mountain/is_hill/is_sandy/is_icy/is_tree_coniferous/
  is_underground).
- Climate-accuracy pass: several land animals ride Naturalist's broad `#c:`
  family tags, which mix climates. We override their `has_<animal>` with
  `replace:true` onto an explicit Still Life climate band so temperate forest
  fauna stay out of tropical jungle, tropical fauna stay out of cold/temperate,
  and arid/savanna fauna stay out of lush forest. See CLIMATE BANDS below.
- Ecologics places penguin/squirrel/camel via data biome_modifiers targeting
  vanilla ids (frozen_ocean/snowy_plains/plains/desert) that Still Life does
  not use, and coconut_crab via a code mixin. So we add explicit
  `neoforge:add_spawns` for penguin/squirrel/coconut_crab onto fitting SL
  biomes, and `neoforge:remove_spawns` to strip Ecologics' camel.
- Route 1: the 13 SL biomes carrying the identical livestock blob
  {sheep12,pig10,chicken10,cow8,horse1,donkey1} (7 caves + 6 rivers) get
  regional signatures via remove_spawns (strip the blob) + add_spawns (restore
  a fitting subset). We do NOT rewrite the SL biome files.
- arid_desert (currently lifeless) gets camel + rabbit.
"""
import json, os, pathlib

ROOT = pathlib.Path(__file__).parent
def wj(relpath, obj):
    p = ROOT / relpath
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(obj, indent=2) + "\n")
    print("wrote", relpath)

# ---------------------------------------------------------------------------
# 1. Missing #c: bridge tags that Naturalist has_* tags reference.
#    (Still Life biome families grouped to match the vanilla convention tag.)
# ---------------------------------------------------------------------------
SL = "still_life:"
def sl(*names): return [SL + n for n in names]

# SL "mountain/highland" family (matches Naturalist has_canary/has_robin #c:is_mountain
# and #c:is_hill). Mirrors the SL members of #minecraft:is_mountain plus highlands.
mountain = sl(
    "alpine_heathlands","alpine_plains","alpine_tundra","arid_highlands",
    "barren_mediterranean_highlands","barren_peaks","boreal_alpine_tundra",
    "cold_barren_highlands","dry_tropical_highlands","mediterranean_highlands",
    "mediterranean_wooded_highlands","savanna_highlands","snowy_barren_peaks",
    "snowy_boreal_alpine_tundra","snowy_peaks","taiga_highlands",
    "tropical_highlands","wooded_highlands",
)
wj("data/c/tags/worldgen/biome/is_mountain.json", {"replace": False, "values": mountain})
# is_hill -> same highland family (SL has no distinct hill tier)
wj("data/c/tags/worldgen/biome/is_hill.json",
   {"replace": False, "values": [{"id": "#c:is_mountain", "required": False}]})

# is_sandy -> arid/desert + hot beaches (Naturalist has_rattlesnake/has_cardinal)
wj("data/c/tags/worldgen/biome/is_sandy.json", {"replace": False, "values": sl(
    "arid_beach","arid_desert","arid_highlands","semiarid_desert",
    "wooded_semiarid_desert","xeric_shrubland","savanna_beach","tropical_beach",
)})

# is_icy -> arctic/glacier family (Naturalist has_bluejay)
wj("data/c/tags/worldgen/biome/is_icy.json", {"replace": False, "values": sl(
    "arctic_glacier","glacial_basin","snowy_peaks","snowy_barren_peaks",
    "snowy_tundra","frozen_caves","arctic_desert","arctic_desert_basin",
    "barren_arctic_desert",
)})

# is_tree/coniferous -> SL taiga/boreal (Naturalist has_bluejay references
# #c:is_tree/coniferous; the '/' is a real path segment -> is_tree/coniferous.json)
wj("data/c/tags/worldgen/biome/is_tree/coniferous.json", {"replace": False, "values": sl(
    "evergreen_taiga","cold_taiga","cold_taiga_clearings","pine_woods","larch_woodlands",
)})

# is_underground -> SL caves (Naturalist has_mole references #c:is_underground indirectly;
# defined for completeness — caves list matches the Route 1 cave set)
wj("data/c/tags/worldgen/biome/is_underground.json", {"replace": False, "values": sl(
    "barren_caves","frozen_caves","glowing_caves","haunted_depths",
    "infested_tunnels","mushroom_caves","scorched_caves",
)})

# ---------------------------------------------------------------------------
# 2. Naturalist has_* additions for animals whose tags target vanilla-only ids
#    (so they reach the fitting Still Life biomes). replace:false = additive.
# ---------------------------------------------------------------------------
NB = "data/naturalist/tags/worldgen/biome/"
# mammoth: cold peaks / arctic
wj(NB+"has_mammoth.json", {"replace": False, "values": sl(
    "snowy_peaks","snowy_barren_peaks","arctic_glacier","glacial_basin",
    "alpine_tundra","snowy_tundra","barren_arctic_desert","arctic_desert",
)})
# great_white_shark: DROPPED from the pack (disabled via naturalist-server.toml
# great_white_shark_removed=true). No has_* tag — routing a mob that never spawns.
# capybara: SL wetlands / marshes / tropical (targets vanilla jungle+swamp only)
wj(NB+"has_capybara.json", {"replace": False, "values": [
    {"id":"#c:is_swamp","required":False},
    *sl("tropical_wetlands","tropical_rainforest","monsoon_forest",
        "tropical_rainforest_river","mangrove_marsh"),
]})
# hedgehog / turkey / komodo_dragon: handled in the climate-accuracy pass (2b),
# which fully replaces their has_* tags with a Still Life climate band.
# tiger: SL jungle + mediterranean forest (targets vanilla jungle/mountain/savanna)
wj(NB+"has_tiger.json", {"replace": False, "values": [
    {"id":"#c:is_jungle","required":False},
    *sl("mangrove_marsh","monsoon_forest","mediterranean_wooded_highlands"),
]})

# ---------------------------------------------------------------------------
# 2b. CLIMATE-ACCURACY PASS — restrict climate-sensitive land animals to an
#     explicit Still Life climate band (replace:true, so the broad `#c:` family
#     routing in the Naturalist jar is REPLACED, not merely extended).
#
#     SL climate bands (from the still_life 0.1.1 biome set):
# ---------------------------------------------------------------------------
# Temperate + cool/boreal forests (no tropical). Mediterranean/warm-temperate
# count as warm-temperate forest; taiga/pine/larch are the boreal tier.
FOREST_TEMPERATE_BOREAL = sl(
    # temperate + warm-temperate/mediterranean forest
    "birch_forest","temperate_forest","temperate_mixed_forest",
    "old_growth_temperate_forest","mediterranean_forest",
    "mediterranean_wooded_highlands","warm_temperate_woodlands",
    "warm_temperate_clearings","mediterranean_shrubland",
    # cool / boreal
    "evergreen_taiga","cold_taiga","cold_taiga_clearings",
    "larch_woodlands","pine_woods","taiga_highlands",
)
# Tropical band (jungle/rainforest/monsoon/mangrove/humid).
TROPICAL = sl(
    "tropical_rainforest","old_growth_tropical_rainforest","tropical_wetlands",
    "monsoon_forest","humid_savanna","mangrove_marsh","tropical_rainforest_river",
)
# Arid + savanna band (hot dry deserts, xeric scrub, savannas, dry highlands).
ARID_SAVANNA = sl(
    # arid / desert / xeric
    "arid_desert","arid_highlands","arid_beach","semiarid_desert",
    "wooded_semiarid_desert","xeric_shrubland","cold_desert","cold_semi_desert",
    "desert_river","dry_tropical_highlands","tropical_dry_forest",
    # savanna / dry steppe
    "grassland_savanna","wooded_savanna","savanna_highlands","savanna_beach",
    "flooded_savanna","shrub_steppe","mediterranean_steppe",
)

# --- Temperate/boreal-forest-only (exclude tropical jungle) ---
for a in ("deer","bear","black_bear","boar","turkey","hedgehog","mole","rat"):
    wj(NB+"has_%s.json" % a, {"replace": True, "values": FOREST_TEMPERATE_BOREAL})
# --- Tropical-only ---
for a in ("tortoise","coral_snake","jungle_scorpion"):
    wj(NB+"has_%s.json" % a, {"replace": True, "values": TROPICAL})
# --- Arid/savanna-only ---
for a in ("rattlesnake","desert_scorpion","vulture","komodo_dragon","lizard"):
    wj(NB+"has_%s.json" % a, {"replace": True, "values": ARID_SAVANNA})
# --- Cold-only: mammoth already snowy (has_mammoth above stays cold-band). ---

# ---------------------------------------------------------------------------
# 3. Ecologics spawns -> Still Life biomes (mod targets vanilla ids SL doesn't use).
# ---------------------------------------------------------------------------
EB = "data/zz_newhaven_mob_biomes/neoforge/biome_modifier/"

# penguin -> SL arctic/cold coasts + arctic oceans (mod default: frozen_ocean/river/snowy_plains)
wj(EB+"eco_spawn_penguin.json", {
    "type":"neoforge:add_spawns",
    "biomes": sl("arctic_beach","cold_tundra_beach","tundra_beach",
                 "arctic_shallow_ocean","arctic_glacier","glacial_basin"),
    "spawners": {"type":"ecologics:penguin","weight":2,"minCount":4,"maxCount":5},
})
# squirrel -> SL forests (mod default: plains). NOTE: biome_modifier `biomes` takes
# a tag STRING or biome-id list, NOT the {id,required} tag-entry object (that form is
# only valid inside a tag file's values). #minecraft:is_forest already contains SL
# forests; #c:is_forest bridges to it, so the single vanilla tag suffices.
wj(EB+"eco_spawn_squirrel.json", {
    "type":"neoforge:add_spawns",
    "biomes": "#minecraft:is_forest",
    "spawners": {"type":"ecologics:squirrel","weight":10,"minCount":2,"maxCount":3},
})
# coconut_crab -> SL tropical/warm beaches (mod places via mixin onto vanilla warm beaches;
# SL uses its own beach biomes, so add explicitly)
wj(EB+"eco_spawn_coconut_crab.json", {
    "type":"neoforge:add_spawns",
    "biomes": sl("tropical_beach","arid_beach","savanna_beach"),
    "spawners": {"type":"ecologics:coconut_crab","weight":8,"minCount":1,"maxCount":2},
})
# REMOVE Ecologics' camel add (vanilla owns camels). Ecologics 2.3.7 has no
# ecologics:camel entity — its spawn_camel.json adds the VANILLA minecraft:camel
# to minecraft:desert. Undo exactly that add. minecraft:desert is not generated
# by Still Life, so this is a no-op in the New Haven world today, but it keeps
# the removal faithful and future-proof; our arid_desert camel add (below)
# targets still_life:arid_desert independently.
wj(EB+"eco_remove_camel.json", {
    "type":"neoforge:remove_spawns",
    "biomes": "minecraft:desert",
    "entity_types": ["minecraft:camel"],
})

# ---------------------------------------------------------------------------
# 4. Route 1 — vanilla-livestock biome separation.
#    Strip the identical {sheep12,pig10,chicken10,cow8,horse1,donkey1} blob from
#    13 SL biomes, then re-add a fitting regional signature.
# ---------------------------------------------------------------------------
LIVESTOCK = ["minecraft:sheep","minecraft:pig","minecraft:chicken",
             "minecraft:cow","minecraft:horse","minecraft:donkey"]

CAVES = sl("barren_caves","frozen_caves","glowing_caves","haunted_depths",
           "infested_tunnels","mushroom_caves","scorched_caves")

# Rivers keep their region: strip blob everywhere, restore per-river signature.
RIVER_BLOB = sl("boreal_river","savanna_river","steppe_river","temperate_river",
                "tundra_river","warm_temperate_river")

def spawner(t,w,lo,hi): return {"type":"minecraft:"+t,"weight":w,"minCount":lo,"maxCount":hi}

RB = "data/zz_newhaven_mob_biomes/neoforge/biome_modifier/"

# 4a. Strip livestock from all 13 blob biomes (caves + rivers) in one modifier.
wj(RB+"route1_strip_blob.json", {
    "type":"neoforge:remove_spawns",
    "biomes": CAVES + RIVER_BLOB,
    "entity_types": LIVESTOCK,
})
# Caves get NO livestock back (harsh/barren strip entirely per brief).

# 4b. River signatures (river-valley = cattle+horses; savanna river = horses+cattle;
#     temperate/boreal river = cattle+horses light; warm_temperate = cattle+horses;
#     tundra river = sparse). Legible, not a rebalance.
wj(RB+"route1_river_temperate.json", {
    "type":"neoforge:add_spawns",
    "biomes": sl("temperate_river","warm_temperate_river","boreal_river"),
    "spawners": [spawner("cow",8,2,4), spawner("horse",3,2,4), spawner("sheep",2,2,3)],
})
wj(RB+"route1_river_savanna.json", {
    "type":"neoforge:add_spawns",
    "biomes": sl("savanna_river","steppe_river"),
    "spawners": [spawner("horse",5,2,5), spawner("cow",6,2,4), spawner("donkey",2,1,2)],
})
wj(RB+"route1_river_tundra.json", {
    "type":"neoforge:add_spawns",
    "biomes": sl("tundra_river"),
    "spawners": [spawner("cow",3,1,2), spawner("horse",1,1,2)],
})

# ---------------------------------------------------------------------------
# 5. arid_desert (currently lifeless) -> camel + rabbit.
# ---------------------------------------------------------------------------
wj(RB+"arid_desert_camel_rabbit.json", {
    "type":"neoforge:add_spawns",
    "biomes": sl("arid_desert"),
    "spawners": [spawner("camel",1,1,1), spawner("rabbit",4,2,3)],
})

# ---------------------------------------------------------------------------
# 6. Aquaculture starshell_turtle SUPPRESS (WORLDGEN-ENRICH-MASTER §B4).
#    Its fish_spawn include tag is #twilightforest:in_twilight_forest — a MISSING
#    tag (no Twilight Forest mod) -> resolves EMPTY -> Aquaculture's exclude-only
#    code path adds the spawn to ~ALL biomes. It's a TF-themed turtle out of place
#    everywhere. remove_spawns across the whole overworld strips it everywhere.
wj(EB+"suppress_starshell_turtle.json", {
    "type":"neoforge:remove_spawns",
    "biomes": "#minecraft:is_overworld",
    "entity_types": ["aquaculture:starshell_turtle"],
})

print("done")
