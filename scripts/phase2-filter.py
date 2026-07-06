#!/usr/bin/env python3
"""Phase-2 vision gate over the live keeper gallery.

Phase 1 (filter-seeds.py) scores raw border-scale geography; this pass makes the
VISION's requirements hard gates over the keepers already rendered into live/:
home harbor on the main sea, deep water in the expedition band, a natural ocean
border, the 5-14 island sweet band, and climate CAPACITY for the final biome
list (warm water somewhere, survivable home region). Climate gates test shares/
spread only — the still_life:* biome identities are a scaffold; what persists
across a biome-set swap is the seeded climate field.

Writes seed-keyed live/seed-reviews.json (machine-owned; human verdicts stay in
seed-feedback.json) and regenerates the gallery so cards carry a P2 chip.
Run it again after any filter-seeds.py --rerank.

  python3 scripts/phase2-filter.py                 # gate all live tiles, write reviews
  python3 scripts/phase2-filter.py --ai-manifest   # print the shortlist for the AI pass
  python3 scripts/phase2-filter.py --ai-ingest F   # merge AI rating fragments into reviews
"""

import argparse
import glob
import importlib.util
import json
import os
import re
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)

_spec = importlib.util.spec_from_file_location("filter_seeds", os.path.join(HERE, "filter-seeds.py"))
fs = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(fs)  # reuse border_metrics/soft_score verbatim — numbers can't diverge

THRESHOLDS_VERSION = "p2v1"

# --- Hard gates (thresholds tuned on the 2026-07-06 keeper distributions) ------
# Each gate names the lane/spec requirement it enforces; "survives alone" counts
# are against the 437-keeper snapshot the thresholds were tuned on.
P2_HARBOR_MIN = 0.02      # spawn port + market (lanes 06-08): coast share in 5k box (~p40; 281/437)
P2_DEEP_MIN = 0.10        # sea-fed winter + monuments (lanes 02-03): deep share in 10k (398/437)
P2_BORDER_MIN = 0.55      # Lane 10 wants an ocean fade, not an admin wall (~p40; 276/437)
P2_VOYAGE_MIN = 5         # expedition rhythm: the scorer's IDEAL band becomes the gate
P2_VOYAGE_MAX = 14        # (336/437)
P2_VARIETY_MIN = 3        # non-degenerate home region (351/437)
P2_SPAWN_BAD = ("arctic", "frozen", "tundra", "taiga", "desert", "arid", "scorched", "cold_")
                          # survivable Serene Seasons home (365/437)

# Cold water is ADVISORY, not a gate: top-10 biome truncation proves false
# negatives (both human keeps show zero cold share), and it is the check most
# exposed to a temperature-noise retune. Shares are recorded; the AI pass ranks
# cold/arctic-capable seeds up (SEA_SPEC ice-fishing class).
P2_PATCHWORK_VARIETY = 13  # above p90 of keepers — spawn region likely fragmented

# Scan JSONs for the live keepers, most likely dir first.
RESULTS_DIRS = [p for p in os.environ.get("P2_RESULTS_DIRS", "").split(":") if p] or [
    os.path.join(ROOT, "seed-test", "hunt-2026-07-05-40k"),
    os.path.join(ROOT, "seed-test", "still-life-scan-results-40k"),
    os.path.join(ROOT, "seed-test", "still-life-scan-results"),
]
LIVE_DIR = os.environ.get("LIVE_DIR", os.path.join(ROOT, "preview-shots", "worldgen-phase-1", "live"))
TILE_PAT = re.compile(r"^s(\d+)_(v\d+)_(-?\d+)\.png$")

GATE_ORDER = ["reach", "harbor", "deep", "border", "islands", "warm", "spawn", "variety"]


def ocean_shares(d):
    """(warm, cold, arctic) ocean percentage shares from top_biomes.

    still_life ocean temps: arctic/cold/temperate/subtropical/tropical, each
    _shallow_ocean/_deep_ocean. Shares are top-10 truncated, so 0 means
    "not in the top 10", not "absent".
    """
    warm = cold = arctic = 0.0
    for name, pct in (d.get("top_biomes") or {}).items():
        n = name.split(":", 1)[-1]
        if "ocean" not in n:
            continue
        if "tropical" in n:  # matches tropical_ and subtropical_
            warm += pct
        if n.startswith("arctic"):
            arctic += pct
            cold += pct
        elif n.startswith("cold"):
            cold += pct
    return round(warm, 1), round(cold, 1), round(arctic, 1)


