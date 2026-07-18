#!/usr/bin/env python3
"""Rank scanned seeds: hard-filter, then soft-score the survivors.

Reads scanner JSON files and prints a ranked Phase 1 geography table.
Set RESULTS_DIR for Still Life runs, e.g. .run/seed-test/still-life-scan-results.
"""

import glob
import json
import os
import re
import statistics
import sys

# --- Scale doctrine -----------------------------------------------------------
# Scoring is BORDER-SCALE: the pack's docs (SEA_SPEC §11 voyage bands, Lane 02's
# boat-pace lock, SURVIVAL_SPEC §5.1 day length) set the operative world size,
# not the raw scan extent. All metrics are computed inside a playable ring
# (~15k), with an explicit reward for geography that JUSTIFIES a border there —
# wide open ocean at the max horizons — so the cut feels like the world's edge
# rather than an admin wall.
SCORER_VERSION = "v2"  # tile filenames carry this (s###_v2_<seed>.png) so the gallery
                       # shows which generation of the scorer selected each map.
                       # v1 = region-scale (pre-2026-07-06), v2 = border-scale (this file).
BORDER_R = int(os.environ.get("BORDER_R", "15000"))  # playable-heart radius
VOYAGE_MIN, VOYAGE_MAX = 2000, 10000  # expedition band: islands one day's sail away
HARBOR_R = 5000                       # a home-port shoreline must exist inside this
DEEP_R = 10000                        # deep water (monuments/deep catch) inside this

# --- Hard filter: RING-QUALITY ------------------------------------------------
# Spawn is placed on demand post-seed, so the gate is about the playable RING
# containing the right ingredients: an ocean-leaning balance, ONE big connected
# sea (not a landmass riddled with bays), at least one continental coast to
# visit, and islands at voyage distance.
RING_OCEAN_MIN, RING_OCEAN_MAX = 42.0, 72.0  # ocean share inside the border ring
                                      # (72 ceiling keeps archipelago worlds in play)
MIN_CONTINENT_SIZE = 25_000_000       # "crossing rewards a train" — real continents run 90-200M;
                                      # a 1M blob is a 1km speck, so the floor is 25M block².
MIN_RING_SEA_FRAC = 0.20              # biggest connected sea >= 20% of the ring
MIN_VOYAGE_ISLANDS = 2                # islands present in the 2k-10k expedition band

# --- Gold star ⭐ — a PLUS, never a disqualifier -----------------------------
# A region-passing seed also earns a gold star if origin ITSELF is already a
# spawn-ready coastal large continent with islands nearby (you could drop the home
# port at 0,0 as-is). Tracked and shown SEPARATELY from the confidence score — it
# does not change pass/fail or the ranking, it's just a bonus flag.
GOLDSTAR_COASTAL_MAX = 256            # origin within this many blocks of ocean
GOLDSTAR_MIN_ISLANDS_NEAR = 2         # islands within 2000 of origin

# --- Phase 1 soft-score weights: BORDER-SCALE GEOGRAPHY -----------------------
# Everything scored here is a function of the ocean/land/island geometry
# (continentalness noise), which is baked into the seed. Each weight cites the
# plan it serves; together they encode "one expedition per 25-minute day" at the
# locked 30-38 km/h boat pace. ~100 max.
W_RING_SEA = 30            # largest connected sea INSIDE the ring — SEA_SPEC: the ocean is the map
RING_SEA_FULL = 0.62       # a sea covering 62% of the ring earns full points (p75 of real
                           # scans is ~65%, so full marks mean genuinely sea-dominated)
W_VOYAGE_ISLANDS = 20      # islands in the 2k-10k band — SEA_SPEC §11 voyage bands.
VOYAGE_IDEAL_MIN = 5       # PEAKED, not linear: the vision wants sparse-but-there.
VOYAGE_IDEAL_MAX = 14      # 5-14 islands = full points; fewer ramps up, more tapers (clutter)
W_NATURAL_BORDER = 15      # open ocean at the max horizons — the border has a world-reason
W_SEA_REACH = 10           # the main sea touches the 5k home box (no landlocked heart)
W_DEEP_BAND = 10           # deep ocean inside 10k — monuments/deep catch in expedition range
DEEP_BAND_FULL = 0.15      # deep-cell share of the 10k window for full points
W_CONTINENTS = 10          # distinct continental coasts in the ring; 2-4 ideal (co-op voyage
                           # destinations — not one wall, not confetti); 1 or 5+ earns half
