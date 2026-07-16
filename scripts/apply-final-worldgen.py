#!/usr/bin/env python3
"""Apply the FINAL launch worldgen for New Haven onto the real pack overlay.

The overlay density-function JSONs are gitignored (generated), so this script is
the tracked source of truth: it regenerates server/datapacks/zz_new_haven_still_
life_tuning/ deterministically from the locked config below. Idempotent — always
rebuilds from the tracked bases (orogeny-stock.json, volcanic-islands-base.json),
so running it twice yields the same overlay.

LOCKED (Phase 2 close, 2026-07-16):
  seed 424015194276, spawn/center -15811 / -2055, Still Life + Lithosphere.
  Climate = optimizer champion iter-1707 (score 0.986, 109/109 biomes, cozy
  mediterranean+temperate spawn heart, frozen mountains banished far). Islands =
  volcanic_islands amplitude 2.2x ("More" on the island scale): +5 deep-ocean
  islands while holding all 109 biomes and leaving every mainland coast + biome
  untouched (the continents<-0.28 gate keeps it ocean-only).

Usage: python3 scripts/apply-final-worldgen.py            # apply to real overlay
       python3 scripts/apply-final-worldgen.py --verify   # + diff vs a22 experiment
"""
import argparse
import importlib.util
import json
import os
import shutil

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# --- LOCKED CONFIG (edit here, re-run to re-apply) ---------------------------
CLIMATE = {  # optimizer iter-1707 params
    "offset": 0.14, "mult": 2.5, "temp_xz": 0.55,
    "veg_offset": 0.3, "veg_mult": 2.55, "veg_xz": 0.11,
    "uplift_offset": 0.12, "uplift_mult": 1.08, "temp_shape": 0.53,
}
# island amplitude profile "a22" (== island-experiment.py 'a22'): lower the rise
# threshold + scale volcanic_islands output so deep-ocean seamounts surface.
ISLAND_THRESHOLD = (0.25, 0.55)   # (location, value) replacing the stock 0.55 point
ISLAND_TOP = 0.72                 # replaces the stock 0.95 full-height point
ISLAND_AMP = 2.2                  # scales the whole island term
# -----------------------------------------------------------------------------


def load(path, name):
    spec = importlib.util.spec_from_file_location(name, os.path.join(REPO, path))
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


def apply_islands(overlay):
    """Rebuild volcanic_islands.json from the tracked base + the locked island
    profile. Starting from the base every time keeps this idempotent."""
    base = os.path.join(REPO, "scripts/volcanic-islands-base.json")
    dst = os.path.join(overlay, "data/lithosphere/worldgen/density_function/volcanic_islands.json")
    vj = json.load(open(base))

    def walk(o):
        if isinstance(o, dict):
            for p in (o.get("points") or []):
                if p.get("location") == 0.55:
                    p["location"], p["value"] = ISLAND_THRESHOLD
                elif p.get("location") == 0.95:
                    p["location"] = ISLAND_TOP
            for v in o.values():
                walk(v)
        elif isinstance(o, list):
            for v in o:
                walk(v)
    walk(vj)
    if ISLAND_AMP != 1.0:
        inner = vj["argument"]["argument"]
        vj["argument"]["argument"] = {"type": "mul", "argument1": ISLAND_AMP, "argument2": inner}
    json.dump(vj, open(dst, "w"), indent=2)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--verify", action="store_true",
                    help="diff the applied overlay vs the a22 experiment slot (slot7)")
    args = ap.parse_args()
    co = load("scripts/climate-optimize.py", "co")

    overlay = co.SRC_OVERLAY            # the REAL pack overlay (server/datapacks/...)
    print(f"applying locked worldgen -> {overlay}")
    co.write_overlay({**co.BASELINE, **CLIMATE}, overlay)   # temperature/veg/uplift
    apply_islands(str(overlay))                             # islands
    print(f"  climate = iter-1707, islands = {ISLAND_AMP}x")
    print("  wrote: temperature.json, vegetation.json, temp_lin.json, orogeny.json, "
          "volcanic_islands.json  (continents.json = locked geography, untouched)")

    if args.verify:
        exp = co.SLOT_OVERLAYS / "slot7" / co.SRC_OVERLAY.name   # last a22 experiment
        df = "data/{}/worldgen/density_function/{}"
        checks = [("still_life", "temperature.json"), ("still_life", "vegetation.json"),
                  ("lithosphere", "orogeny.json"), ("lithosphere", "volcanic_islands.json"),
                  ("lithosphere", "continents.json")]
        allok = True
        for ns, fn in checks:
            a = json.load(open(os.path.join(overlay, df.format(ns, fn))))
            b = json.load(open(os.path.join(exp, df.format(ns, fn))))
            ok = a == b
            allok &= ok
            print(f"  verify {ns}:{fn:22} {'MATCH' if ok else 'DIFFERS'}")
        print("VERIFIED — real overlay reproduces the a22 experiment scan (109/109, +islands)"
              if allok else "MISMATCH — investigate before shipping")


if __name__ == "__main__":
    main()
