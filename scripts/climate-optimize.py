#!/usr/bin/env python3
"""Pure-noise climate optimizer for seed 424015194276 at its locked center.

Hill-climbs the GLOBAL temperature/vegetation noise params (offset, multiplier,
xz_scales) plus the mountain-uplift knobs (orogeny offset/multiplier) to
maximize the preference score in scripts/climate-score.py against the pins
saved from climate-tuner.html. The locked geography SHAPE is never touched:
continents.json reads only the orogeny noise, so overriding the orogeny
density function raises mountains without moving any coastline.

Each iteration writes the overlay, runs one centered scan, scores it, and keeps
the change if it improves. State + a leaderboard persist so the loop can be
stopped and resumed (e.g. as a systemd --user unit). The baseline overlay
temperature/vegetation files are restored on exit.

Usage: python3 scripts/climate-optimize.py --iters 30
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
import tempfile
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
SEED = "424015194276"
CX, CZ = -15811, -2055
OVERLAY = REPO / "server/datapacks/zz_new_haven_still_life_tuning"
TNOISE = OVERLAY / "data/minecraft/worldgen/noise/temperature.json"
TSPLINE = OVERLAY / "data/still_life/worldgen/density_function/temperature.json"
VEG = OVERLAY / "data/still_life/worldgen/density_function/vegetation.json"
# mountain uplift: overriding the orogeny DENSITY FUNCTION cannot move the
# land/sea mask — the locked continents.json reads only the orogeny NOISE.
# Consumers of the DF: mountains_shape, topography_mountains, coastal_cliffs,
# mesas, swamp_placement, and the erosion biome parameter.
OROG = OVERLAY / "data/lithosphere/worldgen/density_function/orogeny.json"
OROG_STOCK = REPO / "scripts/orogeny-stock.json"
RESULTS = REPO / "seed-test/climate-424"
SLOT_RESULT = REPO / "seed-test/still-life-slot0/scan-results" / f"{SEED}.json"
OUT = REPO / "preview-shots/worldgen-phase-1/finalists/climate-424"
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
}
STOCK_AMPS = [1.25, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5]
BASELINE = {"offset": 0.08, "mult": 1.35, "temp_xz": 0.35,
            "veg_offset": 0.0, "veg_mult": 1.0, "veg_xz": 0.12,
            "uplift_offset": 0.0, "uplift_mult": 1.0}
MANAGED = (TNOISE, TSPLINE, VEG, OROG)


def clamp(name, v):
    lo, hi, _ = BOUNDS[name]
    return max(lo, min(hi, v))


def write_overlay(p):
    json.dump({"amplitudes": STOCK_AMPS, "firstOctave": -13}, TNOISE.open("w"), indent=2)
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
                       {"location": 1, "value": 1, "derivative": 0}]}}}, TSPLINE.open("w"), indent=2)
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
                       {"location": 1, "value": 1, "derivative": 0}]}}}, VEG.open("w"), indent=2)
    orog = json.loads(OROG_STOCK.read_text())
    spline = orog["argument"]["argument"]
    orog["argument"]["argument"] = {
        "type": "add", "argument1": round(p["uplift_offset"], 4),
        "argument2": {"type": "mul", "argument1": round(p["uplift_mult"], 4),
                      "argument2": spline}}
    json.dump(orog, OROG.open("w"), indent=2)


def run_scan():
    env = dict(os.environ, SLOTS="1", SCAN_RADIUS="20000", SCAN_SHAPE="square",
               CENTER_X=str(CX), CENTER_Z=str(CZ), SCAN_TIMEOUT="720",
               RESULTS=str(RESULTS))
    SLOT_RESULT.unlink(missing_ok=True)
    (RESULTS / f"{SEED}.json").unlink(missing_ok=True)
    subprocess.run(["bash", "scripts/seed-cycler-still-life.sh", "scripts/seeds-climate-424.txt"],
                   cwd=REPO, env=env, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    got = RESULTS / f"{SEED}.json"
    if not got.exists() and SLOT_RESULT.exists():
        shutil.copy(SLOT_RESULT, got)
    return got if got.exists() else None


def score(scan_path):
    args = [sys.executable, "scripts/climate-score.py", str(scan_path)]
    if MARKERS.exists():
        args += ["--markers", str(MARKERS)]
    out = subprocess.run(args, cwd=REPO, capture_output=True, text=True)
    return json.loads(out.stdout)


def render(scan_path, png):
    subprocess.run([sys.executable, "scripts/render-seed-map.py", str(scan_path), str(png),
                    "--mode", "biome", "--scale", "2"], cwd=REPO,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


SCORE_VERSION = 7  # must match scripts/climate-score.py; stale state is archived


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
                    help="number of iterations; <=0 runs forever until SIGTERM/Ctrl-C")
    args = ap.parse_args()

    # SIGTERM (systemctl stop) -> clean exit so the finally block restores the overlay
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))

    OUT.mkdir(parents=True, exist_ok=True)
    bk = Path(tempfile.mkdtemp())
    # index the backups: TNOISE and TSPLINE are both named temperature.json,
    # and name-keyed backups would restore one over the other
    for i, f in enumerate(MANAGED):
        shutil.copy(f, bk / f"{i}-{f.name}")
    state = load_state()
    leader = json.loads(LEADER.read_text()) if LEADER.exists() else []
    # climb from a drifting `current`, not the global best: a random restart
    # that doesn't immediately beat the best still gets explored for a while
    # merge over BASELINE so state saved before a knob existed stays loadable
    current = {**BASELINE, **state["best_params"]}
    current_score = -1.0
    stale = 0
    counter = itertools.count() if args.iters <= 0 else range(args.iters)
    try:
        for it in counter:
            if current_score < 0:
                cand = dict(current)                      # evaluate the start point itself
            elif stale >= 6:
                cand = {n: clamp(n, random.uniform(BOUNDS[n][0], BOUNDS[n][1])) for n in BOUNDS}
                current_score = -1.0                      # restart: adopt wherever we land
                stale = 0
            else:
                cand = perturb(current)
            write_overlay(cand)
            scan = run_scan()
            if not scan:
                print(f"[{it}] scan FAILED, skipping", flush=True)
                continue
            sc = score(scan)
            state["iters"] += 1
            it_no = state["iters"]
            # render + keep EVERY candidate so all can be browsed and ranked
            cand_dir = OUT / "cand"
            cand_dir.mkdir(parents=True, exist_ok=True)
            png_rel = f"climate-424/cand/iter-{it_no:04d}.png"
            render(scan, OUT / "cand" / f"iter-{it_no:04d}.png")
            # keep the raw scan too (gzipped) so any candidate can be re-scored
            # or analyzed later without re-scanning
            with open(scan, "rb") as fin, \
                    gzip.open(cand_dir / f"iter-{it_no:04d}.json.gz", "wb") as fout:
                shutil.copyfileobj(fin, fout)
            entry = {"iter": it_no, "params": {k: round(v, 4) for k, v in cand.items()},
                     "score": sc["score"], "match": sc["match"], "naturalness": sc["naturalness"],
                     "coverage": sc.get("coverage"), "snow": sc.get("snow"),
                     "snow_frac": sc.get("snow_frac"), "biomes_present": sc.get("biomes_present"),
                     "biomes_possible": sc.get("biomes_possible"),
                     "missing_biomes": sc.get("missing_biomes"), "png": png_rel}
            improved = sc["score"] > state["best_score"]
            print(f"[{it}] score={sc['score']} match={sc['match']} nat={sc['naturalness']} "
                  f"cov={sc.get('coverage')} snow={sc.get('snow')} "
                  f"({sc.get('biomes_present')}/{sc.get('biomes_possible')}) "
                  f"{'** NEW BEST' if improved else ''} params={entry['params']}", flush=True)
            # accept onto `current` with a small plateau tolerance so the walk can drift
            if sc["score"] >= current_score - 0.005:
                current = dict(cand)
                current_score = sc["score"]
            if improved:
                state["best_score"] = sc["score"]
                state["best_params"] = cand
                shutil.copy(OUT / "cand" / f"iter-{it_no:04d}.png", OUT / "opt-best.png")
                shutil.copy(scan, RESULTS / "opt-best.json")
                stale = 0
            else:
                stale += 1
            leader.append(entry)
            leader = sorted(leader, key=lambda e: -e["score"])[:300]
            STATE.write_text(json.dumps(state, indent=2))
            LEADER.write_text(json.dumps(leader, indent=2))
    finally:
        for i, f in enumerate(MANAGED):
            shutil.copy(bk / f"{i}-{f.name}", f)
        shutil.rmtree(bk, ignore_errors=True)
        print(f"[done] best_score={state['best_score']} best_params={state['best_params']} "
              f"(overlay restored)", flush=True)


if __name__ == "__main__":
    main()