W_HARBOR = 5               # coast cells inside 5k — a shoreline exists for the home port
HARBOR_FULL = 0.04         # coast share of the 5k window for full points

# Biome variety/spawn biome are context only. Phase 1 ranking is geography.
VARIETY_FULL = 10                # distinct biomes for full variety points (Phase 2 use)

TOP_N = 20

# Auto-render every hard-filter PASSER to a wide geo PNG (the "fast renderer"), so
# survivors land in the review folder without a manual step. RENDER=0 to skip.
AUTO_RENDER = os.environ.get("RENDER", "1") != "0"
RENDER_DIR = os.environ.get(
    "RENDER_DIR",
    os.path.join(os.path.dirname(__file__), "..", "preview-shots", "worldgen-phase-1", "10k-radius"),
)

# Streaming keeper bar (--one mode): a passer must ALSO clear this score to render into
# the live review gallery, so `live/` shows standouts only, not every borderline pass.
KEEPER_MIN = float(os.environ.get("KEEPER_MIN", "88"))  # new scale: pass median ~83, so 88 ≈ standouts
LIVE_DIR = os.environ.get(
    "LIVE_DIR",
    os.path.join(os.path.dirname(__file__), "..", "preview-shots", "worldgen-phase-1", "live"),
)

RESULTS_DIR = os.environ.get(
    "RESULTS_DIR",
    os.path.join(os.path.dirname(__file__), "..", "seed-test", "scan-results"),
)


def region_continent_size(d):
    """Largest continent-class blob anywhere in the region (0 if none)."""
    sizes = [b["size_blocks"] for b in d.get("blobs", []) if b.get("is_continent")]
    return max(sizes) if sizes else 0