def land_top3_share(d):
    """Concentration of the top 3 land biomes among non-ocean top_biomes entries.
    Very high -> monoculture (islands all feel the same); very low with high
    variety -> patchwork. Advisory climate-feel proxy, never a gate."""
    land = sorted((pct for name, pct in (d.get("top_biomes") or {}).items()
                   if "ocean" not in name.split(":", 1)[-1]), reverse=True)
    total = sum(land)
    return round(sum(land[:3]) / total, 3) if total else None


def evaluate(d):
    """Return (failed_gates, metrics) for one scan result."""
    m = fs.border_metrics(d)
    warm, cold, arctic = ocean_shares(d)
    spawn = (d.get("spawn_biome") or "").split(":", 1)[-1]
    variety = d.get("biome_variety_1500", 0)

    failed = []
    if not m["sea_reaches_center"]:
        failed.append("reach")
    if m["harbor_frac"] < P2_HARBOR_MIN:
        failed.append("harbor")
    if m["deep_frac"] < P2_DEEP_MIN:
        failed.append("deep")
    if m["natural_border"] < P2_BORDER_MIN:
        failed.append("border")
    if not P2_VOYAGE_MIN <= m["voyage_islands"] <= P2_VOYAGE_MAX:
        failed.append("islands")
    if warm <= 0:
        failed.append("warm")
    if any(t in spawn for t in P2_SPAWN_BAD):
        failed.append("spawn")
    if variety < P2_VARIETY_MIN:
        failed.append("variety")

    metrics = {
        "harbor_frac": round(m["harbor_frac"], 4),
        "deep_frac": round(m["deep_frac"], 3),
        "natural_border": round(m["natural_border"], 3),
        "voyage_islands": m["voyage_islands"],
        "sea_reaches_center": m["sea_reaches_center"],
        "ring_ocean_pct": round(m["ring_ocean_pct"], 1),
        "warm_ocean_share": warm,
        "cold_ocean_share": cold,       # advisory: ice-fishing capacity
        "arctic_ocean_share": arctic,   # advisory: true arctic water
        "spawn_biome": spawn,
        "biome_variety_1500": variety,
        "land_top3_share": land_top3_share(d),          # climate-feel proxy
        "patchwork_flag": variety >= P2_PATCHWORK_VARIETY,
    }
    return failed, metrics


def live_tiles():
    """seed -> (tile filename, score, scorer version) from live/*.png."""
    tiles = {}
    for p in sorted(glob.glob(os.path.join(LIVE_DIR, "*.png"))):
        m = TILE_PAT.match(os.path.basename(p))
        if m:
            tiles[m.group(3)] = (os.path.basename(p), int(m.group(1)), m.group(2))
    return tiles


def find_scan(seed):
    for d in RESULTS_DIRS:
        p = os.path.join(d, f"{seed}.json")
        if os.path.exists(p):
            return p
    return None


def reviews_path():
    return os.path.join(LIVE_DIR, "seed-reviews.json")


def load_reviews():
    p = reviews_path()
    if os.path.exists(p):
        try:
            return json.load(open(p))
        except (ValueError, OSError):
            print(f"warning: could not parse {p}; starting fresh", file=sys.stderr)
    return {}


def save_reviews(reviews):
    p = reviews_path()
    tmp = p + ".tmp"
    with open(tmp, "w") as f:
        json.dump(reviews, f, indent=2)
    os.replace(tmp, p)


def regen_gallery():
    subprocess.run([sys.executable, os.path.join(HERE, "render-gallery.py"), LIVE_DIR],
                   check=True, capture_output=True, text=True)


