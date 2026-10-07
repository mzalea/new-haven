"""Pull the fixed-shape trees (not Dynamic Trees) out of a world, in the same form treeshapes.py writes.

usage: statictrees.py <out shapes.json> [--region DIR] [--chunks 60] [--stages 6] [--min-trees 8]

A fixed-shape tree is a connected run of log and wood blocks of one wood with leaves on it. Trees are
grouped by wood and by the leaves they carry (an oak log under birch leaves is its own kind). Only
chunks nobody has played in are sampled, and a tree must carry leaves and stand on natural ground, so
builds and village timber are left out. Read-only. NH_WORKERS caps the pool (default 3).
"""
import argparse
import json
import os
from collections import Counter, defaultdict, deque
from multiprocessing import Pool

import numpy as np

import paths
import treeshapes
from treeshapes import N6, block, box_ids, diorama, stats, use_region

N26 = [(dx, dy, dz) for dx in (-1, 0, 1) for dy in (-1, 0, 1) for dz in (-1, 0, 1) if (dx, dy, dz) != (0, 0, 0)]
GROUND_NO = ('planks', 'brick', 'cobble', 'glass', 'wool', 'concrete', 'terracotta', 'slab', 'stairs', 'fence', 'air', 'water', 'leaves')


def wood_of(name):
    """'minecraft:jungle' for jungle_log and jungle_wood; None for anything that is not tree wood."""
    ns, path = name.split(':')
    if ns == 'dynamictrees' or path.startswith('stripped_'): return None
    for suffix in ('_log', '_wood'):
        if path.endswith(suffix): return ns + ':' + path[:-len(suffix)]
    return None