def border_metrics(d):
    """All ring-scoped geography metrics, computed in one cached pass.

    Grid legend: D=deep_ocean, O=ocean, C=coast, L=land (space=outside).
    Cell size derives from the scan (64 blocks at radius 20000 / side 625).
    """
    if "_border" in d:
        return d["_border"]
    m = {
        "ring_ocean_pct": 0.0, "ring_sea_frac": 0.0, "sea_reaches_center": False,
        "voyage_islands": 0, "deep_frac": 0.0, "harbor_frac": 0.0,
        "continents_in_ring": 0, "natural_border": 0.0,
    }
    rows = d.get("grid", {}).get("rows")
    if not rows:
        d["_border"] = m
        return m
    side = len(rows)
    R = d.get("scan_radius", 20000)
    cell = (2.0 * R) / side
    blocks_per_cell = cell * cell

    def win(r):
        lo = max(0, int(round((R - r) / cell)))
        return lo, min(side - 1, side - 1 - lo)

    b_lo, b_hi = win(min(BORDER_R, R))
    c_lo, c_hi = win(HARBOR_R)
    d_lo, d_hi = win(DEEP_R)
    is_ocean = lambda ch: ch in ("D", "O")
    is_land = lambda ch: ch in ("C", "L")

    # Ring ocean balance + largest connected sea INSIDE the ring, noting whether
    # that sea reaches the 5k home box.
    ring_cells = (b_hi - b_lo + 1) ** 2
    ocean_cells = 0
    seen = [[False] * side for _ in range(side)]
    best_cells, best_touches = 0, False
    for sy in range(b_lo, b_hi + 1):
        row = rows[sy]
        for sx in range(b_lo, b_hi + 1):
            if not is_ocean(row[sx]):
                continue
            ocean_cells += 1
            if seen[sy][sx]:
                continue
            stack = [(sy, sx)]
            seen[sy][sx] = True
            cells, touches = 0, False
            while stack:
                cy, cx = stack.pop()
                cells += 1
                if c_lo <= cy <= c_hi and c_lo <= cx <= c_hi:
                    touches = True
                for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    ny, nx = cy + dy, cx + dx
                    if (b_lo <= ny <= b_hi and b_lo <= nx <= b_hi
                            and is_ocean(rows[ny][nx]) and not seen[ny][nx]):
                        seen[ny][nx] = True
                        stack.append((ny, nx))
            if cells > best_cells:
                best_cells, best_touches = cells, touches
    m["ring_ocean_pct"] = 100.0 * ocean_cells / ring_cells
    m["ring_sea_frac"] = best_cells / ring_cells
    m["sea_reaches_center"] = best_touches

    # Deep water inside the expedition radius; coast inside the harbor radius.
    deep = sum(1 for y in range(d_lo, d_hi + 1)
               for x in range(d_lo, d_hi + 1) if rows[y][x] == "D")
    m["deep_frac"] = deep / ((d_hi - d_lo + 1) ** 2)
    coast = sum(1 for y in range(c_lo, c_hi + 1)
                for x in range(c_lo, c_hi + 1) if rows[y][x] == "C")
    m["harbor_frac"] = coast / ((c_hi - c_lo + 1) ** 2)

    # Natural border: does the world fade to open sea at the horizon? Half the
    # signal is the ring's perimeter, half is the annulus beyond it (if scanned).
    perim = perim_ocean = 0
    for i in range(b_lo, b_hi + 1):
        edges = {(b_lo, i), (b_hi, i), (i, b_lo), (i, b_hi)}
        for y, x in edges:
            perim += 1
            if is_ocean(rows[y][x]):
                perim_ocean += 1
    ann = ann_ocean = 0
    for y in range(side):
        row = rows[y]
        for x in range(side):
            if b_lo <= y <= b_hi and b_lo <= x <= b_hi:
                continue
            ch = row[x]
            if ch == " ":
                continue
            ann += 1
            if is_ocean(ch):
                ann_ocean += 1
    perim_frac = perim_ocean / perim if perim else 0.0
    if ann:
        m["natural_border"] = 0.5 * perim_frac + 0.5 * (ann_ocean / ann)
    else:
        m["natural_border"] = perim_frac

    # Land components over the whole grid: continent-class blobs that offer a
    # coast inside the ring, and island-class blobs centred in the voyage band.
    seen_land = [[False] * side for _ in range(side)]
    for sy in range(side):
        row = rows[sy]
        for sx in range(side):
            if not is_land(row[sx]) or seen_land[sy][sx]:
                continue
            stack = [(sy, sx)]
            seen_land[sy][sx] = True
            cells = sum_y = sum_x = 0
            in_ring = False
            while stack:
                cy, cx = stack.pop()
                cells += 1
                sum_y += cy
                sum_x += cx
                if b_lo <= cy <= b_hi and b_lo <= cx <= b_hi:
                    in_ring = True
                for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    ny, nx = cy + dy, cx + dx
                    if (0 <= ny < side and 0 <= nx < side
                            and is_land(rows[ny][nx]) and not seen_land[ny][nx]):
                        seen_land[ny][nx] = True
                        stack.append((ny, nx))
            if cells * blocks_per_cell >= MIN_CONTINENT_SIZE:
                if in_ring:
                    m["continents_in_ring"] += 1
            elif cells >= 2:
                cyw = -R + (sum_y / cells + 0.5) * cell
                cxw = -R + (sum_x / cells + 0.5) * cell
                if VOYAGE_MIN <= (cyw * cyw + cxw * cxw) ** 0.5 <= VOYAGE_MAX:
                    m["voyage_islands"] += 1

    d["_border"] = m
    return m


def hard_filter(d):
    """Ring-quality gate. Return None if the seed passes, else the rejection reason."""
    m = border_metrics(d)
    if not RING_OCEAN_MIN <= m["ring_ocean_pct"] <= RING_OCEAN_MAX:
        return f"ring ocean {m['ring_ocean_pct']:.0f}% outside {RING_OCEAN_MIN:g}-{RING_OCEAN_MAX:g}"
    if m["ring_sea_frac"] < MIN_RING_SEA_FRAC:
        return (f"biggest ring sea {m['ring_sea_frac']*100:.0f}% < "
                f"{MIN_RING_SEA_FRAC*100:.0f}% (bays, not one ocean)")
    if m["continents_in_ring"] < 1:
        return "no continental coast inside the border ring"
    if m["voyage_islands"] < MIN_VOYAGE_ISLANDS:
        return f"only {m['voyage_islands']} islands in the 2k-10k voyage band"
    return None


