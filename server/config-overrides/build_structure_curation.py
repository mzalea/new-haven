#!/usr/bin/env python3
"""
Build New Haven's worldgen structure curation from the captain's ballot decisions.

Writes the mods' own CristelLib / Towns&Towers enable-toggle configs (tracked under
server/config-overrides/, bind-mounted read-only by compose.yml so a fresh boot can't
regenerate them at defaults) and the zz_newhaven_structures datapack (wires the
rustic + tudor themed T&T structures into fitting Still Life biomes — Still Life ships
compat tags for the other themed variants but not these two).

The full key set for each config is embedded below, so the script is the single
source of truth: it does NOT read the boot-generated server/data/config/ files
(those are gitignored). Same inputs -> same outputs. Re-run after changing a decision.

Source of truth for the decisions: notes-structure-review-2026-08-10.md (captain ballot).
Vanilla minecraft: REPLACED/CUT structures are handled separately — YUNG's mods replace
their vanilla counterparts at mod default, and the tracked zz_newhaven_vanilla_off
datapack empties the vanilla village / pillager-outpost / ruined-portal structure sets.
Those are not CristelLib-controlled and so are not emitted here.
"""
import json, os, shutil

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT  = os.path.join(REPO, "server", "config-overrides")
DP   = os.path.join(REPO, "pack", "datapacks", "zz_newhaven_structures")


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent="\t")
        f.write("\n")


# ---- Towns & Towers (structure_enable_or_disable_new.json5) -------------------
# Ballot (2026-08-10). village_ocean here = T&T's own ocean village = CUT
# (the captain kept joshie:village_ocean / Tidal Towns instead).
TT_OTHER = {          # both CUT per ballot "T&T other"
    "mimic_desert": False,
    "wreckage_ocean": False,
}
TT_TOWERS_EXCL = {
    "pillager_outpost_iberian": True,
    "pillager_outpost_mediterranean": True,
    "pillager_outpost_rustic": True,
    "pillager_outpost_swedish": True,
    "pillager_outpost_tudor": True,
    "pillager_outpost_classic": False,
    "pillager_outpost_oriental": False,
    "pillager_outpost_nilotic": False,   # not in ballot outpost list; cull default
}
TT_TOWERS = {         # non-exclusive (vanilla-biome) pillager outposts
    "pillager_outpost_forest": True,
    "pillager_outpost_savanna": True,
    "pillager_outpost_savanna_plateau": True,
    "pillager_outpost_snowy_beach": True,
    "pillager_outpost_snowy_taiga": True,
    "pillager_outpost_sparse_jungle": True,
    "pillager_outpost_badlands": True,
    "pillager_outpost_beach": False,
    "pillager_outpost_birch_forest": False,
    "pillager_outpost_desert": False,
    "pillager_outpost_flower_forest": False,
    "pillager_outpost_grove": False,
    "pillager_outpost_jungle": False,
    "pillager_outpost_meadow": False,
    "pillager_outpost_mushroom_fields": False,
    "pillager_outpost_ocean": False,
    "pillager_outpost_old_growth_taiga": False,
    "pillager_outpost_snowy_plains": False,
    "pillager_outpost_snowy_slopes": False,
    "pillager_outpost_sunflower_plains": False,
    "pillager_outpost_swamp": False,
    "pillager_outpost_taiga": False,
    "pillager_outpost_wooded_badlands": False,
}
TT_TOWNS_EXCL = {
    "village_iberian": True,
    "village_mediterranean": True,
    "village_rustic": True,
    "village_swedish": True,
    "village_tudor": True,
    "village_classic": False,
    "village_nilotic": False,
    "village_piglin": False,
    "village_wandering_trader_camp": False,
}
TT_TOWNS = {          # non-exclusive (vanilla-biome) villages
    "village_flower_forest": True,
    "village_forest": True,
    "village_jungle": True,
    "village_meadow": True,
    # A6 (WORLDGEN-ENRICH-MASTER §A): DROP the keep. Still Life ships no surface
    # mushroom biome (only the mushroom_caves cave biome), so this village is
    # unbridgeable and would generate nowhere — disable it rather than leave it inert.
    "village_mushroom_fields": False,
    "village_old_growth_taiga": True,
    "village_snowy_taiga": True,
    "village_sparse_jungle": True,
    "village_swamp": True,
    "village_badlands": False,
    "village_beach": False,
    "village_birch_forest": False,
    "village_grove": False,
    "village_ocean": False,          # T&T's own — Tidal Towns kept instead
    "village_savanna_plateau": False,
    "village_snowy_slopes": False,
    "village_sunflower_plains": False,
    "village_wooded_badlands": False,
}

