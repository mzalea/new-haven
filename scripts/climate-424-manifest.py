#!/usr/bin/env python3
"""Build a manifest of climate-band shares for the 424015194276 climate sweep.

Reads every .run/seed-test/climate-424/*.json scan and writes climate-424/manifest.json
next to the rendered PNGs, so the gallery page can show real temperature-band
breakdowns per option without hardcoding numbers.
"""
import json
from collections import Counter
from pathlib import Path

SRC = Path(".run/seed-test/climate-424")
OUT = Path("archive/preview-shots/worldgen-phase-1/finalists/climate-424")

BANDS = [
    ("f", "frozen ocean"), ("c", "cold ocean"), ("o", "temperate ocean"),
    ("w", "warm ocean"), ("h", "hot ocean"),
    ("F", "frozen land"), ("C", "cold land"), ("T", "temperate land"),
    ("W", "warm land"), ("H", "hot land"),
]

# Short editorial note per option (params live in scripts/run-climate-424.sh).
NOTES = {
    "baseline": "Today's tuning. Warm/subtropical world — barely any cold.",
    "A-cozy-heart": "Warm offset, wide bands, tamed extremes: temperate-cozy playable core, cold pushed to one far edge.",
    "B-varied-quilt": "Fine bands: every voyage island gets its own climate. Most texture, busiest transitions.",
    "C-four-quarters": "Wide coherent zones, strong extremes: a real frozen quarter and warm quarter as expedition targets around a temperate home.",
    "D-current-clean": "Conservative — today's big temperate story with softer edges, no knife-edge climate discs.",
}
ORDER = ["baseline", "A-cozy-heart", "B-varied-quilt", "C-four-quarters", "D-current-clean"]


def shares(path):
    d = json.loads(path.read_text())
    cg = d["climate_grid"]
    c = Counter("".join(cg["rows"]))
    c.pop(" ", None)
    total = sum(c.values()) or 1
    out = {name: round(100 * c.get(ch, 0) / total, 1) for ch, name in BANDS}
    cold = sum(c.get(ch, 0) for ch in "fcFC")
    warm = sum(c.get(ch, 0) for ch in "whWH")
    return {
        "spawn_biome": d.get("spawn_biome", "?"),
        "ocean_percent": d.get("ocean_percent"),
        "bands": out,
        "cold_pct": round(100 * cold / total, 1),
        "warm_pct": round(100 * warm / total, 1),
    }


def main():
    manifest = {}
    for name in ORDER:
        p = SRC / f"{name}.json"
        png = OUT / f"{name}.png"
        if not p.exists() or not png.exists():
            continue
        entry = shares(p)
        entry["note"] = NOTES.get(name, "")
        entry["png"] = f"climate-424/{name}.png"
        manifest[name] = entry
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "manifest.json").write_text(json.dumps(manifest, indent=2))
    print(f"wrote {OUT/'manifest.json'} with {len(manifest)} options")


if __name__ == "__main__":
    main()