def is_goldstar(d):
    """PLUS marker (never a disqualifier): origin is already a spawn-ready coastal
    large continent with islands nearby. Independent of the confidence score."""
    origin_blob = next((b for b in d.get("blobs", []) if b.get("contains_origin")), None)
    return bool(
        d.get("spawn_is_continent")
        and origin_blob is not None
        and origin_blob["size_blocks"] >= MIN_CONTINENT_SIZE
        and 0 <= d["nearest_ocean_blocks"] <= GOLDSTAR_COASTAL_MAX
        and d["islands_within_2000"] >= GOLDSTAR_MIN_ISLANDS_NEAR
    )


def metric_summary(name, values):
    values = sorted(values)
    if not values:
        return None
    return (
        f"{name}: min {values[0]}, p25 {round(statistics.quantiles(values, n=4, method='inclusive')[0], 1)}, "
        f"median {round(statistics.median(values), 1)}, p75 {round(statistics.quantiles(values, n=4, method='inclusive')[2], 1)}, max {values[-1]}"
    )


def format_seed_line(d):
    star = "⭐" if is_goldstar(d) else "  "
    m = border_metrics(d)
    return (
        f"{star} {d['seed']:>20}  ringOcean={m['ring_ocean_pct']:>5.1f}%  "
        f"ringSea={m['ring_sea_frac']*100:>5.1f}%  isles(2-10k)={m['voyage_islands']:>2}  "
        f"cont={m['continents_in_ring']}  biome={d['spawn_biome']}"
    )


def print_diagnostics(results):
    print(f"Batch diagnostics (border-scale, ring={BORDER_R}):")

    ring_ocean = [round(border_metrics(d)["ring_ocean_pct"], 1) for d in results]
    ring_sea = [round(border_metrics(d)["ring_sea_frac"] * 100, 1) for d in results]
    voyage = [border_metrics(d)["voyage_islands"] for d in results]
    nat = [round(border_metrics(d)["natural_border"], 2) for d in results]

    for summary in [
        metric_summary("  ring_ocean_pct", ring_ocean),
        metric_summary("  ring_sea_pct", ring_sea),
        metric_summary("  voyage_islands", voyage),
        metric_summary("  natural_border", nat),
    ]:
        if summary:
            print(summary)

    in_ocean = sum(1 for v in ring_ocean if RING_OCEAN_MIN <= v <= RING_OCEAN_MAX)
    low_ocean = sum(1 for v in ring_ocean if v < RING_OCEAN_MIN)
    high_ocean = sum(1 for v in ring_ocean if v > RING_OCEAN_MAX)
    sea_ok = sum(1 for d in results if border_metrics(d)["ring_sea_frac"] >= MIN_RING_SEA_FRAC)
    cont_ok = sum(1 for d in results if border_metrics(d)["continents_in_ring"] >= 1)
    islands_ok = sum(1 for v in voyage if v >= MIN_VOYAGE_ISLANDS)
    stars = sum(1 for d in results if is_goldstar(d))

    print()
    print("Hard-gate hit rates (ring-quality):")
    print(f"  ring ocean band {RING_OCEAN_MIN:g}-{RING_OCEAN_MAX:g}: {in_ocean}/{len(results)} in band, {low_ocean} low, {high_ocean} high")
    print(f"  connected sea >= {MIN_RING_SEA_FRAC*100:.0f}% of ring: {sea_ok}/{len(results)}")
    print(f"  continental coast in ring: {cont_ok}/{len(results)}")
    print(f"  voyage-band islands >= {MIN_VOYAGE_ISLANDS}: {islands_ok}/{len(results)}")
    print(f"  ⭐ gold stars (origin already spawn-ready): {stars}/{len(results)}")

    print()
    print("Near misses:")

    near_ocean = sorted(
        (d for d in results if border_metrics(d)["ring_ocean_pct"] < RING_OCEAN_MIN),
        key=lambda d: RING_OCEAN_MIN - border_metrics(d)["ring_ocean_pct"],
    )[:5]
    if near_ocean:
        print(f"  Closest below ring-ocean minimum ({RING_OCEAN_MIN:g}):")
        for d in near_ocean:
            print(f"    {format_seed_line(d)}")

    near_islands = sorted(
        (d for d in results
         if RING_OCEAN_MIN <= border_metrics(d)["ring_ocean_pct"] <= RING_OCEAN_MAX
         and border_metrics(d)["continents_in_ring"] >= 1
         and border_metrics(d)["voyage_islands"] < MIN_VOYAGE_ISLANDS),
        key=lambda d: MIN_VOYAGE_ISLANDS - border_metrics(d)["voyage_islands"],
    )[:5]
    if near_islands:
        print(f"  In-band with a continent but short on voyage-band islands (< {MIN_VOYAGE_ISLANDS}):")
        for d in near_islands:
            print(f"    {format_seed_line(d)}")


