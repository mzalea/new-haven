#!/usr/bin/env python3
"""Score a climate scan against preference pins + a naturalness objective.

Reads a scanner JSON (with climate_grid) and a markers file, prints a JSON
score. Used by the pure-noise optimizer loop to rank parameter combinations.

  score = W_MATCH*pin_match + W_NAT*naturalness + W_COV*coverage**COV_EXP + W_SNOW*snow

- pin match: cells near each pin that sit in the pin's target temperature band
  (graded by band distance; land pins want land). Pins are distance-weighted:
  a pin at the scan center (spawn) counts fully, far pins count less
  (w = 1 / (1 + dist/PIN_HALF_DIST)) — the player lives near spawn, so the
  hearth pins must be honored before the expedition pins.
- naturalness: penalizes single-cell speckle and knife-edge extreme adjacencies
  (e.g. frozen touching hot), rewards coherent zones.
- snow: rewards a modest wintry presence (snowy_*/frozen_* biomes — Still Life
  peaks, alpine tundra) on land within player reach of spawn. Ramps to full
  credit at SNOW_TARGET share of reachable land; more than that is neither
  rewarded nor punished (the temperate hearth pins keep it from running away).
"""
import argparse
import json
import math
from collections import deque
from pathlib import Path

OCEAN_BANDS = "fcowh"   # index = temperature band 0..4
LAND_BANDS = "FCTWH"
CLASS_BAND = {"frozen": 0, "cold": 1, "temperate": 2, "warm": 3, "desert": 4}
LAND_CLASSES = {"temperate", "desert", "warm"}
# with pins: match + naturalness + biome coverage; without pins: naturalness + coverage
SCORE_VERSION = 8  # bump when the formula changes; optimizer resets stale state
W_MATCH, W_NAT, W_COV, W_SNOW = 0.20, 0.05, 0.65, 0.10
COV_EXP = 4  # coverage enters the score as frac**COV_EXP: the last missing
             # biomes are worth far more than the first, so match/snow can no
             # longer outbid the final stretch toward all 109
PIN_RADIUS = 2200          # blocks scored around each pin
PIN_HALF_DIST = 10000      # pin weight halves every this many blocks from center
SNOW_REACH = 12000         # blocks from center: about one day's sail
SNOW_TARGET = 0.02         # share of reachable land that should read wintry
SNOW_WORDS = ("snowy", "frozen", "glacier", "ice_")


def load_grid(scan_path):
    d = json.loads(Path(scan_path).read_text())
    cg = d["climate_grid"]
    rows = cg["rows"]
    n = cg["side"]
    res = d.get("resolution", 64)
    # band[j][i] in 0..4, is_land[j][i], or None outside
    band = [[None] * n for _ in range(n)]
    land = [[False] * n for _ in range(n)]
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch == " ":
                continue
            if ch in LAND_BANDS:
                band[j][i] = LAND_BANDS.index(ch); land[j][i] = True
            elif ch in OCEAN_BANDS:
                band[j][i] = OCEAN_BANDS.index(ch)
    return band, land, n, res


def cell_of(world, center, res, n):
    """World coord -> grid index along one axis (i for x, j for z)."""
    r = n // 2
    return int(round((world - center) / res)) + r


def pin_match(band, land, n, res, center, markers):
    if not markers:
        return None, []
    r = n // 2
    rad_cells = max(1, int(PIN_RADIUS / res))
    per = []
    for m in markers:
        ci = cell_of(m["x"], center["x"], res, n)
        cj = cell_of(m["z"], center["z"], res, n)
        target = CLASS_BAND.get(m["class"], 2)
        want_land = m["class"] in LAND_CLASSES
        tot = w = 0.0
        for dj in range(-rad_cells, rad_cells + 1):
            for di in range(-rad_cells, rad_cells + 1):
                i, j = ci + di, cj + dj
                if i < 0 or j < 0 or i >= n or j >= n or band[j][i] is None:
                    continue
                if di * di + dj * dj > rad_cells * rad_cells:
                    continue
                b = band[j][i]
                s = max(0.0, 1.0 - abs(b - target) / 2.0)
                if want_land and not land[j][i]:
                    s *= 0.4
                if (not want_land) and land[j][i]:
                    s *= 0.7
                tot += s; w += 1.0
        frac = (tot / w) if w else 0.0
        dist = math.hypot(m["x"] - center["x"], m["z"] - center["z"])
        weight = 1.0 / (1.0 + dist / PIN_HALF_DIST)
        per.append({"class": m["class"], "x": m["x"], "z": m["z"],
                    "match": round(frac, 3), "weight": round(weight, 3)})
    wsum = sum(p["weight"] for p in per)
    return sum(p["match"] * p["weight"] for p in per) / wsum, per