def build_tt():
    data = {
        "other": dict(sorted(TT_OTHER.items())),
        "towers": {"exclusives": dict(sorted(TT_TOWERS_EXCL.items()))},
        "towns": {"exclusives": dict(sorted(TT_TOWNS_EXCL.items()))},
    }
    data["towers"].update(sorted(TT_TOWERS.items()))
    data["towns"].update(sorted(TT_TOWNS.items()))
    return data


# ---- Let's Do Meadow (cristellib/meadow/structure_toggle_config.json5) --------
# Ballot: CUT all 5.
MEADOW = ["chalet", "chapel", "logging_camp", "monument", "observation_post"]
def build_meadow():
    return {k: {k: False} for k in MEADOW}


# ---- Villages & Pillages (cristellib/villagesandpillages/...) -----------------
# Ballot: keep the witch village (only structure present).
def build_vp():
    return {"village_witch": {"village_witch": True}}


CONFIG_JOBS = [
    ("towns_and_towers/structure_enable_or_disable_new.json5",       build_tt),
    ("cristellib/meadow/structure_toggle_config.json5",             build_meadow),
    ("cristellib/villagesandpillages/structure_toggle_config.json5", build_vp),
]

def build_configs():
    for rel, fn in CONFIG_JOBS:
        data = fn()
        write_json(os.path.join(OUT, rel), data)
        print(f"config  {rel}  -> {_count_true(data)} enabled")

def _count_true(o):
    if isinstance(o, bool): return 1 if o else 0
    if isinstance(o, dict): return sum(_count_true(v) for v in o.values())
    return 0


# ---- datapack: wire rustic + tudor into Still Life biomes + thin shipwrecks --
WIRE = {
    "village_rustic":          ["still_life:larch_woodlands", "still_life:old_growth_temperate_forest"],
    "pillager_outpost_rustic": ["still_life:larch_woodlands", "still_life:old_growth_temperate_forest"],
    "village_tudor":           ["still_life:warm_temperate_woodlands", "still_life:temperate_forest"],
    "pillager_outpost_tudor":  ["still_life:warm_temperate_woodlands", "still_life:temperate_forest"],
}

# Shipwreck thinning (ballot: "Revamped Shipwrecks + thin them out", ~1/4 density).
# With the Revamped Shipwrecks datapack installed, vanilla minecraft:shipwrecks is
# emptied and the ACTIVE placement set is revamped_shipwrecks:shipwreck (24/4).
# This datapack sorts after `revamped_shipwrecks` (zz_ prefix), so this same-path
# override wins: spacing 24->48, separation 4->8 (~1/4 as dense). salt + structures
# list are byte-faithful to Revamped's set so only frequency changes.
SHIPWRECK_SET = {
    "structures": [
        {"structure": "revamped_shipwrecks:shipwreck", "weight": 1},
        {"structure": "revamped_shipwrecks:shipwreck_beached", "weight": 1},
    ],
    "placement": {
        "type": "random_spread",
        "spacing": 48,
        "separation": 8,
        "salt": 275348504,
    },
}
# ---- static structure sets kept as-is (not curated, just staged in this pack) ---
CITADEL_SET = {
    "structures": [{"structure": "friendsandfoes:citadel", "weight": 1}],
    "placement": {
        "type": "minecraft:random_spread", "salt": 878514152,
        "spacing": 48, "separation": 12,
        "exclusion_zone": {"other_set": "minecraft:nether_complexes", "chunk_count": 8},
    },
}
OCEAN_RUINS_SET = {
    "structures": [
        {"structure": "minecraft:ocean_ruin_cold", "weight": 1},
        {"structure": "minecraft:ocean_ruin_warm", "weight": 1},
    ],
    "placement": {"type": "minecraft:random_spread", "salt": 14357621,
                  "spacing": 40, "separation": 10},
}


