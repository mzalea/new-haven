"""How dense are the forests, chunk by chunk? Reads trees.npz (treemap.py) and prints leaf, wood and
branch blocks per chunk for each kind of forest, so a new forest can be held to an existing one.

usage: density.py <trees.npz> [out.json] [--min-leaves 100]

A chunk belongs to the forest kind whose leaves it has most of. "wood" is logs, wood blocks and
Dynamic Trees branches together (what a client has to draw besides leaves).
"""
import argparse
import json
from collections import defaultdict

import numpy as np

PCT = (50, 75, 90, 95, 99)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('trees'); ap.add_argument('out', nargs='?')
    ap.add_argument('--min-leaves', type=int, default=100, help='a chunk with fewer leaf blocks is not forest')
    a = ap.parse_args()
    t = np.load(a.trees)
    names, rows, which = t['blk_names'], t['blk_chunks'], t['blk']
    key = rows[:, 0].astype(np.int64) * (1 << 32) + (rows[:, 1].astype(np.int64) & 0xffffffff)
    chunks, inv = np.unique(key, return_inverse=True)
    is_leaf = np.char.endswith(names, '_leaves')
    is_dt = np.char.startswith(names, 'dynamictrees:')
    leaves = np.bincount(inv, weights=rows[:, 2] * is_leaf[which], minlength=len(chunks))
    wood = np.bincount(inv, weights=rows[:, 2] * ~is_leaf[which], minlength=len(chunks))
    # kind of forest: the leaf type with the most blocks in the chunk
    kind_names = sorted({str(n) for n in names[is_leaf]})
    per_kind = np.zeros((len(kind_names), len(chunks)))
    for i, n in enumerate(kind_names):
        m = names[which] == n
        per_kind[i] = np.bincount(inv[m], weights=rows[m, 2], minlength=len(chunks))
    top = per_kind.argmax(0)
    forest = leaves >= a.min_leaves
    groups = defaultdict(list)
    for i, n in enumerate(kind_names):
        m = forest & (top == i)
        if m.sum() >= 200: groups[n] = m
    groups['ALL Dynamic Trees forest'] = forest & np.isin(top, [i for i, n in enumerate(kind_names) if n.startswith('dynamictrees:')])
    groups['ALL fixed-shape forest'] = forest & np.isin(top, [i for i, n in enumerate(kind_names) if not n.startswith('dynamictrees:')])
    out = {}
    print('%-40s %8s | leaves per chunk %s | wood per chunk %s' % ('forest (by dominant leaf)', 'chunks',
          ' '.join('p%-4d' % p for p in PCT), ' '.join('p%-4d' % p for p in PCT)))
    for n, m in sorted(groups.items(), key=lambda kv: -kv[1].sum()):
        lp = np.percentile(leaves[m], PCT).round().astype(int).tolist()
        wp = np.percentile(wood[m], PCT).round().astype(int).tolist()
        out[n] = dict(chunks=int(m.sum()), leaves=dict(zip(map(str, PCT), lp)), wood=dict(zip(map(str, PCT), wp)),
                      leaves_mean=float(leaves[m].mean()), wood_mean=float(wood[m].mean()))
        print('%-40s %8d | %s | %s' % (n, m.sum(), ' '.join('%-5d' % v for v in lp), ' '.join('%-5d' % v for v in wp)))
    if a.out: json.dump(out, open(a.out, 'w'), indent=1)


if __name__ == '__main__':
    main()
