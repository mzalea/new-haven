"""Read-only: one row per Dynamic Trees tree in a world, plus per-chunk visit time.

usage: treemap.py <region_dir> <out.npz> [max_regions]   (NH_WORKERS caps the pool)

Also writes per-chunk counts of every tree block (logs, wood, leaves, Dynamic
Trees branches), so fixed-shape trees count as log sources and forest density
can be compared chunk by chunk.

A tree is one dynamictrees:rooty_* block. Species comes from the root's block
entity when it has one; otherwise it is left empty and resolved later from the
trunk block and biome (coverage.py), the way Dynamic Trees does at chop time.
"""
import glob
import os
import sys
from collections import Counter
from multiprocessing import Pool

import numpy as np

from region import iter_chunks, section_biomes, section_blocks

# counted per chunk: what trees are made of, Dynamic Trees or fixed-shape
TREE_BLOCKS = ('_log', '_wood', '_leaves', '_branch')


def block_at(secs, x, y, z):
    s = secs.get(y >> 4)
    if not s: return '?'
    names, idx = s
    return names[0] if idx is None else names[int(idx[((y & 15) << 8) | (z << 4) | x])]


def biome_at(bios, x, y, z):
    s = bios.get(y >> 4)
    if not s: return '?'
    pal, idx = s
    return pal[0] if idx is None else pal[int(idx[((y & 15) >> 2) * 16 + (z >> 2) * 4 + (x >> 2)])]


def do_region(path):
    trees, chunks, logs, problems = [], [], [], Counter()
    try:
        it = list(iter_chunks(path))
    except OSError as e:
        return trees, chunks, logs, Counter({'unreadable region: %s' % e: 1})
    for c, err in it:
        if c is None:
            problems[err.split(':')[0]] += 1
            continue
        full = c.get('Status') == 'minecraft:full'
        cx, cz, inhabited = c['xPos'], c['zPos'], c.get('InhabitedTime', 0)
        chunks.append((cx, cz, inhabited, 1 if full else 0))
        if not full: continue
        secs, bios = {}, {}
        for sec in c.get('sections', []):
            names, idx = section_blocks(sec)
            if names: secs[sec['Y']] = (names, idx)
            bios[sec['Y']] = section_biomes(sec)
        species = {(be.get('x'), be.get('y'), be.get('z')): be.get('species')
                   for be in c.get('block_entities', []) if be.get('id') == 'dynamictrees:tile_entity_species'}
        placed = Counter()
        for names, idx in secs.values():
            if idx is None: continue
            for j, n in enumerate(names):
                if n.endswith(TREE_BLOCKS): placed[n] += int(np.count_nonzero(idx == j))
        logs.extend((cx, cz, n, k) for n, k in placed.items() if k)
        for sy, (names, idx) in secs.items():
            roots = [j for j, n in enumerate(names) if n.startswith('dynamictrees:rooty_')]
            if not roots or idx is None: continue
            for j in roots:
                for w in np.nonzero(idx == j)[0]:
                    w = int(w); x = w & 15; z = (w >> 4) & 15; y = sy * 16 + (w >> 8)
                    wx, wz = cx * 16 + x, cz * 16 + z
                    trees.append((wx, y, wz, species.get((wx, y, wz)) or '',
                                  block_at(secs, x, y + 1, z), biome_at(bios, x, y + 1, z), names[j], inhabited))
    return trees, chunks, logs, problems


def table(values):
    names = sorted(set(values))
    ix = {n: i for i, n in enumerate(names)}
    return np.array(names), np.array([ix[v] for v in values], dtype=np.int32)


if __name__ == '__main__':
    if len(sys.argv) < 3: sys.exit(__doc__)
    files = sorted(glob.glob(os.path.join(sys.argv[1], 'r.*.mca')))
    if len(sys.argv) > 3: files = files[:int(sys.argv[3])]
    if not files: sys.exit('no region files in ' + sys.argv[1])
    trees, chunks, logs, problems = [], [], [], Counter()
    with Pool(int(os.environ.get('NH_WORKERS', min(16, os.cpu_count())))) as p:
        for t, c, lg, pr in p.imap_unordered(do_region, files, chunksize=4):
            trees.extend(t); chunks.extend(c); logs.extend(lg); problems.update(pr)
    out = dict(chunks=np.array(chunks, dtype=np.int64),
               x=np.array([t[0] for t in trees], dtype=np.int32),
               y=np.array([t[1] for t in trees], dtype=np.int32),
               z=np.array([t[2] for t in trees], dtype=np.int32),
               inhabited=np.array([t[7] for t in trees], dtype=np.int64))
    for k, col in (('species', 3), ('trunk', 4), ('biome', 5), ('soil', 6)):
        out[k + '_names'], out[k] = table([t[col] for t in trees])
    # blk_*: every tree block type per chunk; log_*: the placed-log subset coverage.py reads
    out['blk_names'], out['blk'] = table([l[2] for l in logs])
    out['blk_chunks'] = np.array([(l[0], l[1], l[3]) for l in logs], dtype=np.int32).reshape(-1, 3)
    only_logs = [l for l in logs if l[2].endswith('_log')]
    out['log_names'], out['log'] = table([l[2] for l in only_logs])
    out['log_chunks'] = np.array([(l[0], l[1], l[3]) for l in only_logs], dtype=np.int32).reshape(-1, 3)
    np.savez_compressed(sys.argv[2], **out)
    print('regions', len(files), 'chunks', len(chunks), 'trees', len(trees))
    if problems: print('unreadable chunks:', dict(problems))
