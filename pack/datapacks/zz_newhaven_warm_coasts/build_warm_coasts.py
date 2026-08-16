#!/usr/bin/env python3
"""Warm-coast no-snow tuning — warm shorelines never render falling snow.

Problem: SereneSeasons only applies its winter temperature dip to un-tagged, non-
blacklisted biomes whose BASE temperature is <= 0.8 (SeasonHooks.getBiomeTemperatureInSeason:
the `getBaseTemperature() <= 0.8` gate). In deep winter that dip is -0.8, so a 0.8 biome
lands at 0.0 — below the 0.15 snow line — and its precipitation renders as SNOW. Several
Still Life warm/mild shore + marsh biomes sit at exactly 0.8, so tropical/savanna/temperate
beaches visibly snow in winter, which reads absurd on a tropical coast.

We keep these biomes UN-tagged (so SereneSeasons still gates their CROPS by season — the
captain's call: tropical crops obey seasons) and instead lift them just clear of the snow
mechanism: RE-EMIT each biome JSON changing ONLY `temperature` -> 0.95. That is:
  - > 0.8, so the SS winter dip is never applied to them at all (gate skips), and
  - even if it were, 0.95 - 0.8 = 0.15 stays on the rain side of the line, and
  - == the pack's other tropical biomes (tropical_rainforest et al. are already 0.95), so
    the family is consistent, and
  - < the #c:is_hot cutoff (jungle is 0.95 and is not is_hot), so NeoForge's auto climate
    tags do not shift — Aquaculture's #c:is_hot-excluded river/carp spawns are unaffected.

Every other field (spawners, effects, carvers, ALL features incl. the harmless
minecraft:freeze_top_layer, which is a no-op above 0.15) is passed through verbatim from
the SL zip. Loads after still_life (zz_ prefix) so these same-id overrides win; no other
overlay re-emits these four (freeze_tuning only touches cold biomes).

Genuinely-cold beaches (arctic/taiga/cold_tundra) are DELIBERATELY omitted — they should
stay snowy. tundra_beach (0.8, cold-themed) is likewise left alone. arid_beach (1.7) and
mediterranean_beach (1.4) are already above the gate and never snow, so not re-emitted.

Idempotent: deterministic given the SL zip input.
"""
import json, pathlib, re, shutil, zipfile

ROOT = pathlib.Path(__file__).parent
REPO = ROOT.parents[2]
SL_ZIP = REPO / "pack" / "worldgen" / "still_life 0.1.1 25.07.2025.zip"

# Warm shore/marsh biomes at base temp 0.8 (dip into snow in winter) -> lift to 0.95.
WARM_NO_SNOW = {
    "tropical_beach": 0.95,
    "mangrove_marsh": 0.95,
    "temperate_beach": 0.95,
    "savanna_beach": 0.95,
}


def _loads(txt):
    # SL ships lenient JSON (trailing commas); strip them so Python can parse, then
    # re-emit strict JSON (semantically identical).
    return json.loads(re.sub(r",(\s*[}\]])", r"\1", txt))


def main():
    z = zipfile.ZipFile(SL_ZIP)
    out_dir = ROOT / "data" / "still_life" / "worldgen" / "biome"
    if out_dir.exists():
        shutil.rmtree(out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)

    for b, temp in WARM_NO_SNOW.items():
        d = _loads(z.read(f"data/still_life/worldgen/biome/{b}.json").decode())
        old = d.get("temperature")
        d["temperature"] = temp
        (out_dir / f"{b}.json").write_text(json.dumps(d, indent=2) + "\n")
        print(f"warm no-snow {b}: temperature {old} -> {temp}")

    (ROOT / "pack.mcmeta").write_text(json.dumps({
        "pack": {"pack_format": 48,
                 "description": "New Haven — warm-coast no-snow: lift warm shore/marsh biomes (tropical/temperate/savanna beaches + mangrove marsh) above the 0.8 SereneSeasons winter-dip gate so they never render falling snow; crops stay season-gated (biomes remain un-tagged)."}
    }, indent=2) + "\n")
    print(f"\n{len(WARM_NO_SNOW)} warm biomes re-temped to 0.95 (no winter snow)")


if __name__ == "__main__":
    main()
