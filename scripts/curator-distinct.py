#!/usr/bin/env python3
"""Filter the curator board to TRUE 109/109 candidates, then select the most
DISTINCT subset (drop near-duplicate layouts) and emit a static gallery page.

Distinctness = layout-signature Hamming distance (the 4x4 compass grid: which
directions are jungle/desert/temperate/etc.) + climate-feel distance
(cozy/dry/jungle/snow shares of the heart). Selection is greedy farthest-point:
seed with the best cozy-heart 109 (the launch goal), then repeatedly add the
candidate whose nearest already-picked neighbour is farthest away, so each map
shown is as unlike the others as the pool allows.

Output: archive/preview-shots/worldgen-phase-1/finalists/distinct-109.html — served by
the running gallery at http://localhost:8109/finalists/distinct-109.html
(paths are relative to that served root).

Usage: curator-distinct.py [--k 6] [--min-sep 0.15]
"""
import argparse
import json
import math
import os
import subprocess
import sys

BASE = os.path.expanduser(
    "~/worktrees/feat/climate-tuner/archive/preview-shots/worldgen-phase-1/finalists/climate-424")
BOARD = os.path.join(BASE, "curator-board.jsonl")
FINALISTS = os.path.expanduser(
    "~/worktrees/feat/climate-tuner/archive/preview-shots/worldgen-phase-1/finalists")
OUT_HTML = os.path.join(FINALISTS, "distinct-109.html")
ATLAS_DIR = os.path.join(FINALISTS, "atlas")
ATLAS_SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "curator-atlas.py")

# Legend for the ATLAS renders (matches curator-atlas.CLASSES) — distinct,
# high-contrast families, the same colors you see on the maps.
ATLAS_LEGEND = [
    ("jungle / tropical", "#1c7a33"), ("temperate forest", "#4f9f4a"),
    ("mediterranean", "#a9b25a"), ("dry grassland", "#cfc266"),
    ("desert / arid", "#e3c060"), ("boreal / taiga", "#2f6f4f"),
    ("tundra / arctic", "#c6d2d8"), ("snow / ice", "#eef2f5"),
    ("mountain / peaks", "#8a7d6b"), ("wetland / swamp", "#566b3f"),
    ("beach / coast", "#e7d696"), ("warm shallow sea", "#33b0c2"),
    ("ocean", "#366fa6"), ("deep ocean", "#16324f"),
]


