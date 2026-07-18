#!/usr/bin/env python3
"""Bake a shortlist of the top UNIQUE v12 candidates: filter the live leaderboard
to good cozy-blend spawns, dedupe near-twin layouts (greedy farthest-point over a
coarse climate-family signature), render each as a legible atlas, emit a local
gallery + ranked summary. No network, no service control — read-only on the run.

Usage: bake-shortlist.py [--k 6] [--min-cov 108] [--max-dry 0.10]
"""
import argparse
import base64
import gzip
import json
import os
import subprocess
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FIN = os.path.join(REPO, "archive/preview-shots/worldgen-phase-1/finalists")
C424 = os.path.join(FIN, "climate-424")
LEADER = os.path.join(C424, "opt-leaderboard.json")
SHORT_DIR = os.path.join(FIN, "shortlist")
ATLAS = os.path.join(REPO, "scripts/curator-atlas.py")


def classify(name):
    """Coarse climate family for the layout signature (mirrors curator-atlas)."""
    n = name.split(":")[-1]
    if "ocean" in n or "river" in n:
        return "."
    if any(w in n for w in ("snowy", "frozen", "glacier", "ice_", "arctic", "tundra")):
        return "A"
    if any(w in n for w in ("taiga", "boreal", "evergreen", "larch")):
        return "B"
    if "mediterranean" in n:
        return "M"
    if any(w in n for w in ("desert", "arid", "xeric", "dune", "badlands",
                            "savanna", "semiarid", "steppe", "shrubland")):
        return "D"
    if any(w in n for w in ("rainforest", "jungle", "tropical", "monsoon", "humid")):
        return "J"
    return "T"  # temperate / forest / grassland / meadow / highland default


def sig_of(scan_path, side=6):
    """side x side grid of the dominant land family — the layout fingerprint."""
    d = json.load(gzip.open(scan_path, "rt"))
    bg = d.get("biome_grid")
    rows, legend, n = bg["rows"], bg["legend"], bg["side"]
    step = n // side
    out = []
    for gj in range(side):
        for gi in range(side):
            from collections import Counter
            c = Counter()
            for j in range(gj * step, (gj + 1) * step):
                for i in range(gi * step, (gi + 1) * step):
                    c[classify(legend.get(rows[j][i], ""))] += 1
            # dominant NON-ocean family if any land, else ocean
            land = [(k, v) for k, v in c.items() if k != "."]
            out.append(max(land, key=lambda kv: kv[1])[0] if land else ".")
    return "".join(out)