def soft_score(d):
    m = border_metrics(d)
    # Pillar: one big CONNECTED navigable sea inside the playable ring.
    score = min(m["ring_sea_frac"] / RING_SEA_FULL, 1.0) * W_RING_SEA
    n_isl = m["voyage_islands"]
    if n_isl < VOYAGE_IDEAL_MIN:
        isl = n_isl / VOYAGE_IDEAL_MIN
    elif n_isl <= VOYAGE_IDEAL_MAX:
        isl = 1.0
    else:  # 20-30+ islands in the band is clutter, not sparse voyage targets
        isl = max(0.5, 1.0 - (n_isl - VOYAGE_IDEAL_MAX) / 16.0)
    score += isl * W_VOYAGE_ISLANDS
    score += m["natural_border"] * W_NATURAL_BORDER
    if m["sea_reaches_center"]:
        score += W_SEA_REACH
    score += min(m["deep_frac"] / DEEP_BAND_FULL, 1.0) * W_DEEP_BAND
    n = m["continents_in_ring"]
    score += W_CONTINENTS if 2 <= n <= 4 else (W_CONTINENTS * 0.5 if n >= 1 else 0.0)
    score += min(m["harbor_frac"] / HARBOR_FULL, 1.0) * W_HARBOR
    # NOTE: biome variety is deliberately NOT scored here — it's Tier 2 (Phase 2).
    return round(score, 1)


def evaluate_one(path):
    """Streaming single-seed eval for the keeper watcher: gate + score one result,
    and if it clears the keeper bar, render a score-prefixed PNG into live/ and
    regenerate the gallery. Prints REJECT / PASS / KEEPER."""
    import subprocess

    with open(path) as f:
        d = json.load(f)
    d["_path"] = path
    seed = d["seed"]

    # Don't resurface a seed you've already ruled on (downvoted/kept/etc).
    fb_path = os.path.join(os.path.normpath(LIVE_DIR), "seed-feedback.json")
    if os.path.exists(fb_path):
        try:
            if str(seed) in json.load(open(fb_path)):
                print(f"SKIP   {seed}: already reviewed")
                return
        except (ValueError, OSError):
            pass

    reason = hard_filter(d)
    if reason:
        print(f"REJECT {seed}: {reason}")
        return
    score = soft_score(d)
    if score < KEEPER_MIN:
        print(f"PASS   {seed}: score {score} < keeper {KEEPER_MIN:g} (not rendered)")
        return

    live = os.path.normpath(LIVE_DIR)
    os.makedirs(live, exist_ok=True)
    # Drop any prior tile for this seed so a re-score doesn't leave a stale duplicate.
    for old in glob.glob(os.path.join(live, f"*_{seed}.png")):
        os.remove(old)
    out = os.path.join(live, f"s{round(score):03d}_{SCORER_VERSION}_{seed}.png")
    here = os.path.dirname(__file__)
    # Keep tiles ~1200px regardless of scan radius (313-grid@10k -> 4x, 625-grid@20k -> 2x).
    side = d.get("grid", {}).get("side", 313)
    scale = max(1, round(1200 / side))
    try:
        subprocess.run([sys.executable, os.path.join(here, "render-seed-map.py"),
                        path, out, "--scale", str(scale), "--guides"],
                       check=True, capture_output=True, text=True)
        subprocess.run([sys.executable, os.path.join(here, "render-gallery.py"), live],
                       check=True, capture_output=True, text=True)
        print(f"KEEPER {seed}: score {score} -> {os.path.basename(out)}")
    except subprocess.CalledProcessError as e:
        print(f"KEEPER {seed}: score {score} but render failed — {e.stderr.strip() or e}")


