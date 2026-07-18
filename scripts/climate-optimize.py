#!/usr/bin/env python3
"""Pure-noise climate optimizer for seed 424015194276 at its locked center.

Hill-climbs the GLOBAL temperature/vegetation noise params (offset, multiplier,
xz_scales) plus the mountain-uplift knobs (orogeny offset/multiplier) to
maximize the preference score in archive/scripts/climate-score.py against the pins
saved from climate-tuner.html. The locked geography SHAPE is never touched:
continents.json reads only the orogeny noise, so overriding the orogeny
density function raises mountains without moving any coastline.

Each generation writes N per-slot overlay copies, runs N centered scans in
parallel Docker slots, scores them, and climbs from the generation's best.
The repo overlay under server/datapacks/ is never written — each slot gets
its own copy under .run/seed-test/opt-overlays/ — so nothing needs restoring on
exit. State + a leaderboard persist so the loop can be stopped and resumed
(e.g. as a systemd --user unit).

Usage: python3 scripts/climate-optimize.py --iters 0 --parallel 4
"""
import argparse
import gzip
import itertools
import json
import os
import random
import shutil
import signal
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
SEED = "424015194276"
CX, CZ = -15811, -2055
SRC_OVERLAY = REPO / "server/datapacks/zz_new_haven_still_life_tuning"
# mountain uplift: overriding the orogeny DENSITY FUNCTION cannot move the
# land/sea mask — the locked continents.json reads only the orogeny NOISE.
# Consumers of the DF: mountains_shape, topography_mountains, coastal_cliffs,
# mesas, swamp_placement, and the erosion biome parameter.
OROG_STOCK = REPO / "scripts/orogeny-stock.json"
RESULTS = REPO / ".run/seed-test/climate-424"
SLOT_OVERLAYS = REPO / ".run/seed-test/opt-overlays"
OUT = REPO / "archive/preview-shots/worldgen-phase-1/finalists/climate-424"
MARKERS = OUT / "markers-424.json"
STATE = OUT / "opt-state.json"
LEADER = OUT / "opt-leaderboard.json"

# param: (lo, hi, step-stddev)
BOUNDS = {
    "offset":     (-0.45, 0.25, 0.05),
    "mult":       (1.00, 2.60, 0.12),
    "temp_xz":    (0.12, 0.55, 0.05),
    "veg_offset": (-0.30, 0.30, 0.05),
    "veg_mult":   (1.00, 2.60, 0.12),
    "veg_xz":     (0.04, 0.20, 0.03),
    "uplift_offset": (-0.10, 0.35, 0.05),
    "uplift_mult":   (0.90, 2.00, 0.10),
    "temp_shape":    (-0.60, 0.60, 0.08),
}
STOCK_AMPS = [1.25, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5]
BASELINE = {"offset": 0.08, "mult": 1.35, "temp_xz": 0.35,
            "veg_offset": 0.0, "veg_mult": 1.0, "veg_xz": 0.12,
            "uplift_offset": 0.0, "uplift_mult": 1.0, "temp_shape": 0.0}
PROBES = None  # set in main() from OUT; a JSON list of param dicts to try next


def clamp(name, v):
    lo, hi, _ = BOUNDS[name]
    return max(lo, min(hi, v))


def slot_overlay(slot):
    """Per-slot copy of the repo overlay; parallel scans never share files."""
    dst = SLOT_OVERLAYS / f"slot{slot}" / SRC_OVERLAY.name
    shutil.copytree(SRC_OVERLAY, dst, dirs_exist_ok=True)
    return dst