def hamming(a, b):
    return sum(1 for x, y in zip(a, b) if x != y)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--k", type=int, default=6)
    ap.add_argument("--min-cov", type=int, default=108)
    ap.add_argument("--max-dry", type=float, default=0.10)
    ap.add_argument("--min-heart", type=float, default=0.9)
    ap.add_argument("--pool", type=int, default=50, help="top-N by score to consider")
    args = ap.parse_args()

    L = json.load(open(LEADER))
    pool = []
    for e in L:
        cov = e.get("biomes_present") or 0
        dry = e.get("dry_frac") or 0.0
        heart = e.get("heart") or 0.0
        if cov >= args.min_cov and dry <= args.max_dry and heart >= args.min_heart:
            it = e["iter"]
            scan = os.path.join(C424, f"cand/iter-{it:04d}.json.gz")
            if os.path.exists(scan):
                e["_scan"] = scan
                pool.append(e)
        if len(pool) >= args.pool:
            break
    if not pool:
        print("no candidates pass the filter yet", file=sys.stderr)
        sys.exit(1)

    # signatures + greedy farthest-point selection (seed = best score)
    for e in pool:
        e["_sig"] = sig_of(e["_scan"])
    picked = [pool[0]]
    while len(picked) < args.k and len(picked) < len(pool):
        best, bestd = None, -1
        for e in pool:
            if e in picked:
                continue
            d = min(hamming(e["_sig"], p["_sig"]) for p in picked)
            if d > bestd:
                best, bestd = e, d
        if best is None or bestd <= 0:   # nothing new/distinct left
            break
        picked.append(best)

    os.makedirs(SHORT_DIR, exist_ok=True)
    cards = []
    for rank, e in enumerate(picked):
        it = e["iter"]
        png = os.path.join(SHORT_DIR, f"pick-{rank + 1}-iter-{it:04d}.png")
        subprocess.run([sys.executable, ATLAS, e["_scan"], png, "--scale", "2"],
                       cwd=REPO, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        e["_png"] = png
        cards.append(e)
        print(f"#{rank + 1}  iter-{it:04d}  score={e['score']:.3f}  cov={e.get('biomes_present')}  "
              f"heart={e.get('heart'):.2f}  medit={e.get('medit_frac'):.3f}  dry={e.get('dry_frac'):.3f}  "
              f"cold_near={e.get('near_cold_high')}  missing={e.get('biomes_possible',109)-e.get('biomes_present',0)}")

    # local gallery
    def b64(p):
        return base64.b64encode(open(p, "rb").read()).decode()
    LEG = [("jungle", "#1c7a33"), ("temperate", "#4f9f4a"), ("mediterranean", "#a9b25a"),
           ("dry grassland", "#cfc266"), ("desert", "#e3c060"), ("boreal", "#2f6f4f"),
           ("tundra", "#c6d2d8"), ("snow", "#eef2f5"), ("mountain", "#8a7d6b"),
           ("warm sea", "#33b0c2"), ("ocean", "#366fa6"), ("deep ocean", "#16324f")]
    leg = "".join(f'<span class=li><i style="background:{c}"></i>{n}</span>' for n, c in LEG)
    cell = []
    for rank, e in enumerate(cards):
        miss = (e.get("biomes_possible", 109) or 109) - (e.get("biomes_present", 0) or 0)
        badge = ("<span class='b g'>109/109</span>" if miss == 0
                 else f"<span class='b a'>{e.get('biomes_present')}/109</span>")
        cell.append(f"""<div class=card><div class=iw>
<img src="data:image/png;base64,{b64(e['_png'])}">{badge}
<span class=lb>#{rank + 1} · iter-{e['iter']:04d}</span></div>
<div class=m><b>{e['score']:.3f}</b> score ·
heart {e.get('heart'):.2f} · medit {e.get('medit_frac'):.3f} ·
tan {e.get('dry_frac'):.3f} · cold-near {e.get('near_cold_high')}</div></div>""")
    html = f"""<!doctype html><meta charset=utf-8><title>v12 shortlist — top unique cozy spawns</title>
<style>body{{background:#191b1d;color:#e2e6ec;font-family:system-ui,sans-serif;margin:0;padding:24px}}
h1{{font-size:1.2rem;margin:0 0 2px}}.s{{color:#7f8895;font-size:.82rem;margin-bottom:18px}}
.g{{display:grid;grid-template-columns:repeat(auto-fill,minmax(340px,1fr));gap:16px}}
.card{{background:#23262a;border:1px solid #363b43;border-radius:10px;overflow:hidden}}
.iw{{position:relative}}.iw img{{width:100%;display:block}}
.b{{position:absolute;top:9px;right:9px;font-size:.7rem;font-weight:700;padding:3px 8px;border-radius:12px}}
.b.g{{background:rgba(79,159,74,.92);color:#fff}}.b.a{{background:rgba(212,168,75,.92);color:#191b1d}}
.lb{{position:absolute;bottom:9px;left:9px;background:rgba(0,0,0,.55);color:#dfe4ea;font-size:.72rem;
padding:2px 8px;border-radius:4px;font-family:monospace}}
.m{{padding:10px 13px;font-size:.76rem;color:#aeb6c0}}.m b{{color:#a9b25a;font-size:1.05rem}}
.leg{{display:flex;flex-wrap:wrap;gap:7px 15px;margin-top:20px;padding:14px;background:#23262a;
border:1px solid #363b43;border-radius:8px}}.li{{display:flex;align-items:center;gap:5px;font-size:.7rem;color:#aeb6c0}}
.li i{{width:12px;height:12px;border-radius:2px;display:inline-block}}</style>
<h1>v12 shortlist — top unique cozy spawns</h1>
<div class=s>Seed 424015194276 · v12 blend objective · picked {len(cards)} most-distinct layouts from the top {len(pool)} scoring candidates · ranked by score</div>
<div class=g>{''.join(cell)}</div>
<div class=leg>{leg}</div>"""
    out = os.path.join(FIN, "v12-shortlist.html")
    open(out, "w").write(html)
    print(f"\ngallery -> {out}")


if __name__ == "__main__":
    main()
