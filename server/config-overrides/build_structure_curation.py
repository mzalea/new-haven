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
# VILLAGES → OFF (procedural). CristelLib rebuilds the T&T village structure_set
# at runtime FROM this config, overriding the empty-set datapack — so any `true`
# here regenerates procedural villages. Villages are HAND-PLACED for launch, so ALL
# village toggles (biome + exclusives) are False. The structures stay REGISTERED
# (mod ships them), so `/place structure` still works. Outposts are unchanged.
TT_TOWNS_EXCL = {
    "village_iberian": False,
    "village_mediterranean": False,
    "village_rustic": False,
    "village_swedish": False,
    "village_tudor": False,
    "village_classic": False,
    "village_nilotic": False,
    "village_piglin": False,
    "village_wandering_trader_camp": False,
}
TT_TOWNS = {          # non-exclusive (vanilla-biome) villages — ALL OFF (hand-placed)
    "village_flower_forest": False,
    "village_forest": False,
    "village_jungle": False,
    "village_meadow": False,
    "village_mushroom_fields": False,
    "village_old_growth_taiga": False,
    "village_snowy_taiga": False,
    "village_sparse_jungle": False,
    "village_swamp": False,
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
# village_witch is a VILLAGE → OFF procedurally (hand-placed like all villages).
# Structure stays registered for /place structure.
def build_vp():
    return {"village_witch": {"village_witch": False}}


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
# Villages are OFF procedurally (hand-placed), so the village_rustic/village_tudor
# biome bridges are dropped — only the still-active rustic/tudor OUTPOSTS are wired.
WIRE = {
    "pillager_outpost_rustic": ["still_life:larch_woodlands", "still_life:old_growth_temperate_forest"],
    "pillager_outpost_tudor":  ["still_life:warm_temperate_woodlands", "still_life:temperate_forest"],
}

# Shipwrecks: MORE underwater/diving content, beached kept sensible (captain 2026-08-13).
# With the Revamped Shipwrecks datapack installed the ACTIVE set is
# revamped_shipwrecks:shipwreck. This datapack sorts after `revamped_shipwrecks` (zz_
# prefix), so this same-path override wins:
#   - density: spacing 32 / separation 6 (~2x denser than the prior 48/8).
#   - weights: submerged shipwreck 3 : beached 1 (~75% underwater, 25% beached) — more
#     dive wrecks, coast doesn't re-clutter.
# salt is byte-faithful to Revamped's set; only frequency + weights change. Beached is
# further restricted to warm/temperate coasts via the has_structure/shipwreck_beached
# tag override below.
SHIPWRECK_SET = {
    "structures": [
        {"structure": "revamped_shipwrecks:shipwreck", "weight": 3},
        {"structure": "revamped_shipwrecks:shipwreck_beached", "weight": 1},
    ],
    "placement": {
        "type": "random_spread",
        "spacing": 32,
        "separation": 6,
        "salt": 275348504,
    },
}
# Submerged wrecks reach ALL SL seas (5 shallow + 5 deep, incl. arctic). SL already fills
# #minecraft:has_structure/shipwreck via #minecraft:is_ocean, but we re-assert the full
# SL ocean list explicitly (replace:false, additive) so arctic coverage is guaranteed.
SHIPWRECK_OCEANS = [
    "arctic_shallow_ocean", "cold_shallow_ocean", "temperate_shallow_ocean",
    "subtropical_shallow_ocean", "tropical_shallow_ocean",
    "arctic_deep_ocean", "cold_deep_ocean", "temperate_deep_ocean",
    "subtropical_deep_ocean", "tropical_deep_ocean",
]
# Beached wrecks ONLY on warm/temperate coasts (replace:true drops SL's cold beaches
# arctic/tundra/cold_tundra/taiga_beach + vanilla beaches).
SHIPWRECK_BEACHES = [
    "temperate_beach", "mediterranean_beach", "tropical_beach",
    "savanna_beach", "arid_beach",
]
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
# Woodland mansions kept (combat server) but made ~2.5x rarer: same-id override of
# minecraft:mansions, byte-faithful to vanilla except spacing 80->200 / separation 20->40.
MANSIONS_SET = {
    "structures": [{"structure": "minecraft:mansion", "weight": 1}],
    "placement": {"type": "minecraft:random_spread", "salt": 10387319,
                  "spacing": 200, "separation": 40},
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

# A1 — Tidal Towns ocean village: DROPPED. Villages are OFF procedurally (hand-placed
# for launch); joshie:village_ocean stays emptied by zz_newhaven_vanilla_off.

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
    write_json(dp("minecraft", "worldgen", "structure_set", "mansions.json"), MANSIONS_SET)
    print("datapack minecraft:mansions -> spacing 200 / separation 40 (~2.5x rarer)")
    write_json(dp("revamped_shipwrecks", "worldgen", "structure_set", "shipwreck.json"), SHIPWRECK_SET)
    print("datapack revamped_shipwrecks:shipwreck -> spacing 32 / separation 6, weights 3:1 submerged:beached")
    # Submerged wrecks: assert full SL ocean coverage (additive).
    write_json(dp("minecraft", "tags", "worldgen", "biome", "has_structure", "shipwreck.json"),
               {"replace": False, "values": ["still_life:" + b for b in SHIPWRECK_OCEANS]})
    # Beached wrecks: warm/temperate coasts only (replace = drop cold + vanilla beaches).
    write_json(dp("minecraft", "tags", "worldgen", "biome", "has_structure", "shipwreck_beached.json"),
               {"replace": True, "values": ["still_life:" + b for b in SHIPWRECK_BEACHES]})
    print("datapack shipwreck_beached -> 5 warm/temperate SL beaches only")

    # -- §A1 Tidal Towns ocean village: DROPPED — villages are OFF (hand-placed).
    #    (village_ocean struct override removed; joshie:village_ocean stays emptied
    #    by zz_newhaven_vanilla_off.) --

    # -- §A2 witch structures: fill bare #c:swamp once -> YUNG witch_hut + witch_circle
    #    (village_witch is now OFF procedurally, but witch_hut/witch_circle are YUNG
    #    non-village structures and still want the swamp bridge) --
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

    # -- §A5 T&T inert OUTPOSTS (village rows dropped — villages are OFF/hand-placed;
    #    meadow_swiss + outpost_savanna already SL-bridged, omitted) --
    A5 = {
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
