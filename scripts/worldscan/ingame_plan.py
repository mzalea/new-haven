"""Pick the regions and sample trees for ingame-test.sh.

usage: ingame_plan.py <resolved.npz> <out.json> [--regions 8] [--per-species 6]

Greedy cover: keeps adding the region that holds the most species not yet
covered (a species is covered once a region has --per-species of its trees).
Samples prefer trees in chunks nobody has played in, so the scratch copy never
fells a tree near somebody's build even though it is only a copy.
"""
import argparse
import json
from collections import defaultdict

import numpy as np

ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
ap.add_argument('resolved'); ap.add_argument('out')
ap.add_argument('--regions', type=int, default=8)
ap.add_argument('--per-species', type=int, default=6)
ap.add_argument('--spacing', type=int, default=40, help='min blocks between samples; a felled tree takes its neighbours with it')
a = ap.parse_args()

r = np.load(a.resolved)
live = r['after_log'] != '(no trunk)'
x, y, z = r['x'][live], r['y'][live], r['z'][live]
sp, log, how, inh = r['after_species'][live], r['after_log'][live], r['after_how'][live], r['inhabited'][live]
changed = (r['before_log'][live] != log)
rx, rz = x >> 9, z >> 9

by_region = defaultdict(lambda: defaultdict(list))
order = np.lexsort((inh, ~changed))          # changed drops first, then least visited
for i in order:
    by_region[(int(rx[i]), int(rz[i]))][str(sp[i])].append(int(i))

want = set(np.unique(sp).tolist())
regions, samples = [], []
while want and len(regions) < a.regions:
    best = max(by_region, key=lambda k: sum(1 for s in want if len(by_region[k].get(s, ())) >= a.per_species))
    got = [s for s in want if len(by_region[best].get(s, ())) >= a.per_species]
    if not got:
        best = max(by_region, key=lambda k: sum(1 for s in want if by_region[k].get(s)))
        got = [s for s in want if by_region[best].get(s)]
        if not got: break
    regions.append(best)
    for s in got:
        picked = 0
        for i in by_region[best][s]:
            if any(abs(int(x[i]) - p['x']) < a.spacing and abs(int(z[i]) - p['z']) < a.spacing for p in samples): continue
            samples.append(dict(x=int(x[i]), y=int(y[i]), z=int(z[i]), species=s, log=str(log[i]), how=str(how[i])))
            picked += 1
            if picked == a.per_species: break
        if picked: want.discard(s)
    del by_region[best]

json.dump(dict(regions=['r.%d.%d.mca' % k for k in regions], samples=samples, uncovered=sorted(want)),
          open(a.out, 'w'), indent=1)
print(len(regions), 'regions,', len(samples), 'sample trees; species not covered:', sorted(want) or 'none')