def run_filter():
    tiles = live_tiles()
    if not tiles:
        sys.exit(f"No scored tiles in {LIVE_DIR} — nothing to gate.")
    reviews = load_reviews()

    gate_kills = {g: 0 for g in GATE_ORDER}
    passed, failed_seeds, missing = [], [], []
    now = int(time.time() * 1000)
    for seed, (tile, score, ver) in sorted(tiles.items(), key=lambda kv: -kv[1][1]):
        scan = find_scan(seed)
        if not scan:
            missing.append(seed)
            continue
        with open(scan) as f:
            d = json.load(f)
        failed, metrics = evaluate(d)
        for g in failed:
            gate_kills[g] += 1
        entry = reviews.get(seed, {})  # preserve any ai_* fields
        entry.update({
            "phase2": "pass" if not failed else "fail",
            "failed_gates": failed,
            "metrics": metrics,
            "phase1_score": score,
            "thresholds_version": THRESHOLDS_VERSION,
            "scorer_version": fs.SCORER_VERSION,
            "ts": now,
        })
        reviews[seed] = entry
        (passed if not failed else failed_seeds).append((score, seed, metrics))

    save_reviews(reviews)
    regen_gallery()

    print(f"Phase 2 ({THRESHOLDS_VERSION}) over {len(tiles)} live tiles: "
          f"{len(passed)} pass, {len(failed_seeds)} fail, {len(missing)} missing scans.")
    print("\nGate kill counts (a seed can fail several):")
    for g in GATE_ORDER:
        print(f"  {g:<8} {gate_kills[g]:>4}")
    if missing:
        print(f"\nNo scan JSON found for {len(missing)} seed(s): {', '.join(missing[:8])}"
              + (" ..." if len(missing) > 8 else ""))

    passed.sort(key=lambda t: (-(t[2]["cold_ocean_share"] > 0), -t[0]))
    print(f"\nShortlist ({len(passed)}), cold-capable first, then phase-1 score:")
    header = f"{'seed':>20} {'p1':>4} {'harbor':>7} {'deep':>5} {'natB':>5} {'isl':>4} {'warm%':>6} {'cold%':>6} {'arct%':>6}  spawn_biome"
    print(header)
    print("-" * len(header))
    for score, seed, m in passed:
        print(f"{seed:>20} {score:>4} {m['harbor_frac']:>7.3f} {m['deep_frac']:>5.2f} "
              f"{m['natural_border']:>5.2f} {m['voyage_islands']:>4} {m['warm_ocean_share']:>6.1f} "
              f"{m['cold_ocean_share']:>6.1f} {m['arctic_ocean_share']:>6.1f}  {m['spawn_biome']}")


def ai_manifest():
    """Print the shortlist as one JSON object per line: seed, tile path, metrics.
    The in-session AI pass walks this, reads each tile, and writes rating
    fragments for --ai-ingest."""
    reviews = load_reviews()
    tiles = live_tiles()
    rows = []
    for seed, r in reviews.items():
        if r.get("phase2") != "pass" or seed not in tiles:
            continue
        rows.append({"seed": seed, "tile": os.path.join(LIVE_DIR, tiles[seed][0]),
                     "phase1_score": r.get("phase1_score"), "metrics": r.get("metrics", {})})
    rows.sort(key=lambda r: (-(r["metrics"].get("cold_ocean_share", 0) > 0),
                             -(r["phase1_score"] or 0)))
    for row in rows:
        print(json.dumps(row))
    print(f"# {len(rows)} shortlisted seeds", file=sys.stderr)


def ai_ingest(path):
    """Merge AI rating fragments into seed-reviews.json.

    Fragment file: {"<seed>": {"ai_rating": 87, "pros": [...], "cons": [...],
                               "ai_notes": "...", "bluemap": true}, ...}
    Only ai_* / pros / cons / bluemap keys are accepted; phase2 gate fields
    stay machine-owned by run_filter().
    """
    allowed = {"ai_rating", "pros", "cons", "ai_notes", "bluemap", "climate_star"}
    with open(path) as f:
        frags = json.load(f)
    reviews = load_reviews()
    merged = 0
    for seed, frag in frags.items():
        seed = str(seed)
        if seed not in reviews:
            print(f"skip {seed}: not in seed-reviews.json (run the filter first)", file=sys.stderr)
            continue
        reviews[seed].update({k: v for k, v in frag.items() if k in allowed})
        reviews[seed]["ai_ts"] = int(time.time() * 1000)
        merged += 1
    save_reviews(reviews)
    regen_gallery()
    print(f"Merged AI reviews for {merged}/{len(frags)} seed(s) into {reviews_path()}")


def main():
    ap = argparse.ArgumentParser(description="Vision-based phase-2 gate + AI review store for live keepers.")
    ap.add_argument("--ai-manifest", action="store_true", help="print the pass shortlist for the AI batch review")
    ap.add_argument("--ai-ingest", metavar="JSON", help="merge AI rating fragments into seed-reviews.json")
    args = ap.parse_args()
    if args.ai_manifest:
        ai_manifest()
    elif args.ai_ingest:
        ai_ingest(args.ai_ingest)
    else:
        run_filter()


if __name__ == "__main__":
    main()