def extract(job):
    cx, cz, wood = job
    secs = treeshapes.load_chunk(cx, cz)
    if not secs: return []
    starts = []
    for sy, (pal, idx) in secs.items():
        if idx is None: continue
        for j, e in enumerate(pal):
            if wood_of(e['Name']) != wood: continue
            for w in np.nonzero(idx == j)[0]:
                w = int(w); starts.append((cx * 16 + (w & 15), sy * 16 + (w >> 8), cz * 16 + ((w >> 4) & 15)))
    seen, out = set(), []
    for s in starts:
        if s in seen: continue
        comp, q = [], deque([s]); seen.add(s)
        while q and len(comp) < 4000:
            p = q.popleft()
            b = block(*p)
            if b is None or wood_of(b['Name']) != wood: continue
            comp.append((p, b['Name']))
            for d in N26:
                n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
                if n not in seen: seen.add(n); q.append(n)
        if len(comp) >= 4000: continue                       # one log under leaves is a bush, and counts
        low = min(p[1] for p, _ in comp)
        feet = [p for p, _ in comp if p[1] == low]
        mx, mz = np.mean([p[0] for p in feet]), np.mean([p[2] for p in feet])
        x, _, z = min(feet, key=lambda p: (p[0] - mx) ** 2 + (p[2] - mz) ** 2)
        if (x >> 4, z >> 4) != (cx, cz): continue            # the neighbouring chunk's job owns this tree
        y = low - 1
        ground = block(x, y, z)
        if ground is None or any(w in ground['Name'] for w in GROUND_NO): continue
        # leaves: same rule as the Dynamic Trees extractor, a leaf belongs to the wood that reaches it first
        cset = {p for p, _ in comp}
        pad = 7
        x0, x1 = min(p[0] for p in cset) - pad, max(p[0] for p in cset) + pad
        y0, y1 = low - 2, max(p[1] for p in cset) + pad
        z0, z1 = min(p[2] for p in cset) - pad, max(p[2] for p in cset) + pad
        ids = box_ids(x0, x1, y0, y1, z0, z1)
        names = np.array(treeshapes._names + [''])[ids]
        base = np.char.partition(names, '|')[..., 0]
        is_leaf = np.char.endswith(base, '_leaves')
        woody = np.zeros(ids.shape, bool)
        for suffix in ('_branch', '_log', '_wood'): woody |= np.char.endswith(base, suffix)
        owner = np.zeros(ids.shape, np.int8); q = deque()
        for yy, zz, xx in zip(*np.nonzero(woody)):
            owner[yy, zz, xx] = 1 if (int(xx) + x0, int(yy) + y0, int(zz) + z0) in cset else 2
            q.append((int(yy), int(zz), int(xx), 0))
        leaves = []
        Y, Z, X = ids.shape
        while q:
            yy, zz, xx, depth = q.popleft()
            if depth >= 6: continue
            for d in N6:
                ny, nz, nx = yy + d[1], zz + d[2], xx + d[0]
                if not (0 <= ny < Y and 0 <= nz < Z and 0 <= nx < X) or owner[ny, nz, nx] or not is_leaf[ny, nz, nx]: continue
                owner[ny, nz, nx] = owner[yy, zz, xx]
                if owner[ny, nz, nx] == 1: leaves.append(((nx + x0, ny + y0, nz + z0), str(base[ny, nz, nx])))
                q.append((ny, nz, nx, depth + 1))
        if len(leaves) < 6: continue
        share = Counter(n for _, n in leaves)
        top_leaf = share.most_common(1)[0][0]
        leaves = [(p, n) for p, n in leaves if share[n] >= 0.15 * len(leaves)]
        ys = [p[1] - y for p in cset] + [p[1] - y for p, _ in leaves]
        xs = [p[0] - x for p in cset] + [p[0] - x for p, _ in leaves]
        zs = [p[2] - z for p in cset] + [p[2] - z for p, _ in leaves]
        leaf_wood = top_leaf.split(':')[0] + ':' + top_leaf.split(':')[1][:-len('_leaves')]
        kind = wood.split(':')[1] + ('' if leaf_wood.split(':')[1] in (wood.split(':')[1], 'flowering_' + wood.split(':')[1]) else '_with_' + top_leaf.split(':')[1])
        out.append(dict(species='static:' + kind, x=x, y=y, z=z, soil=ground['Name'], base=int(8 * round(len(feet) ** 0.5)),
                        height=max(ys), width=max(max(xs) - min(xs), max(zs) - min(zs)) + 1, logs=float(len(comp)),
                        branches=[(p[0] - x, p[1] - y, p[2] - z, 8, n) for p, n in comp],
                        leaves=[(p[0] - x, p[1] - y, p[2] - z, n) for p, n in leaves]))
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out')
    ap.add_argument('--region', default=paths.WORLD + '/region')
    ap.add_argument('--chunks', type=int, default=60, help='chunks sampled per wood')
    ap.add_argument('--stages', type=int, default=6)
    ap.add_argument('--min-trees', type=int, default=8, help='kinds with fewer sampled trees are left out')
    a = ap.parse_args()
    t = np.load(treeshapes.tree_list(a.region, os.path.dirname(os.path.abspath(a.out))))
    names, rows, which = t['blk_names'], t['blk_chunks'], t['blk']
    unplayed = {(int(c[0]), int(c[1])) for c in t['chunks'] if c[3] == 1 and c[2] == 0}
    rng = np.random.default_rng(11)
    jobs, totals = [], Counter()
    woods = defaultdict(list)
    for i, n in enumerate(names):
        w = wood_of(str(n))
        if w: woods[w].append(i)
    for w, ids in sorted(woods.items()):
        m = np.isin(which, ids)
        totals[w] = int(rows[m, 2].sum())
        cand = sorted({(int(r[0]), int(r[1])) for r in rows[m] if r[2] >= 3} & unplayed)
        if totals[w] < 500 or not cand: continue
        for k in rng.choice(len(cand), min(a.chunks, len(cand)), replace=False):
            jobs.append((cand[k][0], cand[k][1], w))
    jobs.sort(key=lambda j: (j[0] >> 5, j[1] >> 5, j[0], j[1]))
    use_region(a.region)
    with Pool(int(os.environ.get('NH_WORKERS', 3)), initializer=use_region, initargs=(a.region,)) as p:
        found = [m for part in p.imap(extract, jobs, chunksize=4) for m in part]
    by = defaultdict(list)
    for m in found: by[m['species']].append(m)
    out = {}
    for s, trees in sorted(by.items()):
        if len(trees) < a.min_trees: continue
        trees.sort(key=lambda m: (m['logs'], len(m['leaves']), m['x'], m['z']))
        keep = np.unique(np.linspace(0, len(trees) - 1, min(a.stages, len(trees))).round().astype(int))
        picked = [trees[i] for i in keep]
        for m in {id(picked[0]): picked[0], id(picked[-1]): picked[-1]}.values():
            m['terrain'] = diorama(m)
        wood = [w for w in totals if w.split(':')[1] == s.split(':')[1].split('_with_')[0]]
        per_tree = float(np.median([m['logs'] for m in trees]))
        out[s] = dict(sampled=len(trees), stats=stats(trees), trees=picked, biomes=[],
                      world=int(totals[wood[0]] / max(per_tree, 1)) if wood else 0)       # rough: wood blocks / typical tree
        print('%-40s sampled %3d  heights %s' % (s, len(trees), [m['height'] for m in picked]))
    json.dump(dict(species=out, terrain_names=treeshapes._names, source=dict(region=os.path.abspath(a.region), pack=paths.PACK_SRC,
                   trees=sum(len(v) for v in by.values()), bare_roots=0)), open(a.out, 'w'), separators=(',', ':'))
    print('wrote', a.out, '%.1f MB' % (os.path.getsize(a.out) / 1e6))


if __name__ == '__main__':
    main()