def rerank():
    """Re-score every scan JSON in RESULTS_DIR against the current criteria and
    bring the live/ review gallery in line: existing tiles are RENAMED to their
    new score prefix (nothing is removed — hard-filter fails sink to s000_),
    seeds that now clear the keeper bar but were never rendered get a tile, and
    the gallery HTML is regenerated. Ratings survive: feedback keys off the seed,
    not the filename. Prints an old→new movement table."""
    import subprocess

    live = os.path.normpath(LIVE_DIR)
    files = sorted(glob.glob(os.path.join(RESULTS_DIR, "*.json")))
    if not files:
        sys.exit(f"No results in {os.path.normpath(RESULTS_DIR)} — nothing to rerank.")

    tile_pat = re.compile(r"^(?:s(\d+)_)?(?:v(\d+)_)?(-?\d+)\.png$")
    tiles = {}  # seed -> (path, old_score or None, old_version or None)
    for p in glob.glob(os.path.join(live, "*.png")):
        tm = tile_pat.match(os.path.basename(p))
        if tm:
            tiles[tm.group(3)] = (p, int(tm.group(1)) if tm.group(1) else None,
                                  f"v{tm.group(2)}" if tm.group(2) else None)

    fb_path = os.path.join(live, "seed-feedback.json")
    feedback = {}
    if os.path.exists(fb_path):
        try:
            feedback = json.load(open(fb_path))
        except (ValueError, OSError):
            pass

    here = os.path.dirname(__file__)
    moves, renamed, rendered, sunk = [], 0, 0, 0
    for path in files:
        with open(path) as f:
            d = json.load(f)
        seed = str(d["seed"])
        reason = hard_filter(d)
        new = 0.0 if reason else soft_score(d)
        tag = int(round(new))
        verdict = (feedback.get(seed) or {}).get("verdict") or ""
        if seed in tiles:
            old_path, old, old_ver = tiles[seed]
            # Re-tag the score but preserve which scorer generation SELECTED the
            # tile (a tile first rendered under v1 stays labelled v1).
            ver = old_ver or "v1"
            new_path = os.path.join(live, f"s{tag:03d}_{ver}_{seed}.png")
            if os.path.abspath(old_path) != os.path.abspath(new_path):
                os.replace(old_path, new_path)
                renamed += 1
            if reason:
                sunk += 1
            moves.append((seed, old, tag, verdict, reason or ""))
        elif not reason and new >= KEEPER_MIN:
            out = os.path.join(live, f"s{tag:03d}_{SCORER_VERSION}_{seed}.png")
            side = d.get("grid", {}).get("side", 313)
            scale = max(1, round(1200 / side))
            try:
                subprocess.run([sys.executable, os.path.join(here, "render-seed-map.py"),
                                path, out, "--scale", str(scale), "--guides"],
                               check=True, capture_output=True, text=True)
                rendered += 1
                moves.append((seed, None, tag, verdict, "NEW TILE"))
            except subprocess.CalledProcessError as e:
                print(f"render failed for {seed}: {e.stderr.strip() or e}")

    subprocess.run([sys.executable, os.path.join(here, "render-gallery.py"), live],
                   check=True, capture_output=True, text=True)

    moves.sort(key=lambda t: t[2], reverse=True)
    print(f"Reranked {len(files)} scans against ring={BORDER_R} criteria: "
          f"{renamed} tiles renamed, {rendered} newly rendered, {sunk} hard-fails sunk to s000.")
    header = f"{'seed':>20} {'old':>4} {'new':>4} {'Δ':>5}  rated  note"
    print(header)
    print("-" * len(header))
    for seed, old, new, verdict, note in moves[:40]:
        delta = "" if old is None else f"{new - old:+d}"
        print(f"{seed:>20} {('—' if old is None else old):>4} {new:>4} {delta:>5}  {verdict or '·':<5}  {note}")
    if len(moves) > 40:
        print(f"... {len(moves) - 40} more (see gallery order)")


