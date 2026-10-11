"""Which replant rule each chunk falls under (#351 owner rules; runbook, "The rules"), from the claims and the chunks' play time.

usage: zones.py <claims dir> <trees.npz> <out.json> [--ring 2] [--hour-ticks 72000]

claims dir  Open Parties and Claims' player-claims folder (world/data/openpartiesandclaims/player-claims).
trees.npz   treemap.py scan of the same world; `chunks` holds (cx, cz, InhabitedTime, full) per chunk. The hour of
            play is the chunk's own InhabitedTime, never the per-tree `inhabited` array (different length and order).

Zones, first match wins:
- claim   a claimed overworld chunk: every tree comes back as the same kind on the same spot
- ring    within --ring chunks of a claim (Chebyshev): the same as a claim
- played  an hour or more of play (InhabitedTime >= --hour-ticks): standing trees replaced one for one, bare roots
          (spots players chopped) stay bare
- wild    everything else (not listed): the biome table and regrowth

out.json: {"claim": [[cx, cz], ...], "ring": [...], "played": [...], "counts": {...}, "source": {...}}
"""
import argparse
import glob
import gzip
import json
import os

import numpy as np

from region import parse_nbt


def claimed_chunks(folder):
    out = set()
    for f in sorted(glob.glob(os.path.join(folder, '*.nbt'))):
        raw = open(f, 'rb').read()
        try:
            raw = gzip.decompress(raw)
        except OSError:                                    # some files are stored uncompressed
            pass
        d = parse_nbt(raw)
        for claim in ((d.get('dimensions') or {}).get('minecraft:overworld') or {}).get('claims') or []:
            out.update((p['x'], p['z']) for p in claim.get('positions') or [])
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('claims'); ap.add_argument('trees'); ap.add_argument('out')
    ap.add_argument('--ring', type=int, default=2); ap.add_argument('--hour-ticks', type=int, default=72000)
    a = ap.parse_args()
    claim = claimed_chunks(a.claims)
    if not claim: raise SystemExit('no claimed chunks found in %s' % a.claims)
    ring = {(x + dx, z + dz) for x, z in claim for dx in range(-a.ring, a.ring + 1) for dz in range(-a.ring, a.ring + 1)} - claim
    chunks = np.load(a.trees)['chunks']
    played = {(int(cx), int(cz)) for cx, cz, t, _ in chunks if t >= a.hour_ticks} - claim - ring
    counts = dict(claim=len(claim), ring=len(ring), played=len(played))
    json.dump(dict(claim=sorted(claim), ring=sorted(ring), played=sorted(played), counts=counts,
                   source=dict(claims=os.path.abspath(a.claims), trees=os.path.abspath(a.trees), ring=a.ring, hour_ticks=a.hour_ticks)),
              open(a.out, 'w'))
    print('zones: %s -> %s' % (counts, a.out))


if __name__ == '__main__':
    main()
