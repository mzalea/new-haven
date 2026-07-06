#!/usr/bin/env python3
"""Score a climate scan against preference pins + a naturalness objective.

Reads a scanner JSON (with climate_grid) and a markers file, prints a JSON
score. Used by the pure-noise optimizer loop to rank parameter combinations.

  score = W_COV*coverage**COV_EXP + W_HEART*heart + W_MOUNT*mountain
          + W_NAT*naturalness + W_SNOW*snow

v9 (2026-07-13): pins retired (the pack owner), replaced by a CO-PRIMARY objective —
full 109 biome coverage AND a cozy mediterranean/temperate spawn heart, both
weighted so the search climbs into the (previously empty) cozy+complete corner.

- coverage: fraction of the 109 possible biomes present in the window, entered
  as frac**COV_EXP so the final biomes dominate (co-primary with heart).
- heart: cozy (mediterranean/temperate) minus dry (savanna/arid/desert) land
  share within HEART_RADIUS of spawn — the home region should feel cozy, not
  sun-bleached. Full credit at cozy>=~0.6 with no dry.
- mountain: presence of at least one real range — land cells estimated y>=160,
  ramped to full credit at MOUNT_TARGET. A nudge (low weight), not a mandate.
- naturalness: penalizes single-cell speckle and knife-edge extreme adjacencies
  (e.g. frozen touching hot), rewards coherent zones.
- snow: modest wintry presence on land within player reach; ramps to full credit
  at SNOW_TARGET share of reachable land. Kept small — coverage already forces
  the arctic family onto the map; this just keeps a little frost near home.

pin_match() is retained (computed for display) but carries zero weight in v9.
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
# v12 co-primary objective: full coverage + a cozy spawn heart that BLENDS
# mediterranean olive AND lush temperate green (warm coast easing into green
# hills) with the tan dry-grassland pushed OUT, + temperate (not snowy) mountains
# near spawn + the world's frozen terrain banished to a FAR, HIGH, coherent range.
# v11 leaned hard on mediterranean alone (medit is a narrow climate box the walk
# struggled to fill — medit_frac stuck ~0.1); v12 raises temperate to near-parity
# (the pack owner: "blend of both, low tan") and penalizes the tan dry family harder, a
# more reachable target that still reads warm-cozy at spawn, not sun-bleached.
SCORE_VERSION = 12  # bump when the formula changes; optimizer resets stale state
W_COV, W_HEART, W_WARMPEAK, W_COLDFRONTIER, W_MOUNT, W_NAT = 0.42, 0.30, 0.10, 0.10, 0.05, 0.03
W_SNOW = 0.0              # retired v10: no longer reward snow near spawn
W_MATCH = 0.0            # pins retired (v9) — computed for display only
COV_EXP = 4  # coverage enters the score as frac**COV_EXP: the last missing
             # biomes are worth far more than the first, so heart/mount/warmpeak
             # can nudge the walk toward cozy without abandoning the last 109
PIN_RADIUS = 2200          # blocks scored around each pin (display only)
PIN_HALF_DIST = 10000      # pin weight halves every this many blocks from center
HEART_RADIUS = 4500        # blocks around spawn that define the "home region"
                           # (v11: widened from 3200 to cover the mid-distance basin)
HEART_TARGET = 0.6         # weighted cozy share at which the heart term saturates
HEART_MEDIT_W = 1.0        # mediterranean olive — the warm core of the blend, full credit
HEART_TEMP_W = 0.85        # lush temperate green — a wanted co-star (v12: raised 0.55->0.85
                           # for the "blend of both" heart, not a discounted second choice)
HEART_DRY_W = 0.8          # tan dry-grassland/desert near home is what we're pushing OUT
                           # (v12: raised 0.5->0.8 for "low tan")
HEART_COLD_W = 0.9         # snow/tundra/arctic near home breaks the cozy heart — subtract hard
MEDIT_WORDS = ("mediterranean",)              # the warm olive palette — core of the blend
TEMP_WORDS = ("temperate",)                   # temperate_*, warm_temperate_*, old_growth_temperate
HEART_COLD_WORDS = ("snowy", "frozen", "glacier", "ice_", "arctic", "tundra")
MOUNT_TARGET = 1500        # land cells at est. y>=160 for full mountain credit
WARMPEAK_RADIUS = 5500     # blocks around spawn whose SUMMITS should be green
WARMPEAK_MIN_Y = 165       # est. surface Y of the summit zone (where snow caps form;
                           # mid-slopes below this are already warm and would dilute)
WARMPEAK_COLD_WEIGHT = 2.0 # a visible snow cap outweighs green — count cold 2x
WARMPEAK_TARGET = 0.6      # weighted warm-share of summits for full credit
COLDFRONTIER_NEAR = 7000   # blocks: cold-high terrain inside this is an intrusion (penalize)
COLDFRONTIER_MIN_Y = 140   # est. surface Y above which cold reads as a snowy PEAK/range
COLDFRONTIER_TARGET = 300  # far cold-high cells for a full-credit "real range" exists
COZY_WORDS = ("mediterranean", "temperate")   # (retained for compatibility; heart uses MEDIT/TEMP)
DRY_WORDS = ("savanna", "xeric", "arid", "semiarid", "desert",  # matches the atlas 'dry'/
             "steppe", "shrubland", "dune", "badlands")         # 'desert' tan families exactly
# a near-spawn peak reads "cozy/warm" if its biome is any of these; COLD_PEAK
# words are what we're pushing OFF the home mountains
WARM_PEAK_WORDS = ("temperate", "mediterranean", "warm", "wooded", "forest",
                   "grassland", "meadow", "savanna", "tropical", "jungle")
COLD_PEAK_WORDS = ("snowy", "frozen", "glacier", "ice_", "arctic", "tundra",
                   "alpine", "barren_peaks", "snowy_peaks", "cold_barren")
SNOW_REACH = 12000         # blocks from center: about one day's sail (display only)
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


def heart(d, land, n, res):
    """Cozy MEDITERRANEAN spawn-heart term. Of land within HEART_RADIUS of
    center, a weighted share: mediterranean at full weight, plain temperate at
    reduced weight, minus dry (savanna/arid/desert) and minus cold (snow/tundra/
    arctic) — the home region should read warm-olive, not sun-bleached and not
    wintry. Ramped to full credit at HEART_TARGET.
    Returns (score, cozy_frac, dry_frac, medit_frac, cold_frac)."""
    bg = d.get("biome_grid")
    if not bg or bg.get("side") != n:
        return 0.0, 0.0, 0.0, 0.0, 0.0
    legend = bg["legend"]
    rows = bg["rows"]
    r = n // 2
    rad_cells = HEART_RADIUS / res
    land_cells = medit = temp = dry = cold = 0
    for j in range(n):
        for i in range(n):
            if not land[j][i]:
                continue
            if (i - r) ** 2 + (j - r) ** 2 > rad_cells ** 2:
                continue
            name = legend.get(rows[j][i], "")
            land_cells += 1
            # cold is checked first: an "arctic_*"/"tundra" biome must never also
            # count as cozy, and mediterranean/temperate never carry cold words
            if any(w in name for w in HEART_COLD_WORDS):
                cold += 1
            elif any(w in name for w in MEDIT_WORDS):
                medit += 1
            elif any(w in name for w in TEMP_WORDS):
                temp += 1
            elif any(w in name for w in DRY_WORDS):
                dry += 1
    if not land_cells:
        return 0.0, 0.0, 0.0, 0.0, 0.0
    medit_f = medit / land_cells
    temp_f = temp / land_cells
    dry_f = dry / land_cells
    cold_f = cold / land_cells
    cozy_f = medit_f + temp_f
    weighted = (HEART_MEDIT_W * medit_f + HEART_TEMP_W * temp_f
                - HEART_DRY_W * dry_f - HEART_COLD_W * cold_f)
    score = max(0.0, min(1.0, weighted / HEART_TARGET))
    return (score, round(cozy_f, 3), round(dry_f, 3),
            round(medit_f, 3), round(cold_f, 3))


def mountain(d, land, n):
    """Presence of at least one real range: land cells with estimated surface
    y>=160, ramped to full credit at MOUNT_TARGET. Returns (score, high_cells)."""
    hg = d.get("height_grid")
    if not hg or hg.get("side") != n:
        return 0.0, 0
    rows = hg["rows"]
    high = 0
    for j in range(n):
        for i in range(n):
            if not land[j][i]:
                continue
            ch = rows[j][i]
            if ch != " " and 64 + 8 * int(ch, 36) >= 160:
                high += 1
    return min(1.0, high / MOUNT_TARGET), high


def warmpeak(d, land, n, res):
    """Temperate-not-snowy mountains near spawn. Of land cells within
    WARMPEAK_RADIUS whose est. surface is high (>=WARMPEAK_MIN_Y), the fraction
    whose biome reads warm/green rather than snow/tundra/alpine, ramped to
    WARMPEAK_TARGET. Returns (score, warm_high, cold_high). If there is no high
    terrain near spawn the term is neutral (1.0) — it can't be violated."""
    bg, hg = d.get("biome_grid"), d.get("height_grid")
    if not bg or not hg or bg.get("side") != n or hg.get("side") != n:
        return 0.0, 0, 0
    legend, brows, hrows = bg["legend"], bg["rows"], hg["rows"]
    r = n // 2
    rad = WARMPEAK_RADIUS / res
    warm = cold = 0
    for j in range(n):
        for i in range(n):
            if not land[j][i]:
                continue
            if (i - r) ** 2 + (j - r) ** 2 > rad ** 2:
                continue
            hch = hrows[j][i]
            if hch == " " or 64 + 8 * int(hch, 36) < WARMPEAK_MIN_Y:
                continue
            name = legend.get(brows[j][i], "")
            if any(w in name for w in COLD_PEAK_WORDS):
                cold += 1
            elif any(w in name for w in WARM_PEAK_WORDS):
                warm += 1
    if warm + cold == 0:
        return 1.0, 0, 0  # no home summits to be cold — nothing to penalize
    # weight cold summits more: even a small visible snow cap should hurt
    share = warm / (warm + WARMPEAK_COLD_WEIGHT * cold)
    return min(1.0, share / WARMPEAK_TARGET), warm, cold