def write_overlay(p, overlay):
    tnoise = overlay / "data/minecraft/worldgen/noise/temperature.json"
    tspline = overlay / "data/still_life/worldgen/density_function/temperature.json"
    tlin = overlay / "data/new_haven/worldgen/density_function/temp_lin.json"
    veg = overlay / "data/still_life/worldgen/density_function/vegetation.json"
    orog_path = overlay / "data/lithosphere/worldgen/density_function/orogeny.json"
    json.dump({"amplitudes": STOCK_AMPS, "firstOctave": -13}, tnoise.open("w"), indent=2)
    # temp_lin: the clamped linear map, registered as its own cached function so
    # the shape mix below can reference it several times at one evaluation cost
    tlin.parent.mkdir(parents=True, exist_ok=True)
    json.dump({
        "type": "cache_2d", "argument": {"type": "minecraft:spline", "spline": {
            "coordinate": {"type": "add", "argument1": round(p["offset"], 4), "argument2": {
                "type": "mul", "argument1": round(p["mult"], 4), "argument2": {
                    "type": "shifted_noise", "noise": "minecraft:temperature",
                    "xz_scale": round(p["temp_xz"], 4), "y_scale": 0,
                    "shift_x": "minecraft:shift_x", "shift_y": 0, "shift_z": "minecraft:shift_z"}}},
            "points": [{"location": -1, "value": -1, "derivative": 0},
                       {"location": -1, "value": -1, "derivative": 1},
                       {"location": 1, "value": 1, "derivative": 1},
                       {"location": 1, "value": 1, "derivative": 0}]}}}, tlin.open("w"), indent=2)
    # final temperature: (1-shape)*lin + shape*lin^3. Endpoints stay at +/-1;
    # negative shape moves land into BOTH tails (arctic and tropical) at the
    # expense of the mid bands, positive shape widens the alpine mid. This is
    # the third degree of freedom a linear offset/mult map cannot express.
    shape = round(p["temp_shape"], 4)
    json.dump({
        "type": "add",
        "argument1": {"type": "mul", "argument1": round(1 - shape, 4),
                      "argument2": "new_haven:temp_lin"},
        "argument2": {"type": "mul", "argument1": shape,
                      "argument2": {"type": "mul", "argument1": "new_haven:temp_lin",
                                    "argument2": {"type": "mul",
                                                  "argument1": "new_haven:temp_lin",
                                                  "argument2": "new_haven:temp_lin"}}}},
        tspline.open("w"), indent=2)
    json.dump({
        "type": "cache_2d", "argument": {"type": "minecraft:spline", "spline": {
            "coordinate": {"type": "add", "argument1": round(p["veg_offset"], 4), "argument2": {
                "type": "mul", "argument1": round(p["veg_mult"], 4), "argument2": {
                    "type": "shifted_noise", "noise": "minecraft:vegetation",
                    "xz_scale": round(p["veg_xz"], 4), "y_scale": 0,
                    "shift_x": "minecraft:shift_x", "shift_y": 0, "shift_z": "minecraft:shift_z"}}},
            "points": [{"location": -1, "value": -1, "derivative": 0},
                       {"location": -1, "value": -1, "derivative": 1},
                       {"location": 1, "value": 1, "derivative": 1},
                       {"location": 1, "value": 1, "derivative": 0}]}}}, veg.open("w"), indent=2)
    orog = json.loads(OROG_STOCK.read_text())
    spline = orog["argument"]["argument"]
    orog["argument"]["argument"] = {
        "type": "add", "argument1": round(p["uplift_offset"], 4),
        "argument2": {"type": "mul", "argument1": round(p["uplift_mult"], 4),
                      "argument2": spline}}
    json.dump(orog, orog_path.open("w"), indent=2)


