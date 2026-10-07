"""Measure a replanted set of wild patches on the scratch server: save, copy the regions, re-scan, and count trees, bare
roots, heights, species, leaves and wood per chunk, whole and per patch. Scratch only.

usage: mix_measure.py <tag> [--area wild.json] [--planted wild-<tag>-planted.json] [--old wild-old-heights.json]
Writes ~/.cache/nh-tree-shapes/world-after-<tag>.json and keeps the regions in run/wild-regions-<tag>-saved/.
"""
import argparse
import json
import os
import shutil
import subprocess
import sys
import time
from collections import Counter

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import treeshapes
from garden import Rcon

A = os.path.expanduser('~/.cache/nh-tree-shapes/'); B = os.path.expanduser('~/backups/new-haven-prod/full-region-2026-09-29')
REGS = 'r.-19.-3 r.-35.12 r.-37.2 r.-31.-20 r.-32.9 r.-49.-21 r.-27.12 r.-27.9 r.-43.10 r.-48.-3 r.-28.10 r.-30.-18 r.-34.7 r.-28.8 r.-18.-7'.split()


def per_chunk(npz, chunks):
    t = np.load(npz); bn = [str(s) for s in t['blk_names']]
    leaves = Counter(); wood = Counter()
    for (a, b, n), k in zip(t['blk_chunks'], t['blk']):
        c = (int(a), int(b))
        if c not in chunks: continue
        name = bn[k]
        if name.endswith('_leaves'): leaves[c] += int(n)
        elif name.endswith(('_log', '_wood', '_branch')): wood[c] += int(n)
    return leaves, wood


def pct(cnt, chunks):
    v = sorted(cnt.get(c, 0) for c in chunks); return dict(median=v[len(v) // 2], p95=v[int(.95 * len(v))], mean=round(sum(v) / len(v), 1), total=sum(v))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('tag'); ap.add_argument('--area', default=A + 'wild.json'); ap.add_argument('--planted'); ap.add_argument('--old', default=A + 'wild-old-heights.json')
    ap.add_argument('--port', type=int, default=25696); ap.add_argument('--password', default='treestest')
    ap.add_argument('--from', dest='from_dir', help='measure this saved region set instead of saving and copying the live world')
    a = ap.parse_args()
    planted_path = a.planted or A + 'wild-%s-planted.json' % a.tag
    area = json.load(open(a.area)); chunks = {tuple(c) for c in area['area']}
    # which patch a chunk belongs to: the block origin (area['blocks'], block coords) it is nearest to
    origins = {name: (px >> 4, pz >> 4) for name, (px, pz) in area.get('blocks', {}).items()}
    patch_of = {c: min(origins, key=lambda n: max(abs(c[0] - origins[n][0] - 3.5), abs(c[1] - origins[n][1] - 3.5))) for c in chunks} if origins else {}
    W = a.from_dir or A + 'run/wild-regions-%s-saved' % a.tag
    if not a.from_dir:
        print(Rcon(a.port, a.password).cmd('save-all flush')[:60]); time.sleep(3)
        os.makedirs(W, exist_ok=True)
        for r in REGS: shutil.copy2(A + 'run/data/world/region/%s.mca' % r, W + '/%s.mca' % r)
    npz = A + 'wild-after-%s.npz' % a.tag
    subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'treemap.py'), W, npz], env=dict(os.environ, NH_WORKERS='3'), check=True, capture_output=True)
    before_l, before_w = per_chunk(B + '/trees.npz', chunks); after_l, after_w = per_chunk(npz, chunks)
    old = json.load(open(a.old)); old_h = [q['height'] for q in old if q['height'] > 0]; old_bare = sum(1 for q in old if q['height'] == 0)
    planted = json.load(open(planted_path))['kept']
    t = np.load(npz); tr = [str(s) for s in t['trunk_names']]
    treeshapes.use_region(W); t0 = time.time(); new_h = []; new_bare = 0; per_patch = {}
    for x, y, z, k in zip(t['x'], t['y'], t['z'], t['trunk']):
        c = ((int(x) >> 4), (int(z) >> 4))
        if c not in chunks: continue
        p = per_patch.setdefault(patch_of.get(c, '?'), dict(trees=0, bare=0, heights=[]))
        if tr[k] == 'minecraft:air': new_bare += 1; p['bare'] += 1; continue
        m = treeshapes.extract((int(x), int(y), int(z), tr[k]))
        if m and m['height'] > 0: new_h.append(m['height']); p['trees'] += 1; p['heights'].append(m['height'])
    print('new heights in %.0f s' % (time.time() - t0))
    kinds_by_patch = {}
    for q in planted: kinds_by_patch.setdefault(patch_of.get((q['x'] >> 4, q['z'] >> 4), '?'), Counter())[q['key']] += 1
    spared = Counter()
    for x, z, k in zip(t['x'], t['z'], t['trunk']):
        c = ((int(x) >> 4), (int(z) >> 4))
        if c in chunks and tr[k] == 'dynamictrees:mangrove_branch': spared[patch_of.get(c, '?')] += 1   # prod's own mangroves, left standing
    for name, p in per_patch.items():
        pc = {c for c, n in patch_of.items() if n == name}
        p['chunks'] = sorted(pc); p['spared'] = spared.get(name, 0)
        p['leaves_median'] = pct(after_l, pc)['median'] if pc else 0; p['leaves_before_median'] = pct(before_l, pc)['median'] if pc else 0
        p['kinds'] = kinds_by_patch.get(name, Counter()).most_common(); p['height_median'] = sorted(p['heights'])[len(p['heights']) // 2] if p['heights'] else 0
        del p['heights']
    out = dict(tag=a.tag, chunks=len(chunks), old_trees=len(old_h), old_bare=old_bare, old_heights=old_h,
               new_trees=len(new_h), new_bare=new_bare, new_heights=new_h, new_kind=Counter(q['key'] for q in planted).most_common(),
               before=dict(leaves=pct(before_l, chunks), wood=pct(before_w, chunks)), after=dict(leaves=pct(after_l, chunks), wood=pct(after_w, chunks)),
               patches=per_patch)
    json.dump(out, open(A + 'world-after-%s.json' % a.tag, 'w'))
    import statistics as st
    print('old trees %d (+%d bare) median height %s | new trees %d (+%d bare) median height %s' % (len(old_h), old_bare, st.median(old_h), len(new_h), new_bare, st.median(new_h) if new_h else None))
    print('before leaves', out['before']['leaves'], '| after leaves', out['after']['leaves'])
    print('kinds', out['new_kind'][:10])


if __name__ == '__main__':
    main()