# ---- §A structure enrichment bridges (WORLDGEN-ENRICH-MASTER §A) ---------------
# Every enabled-but-inert structure whose biome placement resolves only to vanilla /
# foreign biome ids the Still Life overworld never generates -> spawns nowhere. Fix =
# bridge SL biomes into the structure's has_structure tag (append, replace:false — the
# same proven pattern as rustic/tudor above), or override the structure JSON when its
# `biomes` field is a raw id not a tag (Tidal village_ocean). All still_life:* ids
# grep-verified against the still_life 0.1.1 biome set.
#
# Captain decisions: A6 village_mushroom_fields = DROP (disabled in TT_TOWNS above,
# unbridgeable — SL has no surface mushroom biome); A7 ecologics:desert_ruin = INCLUDE.
# Two rows the audit flagged are ALREADY bridged by Still Life's own shipped T&T
# overrides (village_meadow_swiss -> alpine; pillager_outpost_savanna -> savanna) and
# are NOT re-added here (no-dup rule).
SL_WETLANDS = [  # mirrors zz_newhaven_mob_biomes #c:is_swamp (13 SL wetlands)
    "temperate_swamp", "mediterranean_swamp", "mangrove_marsh", "temperate_marsh",
    "mediterranean_marsh", "tropical_wetlands", "desert_wetlands", "arctic_wetlands",
    "flooded_grasslands", "flooded_savanna", "bog", "mire", "fen",
]
SL_SNOWY = ["snowy_tundra", "snowy_peaks", "snowy_barren_peaks", "arctic_desert",
            "barren_tundra", "alpine_tundra", "snowy_boreal_alpine_tundra", "glacial_basin"]

def _opt(*names):
    return [{"id": "still_life:" + n, "required": False} for n in names]

def _tag(replace, *names):
    return {"replace": replace, "values": _opt(*names)}

# A1 — Tidal Towns ocean village: structure `biomes` is a RAW id (minecraft:deep_ocean),
# not a tag -> override the whole structure JSON (byte-faithful, tidal-towns 1.3.4)
# repointing biomes to #minecraft:is_deep_ocean (SL fills 5 deep oceans).
VILLAGE_OCEAN_STRUCT = {
    "type": "minecraft:jigsaw",
    "biomes": "#minecraft:is_deep_ocean",
    "step": "surface_structures",
    "spawn_overrides": {},
    "start_pool": "joshie:village/ocean/centers",
    "size": 6,
    "start_height": {"absolute": 0},
    "project_start_to_heightmap": "WORLD_SURFACE_WG",
    "max_distance_from_center": 50,
    "use_expansion_hack": True,
}

