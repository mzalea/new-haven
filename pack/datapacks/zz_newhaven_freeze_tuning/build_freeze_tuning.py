#!/usr/bin/env python3
"""Freeze tuning (captain add-on) — snowy frozen LAND, liquid navigable WATER.

Captain call: cold LAND biomes should freeze (snow layers + surface ice on the
ground), but their OCEANS / RIVERS / shores should stay LIQUID and boatable (no ice
sheets or icebergs). Still Life leans "cold aesthetic, unfrozen water" (audit-8 §4),
so several arctic/tundra LAND biomes sit at temp 0.4-0.7 (above the 0.15 freeze line)
and some cold WATER biomes carry forced ice (arctic_shallow_ocean = temp 0.0 + the
`frozen` temperature_modifier + ice_sheet/icebergs; arctic_deep_ocean + arctic/cold
beaches carry ice_sheet/iceberg features). This overlay decouples the two.

Mechanism: RE-EMIT the affected SL biome JSONs, changing ONLY:
  - `temperature` (cross below 0.15 for land; keep/raise >=0.15 for water),
  - `temperature_modifier` (drop `frozen` on the one ocean that has it),
  - the frozen/iceberg/ice-sheet FEATURES (drop them from water biomes so seas/rivers/
    shores stay open; swap SL's `snow_layers_no_freeze` -> `snow_layers` on land biomes
    we're now freezing, so their snow actually accumulates),
nothing else. Every other field (spawners, effects, carvers, all non-ice features) is
passed through verbatim from the SL zip. Loads after still_life (zz_ prefix) so these
same-id biome overrides win. The champion tuning overlay does not touch biome JSONs
(audit-8 §0), so nothing downstream re-overrides these.

CAUTION (documented): lowering `temperature` shifts NeoForge's auto climate tags
(#c:is_cold gains members below ~0.15; #c:is_temperate loses them). Changes are kept
minimal — only the listed biomes, only enough to cross/stay-off 0.15 — and the mob/crop
curation already targets explicit still_life:* lists or the pack's own #c:is_* bridge
(hand-authored, temp-independent), so this shift does not silently move existing spawns.

Idempotent: re-run for identical bytes (deterministic given the SL zip input).
All biome ids grep-verified against the SL 0.1.1 biome set.
"""
import json, pathlib, re, shutil, zipfile

ROOT = pathlib.Path(__file__).parent
REPO = ROOT.parents[2]
SL_ZIP = REPO / "pack" / "worldgen" / "still_life 0.1.1 25.07.2025.zip"

def _loads(txt):
    # SL ships lenient JSON (trailing commas); MC's parser accepts it. Strip them so
    # Python can parse, then we re-emit strict JSON (semantically identical).
    return json.loads(re.sub(r",(\s*[}\]])", r"\1", txt))

# Ice / iceberg / sheet FEATURE ids to STRIP from water biomes (keep seas/rivers open).
# freeze_top_layer is a no-op above 0.15, but we strip the hard ice-body features
# (sheets/icebergs/coverage) that would block boats regardless.
ICE_BODY_FEATURES = {
    "still_life:pf_other/ground/ice_sheet",
    "still_life:pf_other/ground/ice_sheet_rare",
    "still_life:pf_other/ground/icebergs",
    "still_life:pf_other/ground/ice_coverage",
    "still_life:pf_other/ground/ice_coverage_common",
}

# LAND biomes to FREEZE: set temperature below 0.15. Value chosen just under the line
# (0.1). ONLY genuinely-snowy biomes (name implies snow/alpine peaks) are frozen. The
# green/marginal ones (cold_steppe, dry_cold_steppe, lush_tundra, wooded_tundra,
# barren_tundra) are DELIBERATELY OMITTED — they read wrong under snow, so we leave SL's
# original (unfrozen) temperature untouched (no re-emit = SL's own biome JSON wins).
LAND_FREEZE = {
    "snowy_tundra": 0.1,
    "snowy_barren_peaks": 0.1,
    "alpine_tundra": 0.1,
    "snowy_boreal_alpine_tundra": 0.1,
}
# Reverted (NOT frozen — SL original temp kept): cold_steppe, dry_cold_steppe,
# lush_tundra, wooded_tundra, barren_tundra. Already-arctic biomes (arctic_desert,
# barren_arctic_desert, glacial_basin, snowy_peaks, arctic_glacier) sit below 0.15 in SL
# and freeze on their own -> not re-emitted.
# Land biomes already below 0.15 (arctic_desert -0.9, barren_arctic_desert -2.0,
# glacial_basin -2.0, snowy_peaks -0.2, arctic_glacier -2.0) freeze already -> NOT
# re-emitted (no-dup, avoids needless overrides). Documented in the report.