def run_scan(slot, overlay):
    results = RESULTS / f"slot{slot}"
    results.mkdir(parents=True, exist_ok=True)
    got = results / f"{SEED}.json"
    slot_result = REPO / f".run/seed-test/still-life-slot{slot}/scan-results/{SEED}.json"
    got.unlink(missing_ok=True)
    slot_result.unlink(missing_ok=True)
    env = dict(os.environ, SLOTS="1", SLOT_BASE=str(slot),
               SCAN_RADIUS="20000", SCAN_SHAPE="square",
               CENTER_X=str(CX), CENTER_Z=str(CZ), SCAN_TIMEOUT="900",
               RESULTS=str(results), OVERLAY=str(overlay))
    subprocess.run(["bash", "archive/scripts/seed-cycler-still-life.sh", "archive/scripts/seeds-climate-424.txt"],
                   cwd=REPO, env=env, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    if not got.exists() and slot_result.exists():
        shutil.copy(slot_result, got)
    return got if got.exists() else None


def score(scan_path):
    args = [sys.executable, "archive/scripts/climate-score.py", str(scan_path)]
    if MARKERS.exists():
        args += ["--markers", str(MARKERS)]
    out = subprocess.run(args, cwd=REPO, capture_output=True, text=True)
    return json.loads(out.stdout)


def render(scan_path, png):
    # bake the LEGIBLE climate-family atlas (hillshade relief + spawn crosshair /
    # N arrow / scale bar) so the live gallery shows readable maps as candidates
    # generate — not the muddy real-grass render. Fall back to the plain biome
    # render only if the atlas step fails, so a candidate is never left unrendered.
    r = subprocess.run([sys.executable, "archive/scripts/curator-atlas.py", str(scan_path), str(png),
                        "--scale", "2"], cwd=REPO,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    if r.returncode != 0:
        subprocess.run([sys.executable, "archive/scripts/render-seed-map.py", str(scan_path), str(png),
                        "--mode", "biome", "--scale", "2"], cwd=REPO,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


SCORE_VERSION = 12  # must match archive/scripts/climate-score.py; stale state is archived


def load_state():
    if STATE.exists():
        st = json.loads(STATE.read_text())
        if st.get("score_version") == SCORE_VERSION:
            return st
        # scoring formula changed: old scores are incomparable — archive and restart
        arch = OUT / f"archive-scorev{st.get('score_version', 1)}"
        arch.mkdir(parents=True, exist_ok=True)
        for f in (STATE, LEADER):
            if f.exists():
                shutil.move(str(f), arch / f.name)
        print(f"[state] score formula changed, archived old run to {arch}", flush=True)
    return {"score_version": SCORE_VERSION, "best_params": dict(BASELINE),
            "best_score": -1.0, "iters": 0}


def perturb(p):
    q = dict(p)
    for name in random.sample(list(BOUNDS), k=random.randint(1, len(BOUNDS))):
        q[name] = clamp(name, p[name] + random.gauss(0, BOUNDS[name][2]))
    return q


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--iters", type=int, default=20,
                    help="number of candidates; <=0 runs forever until SIGTERM/Ctrl-C")
    ap.add_argument("--parallel", type=int, default=4,
                    help="Docker scan slots per generation (~3.5GB RAM each)")
    args = ap.parse_args()

    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))

    OUT.mkdir(parents=True, exist_ok=True)
    state = load_state()
    leader = json.loads(LEADER.read_text()) if LEADER.exists() else []
    overlays = [slot_overlay(k) for k in range(args.parallel)]
    # climb from a drifting `current`, not the global best: a random restart
    # that doesn't immediately beat the best still gets explored for a while
    # merge over BASELINE so state saved before a knob existed stays loadable
    current = {**BASELINE, **state["best_params"]}
    current_score = -1.0
    stale_gens = 0
    gens = itertools.count()
    try:
        for g in gens:
            if args.iters > 0 and state["iters"] >= args.iters:
                break
            if stale_gens >= 4:
                # restart the walk somewhere new; adopt wherever we land
                current = {n: clamp(n, random.uniform(BOUNDS[n][0], BOUNDS[n][1]))
                           for n in BOUNDS}
                current_score = -1.0
                stale_gens = 0
                print(f"[gen {g}] stale — random restart", flush=True)
            cands = []
            # hand-designed probes (opt-probes.json in OUT) jump the queue: a
            # human hypothesis is worth more than a random perturbation
            probes_file = OUT / "opt-probes.json"
            if probes_file.exists():
                probes = json.loads(probes_file.read_text())
                take, rest = probes[:args.parallel], probes[args.parallel:]
                cands += [{**BASELINE, **pr} for pr in take]
                if rest:
                    probes_file.write_text(json.dumps(rest, indent=2))
                else:
                    probes_file.unlink()
                print(f"[gen {g}] running {len(take)} probe(s), {len(rest)} queued", flush=True)
            if not cands and current_score < 0:
                cands.append(dict(current))               # evaluate the start point itself
            while len(cands) < args.parallel - 1:
                cands.append(perturb(current))
            if len(cands) < args.parallel:                # one uniform explorer per generation
                cands.append({n: clamp(n, random.uniform(BOUNDS[n][0], BOUNDS[n][1]))
                              for n in BOUNDS})
            futs = {}
            with ThreadPoolExecutor(max_workers=args.parallel) as pool:
                for k, cand in enumerate(cands):
                    write_overlay(cand, overlays[k])
                    futs[pool.submit(run_scan, k, overlays[k])] = (k, cand)
                gen_results = []
                for fut in as_completed(futs):
                    k, cand = futs[fut]
                    scan = fut.result()
                    if not scan:
                        print(f"[gen {g} slot {k}] scan FAILED, skipping", flush=True)
                        continue
                    sc = score(scan)
                    state["iters"] += 1
                    it_no = state["iters"]
                    # render + keep EVERY candidate so all can be browsed and ranked
                    cand_dir = OUT / "cand"
                    cand_dir.mkdir(parents=True, exist_ok=True)
                    png_rel = f"climate-424/cand/iter-{it_no:04d}.png"
                    render(scan, cand_dir / f"iter-{it_no:04d}.png")
                    # keep the raw scan too (gzipped) so any candidate can be
                    # re-scored or analyzed later without re-scanning
                    with open(scan, "rb") as fin, \
                            gzip.open(cand_dir / f"iter-{it_no:04d}.json.gz", "wb") as fout:
                        shutil.copyfileobj(fin, fout)
                    entry = {"iter": it_no, "params": {k2: round(v, 4) for k2, v in cand.items()},
                             "score": sc["score"], "match": sc["match"],
                             "naturalness": sc["naturalness"],
                             "coverage": sc.get("coverage"), "snow": sc.get("snow"),
                             "snow_frac": sc.get("snow_frac"),
                             "heart": sc.get("heart"), "cozy_frac": sc.get("cozy_frac"),
                             "dry_frac": sc.get("dry_frac"), "medit_frac": sc.get("medit_frac"),
                             "cold_frac": sc.get("cold_frac"),
                             "mountain": sc.get("mountain"), "high_cells": sc.get("high_cells"),
                             "warmpeak": sc.get("warmpeak"), "warm_high": sc.get("warm_high"),
                             "cold_high": sc.get("cold_high"),
                             "coldfrontier": sc.get("coldfrontier"),
                             "far_cold_high": sc.get("far_cold_high"),
                             "near_cold_high": sc.get("near_cold_high"),
                             "biomes_present": sc.get("biomes_present"),
                             "biomes_possible": sc.get("biomes_possible"),
                             "missing_biomes": sc.get("missing_biomes"), "png": png_rel}
                    improved = sc["score"] > state["best_score"]
                    print(f"[gen {g} slot {k} #{it_no}] score={sc['score']} "
                          f"cov={sc.get('coverage')} ({sc.get('biomes_present')}/{sc.get('biomes_possible')}) "
                          f"heart={sc.get('heart')} (medit={sc.get('medit_frac')} cozy={sc.get('cozy_frac')} "
                          f"dry={sc.get('dry_frac')} cold={sc.get('cold_frac')}) "
                          f"warmpeak={sc.get('warmpeak')} (warm={sc.get('warm_high')} cold={sc.get('cold_high')}) "
                          f"coldfront={sc.get('coldfrontier')} (far={sc.get('far_cold_high')} "
                          f"near={sc.get('near_cold_high')}) nat={sc['naturalness']} "
                          f"{'** NEW BEST' if improved else ''} params={entry['params']}", flush=True)
                    if improved:
                        state["best_score"] = sc["score"]
                        state["best_params"] = cand
                        shutil.copy(cand_dir / f"iter-{it_no:04d}.png", OUT / "opt-best.png")
                        shutil.copy(scan, RESULTS / "opt-best.json")
                    gen_results.append((sc["score"], cand, improved))
                    leader.append(entry)
                    leader = sorted(leader, key=lambda e: -e["score"])[:300]
                    STATE.write_text(json.dumps(state, indent=2))
                    LEADER.write_text(json.dumps(leader, indent=2))
            if not gen_results:
                continue
            gen_best_score, gen_best, _ = max(gen_results, key=lambda t: t[0])
            # accept onto `current` with a small plateau tolerance so the walk can drift
            if gen_best_score >= current_score - 0.005:
                current = dict(gen_best)
                current_score = gen_best_score
            if any(imp for _, _, imp in gen_results):
                stale_gens = 0
            else:
                stale_gens += 1
    finally:
        print(f"[done] best_score={state['best_score']} best_params={state['best_params']}",
              flush=True)


if __name__ == "__main__":
    main()
