#!/usr/bin/env python3
"""Incremental board miner for the overnight curator loop.

Walks every candidate scan (cand/*.json.gz + archive-*/cand/*.json.gz) under
the finalists/climate-424 dir, computes per-candidate curation metrics, and
appends new rows to curator-board.jsonl (keyed by relative path; already-mined
scans are skipped, so runs are cheap and resumable).

Metrics per candidate:
  cov        true biome coverage: surface grid legend ∪ underground_biomes
             ∪ fine_biomes, intersected with possible_biomes (109)
  fine       whether the scan has fine_biomes (pre-fine-pass scans UNDERCOUNT
             alpine coverage by up to ~6 — treat their cov as a floor)
  cozy/dry/jungle  family share of land within HEART_RADIUS of spawn center
  sig        4x4 sector layout signature, dominant land family per sector:
             J jungle/tropical, D dry, M mediterranean, T temperate,
             B boreal/taiga, A arctic/tundra, . mostly water
  snowish    wintry share of all land (rough feel proxy, not the score term)

Usage: curator-mine.py [--base DIR] [--top N]
Prints the board head (highest cov first, then diversity notes) after mining.
"""
import argparse
import collections
import glob
import gzip
import json
import os
import sys

DEFAULT_BASE = os.path.expanduser(
    "~/worktrees/feat/climate-tuner/archive/preview-shots/worldgen-phase-1/finalists/climate-424")
HEART_RADIUS = 3500
SECTORS = 4

COZY = ("mediterranean", "temperate", "old_growth_temperate", "warm_temperate")
DRY = ("savanna", "xeric", "arid", "semiarid", "desert")
JUNGLE = ("tropical", "monsoon", "humid", "rainforest")
BOREAL = ("taiga", "boreal", "larch")
ARCTIC = ("arctic", "tundra", "snowy", "frozen", "alpine")
NOT_LAND = ("ocean", "caves", "tunnels", "grotto", "cavern", "dripstone",
            "deep_dark", "river")


def is_land(biome_id):
    return not any(t in biome_id for t in NOT_LAND)


def family(biome_id):
    # order matters: arctic before boreal ("snowy_boreal..."), jungle before dry
    # ("tropical_dry_forest" reads jungle), cozy last so warm_temperate wins over
    # nothing else
    if any(t in biome_id for t in ARCTIC):
        return "A"
    if any(t in biome_id for t in BOREAL):
        return "B"
    if any(t in biome_id for t in JUNGLE):
        return "J"
    if any(t in biome_id for t in COZY):
        return "M" if "mediterranean" in biome_id else "T"
    if any(t in biome_id for t in DRY):
        return "D"
    return "T"


def mine_one(path):
    d = json.load(gzip.open(path) if path.endswith(".gz") else open(path))
    bg = d.get("biome_grid")
    if not bg:
        return None
    side, leg, rows, res = bg["side"], bg["legend"], bg["rows"], d["resolution"]

    present = set(leg[c] for r in rows for c in set(r))
    present |= set(d.get("underground_biomes") or [])
    fine = d.get("fine_biomes")
    present |= set(fine or [])
    poss = set(d["possible_biomes"])
    cov = len(present & poss)
    missing = sorted(poss - present)

    n2, rad = side // 2, HEART_RADIUS // res
    heart = collections.Counter()
    for dj in range(-rad, rad + 1):
        for di in range(-rad, rad + 1):
            if di * di + dj * dj > rad * rad:
                continue
            heart[leg[rows[n2 + dj][n2 + di]]] += 1
    hland = {k: v for k, v in heart.items() if is_land(k)}
    htot = sum(hland.values()) or 1

    def share(terms):
        return round(sum(v for k, v in hland.items()
                         if any(t in k for t in terms)) / htot, 2)

    cell = side // SECTORS
    sig = []
    land_all = collections.Counter()
    for sj in range(SECTORS):
        for si in range(SECTORS):
            cnt = collections.Counter()
            for r in range(sj * cell, (sj + 1) * cell):
                row = rows[r]
                for c in range(si * cell, (si + 1) * cell):
                    cnt[leg[row[c]]] += 1
            land = collections.Counter()
            for k, v in cnt.items():
                if is_land(k):
                    land[family(k)] += v
                    land_all[k] += v
            tot = sum(cnt.values())
            lt = sum(land.values())
            sig.append(land.most_common(1)[0][0] if lt > tot * 0.12 else ".")
    ltot = sum(land_all.values()) or 1
    snowish = round(sum(v for k, v in land_all.items()
                        if any(t in k for t in ARCTIC)) / ltot, 3)

    return {
        "cov": cov, "fine": fine is not None, "missing": missing,
        "cozy": share(COZY), "dry": share(DRY), "jungle": share(JUNGLE),
        "sig": "".join(sig), "snowish": snowish,
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=DEFAULT_BASE)
    ap.add_argument("--top", type=int, default=20)
    args = ap.parse_args()

    board_path = os.path.join(args.base, "curator-board.jsonl")
    board = {}
    if os.path.exists(board_path):
        with open(board_path) as f:
            for line in f:
                row = json.loads(line)
                if "scan" not in row:  # skip curator tick-summary rows
                    continue
                board[row["scan"]] = row

    files = sorted(glob.glob(os.path.join(args.base, "cand/iter-*.json.gz")))
    files += sorted(glob.glob(os.path.join(args.base, "archive-*/cand/iter-*.json.gz")))
    new = 0
    with open(board_path, "a") as out:
        for f in files:
            rel = os.path.relpath(f, args.base)
            if rel in board:
                continue
            try:
                row = mine_one(f)
            except Exception as e:
                print(f"skip {rel}: {e}", file=sys.stderr)
                continue
            if row is None:
                continue
            row["scan"] = rel
            row["png"] = rel.replace(".json.gz", ".png")
            board[rel] = row
            out.write(json.dumps(row) + "\n")
            new += 1

    rows = sorted(board.values(), key=lambda r: (-r["cov"], -r["cozy"]))
    print(f"mined {new} new scans, board {len(board)} total\n")
    print(f"{'scan':44} {'cov':>4} {'fine':>4} {'cozy':>5} {'dry':>4} "
          f"{'jngl':>4} {'snow':>5}  sig")
    for r in rows[:args.top]:
        print(f"{r['scan']:44} {r['cov']:4} {str(r['fine']):>4} "
              f"{r['cozy']:5.2f} {r['dry']:4.2f} {r['jungle']:4.2f} "
              f"{r['snowish']:5.3f}  {r['sig']}")
    sigs = collections.Counter(r["sig"] for r in rows if r["cov"] >= 105)
    print(f"\ndistinct layout signatures at cov>=105: {len(sigs)}")
    for s, c in sigs.most_common(12):
        print(f"  {s}  x{c}")


if __name__ == "__main__":
    main()
