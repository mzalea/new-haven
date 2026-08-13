#!/usr/bin/env python3
"""Give Still Life's three cold beaches a proper sand surface (captain add-on §4).

Problem: SL's surface_rule (inside data/minecraft/worldgen/noise_settings/overworld.json)
lists five beaches in its sand condition — temperate/mediterranean/savanna/tropical/arid
_beach — but OMITS taiga_beach, tundra_beach, cold_tundra_beach. Those three fall through
to the default grass rule, so they generate as grassy shores instead of sandy ones.

A datapack merges WHOLE files, so we can't patch just the surface_rule — we must re-emit
noise_settings/overworld.json. To keep the LOCKED champion terrain byte-identical, this
generator READS the Still Life zip's own noise_settings and makes EXACTLY ONE edit: it
appends the three cold-beach ids to the single `biome_is` list that already rules the five
warm beaches to sand (y 30-65). Every other field — noise_router, density functions, spawn
targets, all other surface-rule branches — is passed through verbatim. Terrain shape does
not move; only the surface block on three beach biomes changes (grass -> sand, with the
same sandstone-below handling the other beaches already get).

This datapack sorts after still_life (zz_ prefix) so its noise_settings override wins.
Idempotent: re-run for identical bytes (output is deterministic given the SL zip input).
"""
import json, pathlib, zipfile

ROOT = pathlib.Path(__file__).parent
REPO = ROOT.parents[2]
SL_ZIP = REPO / "pack" / "worldgen" / "still_life 0.1.1 25.07.2025.zip"
NS_PATH = "data/minecraft/worldgen/noise_settings/overworld.json"

WARM_BEACHES = [
    "still_life:temperate_beach", "still_life:mediterranean_beach",
    "still_life:savanna_beach", "still_life:tropical_beach", "still_life:arid_beach",
]
COLD_BEACHES = [
    "still_life:taiga_beach", "still_life:tundra_beach", "still_life:cold_tundra_beach",
]

def main():
    with zipfile.ZipFile(SL_ZIP) as z:
        ns = json.loads(z.read(NS_PATH))

    # Find the ONE surface-rule block whose biome_is == the five warm beaches and append
    # the three cold beaches. Assert exactly one match so a future SL change can't silently
    # edit the wrong (or multiple) rules.
    hits = [0]
    def walk(o):
        if isinstance(o, dict):
            if o.get("type") == "minecraft:biome" and o.get("biome_is") == WARM_BEACHES:
                o["biome_is"] = WARM_BEACHES + COLD_BEACHES
                hits[0] += 1
            for v in o.values():
                walk(v)
        elif isinstance(o, list):
            for x in o:
                walk(x)
    walk(ns)
    assert hits[0] == 1, f"expected exactly 1 warm-beach sand rule, found {hits[0]}"

    out = ROOT / NS_PATH
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(ns, indent=2) + "\n")
    print(f"wrote {NS_PATH} (+3 cold beaches on the sand surface rule)")

    (ROOT / "pack.mcmeta").write_text(json.dumps({
        "pack": {"pack_format": 48,
                 "description": "New Haven — sand surface for Still Life's taiga/tundra/cold_tundra beaches (re-emit of SL noise_settings, terrain byte-identical, only the beach sand rule extended)."}
    }, indent=2) + "\n")
    print("wrote pack.mcmeta")

if __name__ == "__main__":
    main()
