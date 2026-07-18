#!/usr/bin/env python3
"""Island experiment on top of a LOCKED climate champion (default iter-1707).

Replays the champion's exact climate params, then boosts ONLY the
lithosphere:volcanic_islands density function (more + bigger deep-ocean islands).
That function is gated to continents < -0.28, so mainland coasts cannot move; and
island biomes are separate parameter-list entries, so mainland biomes cannot
change. Runs one off-line scan on a spare slot, then proves both: mainland
biome-identical vs the champion, islands bigger + biome-carrying.

Usage: island-experiment.py [--iter 1707] [--slot 7] [--boost moderate|strong]
"""
import argparse
import gzip
import importlib.util
import json
import os
import sys
from collections import Counter, deque

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
C424 = os.path.join(REPO, "archive/preview-shots/worldgen-phase-1/finalists/climate-424")


def load_optimizer():
    spec = importlib.util.spec_from_file_location(
        "co", os.path.join(REPO, "scripts/climate-optimize.py"))
    co = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(co)
    return co


def boost_volcanic(overlay, level):
    """Lower the island threshold + reach full height sooner = more, bigger
    islands. Touches only volcanic_islands.json; the continents<-0.28 gate that
    keeps islands off the mainland is left exactly as-is."""
    path = os.path.join(overlay, "data/lithosphere/worldgen/density_function/volcanic_islands.json")
    vj = json.load(open(path))
    # basic_topography builds height from (volcanic_islands + continents) through a
    # spline; in deep ocean continents ~ -1, so islands must add enough to cross
    # sea level. thr = lower the rise threshold; amp = scale the whole output so
    # (continents + islands) reaches land. The continents<-0.28 gate lives INSIDE
    # the spline as a 0-factor, so scaling preserves mainland safety (0*amp=0).
    thr, top, amp = {"moderate": ((0.38, 0.40), 0.84, 1.0),
                     "medium":   ((0.30, 0.48), 0.80, 1.8),
                     "a22":      ((0.25, 0.55), 0.72, 2.2),
                     "a24":      ((0.25, 0.55), 0.72, 2.4),
                     "strong":   ((0.25, 0.55), 0.72, 2.6)}[level]

    def walk(o):
        if isinstance(o, dict):
            pts = o.get("points")
            if isinstance(pts, list):
                for p in pts:
                    loc = p.get("location")
                    if loc == 0.55:              # inner rise threshold
                        p["location"], p["value"] = thr
                    elif loc == 0.95:            # outer full-height point
                        p["location"] = top
            for v in o.values():
                walk(v)
        elif isinstance(o, list):
            for v in o:
                walk(v)
    walk(vj)
    if amp != 1.0:                               # scale island height inside the cache
        inner = vj["argument"]["argument"]
        vj["argument"]["argument"] = {"type": "mul", "argument1": amp, "argument2": inner}
    json.dump(vj, open(path, "w"), indent=2)


def fam(name):
    x = name.split(":")[-1]
    if "ocean" in x:
        return None
    if "beach" in x:
        return "beach"
    if "river" in x:
        return "river"
    if any(w in x for w in ("snowy", "frozen", "glacier", "ice_", "arctic", "tundra")):
        return "arctic"
    if any(w in x for w in ("taiga", "boreal", "evergreen", "larch")):
        return "boreal"
    if "mediterranean" in x:
        return "medit"
    if any(w in x for w in ("desert", "arid", "xeric", "dune", "badlands", "savanna",
                            "semiarid", "steppe", "shrubland")):
        return "dry"
    if any(w in x for w in ("rainforest", "jungle", "tropical", "monsoon", "humid")):
        return "jungle"
    return "temperate"


def islands_report(scan_path, tag):
    d = json.load(gzip.open(scan_path, "rt"))
    bg = d["biome_grid"]; rows = bg["rows"]; legend = bg["legend"]; n = bg["side"]
    land = [[fam(legend.get(rows[j][i], "")) is not None for i in range(n)] for j in range(n)]
    seen = [[False] * n for _ in range(n)]; comps = []
    for j in range(n):
        for i in range(n):
            if land[j][i] and not seen[j][i]:
                q = deque([(j, i)]); seen[j][i] = True; cells = [(j, i)]
                while q:
                    cj, ci = q.popleft()
                    for dj, di in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                        nj, ni = cj + dj, ci + di
                        if 0 <= nj < n and 0 <= ni < n and land[nj][ni] and not seen[nj][ni]:
                            seen[nj][ni] = True; cells.append((nj, ni)); q.append((nj, ni))
                comps.append(cells)
    islands = [c for c in comps if len(c) < 150]

    def dom(c):
        cc = Counter(fam(legend.get(rows[j][i], "")) for j, i in c)
        core = {k: v for k, v in cc.items() if k not in ("beach", "river")}
        return max(core, key=core.get) if core else "beach-only"
    biomed = [c for c in islands if dom(c) != "beach-only"]
    cov = len(set(legend.values()) & set(d.get("possible_biomes", []))) \
        | 0  # placeholder; coverage from scan below
    print(f"[{tag}] islands={len(islands)}  biome-carrying={len(biomed)}  "
          f"beach-only={len(islands) - len(biomed)}")
    fams = Counter(dom(c) for c in biomed)
    if fams:
        print(f"[{tag}] island biomes: {dict(fams.most_common())}")
    return rows, legend, n, land