def naturalness(band, land, n):
    # 1) knife-edge penalty: fraction of adjacent land pairs with |db| >= 3
    harsh = pairs = 0
    for j in range(n):
        for i in range(n):
            if band[j][i] is None:
                continue
            for di, dj in ((1, 0), (0, 1)):
                i2, j2 = i + di, j + dj
                if i2 >= n or j2 >= n or band[j2][i2] is None:
                    continue
                pairs += 1
                if abs(band[j][i] - band[j2][i2]) >= 3:
                    harsh += 1
    harsh_pen = (harsh / pairs) if pairs else 0.0
    # 2) speckle penalty: fraction of cells in tiny (<12-cell) same-band blobs
    seen = [[False] * n for _ in range(n)]
    speckle = total = 0
    for j in range(n):
        for i in range(n):
            if band[j][i] is None or seen[j][i]:
                continue
            b = band[j][i]
            q = deque([(i, j)]); seen[j][i] = True; cells = []
            while q:
                x, y = q.popleft(); cells.append((x, y))
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    x2, y2 = x + dx, y + dy
                    if 0 <= x2 < n and 0 <= y2 < n and not seen[y2][x2] \
                            and band[y2][x2] == b:
                        seen[y2][x2] = True; q.append((x2, y2))
            total += len(cells)
            if len(cells) < 12:
                speckle += len(cells)
    speckle_pen = (speckle / total) if total else 0.0
    # penalties are tiny fractions of a 625x625 grid — scale them up so the
    # term actually separates candidates instead of sitting at ~1.0 for all
    nat = 1.0 - 12.0 * harsh_pen - 16.0 * speckle_pen
    return max(0.0, nat), round(harsh_pen, 4), round(speckle_pen, 4)


def snow(d, land, n, res):
    """Wintry-biome share of land within SNOW_REACH of the scan center, 0..1
    against SNOW_TARGET. Uses the biome grid (same side/res as climate grid)."""
    bg = d.get("biome_grid")
    if not bg or bg.get("side") != n:
        return 0.0, 0.0
    legend = bg["legend"]
    snowy_chars = {ch for ch, name in legend.items()
                   if any(w in name for w in SNOW_WORDS)}
    r = n // 2
    reach_cells = SNOW_REACH / res
    land_cells = snowy_cells = 0
    for j, row in enumerate(bg["rows"]):
        for i, ch in enumerate(row):
            if not land[j][i]:
                continue
            if (i - r) ** 2 + (j - r) ** 2 > reach_cells ** 2:
                continue
            land_cells += 1
            if ch in snowy_chars:
                snowy_cells += 1
    frac = (snowy_cells / land_cells) if land_cells else 0.0
    return min(1.0, frac / SNOW_TARGET), frac


def coverage(d):
    """Fraction of the world's possible biomes that appear in this window."""
    possible = d.get("possible_biomes") or []
    total = len(possible) or d.get("possible_biome_count", 0)
    seen = set(d.get("biome_grid", {}).get("legend", {}).values())
    seen |= set(d.get("underground_biomes", []))
    seen |= set(d.get("fine_biomes", []))
    present = len(seen & set(possible)) if possible else len(seen)
    frac = (present / total) if total else 0.0
    missing = sorted(set(possible) - seen)
    return frac, present, total, missing


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("scan_json")
    ap.add_argument("--markers", default="")
    args = ap.parse_args()

    band, land, n, res = load_grid(args.scan_json)
    d = json.loads(Path(args.scan_json).read_text())
    center = {"x": 0, "z": 0}
    markers = []
    if args.markers and Path(args.markers).exists():
        mk = json.loads(Path(args.markers).read_text())
        markers = mk.get("markers", [])
        center = mk.get("center", center)

    mean_match, per = pin_match(band, land, n, res, center, markers)
    nat, harsh, speckle = naturalness(band, land, n)
    cov, present, total, missing = coverage(d)
    snow_score, snow_frac = snow(d, land, n, res)
    if mean_match is None:
        score = 0.5 * nat + 0.5 * cov ** COV_EXP
    else:
        score = (W_MATCH * mean_match + W_NAT * nat
                 + W_COV * cov ** COV_EXP + W_SNOW * snow_score)
    print(json.dumps({
        "score_version": SCORE_VERSION,
        "score": round(score, 4),
        "snow": round(snow_score, 4), "snow_frac": round(snow_frac, 4),
        "match": None if mean_match is None else round(mean_match, 4),
        "naturalness": round(nat, 4),
        "coverage": round(cov, 4),
        "biomes_present": present, "biomes_possible": total,
        "missing_count": len(missing),
        "harsh_pen": harsh, "speckle_pen": speckle,
        "per_marker": per,
        "missing_biomes": missing,
    }, indent=2))


if __name__ == "__main__":
    main()
