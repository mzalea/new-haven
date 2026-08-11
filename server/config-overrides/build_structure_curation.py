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
    "village_mushroom_fields": True,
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
def build_datapack():
    if os.path.isdir(DP): shutil.rmtree(DP)
    write_json(os.path.join(DP, "pack.mcmeta"), {
        "pack": {"pack_format": 48,
                 "description": "New Haven — wire T&T rustic/tudor structures into Still Life biomes; thin Revamped shipwrecks to ~1/4 density."}})
    base = os.path.join(DP, "data", "towns_and_towers", "tags", "worldgen", "biome",
                        "has_structure", "exclusives")
    for name, biomes in WIRE.items():
        write_json(os.path.join(base, name + ".json"),
                   {"replace": False,
                    "values": [{"id": b, "required": False} for b in biomes]})
        print(f"datapack {name} -> {', '.join(biomes)}")
    write_json(os.path.join(DP, "data", "revamped_shipwrecks", "worldgen",
                            "structure_set", "shipwreck.json"), SHIPWRECK_SET)
    print("datapack revamped_shipwrecks:shipwreck -> spacing 48 / separation 8 (~1/4 density)")


if __name__ == "__main__":
    build_configs()
    build_datapack()
    print("done.")
