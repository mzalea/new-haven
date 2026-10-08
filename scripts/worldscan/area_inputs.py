"""The planner's inputs for any set of chunks, read from a world copy: the area with its Dynamic Trees roots, the old
trees' heights, and the fixed-shape trees standing there.

usage: area_inputs.py <chunks.json> <out prefix> [--region DIR] [--trees trees.npz] [--biomes biomes.npz]

chunks.json  [[cx, cz], ...] or {"area": [[cx, cz], ...]}.
Writes <prefix>.json ({area, roots, regions, tree_chunks: the chunks holding any wood or leaf block}), <prefix>-old-heights.json (each root with height and width; 0 for a bare
root) and <prefix>-static.json (statictrees.extract over every wood in the area), the files replant.py takes.
Read-only. NH_WORKERS caps the pool (default 3).
"""
import argparse
import json
import os
from multiprocessing import Pool

import numpy as np

import paths
import statictrees
import treeshapes


def measure(root):
    t = treeshapes.extract((root['x'], root['y'], root['z'], root['species']))
    return dict(root, height=t['height'] if t else 0, width=t['width'] if t else 0)


def statics(job):
    return statictrees.extract(job)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('chunks'); ap.add_argument('prefix')
    ap.add_argument('--region', default=paths.WORLD + '/region'); ap.add_argument('--trees', default=paths.WORLD + '/trees.npz')
    a = ap.parse_args()
    raw = json.load(open(a.chunks)); area = sorted({tuple(c) for c in (raw['area'] if isinstance(raw, dict) else raw)})
    chunks = set(area)
    t = np.load(a.trees)
    inside = np.array([((int(x) >> 4), (int(z) >> 4)) in chunks for x, z in zip(t['x'], t['z'])])
    sp, tr, bi = t['species_names'], t['trunk_names'], t['biome_names']
    roots = [dict(x=int(t['x'][i]), y=int(t['y'][i]), z=int(t['z'][i]), trunk=str(tr[t['trunk'][i]]), species=str(sp[t['species'][i]]),
                  biome=str(bi[t['biome'][i]])) for i in np.nonzero(inside)[0]]
    regions = sorted({'r.%d.%d.mca' % (cx >> 5, cz >> 5) for cx, cz in area})
    tree_chunks = sorted({(int(r[0]), int(r[1])) for r in t['blk_chunks'] if (int(r[0]), int(r[1])) in chunks})   # any wood or leaf block at all
    json.dump(dict(area=[list(c) for c in area], roots=roots, regions=regions, tree_chunks=[list(c) for c in tree_chunks]), open(a.prefix + '.json', 'w'))
    print('area %d chunks in %d regions, %d roots' % (len(area), len(regions), len(roots)), flush=True)
    order = sorted(roots, key=lambda q: (q['x'] >> 9, q['z'] >> 9, q['x'] >> 4, q['z'] >> 4))
    names = t['blk_names']; rows = t['blk_chunks']; which = t['blk']
    woods = {statictrees.wood_of(str(n)) for n in names} - {None}
    jobs = sorted({(int(r[0]), int(r[1]), statictrees.wood_of(str(names[w]))) for r, w in zip(rows, which)
                   if (int(r[0]), int(r[1])) in chunks and statictrees.wood_of(str(names[w])) in woods},
                  key=lambda j: (j[0] >> 5, j[1] >> 5, j[0], j[1]))
    treeshapes.use_region(a.region)
    with Pool(int(os.environ.get('NH_WORKERS', 3)), initializer=treeshapes.use_region, initargs=(a.region,)) as p:
        heights = list(p.imap(measure, order, chunksize=32))
        static = [m for part in p.imap(statics, jobs, chunksize=4) for m in part]
    json.dump(heights, open(a.prefix + '-old-heights.json', 'w'))
    json.dump(static, open(a.prefix + '-static.json', 'w'), separators=(',', ':'))
    print('standing %d, bare %d; fixed-shape trees %d' % (sum(1 for h in heights if h['height'] > 0), sum(1 for h in heights if h['height'] == 0), len(static)))


if __name__ == '__main__':
    main()