# WATER biomes to keep LIQUID: ensure temp >= 0.15, drop the `frozen` modifier, and
# strip ice-body features. value: target temperature (None = leave temp as-is, only
# strip ice features / frozen modifier).
WATER_LIQUID = {
    "arctic_shallow_ocean": 0.2,   # was 0.0 + frozen + ice_sheet/icebergs/coverage
    "arctic_deep_ocean": 0.2,      # was 0.5 + ice_sheet_rare/icebergs (temp fine, strip ice)
    "arctic_beach": None,          # 0.4, strip ice_sheet/ice_coverage_common (keep shore snow)
    "cold_tundra_beach": None,     # 0.5, strip ice_sheet/ice_coverage_common
    # cold_shallow_ocean/cold_deep_ocean (0.5, freeze_top_layer only, no ice body) and
    # arctic_river (0.25)/tundra_river (0.4)/tundra_beach (0.8) are already liquid with
    # no ice-body features -> NOT re-emitted (no-dup).
}

def _strip_ice(biome):
    """Remove ice-body features from every decoration step; swap no_freeze snow ->
    freezing snow is handled separately for land."""
    changed = False
    for step in biome.get("features", []):
        keep = [f for f in step if f not in ICE_BODY_FEATURES]
        if len(keep) != len(step):
            step[:] = keep
            changed = True
    return changed

def _freeze_snow(biome):
    """On land we're now freezing, swap SL's snow_layers_no_freeze -> snow_layers so
    snow accumulates with the colder temp (freeze_top_layer, where present, now fires)."""
    changed = False
    for step in biome.get("features", []):
        for i, f in enumerate(step):
            if f == "still_life:snow_layers_no_freeze":
                step[i] = "still_life:snow_layers"
                changed = True
    return changed

def main():
    z = zipfile.ZipFile(SL_ZIP)
    def load(b):
        return _loads(z.read(f"data/still_life/worldgen/biome/{b}.json").decode())
    out_dir = ROOT / "data" / "still_life" / "worldgen" / "biome"
    if out_dir.exists():
        shutil.rmtree(out_dir)   # deterministic: drop stale reverted-biome overrides
    out_dir.mkdir(parents=True, exist_ok=True)

    land_done, water_done = [], []

    for b, temp in LAND_FREEZE.items():
        d = load(b)
        d["temperature"] = temp
        _freeze_snow(d)
        (out_dir / f"{b}.json").write_text(json.dumps(d, indent=2) + "\n")
        land_done.append((b, temp))
        print(f"LAND freeze  {b}: temperature -> {temp} (snow_layers, freeze)")

    for b, temp in WATER_LIQUID.items():
        d = load(b)
        if temp is not None:
            d["temperature"] = temp
        if d.get("temperature_modifier") == "frozen":
            d["temperature_modifier"] = "none"
        _strip_ice(d)
        (out_dir / f"{b}.json").write_text(json.dumps(d, indent=2) + "\n")
        water_done.append((b, d["temperature"]))
        print(f"WATER liquid {b}: temperature -> {d['temperature']}, frozen mod dropped, ice bodies stripped")

    (ROOT / "pack.mcmeta").write_text(json.dumps({
        "pack": {"pack_format": 48,
                 "description": "New Haven — freeze tuning: cold LAND biomes freeze (temp<0.15 + snow), cold OCEAN/RIVER/shore biomes stay liquid (temp>=0.15, ice bodies + frozen modifier removed)."}
    }, indent=2) + "\n")
    print(f"\n{len(land_done)} land re-temped to frozen, {len(water_done)} water kept liquid")

if __name__ == "__main__":
    main()