def coverage(scan_path):
    d = json.load(gzip.open(scan_path, "rt"))
    poss = set(d.get("possible_biomes") or [])
    seen = set(d.get("biome_grid", {}).get("legend", {}).values())
    seen |= set(d.get("underground_biomes", [])) | set(d.get("fine_biomes", []))
    return len(seen & poss), len(poss)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--iter", type=int, default=1707)
    ap.add_argument("--slot", type=int, default=7)
    ap.add_argument("--boost", choices=["moderate", "medium", "a22", "a24", "strong"], default="moderate")
    args = ap.parse_args()
    co = load_optimizer()

    L = json.load(open(os.path.join(C424, "opt-leaderboard.json")))
    e = next((x for x in L if x.get("iter") == args.iter), None)
    if not e:
        print(f"iter-{args.iter} not in leaderboard", file=sys.stderr); sys.exit(1)
    params = {**co.BASELINE, **e["params"]}
    print(f"champion iter-{args.iter} params: {json.dumps(e['params'])}")

    # build overlay = champion climate + boosted islands, in a dedicated dir
    overlay = co.SLOT_OVERLAYS / f"slot{args.slot}" / co.SRC_OVERLAY.name
    import shutil
    if overlay.exists():
        shutil.rmtree(overlay)
    co.slot_overlay(args.slot)
    co.write_overlay(params, overlay)
    boost_volcanic(str(overlay), args.boost)
    print(f"overlay built (climate=iter-{args.iter}, islands={args.boost}) -> {overlay}")

    print("scanning (a few min)...")
    scan = co.run_scan(args.slot, overlay)
    if not scan:
        print("scan FAILED", file=sys.stderr); sys.exit(1)
    out = os.path.join(C424, f"cand/island-test-{args.iter}-{args.boost}.json.gz")
    with open(scan, "rb") as fin, gzip.open(out, "wb") as fo:
        shutil.copyfileobj(fin, fo)

    base = os.path.join(C424, f"cand/iter-{args.iter:04d}.json.gz")
    print("\n=== BEFORE vs AFTER ===")
    br, bl, bn, blm = islands_report(base, "before")
    ar, al, an, alm = islands_report(out, f"after-{args.boost}")

    # mainland safety: of cells that were LAND (non-island) in BEFORE, how many
    # changed biome? (islands excluded — compare the big mainland components)
    def mainland_mask(rows, legend, n, land):
        seen = [[False] * n for _ in range(n)]; comps = []
        for j in range(n):
            for i in range(n):
                if land[j][i] and not seen[j][i]:
                    q = deque([(j, i)]); seen[j][i] = True; cells = [(j, i)]
                    while q:
                        cj, ci = q.popleft()
                        for dj, di in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                            nj, ni = cj + dj, ci + di
                            if 0 <= nj < n and 0 <= ni < n and land[nj][ni] and not seen[nj][ni]:
                                seen[nj][ni] = True; cells.append((nj, ni)); q.append((nj, ni))
                    comps.append(cells)
        m = [[False] * n for _ in range(n)]
        for c in comps:
            if len(c) >= 150:
                for j, i in c:
                    m[j][i] = True
        return m
    bm = mainland_mask(br, bl, bn, blm)
    changed = same = 0
    for j in range(bn):
        for i in range(bn):
            if bm[j][i]:
                if br[j][i] == ar[j][i]:
                    same += 1
                else:
                    changed += 1
    print(f"\nMAINLAND SAFETY: {same} mainland cells identical, {changed} changed "
          f"({100 * changed / max(1, same + changed):.2f}%)")
    cb, tb = coverage(base); ca, ta = coverage(out)
    print(f"COVERAGE: before {cb}/{tb}  ->  after {ca}/{ta}")
    print(f"\nsaved scan: {out}")


if __name__ == "__main__":
    main()