def build_datapack():
    if os.path.isdir(DP): shutil.rmtree(DP)
    write_json(os.path.join(DP, "pack.mcmeta"), {
        "pack": {"pack_format": 48,
                 "description": "New Haven — structure curation: wire T&T rustic/tudor + §A enrichment bridges (inert structures -> Still Life biomes), thin Revamped shipwrecks to ~1/4 density."}})

    def dp(*parts):
        return os.path.join(DP, "data", *parts)

    # -- rustic/tudor exclusives (unchanged) --
    base = dp("towns_and_towers", "tags", "worldgen", "biome", "has_structure", "exclusives")
    for name, biomes in WIRE.items():
        write_json(os.path.join(base, name + ".json"),
                   {"replace": False,
                    "values": [{"id": b, "required": False} for b in biomes]})
        print(f"datapack {name} -> {', '.join(biomes)}")

    # -- static sets kept in this pack --
    write_json(dp("friendsandfoes", "worldgen", "structure_set", "citadel.json"), CITADEL_SET)
    write_json(dp("minecraft", "worldgen", "structure_set", "ocean_ruins.json"), OCEAN_RUINS_SET)
    write_json(dp("revamped_shipwrecks", "worldgen", "structure_set", "shipwreck.json"), SHIPWRECK_SET)
    print("datapack revamped_shipwrecks:shipwreck -> spacing 48 / separation 8 (~1/4 density)")

    # -- §A1 Tidal Towns ocean village (structure-JSON override) --
    write_json(dp("joshie", "worldgen", "structure", "village_ocean.json"), VILLAGE_OCEAN_STRUCT)
    print("§A1 joshie:village_ocean -> #minecraft:is_deep_ocean")

    # -- §A2 witch structures: fill bare #c:swamp once -> V&P village_witch + YUNG
    #    witch_hut + witch_circle all go live together --
    write_json(dp("c", "tags", "worldgen", "biome", "swamp.json"),
               {"replace": False, "values": ["still_life:" + n for n in SL_WETLANDS]})
    print("§A2 #c:swamp -> 13 SL wetlands (village_witch + witch_hut + witch_circle)")

    # -- §A3 YUNG desert_temple: reuse SL desert_pyramid list --
    write_json(dp("betterdeserttemples", "tags", "worldgen", "biome",
                  "has_structure", "better_desert_temple.json"),
               _tag(False, "wooded_semiarid_desert", "xeric_shrubland",
                    "semiarid_desert", "arid_desert", "arid_highlands"))
    print("§A3 desert_temple -> SL deserts")

    # -- §A4 snowy: F&F iceologer_cabin + vanilla igloo --
    write_json(dp("friendsandfoes", "tags", "worldgen", "biome",
                  "has_structure", "iceologer_cabin.json"), _tag(False, *SL_SNOWY))
    write_json(dp("minecraft", "tags", "worldgen", "biome",
                  "has_structure", "igloo.json"), _tag(False, *SL_SNOWY))
    print("§A4 iceologer_cabin + igloo -> SL snowy")

    # -- §A5 T&T inert villages/outposts (8 rows; meadow_swiss + outpost_savanna
    #    already SL-bridged, omitted) --
    A5 = {
        "village_flower_forest_japanese": ("mediterranean_shrubland", "warm_temperate_clearings", "xeric_shrubland"),
        "village_snowy_taiga_viking":     ("cold_taiga", "evergreen_taiga", "snowy_boreal_alpine_tundra"),
        "village_sparse_jungle_polynesian": ("tropical_dry_forest", "monsoon_forest"),
        "pillager_outpost_badlands":      ("arid_desert", "arid_highlands", "semiarid_desert", "wooded_semiarid_desert"),
        "pillager_outpost_savanna_plateau": ("savanna_highlands", "wooded_savanna"),
        "pillager_outpost_snowy_beach":   ("arctic_beach", "cold_tundra_beach", "tundra_beach"),
        "pillager_outpost_snowy_taiga":   ("cold_taiga", "evergreen_taiga"),
        "pillager_outpost_sparse_jungle": ("tropical_dry_forest", "monsoon_forest"),
    }
    tnt_base = dp("towns_and_towers", "tags", "worldgen", "biome", "has_structure")
    for name, biomes in A5.items():
        write_json(os.path.join(tnt_base, name + ".json"), _tag(False, *biomes))
    print(f"§A5 {len(A5)} T&T rows -> themed SL biomes")

    # -- §A7 Ecologics desert_ruin (INCLUDE) --
    write_json(dp("ecologics", "tags", "worldgen", "biome",
                  "has_structure", "desert_ruin.json"),
               _tag(True, "arid_desert", "semiarid_desert", "wooded_semiarid_desert",
                    "xeric_shrubland", "arid_highlands"))
    print("§A7 ecologics:desert_ruin -> SL deserts (include)")


if __name__ == "__main__":
    build_configs()
    build_datapack()
    print("done.")