def coldfrontier(d, land, n, res):
    """Frozen terrain belongs FAR and HIGH — a real mountain range at the cold
    end of the gradient, not a snowcap or tundra basin near home. Coverage forces
    the arctic biomes to exist somewhere; this shapes WHERE. Of cold-and-high
    cells (est. surface >=COLDFRONTIER_MIN_Y, biome in COLD_PEAK_WORDS), score =
    (is there a substantial FAR cold range?) x (is the cold concentrated far, not
    near?). far = beyond COLDFRONTIER_NEAR of spawn. No cold-high anywhere -> 0
    (the arctic range hasn't formed yet; coverage will still pull it in).
    Returns (score, far_cold_high, near_cold_high)."""
    bg, hg = d.get("biome_grid"), d.get("height_grid")
    if not bg or not hg or bg.get("side") != n or hg.get("side") != n:
        return 0.0, 0, 0
    legend, brows, hrows = bg["legend"], bg["rows"], hg["rows"]
    r = n // 2
    near_cells = COLDFRONTIER_NEAR / res
    far = near = 0
    for j in range(n):
        for i in range(n):
            if not land[j][i]:
                continue
            hch = hrows[j][i]
            if hch == " " or 64 + 8 * int(hch, 36) < COLDFRONTIER_MIN_Y:
                continue
            name = legend.get(brows[j][i], "")
            if not any(w in name for w in COLD_PEAK_WORDS):
                continue
            if (i - r) ** 2 + (j - r) ** 2 > near_cells ** 2:
                far += 1
            else:
                near += 1
    if far + near == 0:
        return 0.0, 0, 0
    size = min(1.0, far / COLDFRONTIER_TARGET)   # is there a real FAR range?
    placement = far / (far + near)               # is cold concentrated far, not near?
    return round(size * placement, 4), far, near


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
    heart_score, cozy_f, dry_f, medit_f, cold_f = heart(d, land, n, res)
    mount_score, high_cells = mountain(d, land, n)
    warmpeak_score, warm_hi, cold_hi = warmpeak(d, land, n, res)
    coldfront_score, far_cold, near_cold = coldfrontier(d, land, n, res)
    score = (W_COV * cov ** COV_EXP + W_HEART * heart_score
             + W_WARMPEAK * warmpeak_score + W_COLDFRONTIER * coldfront_score
             + W_MOUNT * mount_score + W_NAT * nat)
    print(json.dumps({
        "score_version": SCORE_VERSION,
        "score": round(score, 4),
        "heart": round(heart_score, 4), "cozy_frac": cozy_f, "dry_frac": dry_f,
        "medit_frac": medit_f, "cold_frac": cold_f,
        "mountain": round(mount_score, 4), "high_cells": high_cells,
        "warmpeak": round(warmpeak_score, 4), "warm_high": warm_hi, "cold_high": cold_hi,
        "coldfrontier": round(coldfront_score, 4), "far_cold_high": far_cold,
        "near_cold_high": near_cold,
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
