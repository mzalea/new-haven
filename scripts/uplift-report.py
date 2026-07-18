#!/usr/bin/env python3
"""Report where the locked geometry's high terrain sits in the climate paint.

Reads a scanner JSON that has height_grid + climate_grid + biome_grid and
answers: which temperature bands cover the mountains? The cold/high-alpine
biome family (snowy_peaks, alpine_tundra, taiga_highlands, ...) only appears
where high uplift overlaps cold/frozen bands, so this tells you whether a
candidate can ever produce them and which knob direction helps.

Usage: python3 scripts/uplift-report.py .run/seed-test/climate-424/opt-best.json
"""
import gzip
import json
import sys
from collections import Counter
from pathlib import Path

BANDS = ["frozen", "cold", "temperate", "warm", "hot"]
OCEAN_BANDS = "fcowh"
LAND_BANDS = "FCTWH"
# rough band needs for the usual last-mile family
FAMILY_NEEDS = {
    "snowy_peaks / snowy_barren_peaks / snowy_boreal_alpine_tundra": "frozen",
    "alpine_tundra / alpine_plains / boreal_alpine_tundra": "frozen-cold",
    "taiga_highlands / cold_barren_highlands / larch_woodlands": "cold",
    "barren_peaks / barren_mediterranean_highlands": "temperate-warm",
    "tropical_highlands / dry_tropical_highlands": "hot",
}


def height_of(ch):
    return None if ch == " " else 64 + 8 * int(ch, 36)


def main():
    p = Path(sys.argv[1])
    raw = gzip.decompress(p.read_bytes()) if p.suffix == ".gz" else p.read_bytes()
    d = json.loads(raw)
    hg, cg, bg = d.get("height_grid"), d["climate_grid"], d["biome_grid"]
    if not hg:
        sys.exit("scan has no height_grid (needs the height-emitting scanner)")
    n = hg["side"]
    hrows, crows, brows = hg["rows"], cg["rows"], bg["rows"]
    legend = bg["legend"]

    tiers = [("lowland  y<120 ", 0, 120), ("upland   y120-159", 120, 160),
             ("mountain y160-199", 160, 200), ("peak     y>=200 ", 200, 999)]
    band_by_tier = {t[0]: Counter() for t in tiers}
    biomes_high = Counter()
    total_land = 0
    for j in range(n):
        for i in range(n):
            hch = hrows[j][i]
            cch = crows[j][i]
            if hch == " " or cch not in LAND_BANDS:
                continue
            total_land += 1
            y = height_of(hch)
            band = BANDS[LAND_BANDS.index(cch)]
            for name, lo, hi in tiers:
                if lo <= y < hi:
                    band_by_tier[name][band] += 1
            if y >= 160:
                biomes_high[legend.get(brows[j][i], "?")] += 1

    print(f"land cells: {total_land}  (64-block cells)")
    print("\ntemperature bands over each height tier (cells / % of tier):")
    for name, lo, hi in tiers:
        c = band_by_tier[name]
        tot = sum(c.values())
        if not tot:
            print(f"  {name}: none")
            continue
        parts = "  ".join(f"{b}={c[b]} ({100*c[b]/tot:.0f}%)" for b in BANDS if c[b])
        print(f"  {name}: {tot} cells | {parts}")

    print("\nbiomes actually generating on y>=160 terrain:")
    for name, cnt in biomes_high.most_common(12):
        print(f"  {cnt:>5}  {name}")

    print("\nwhat the last-mile family needs on high terrain:")
    mountain = band_by_tier[tiers[2][0]] + band_by_tier[tiers[3][0]]
    for fam, need in FAMILY_NEEDS.items():
        have = sum(mountain[b] for b in need.replace("-", " ").split() if b in BANDS)
        print(f"  [{'OK ' if have else 'GAP'}] {need:<15} ({have} mountain cells)  {fam}")


if __name__ == "__main__":
    main()