def main():
    import argparse
    ap = argparse.ArgumentParser(description="Rank scanned seeds; --one streams a single result; "
                                             "--rerank re-scores the live review gallery in place.")
    ap.add_argument("--one", metavar="JSON", help="evaluate one scan JSON; render to live/ if it clears the keeper bar")
    ap.add_argument("--rerank", action="store_true",
                    help="re-score all scans in RESULTS_DIR, rename/render live/ tiles, regenerate the gallery")
    args = ap.parse_args()
    if args.one:
        evaluate_one(args.one)
        return
    if args.rerank:
        rerank()
        return

    files = sorted(glob.glob(os.path.join(RESULTS_DIR, "*.json")))
    if not files:
        sys.exit(f"No results in {os.path.normpath(RESULTS_DIR)} — run scripts/seed-cycler.sh first.")

    passed, rejected = [], []
    results = []
    for path in files:
        with open(path) as f:
            d = json.load(f)
        d["_path"] = path
        results.append(d)
        reason = hard_filter(d)
        if reason:
            rejected.append((d["seed"], reason))
        else:
            passed.append((soft_score(d), d))

    print(f"Scanned {len(files)} seeds — {len(passed)} passed the hard filter, {len(rejected)} rejected.\n")

    if rejected:
        print("Rejected:")
        for seed, reason in rejected:
            print(f"  {seed:>20}  {reason}")
        print()

    print_diagnostics(results)
    print()

    if not passed:
        sys.exit("Nothing passed — loosen thresholds (see 'Locked vs tunable' in the plan) or scan more seeds.")

    # Rank by confidence score only. ⭐ gold star is shown separately — it is a
    # PLUS marker (origin already spawn-ready), never part of the score or the sort.
    passed.sort(key=lambda t: t[0], reverse=True)
    n_star = sum(1 for _, d in passed if is_goldstar(d))
    print(f"Phase 1 ranking — score is BORDER-SCALE GEOGRAPHY ONLY (ring={BORDER_R}); "
          f"⭐ = origin already spawn-ready (a bonus, not part of the score). "
          f"{n_star}/{len(passed)} passed seeds are ⭐.")
    print("'var' and 'spawn_biome' are Phase 2 info (not scored).")
    header = (f"{'⭐':>2} {'seed':>20} {'score':>6} {'ringOc%':>8} {'ringSea%':>9} {'isles':>5} "
              f"{'cont':>4} {'natB':>5} {'deep%':>6} {'reach':>5} {'var*':>4}  spawn_biome*")
    print(header)
    print("-" * len(header))
    for score, d in passed[:TOP_N]:
        star = "⭐" if is_goldstar(d) else " ·"
        m = border_metrics(d)
        print(f"{star:>2} {d['seed']:>20} {score:>6} {m['ring_ocean_pct']:>7.1f} {m['ring_sea_frac']*100:>8.1f} "
              f"{m['voyage_islands']:>5} {m['continents_in_ring']:>4} {m['natural_border']:>5.2f} "
              f"{m['deep_frac']*100:>6.1f} {str(m['sea_reaches_center'])[0]:>5} "
              f"{d['biome_variety_1500']:>4}  {d['spawn_biome']}")

    if AUTO_RENDER:
        render_passers(passed)
    else:
        print("\nReview visually: add seeds to a file, then run: bash scripts/render-seed-maps.sh <seeds-file>")


def render_passers(passed):
    """Fast-render every hard-filter passer to a wide geo PNG. No re-scan — renders
    the scan JSON we already have straight through the lightweight renderer."""
    import subprocess

    script = os.path.join(os.path.dirname(__file__), "render-seed-map.py")
    out_dir = os.path.normpath(RENDER_DIR)
    os.makedirs(out_dir, exist_ok=True)
    print(f"\nAuto-rendering {len(passed)} passer(s) → {out_dir}")
    for _, d in passed:
        src = d["_path"]
        out = os.path.join(out_dir, f"{d['seed']}.png")
        try:
            subprocess.run(
                [sys.executable, script, src, out, "--scale", "4", "--guides"],
                check=True, capture_output=True, text=True,
            )
            print(f"  ✓ {out}")
        except subprocess.CalledProcessError as e:
            print(f"  ✗ {d['seed']}: render failed — {e.stderr.strip() or e}")


if __name__ == "__main__":
    main()
