#!/usr/bin/env python3
"""
Build New Haven's worldgen structure curation from the captain's ballot decisions.

Reads the mods' own CristelLib / Towns&Towers config files (generated on first boot
under server/data/config/), flips each structure's enable toggle per the decisions
below, and writes tracked copies under server/config-overrides/ that compose.yml
bind-mounts read-only into the container. Also builds the zz_newhaven_structures
datapack that wires the rustic + tudor themed T&T structures into fitting Still Life
biomes (Still Life ships compat tags for the others but not these two).

Deterministic: same inputs -> same outputs. Re-run after changing a decision.

Source of truth for the decisions: ops/WORLDGEN-STRUCTURE-BALLOT results + the two
follow-up calls (wire rustic/tudor, drop nilotic/piglin/oriental/wandering_trader).
"""
import json, re, os, shutil, sys

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC  = os.path.join(REPO, "server", "data", "config")
OUT  = os.path.join(REPO, "server", "config-overrides")
DP   = os.path.join(REPO, "pack", "datapacks", "zz_newhaven_structures")

# ---- json5-lite loader: strip comments + trailing commas, then json.loads ----
def load_json5(path):
    t = open(path, encoding="utf-8").read()
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)      # block comments
    t = re.sub(r"//[^\n]*", "", t)                    # line comments
    t = re.sub(r",(\s*[}\]])", r"\1", t)              # trailing commas
    return json.loads(t)

def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent="\t")
        f.write("\n")

# ---- decisions ---------------------------------------------------------------
# Repurposed Structures: remove everything (redundant vanilla clones + doubles YUNG's).
def decide_rs(data):
    for grp in data.values():
        for k in grp:
            grp[k] = False
    return data

# Towns & Towers: keep warm/temperate villages + themed exclusives that fit;
# themed outposts only; drop cold/harsh/off-vibe. rustic+tudor kept here and
# wired to Still Life biomes by the datapack below. wreckage_ocean provisional.
TT_TOWNS_EXCL = {   # villages
    "village_mediterranean": True, "village_iberian": True, "village_rustic": True,
    "village_tudor": True, "village_swedish": True,
    "village_nilotic": False, "village_classic": False, "village_piglin": False,
    "village_wandering_trader_camp": False,
}
TT_TOWERS_EXCL = {  # outposts
    "pillager_outpost_mediterranean": True, "pillager_outpost_iberian": True,
    "pillager_outpost_rustic": True, "pillager_outpost_tudor": True,
    "pillager_outpost_swedish": True,
    "pillager_outpost_nilotic": False, "pillager_outpost_oriental": False,
    "pillager_outpost_classic": False,
}
TT_VILLAGES_KEEP = {  # vanilla-biome villages the captain kept
    "village_beach", "village_forest", "village_flower_forest", "village_birch_forest",
    "village_meadow", "village_grove", "village_savanna_plateau",
    "village_sunflower_plains", "village_jungle", "village_sparse_jungle", "village_ocean",
}
TT_OTHER = {"mimic_desert": True, "wreckage_ocean": True}  # wreckage_ocean = PROVISIONAL

def decide_tt(data):
    # other
    for k in data.get("other", {}):
        data["other"][k] = TT_OTHER.get(k, False)
    # towers (outposts): exclusives per map, every vanilla-biome outpost off
    tw = data["towers"]
    for k in list(tw.keys()):
        if k == "exclusives":
            for e in tw[k]:
                tw[k][e] = TT_TOWERS_EXCL.get(e, False)
        else:
            tw[k] = False
    # towns (villages): exclusives per map, vanilla kept-set true else false
    tn = data["towns"]
    for k in list(tn.keys()):
        if k == "exclusives":
            for e in tn[k]:
                tn[k][e] = TT_TOWNS_EXCL.get(e, False)
        else:
            tn[k] = (k in TT_VILLAGES_KEEP)
    return data

# Let's Do Meadow buildings: chalet/chapel removed; logging_camp provisional keep;
# monument/observation_post provisional remove.
MEADOW = {"chalet": False, "chapel": False, "logging_camp": True,
          "monument": False, "observation_post": False}
def decide_meadow(data):
    for grp, inner in data.items():
        for k in inner:
            inner[k] = MEADOW.get(k, inner[k])
    return data

# Villages & Pillages: keep the witch village.
def decide_vp(data):
    for grp, inner in data.items():
        for k in inner:
            inner[k] = True  # only village_witch present; captain kept it
    return data

JOBS = [
    ("cristellib/repurposed_structures/structure_toggle_config.json5", decide_rs),
    ("towns_and_towers/structure_enable_or_disable_new.json5",         decide_tt),
    ("cristellib/meadow/structure_toggle_config.json5",                decide_meadow),
    ("cristellib/villagesandpillages/structure_toggle_config.json5",   decide_vp),
]

def build_configs():
    for rel, fn in JOBS:
        src = os.path.join(SRC, rel)
        if not os.path.exists(src):
            print(f"!! source missing: {rel}", file=sys.stderr); sys.exit(1)
        data = fn(load_json5(src))
        dst = os.path.join(OUT, rel)
        write_json(dst, data)
        n_on = _count_true(data)
        print(f"config  {rel}  -> {n_on} enabled")

def _count_true(o):
    if isinstance(o, bool): return 1 if o else 0
    if isinstance(o, dict): return sum(_count_true(v) for v in o.values())
    return 0

# ---- datapack: wire rustic + tudor into Still Life biomes --------------------
WIRE = {
    "village_rustic":          ["still_life:larch_woodlands", "still_life:old_growth_temperate_forest"],
    "pillager_outpost_rustic": ["still_life:larch_woodlands", "still_life:old_growth_temperate_forest"],
    "village_tudor":           ["still_life:warm_temperate_woodlands", "still_life:temperate_forest"],
    "pillager_outpost_tudor":  ["still_life:warm_temperate_woodlands", "still_life:temperate_forest"],
}
def build_datapack():
    if os.path.isdir(DP): shutil.rmtree(DP)
    write_json(os.path.join(DP, "pack.mcmeta"), {
        "pack": {"pack_format": 48,
                 "description": "New Haven — wire T&T rustic/tudor structures into Still Life biomes."}})
    base = os.path.join(DP, "data", "towns_and_towers", "tags", "worldgen", "biome",
                        "has_structure", "exclusives")
    for name, biomes in WIRE.items():
        write_json(os.path.join(base, name + ".json"),
                   {"replace": False,
                    "values": [{"id": b, "required": False} for b in biomes]})
        print(f"datapack {name} -> {', '.join(biomes)}")

if __name__ == "__main__":
    build_configs()
    build_datapack()
    print("done.")