def atlas_png(scan_rel):
    """Render the legible atlas for a candidate; return its path relative to the
    served finalists/ dir (for the <img> src). Scan is relative to BASE."""
    os.makedirs(ATLAS_DIR, exist_ok=True)
    name = scan_rel.replace("/", "_").replace(".json.gz", ".png").replace(".json", ".png")
    out = os.path.join(ATLAS_DIR, name)
    scan = os.path.join(BASE, scan_rel)
    subprocess.run([sys.executable, ATLAS_SCRIPT, scan, out, "--scale", "2", "--no-legend"],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return f"atlas/{name}"

# Family colors are REAL representative Still Life biome colors (top-down grass/
# foliage tints as the map actually renders them), so the swatch strip reads
# against the same key as the map pixels — not an invented palette.
FAM = {  # layout-signature letter -> (label, real biome color)
    "J": ("jungle", "#8bb346"), "D": ("dry/desert", "#f2d699"),
    "M": ("mediterranean", "#cfca79"), "T": ("temperate", "#84ab55"),
    "B": ("boreal/taiga", "#789555"), "A": ("cold highland/tundra", "#b48f73"),
    ".": ("ocean", "#4c6b97"),
}
# Map legend: the color bands you actually see on the rendered map, real biome
# colors. Covers map-only features (warm sea, deep ocean) the swatch alphabet
# doesn't encode.
MAP_LEGEND = [
    ("jungle / rainforest", "#8bb346"),
    ("temperate forest", "#84ab55"),
    ("mediterranean / grassland", "#cfca79"),
    ("arid / desert / beach", "#f2d699"),
    ("cold highland &amp; tundra (brown high ground)", "#b48f73"),
    ("boreal / taiga", "#789555"),
    ("warm shallow sea", "#59c0c8"),
    ("shallow ocean", "#4c6b97"),
    ("deep ocean", "#26405e"),
]
COMPASS = ["NW", "N", "NE", "W-nw", "W", "E", "SW-w", "SW", "S", "SE"]
# 4x4 row-major: index -> rough compass tag (row 0 = north, col 0 = west)
TAG16 = ["NW", "N", "N", "NE", "W", "C", "C", "E",
         "W", "C", "C", "E", "SW", "S", "S", "SE"]


def feel_vec(r):
    return [r.get("cozy", 0), r.get("dry", 0), r.get("jungle", 0), r.get("snowish", 0)]


def sig_dist(a, b):
    sa, sb = a["sig"], b["sig"]
    n = min(len(sa), len(sb)) or 1
    return sum(1 for i in range(n) if sa[i] != sb[i]) / n


def dist(a, b):
    fv = feel_vec(a); gv = feel_vec(b)
    feel = math.sqrt(sum((x - y) ** 2 for x, y in zip(fv, gv)))
    return sig_dist(a, b) + 0.5 * feel


def fix_category(biome):
    """Which tweakable tail a missing biome belongs to, or None if it's a
    structural (climate-family) hole that a tiny tweak won't fix."""
    s = biome.split(":")[-1]
    if s.endswith("_river"):
        return ("river", "thin river ribbon — recoverable by a small climate-zone / weirdness nudge")
    if any(w in s for w in ("swamp", "wetland", "flooded", "marsh", "bog", "fen", "mire")):
        return ("wetland", "wetland pocket — recoverable by a small veg-wetness / erosion nudge")
    if any(w in s for w in ("highlands", "alpine", "peaks", "larch")):
        return ("alpine", "sub-cell mountain-core patch — recoverable by a small uplift nudge")
    return None


def fixable(r, max_missing):
    """A near-miss is 'a tiny tweak from 109' iff it is <=max_missing away and
    EVERY missing biome is a tweakable tail category (no structural holes)."""
    miss = r.get("missing", [])
    if not (0 < len(miss) <= max_missing):
        return None
    cats = [fix_category(m) for m in miss]
    if any(c is None for c in cats):
        return None  # a whole family missing — not a tiny tweak
    return cats


def heart_label(r):
    cozy, dry, jung = r.get("cozy", 0), r.get("dry", 0), r.get("jungle", 0)
    if cozy >= 0.6 and dry < 0.15:
        return "cozy mediterranean/temperate heart"
    if cozy >= 0.4:
        return "mostly cozy heart with some dry patches"
    if jung >= 0.35:
        return "warm, lush jungle-leaning heart"
    if dry >= 0.4:
        return "dry, sun-bleached savanna heart"
    return "mixed temperate/dry heart"


def compass_summary(sig):
    """Group the 4x4 tags into directions and name the dominant family each."""
    from collections import Counter, defaultdict
    buckets = defaultdict(Counter)
    for tag, ch in zip(TAG16, sig):
        buckets[tag][ch] += 1
    parts = []
    for tag in ("N", "E", "S", "W", "C", "NW", "NE", "SW", "SE"):
        if tag not in buckets:
            continue
        ch, _ = buckets[tag].most_common(1)[0]
        if ch == ".":
            continue
        parts.append(f"{tag} {FAM[ch][0]}")
    return ", ".join(parts[:5])


def select(cands, k, min_sep, seeded=None):
    """Greedy farthest-point selection. If `seeded` is given, those anchors are
    already 'shown' — new picks must be far from them AND each other (used to
    add near-misses only where they differ from the complete 109s)."""
    picked = list(seeded) if seeded else []
    if not picked:
        pool = [c for c in cands if c.get("cozy", 0) >= 0.5] or cands
        picked = [max(pool, key=lambda c: c.get("cozy", 0))]
    added = []
    limit = k + len(picked) if seeded else k
    while len(picked) < limit and len(added) < len(cands):
        rest = [c for c in cands if c not in picked]
        if not rest:
            break
        best, bestd = None, -1
        for c in rest:
            d = min(dist(c, p) for p in picked)
            if d > bestd:
                best, bestd = c, d
        if bestd < min_sep:  # everything left is a near-duplicate of what's shown
            break
        picked.append(best); added.append(best)
    return added if seeded else picked


def card_html(i, r, near=None):
    img = atlas_png(r["scan"])
    if near is None:
        fine = ' <em>(incl. tiny mountain-core patches — check patch size)</em>' if r.get("fine") else ""
        status = f'<div class="nums">109/109{fine} &middot; cozy {r.get("cozy",0):.0%} &middot; dry {r.get("dry",0):.0%} &middot; snow {r.get("snowish",0):.1%}</div>'
        badge = '<div class="rank done">109</div>'
    else:
        miss = r.get("missing", [])
        items = "".join(
            f'<li>{m.split(":")[-1]} <span class="why">— {why}</span></li>'
            for m, (cat, why) in zip(miss, near))
        status = (f'<div class="nums warn">{r["cov"]}/109 &middot; '
                  f'{len(miss)} to go &middot; cozy {r.get("cozy",0):.0%} &middot; dry {r.get("dry",0):.0%}</div>'
                  f'<ul class="miss">{items}</ul>')
        badge = f'<div class="rank near">{r["cov"]}</div>'
    return f"""
    <div class="card">
      {badge}
      <img loading="lazy" src="{img}" alt="{r['scan']}">
      <div class="meta">
        <div class="heart">{heart_label(r)}</div>
        <div class="dirs">{compass_summary(r['sig'])}</div>
        {status}
        <div class="src">{r['scan']}</div>
      </div>
    </div>"""


def render(complete, near):
    legend = "".join(
        f'<span class="lg"><span class="sw" style="background:{col}"></span>{lab}</span>'
        for lab, col in ATLAS_LEGEND)
    sec_complete = "".join(card_html(i, r) for i, r in enumerate(complete, 1))
    near_block = ""
    if near:
        cards = "".join(card_html(i, r, n) for i, (r, n) in enumerate(near, 1))
        near_block = f"""
<h2>Near-complete &mdash; distinct layouts, a tiny tweak from 109</h2>
<div class="sub2">Only shown when the layout differs from every complete map above AND every missing biome is a known-recoverable tail (thin river, wetland pocket, or sub-cell alpine patch) &mdash; no structural climate-family holes. These are worth a targeted probe to finish.</div>
<div class="grid">{cards}</div>"""
    html = f"""<!doctype html><meta charset=utf-8>
<title>Distinct 109-biome worlds</title>
<style>
 body{{font:15px/1.5 system-ui,sans-serif;margin:0;background:#0f1720;color:#e6edf3}}
 header{{padding:20px 24px 6px}} h1{{margin:0 0 4px;font-size:20px}}
 h2{{margin:18px 24px 2px;font-size:16px}}
 .sub,.sub2{{color:#9fb0c0;font-size:13px}} .sub{{padding:0 24px}} .sub2{{padding:0 24px;margin-bottom:4px}}
 .legend-title{{padding:8px 24px 0;font-size:11px;letter-spacing:.04em;text-transform:uppercase;color:#7f8f9d}}
 .legend{{padding:6px 24px 10px;font-size:12px;color:#9fb0c0;display:flex;gap:14px;flex-wrap:wrap}}
 .lg{{display:inline-flex;align-items:center;gap:5px}}
 .grid{{display:grid;grid-template-columns:repeat(auto-fill,minmax(360px,1fr));gap:18px;padding:12px 24px}}
 .card{{background:#16202b;border:1px solid #24313e;border-radius:10px;overflow:hidden;position:relative}}
 .card img{{width:100%;display:block;aspect-ratio:1;object-fit:cover}}
 .rank{{position:absolute;top:8px;left:8px;padding:2px 9px;border-radius:20px;font-weight:600;font-size:13px}}
 .rank.done{{background:#1f7a3aee}} .rank.near{{background:#b5842aee}}
 .meta{{padding:11px 13px}}
 .heart{{font-weight:600;margin-bottom:3px}}
 .dirs{{color:#9fb0c0;font-size:12.5px;margin-bottom:7px}}
 .sig{{display:flex;flex-wrap:wrap;margin-bottom:7px}}
 .sw{{width:13px;height:13px;display:inline-block;border-radius:2px;margin:1px}}
 .nums{{font-size:12px;color:#c8d4de}} .nums em{{color:#e0b060;font-style:normal}}
 .nums.warn{{color:#e0b060}}
 .miss{{margin:6px 0 0;padding-left:16px;font-size:11.5px;color:#c8d4de}}
 .miss .why{{color:#7f8f9d}}
 .src{{font-size:10.5px;color:#5f6f7d;margin-top:6px;font-family:monospace}}
</style>
<header>
  <h1>Distinct cozy worlds &mdash; complete + almost-there</h1>
  <div class="sub">Each map is a legibility atlas: cells colored by climate family (key below) with hillshade relief, so mountains read as mountains. &#9678; marks spawn; N arrow top-right; 10,000-block scale bar bottom-left. Green badge = all 109 biomes; amber badge = biomes present, with what's left to reach 109.</div>
</header>
<div class="legend-title">Family color key</div>
<div class="legend">{legend}</div>
<h2>Complete &mdash; all 109 biomes</h2>
<div class="grid">{sec_complete}</div>
{near_block}
"""
    with open(OUT_HTML, "w") as f:
        f.write(html)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--k", type=int, default=6)
    ap.add_argument("--min-sep", type=float, default=0.12)
    ap.add_argument("--cozy-min", type=float, default=0.0,
                    help="pre-filter to candidates with at least this cozy heart share")
    ap.add_argument("--near-max-missing", type=int, default=2,
                    help="near-misses may be at most this many biomes short of 109")
    ap.add_argument("--near-min-sep", type=float, default=0.18,
                    help="a near-miss must be at least this distinct from every complete map")
    args = ap.parse_args()

    rows = [json.loads(l) for l in open(BOARD)]
    n109 = [r for r in rows if r["cov"] == 109 and r.get("cozy", 0) >= args.cozy_min]
    if not n109:
        print("no true-109 candidates on the board yet")
        return
    complete = select(n109, args.k, args.min_sep)

    # near-misses: cozy, fixable (all missing biomes tweakable), and DISTINCT
    # from every complete map shown above
    pool = []
    for r in rows:
        if r["cov"] >= 109 or r.get("cozy", 0) < max(args.cozy_min, 0.45):
            continue
        cats = fixable(r, args.near_max_missing)
        if cats:
            r["_cats"] = cats
            pool.append(r)
    added = select(pool, args.k, args.near_min_sep, seeded=list(complete))
    near = [(r, r["_cats"]) for r in added]

    render(complete, near)
    print(f"{len(n109)} true-109; showing {len(complete)} distinct complete + "
          f"{len(near)} distinct fixable near-misses (of {len(pool)} fixable candidates)")
    for i, r in enumerate(complete, 1):
        print(f"  109 #{i} {r['scan']:30} cozy {r.get('cozy',0):.2f} sig {r['sig']}")
    for i, (r, cats) in enumerate(near, 1):
        miss = ",".join(m.split(":")[-1] for m in r.get("missing", []))
        print(f"  ~{r["cov"]} #{i} {r['scan']:30} cozy {r.get('cozy',0):.2f} "
              f"sig {r['sig']}  missing: {miss}")
    print(f"-> {OUT_HTML}")
    print("   http://localhost:8109/finalists/distinct-109.html")


if __name__ == "__main__":
    main()
