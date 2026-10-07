"""Pull real tree models out of a world's region files: for each species, trees from smallest to largest
, as the actual branch blocks (with radius) and leaf blocks from the world.

usage: treeshapes.py <out.json> [--region DIR] [--pack TREEPACK_SRC] [--per-species 150] [--stages 6]

--region  any folder of r.*.mca files (default: the prod copy). A fresh-generation test world works the same.
--pack    the treepack src the world was made with, to name species (default: the repo's).
Read-only. NH_WORKERS caps the pool (default 3). Skips the work when nothing it reads has changed.
"""
import argparse
import hashlib
import json
import subprocess
import os
import struct
import sys
import zlib
import gzip
from collections import OrderedDict, defaultdict, deque
from multiprocessing import Pool

import numpy as np

import paths
from region import parse_nbt, unpack
from coverage import Pack, resolve_all, NO_TREE

HERE = os.path.dirname(os.path.abspath(__file__))
REGION = paths.WORLD + '/region'
N6 = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))
_chunks = OrderedDict()


def load_chunk(cx, cz):
    key = (cx, cz)
    if key in _chunks:
        _chunks.move_to_end(key); return _chunks[key]
    secs = None
    path = os.path.join(REGION, 'r.%d.%d.mca' % (cx >> 5, cz >> 5))
    try:
        with open(path, 'rb') as f:
            f.seek(((cx & 31) + (cz & 31) * 32) * 4)
            off = struct.unpack('>I', f.read(4))[0]
            if off >> 8:
                f.seek((off >> 8) * 4096)
                ln, comp = struct.unpack('>IB', f.read(5))
                body = f.read(ln - 1)
                d = zlib.decompress(body) if comp == 2 else gzip.decompress(body) if comp == 1 else body
                c = parse_nbt(d)
                secs = {}
                for s in c.get('sections', []):
                    bs = s.get('block_states')
                    if not bs: continue
                    pal = bs.get('palette') or []
                    data = bs.get('data')
                    idx = None if data is None or len(pal) == 1 else unpack(data, max(4, (len(pal) - 1).bit_length()), 4096)
                    secs[s['Y']] = (pal, idx)
    except (OSError, struct.error, zlib.error, ValueError, IndexError, KeyError):
        secs = None
    _chunks[key] = secs
    if len(_chunks) > 64: _chunks.popitem(last=False)
    return secs


def block(x, y, z):
    secs = load_chunk(x >> 4, z >> 4)
    if not secs: return None
    s = secs.get(y >> 4)
    if not s: return None
    pal, idx = s
    return pal[0] if idx is None else pal[int(idx[((y & 15) << 8) | ((z & 15) << 4) | (x & 15)])]


def is_branch(b):
    return b is not None and b['Name'].startswith('dynamictrees:') and b['Name'].endswith('_branch')


def extract(job):
    x, y, z, species = job
    first = block(x, y + 1, z)
    if not is_branch(first): return None
    branches, seen, q = [], {(x, y + 1, z)}, deque([(x, y + 1, z)])
    while q and len(branches) < 6000:
        p = q.popleft()
        b = block(*p)
        if not is_branch(b): continue
        branches.append((p, b['Name'], int(b.get('Properties', {}).get('radius', 1))))
        for d in N6:
            n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if n in seen or abs(n[0] - x) > 26 or abs(n[2] - z) > 26 or n[1] <= y or n[1] - y > 60: continue
            seen.add(n); q.append(n)
    if not branches: return None
    # Leaves: spread outward from every trunk in the area at once, through leaf blocks only. A leaf belongs
    # to this tree when this tree's branches reach it first, so a neighbour's canopy or a bush is not counted.
    bset = {p for p, _, _ in branches}
    pad = 7
    bx0, bx1 = min(p[0] for p in bset) - pad, max(p[0] for p in bset) + pad
    by0, by1 = min(p[1] for p in bset) - pad, max(p[1] for p in bset) + pad
    bz0, bz1 = min(p[2] for p in bset) - pad, max(p[2] for p in bset) + pad
    ids = box_ids(bx0, bx1, by0, by1, bz0, bz1)
    names = np.array(_names + [''])[ids]
    is_leaf = np.char.endswith(names, '_leaves')
    wood = np.zeros(ids.shape, bool)
    for suffix in ('_branch', '_log', '_wood'): wood |= np.char.endswith(np.char.partition(names, '|')[..., 0], suffix)
    owner = np.zeros(ids.shape, np.int8)                 # 1 this tree, 2 something else
    q = deque()
    for yy, zz, xx in zip(*np.nonzero(wood)):
        mine = (int(xx) + bx0, int(yy) + by0, int(zz) + bz0) in bset
        owner[yy, zz, xx] = 1 if mine else 2
        q.append((int(yy), int(zz), int(xx), 0))
    leaves = []
    Y, Z, X = ids.shape
    while q:
        yy, zz, xx, depth = q.popleft()
        if depth >= 5: continue
        for d in N6:
            ny, nz, nx = yy + d[1], zz + d[2], xx + d[0]
            if not (0 <= ny < Y and 0 <= nz < Z and 0 <= nx < X) or owner[ny, nz, nx] or not is_leaf[ny, nz, nx]: continue
            owner[ny, nz, nx] = owner[yy, zz, xx]
            if owner[ny, nz, nx] == 1: leaves.append(((nx + bx0, ny + by0, nz + bz0), str(names[ny, nz, nx])))
            q.append((ny, nz, nx, depth + 1))
    if leaves:                                            # drop stray leaf types (a bush growing into the canopy)
        share = defaultdict(int)
        for _, n in leaves: share[n] += 1
        leaves = [(p, n) for p, n in leaves if share[n] >= 0.15 * len(leaves)]
    soil = block(x, y, z)
    ys = [p[1] - y for p, _, _ in branches] + [p[1] - y for p, _ in leaves]
    xs = [p[0] - x for p, _ in leaves] + [p[0] - x for p, _, _ in branches]
    zs = [p[2] - z for p, _ in leaves] + [p[2] - z for p, _, _ in branches]
    return dict(species=species, x=x, y=y, z=z, soil=soil['Name'] if soil else '?',
                base=branches[0][2], height=max(ys), width=max(max(xs) - min(xs), max(zs) - min(zs)) + 1,
                logs=round(sum(r * r for _, _, r in branches) / 64.0, 1),
                branches=[(p[0] - x, p[1] - y, p[2] - z, r, n) for p, n, r in branches],
                leaves=[(p[0] - x, p[1] - y, p[2] - z, n) for p, n in leaves])


AIR = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air'}
# plants and overlays that are not full cubes; left out of the terrain block so it reads as ground
THIN = ('short_grass', 'tall_grass', 'fern', 'flower', 'dandelion', 'poppy', 'tulip', 'orchid', 'allium', 'bluet', 'daisy',
        'cornflower', 'lily', 'bush', 'sapling', 'vine', 'torch', 'carpet', 'seagrass', 'kelp', 'mushroom', 'sugar_cane',
        'wildflowers', 'petals', 'roots', 'sprouts', 'lichen', 'snow', 'reeds', 'cattail', 'clover', 'heather', 'lavender',
        'rooty_water', 'bamboo', 'cactus_flower', 'dripleaf', 'berry', 'crop', 'wheat', 'stem', 'fungus', 'coral_fan', 'pickle')
TREE = ('_leaves', '_branch', '_log', '_wood')
_names, _name_ix = [], {}


def gid(entry):
    n = entry['Name']
    key = n + '|' + entry.get('Properties', {}).get('radius', '1') if n.endswith('_branch') else n
    if key not in _name_ix:
        _name_ix[key] = len(_names); _names.append(key)
    return _name_ix[key]


def box_ids(x0, x1, y0, y1, z0, z1):
    """Block ids for a box (inclusive), shape (Y, Z, X); -1 where nothing is loaded."""
    out = np.full((y1 - y0 + 1, z1 - z0 + 1, x1 - x0 + 1), -1, np.int32)
    for cx in range(x0 >> 4, (x1 >> 4) + 1):
        for cz in range(z0 >> 4, (z1 >> 4) + 1):
            secs = load_chunk(cx, cz)
            if not secs: continue
            ax0, ax1 = max(x0, cx * 16), min(x1, cx * 16 + 15)
            az0, az1 = max(z0, cz * 16), min(z1, cz * 16 + 15)
            for sy in range(y0 >> 4, (y1 >> 4) + 1):
                s = secs.get(sy)
                if not s: continue
                pal, idx = s
                ids = np.array([gid(e) for e in pal], np.int32)
                ay0, ay1 = max(y0, sy * 16), min(y1, sy * 16 + 15)
                dst = out[ay0 - y0:ay1 - y0 + 1, az0 - z0:az1 - z0 + 1, ax0 - x0:ax1 - x0 + 1]
                if idx is None:
                    dst[...] = ids[0]
                else:
                    cube = ids[idx].reshape(16, 16, 16)
                    dst[...] = cube[ay0 - sy * 16:ay1 - sy * 16 + 1, az0 - cz * 16:az1 - cz * 16 + 1, ax0 - cx * 16:ax1 - cx * 16 + 1]
    return out


def diorama(t):
    """The real blocks around one tree (only the ones with a face showing), plus a spot to stand and look at it."""
    x, y, z = t['x'], t['y'], t['z']
    R = int(max(16, min(26, t['width'] // 2 + 11)))
    y0, y1 = y - 6, y + t['height'] + 5
    ids = box_ids(x - R, x + R, y0, y1, z - R, z + R)
    names = np.array(_names + [''])
    nm = names[ids]                                  # -1 picks the '' sentinel
    solid = (ids >= 0) & ~np.isin(nm, list(AIR))
    for pat in THIN:
        solid &= np.char.find(nm, pat) < 0
    pad = np.pad(solid, 1, constant_values=False)
    pad[0, :, :] = True                              # nothing to see from underneath
    buried = (pad[2:, 1:-1, 1:-1] & pad[:-2, 1:-1, 1:-1] & pad[1:-1, 2:, 1:-1] & pad[1:-1, :-2, 1:-1]
              & pad[1:-1, 1:-1, 2:] & pad[1:-1, 1:-1, :-2])
    show = solid & ~buried
    yy, zz, xx = np.nonzero(show)
    blocks = np.stack([xx - R, yy + y0 - y, zz - R, ids[yy, zz, xx]], 1)
    # ground height per column: highest solid block that is not part of a tree
    tree = np.zeros_like(solid)
    for pat in TREE: tree |= np.char.find(nm, pat) >= 0
    g = solid & ~tree
    top = np.where(g.any(0), g.shape[0] - 1 - np.argmax(g[::-1], 0), 0) + y0 - y      # relative to root y
    def ground(dx, dz): return int(top[dz + R, dx + R])
    d = int(max(9, min(R - 2, round(t['height'] * 1.1))))
    aim = (0.5, 1 + t['height'] * 0.5, 0.5)
    best = None
    for ang in range(0, 360, 45):
        dx, dz = int(round(d * np.cos(np.radians(ang)))), int(round(d * np.sin(np.radians(ang))))
        eye = (dx + 0.5, ground(dx, dz) + 1 + 1.62, dz + 0.5)
        hits = 0
        for k in np.linspace(0.05, 0.8, 40):
            px, py, pz = (eye[i] + (aim[i] - eye[i]) * k for i in range(3))
            iy, iz, ix = int(np.floor(py)) - (y0 - y), int(np.floor(pz)) + R, int(np.floor(px)) + R
            if 0 <= iy < solid.shape[0] and solid[iy, iz, ix]: hits += 1
        score = hits * 10 + abs(ground(dx, dz))
        if best is None or score < best[0]: best = (score, eye)
    return dict(R=R, blocks=blocks.tolist(), eye=[round(v, 2) for v in best[1]], stand=[2, ground(2, 0) + 1, 0])


def stats(trees):
    def q(key):
        v = np.array([key(t) for t in trees], float)
        return [round(float(np.percentile(v, p)), 1) for p in (0, 25, 50, 75, 100)]
    return dict(height=q(lambda t: t['height']), width=q(lambda t: t['width']), logs=q(lambda t: t['logs']),
                leaves=q(lambda t: len(t['leaves'])), base=q(lambda t: t['base']),
                leaves_per_log=q(lambda t: len(t['leaves']) / max(t['logs'], 0.1)))


def use_region(path):
    global REGION
    REGION = path
    _chunks.clear()


def fingerprint(*paths):
    """Changes whenever any file under the given paths changes (name, size, or modified time)."""
    h = hashlib.sha1()
    for p in paths:
        files = [p] if os.path.isfile(p) else sorted(os.path.join(d, f) for d, _, fs in os.walk(p) for f in fs if '__pycache__' not in d)
        for f in files:
            st = os.stat(f)
            h.update(('%s|%d|%d\n' % (f, st.st_size, st.st_mtime_ns)).encode())
    return h.hexdigest()


def tree_list(region, cache_dir):
    """trees.npz for a region folder: the prod copy's is already there, others are scanned once and kept."""
    if os.path.realpath(region) == os.path.realpath(paths.WORLD + '/region') and os.path.isfile(paths.WORLD + '/trees.npz'):
        return paths.WORLD + '/trees.npz'
    out, key = os.path.join(cache_dir, 'trees.npz'), fingerprint(region)
    keyfile = out + '.key'
    if not (os.path.isfile(out) and os.path.isfile(keyfile) and open(keyfile).read() == key):
        subprocess.run([sys.executable, os.path.join(HERE, 'treemap.py'), region, out], check=True, stdout=subprocess.DEVNULL)
        open(keyfile, 'w').write(key)
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out')
    ap.add_argument('--region', default=paths.WORLD + '/region')
    ap.add_argument('--pack', default=paths.PACK_SRC)
    ap.add_argument('--per-species', type=int, default=150)
    ap.add_argument('--stages', type=int, default=6)
    a = ap.parse_args()
    out_dir = os.path.dirname(os.path.abspath(a.out))
    os.makedirs(out_dir, exist_ok=True)
    key = fingerprint(a.region, a.pack, os.path.abspath(__file__), os.path.join(HERE, 'treemap.py'), os.path.join(HERE, 'coverage.py')) + '|%d|%d' % (a.per_species, a.stages)
    keyfile = a.out + '.key'
    if os.path.isfile(a.out) and os.path.isfile(keyfile) and open(keyfile).read() == key:
        print('trees unchanged, keeping', a.out); return
    use_region(a.region)
    t = np.load(tree_list(a.region, out_dir))
    sp, log, _ = resolve_all(Pack(paths.dt_jar(), a.pack), t)
    live = log != NO_TREE
    rng = np.random.default_rng(7)
    jobs = []
    for s in np.unique(sp[live]):
        idx = np.flatnonzero(live & (sp == s))
        pristine = idx[t['inhabited'][idx] == 0]          # never visited: untouched worldgen
        pool = pristine if len(pristine) >= a.per_species else idx
        for i in rng.choice(pool, min(a.per_species, len(pool)), replace=False):
            jobs.append((int(t['x'][i]), int(t['y'][i]), int(t['z'][i]), str(s)))
    jobs.sort(key=lambda j: (j[0] >> 9, j[2] >> 9, j[0] >> 4, j[2] >> 4))   # keep chunk cache warm
    with Pool(int(os.environ.get('NH_WORKERS', 3)), initializer=use_region, initargs=(a.region,)) as p:
        found = [m for m in p.imap(extract, jobs, chunksize=16) if m]
    by = defaultdict(list)
    for m in found: by[m['species']].append(m)
    biome = t['biome_names'][t['biome']]
    out = {}
    for s, trees in sorted(by.items()):
        # worldgen trees are nearly all full thickness, so spread the picks over size instead:
        # smallest to largest by log yield, evenly spaced
        trees.sort(key=lambda m: (m['logs'], len(m['leaves']), m['x'], m['z']))
        keep = np.unique(np.linspace(0, len(trees) - 1, min(a.stages, len(trees))).round().astype(int))
        picked = [trees[i] for i in keep]
        for m in {id(picked[0]): picked[0], id(picked[-1]): picked[-1]}.values():
            m['terrain'] = diorama(m)                          # smallest and largest, in their real surroundings
        mask = live & (sp == s)
        names, counts = np.unique(biome[mask], return_counts=True)
        out[s] = dict(sampled=len(trees), stats=stats(trees), trees=picked, world=int(mask.sum()),
                      biomes=[[str(names[i]).split(':')[1], int(counts[i])] for i in np.argsort(-counts)[:5]])
        print('%-28s sampled %3d  heights %s' % (s, len(trees), [m['height'] for m in picked]))
    bare = int((~live).sum())
    json.dump(dict(species=out, terrain_names=_names, source=dict(region=os.path.abspath(a.region), pack=os.path.abspath(a.pack),
                   trees=int(live.sum()), bare_roots=bare)), open(a.out, 'w'), separators=(',', ':'))
    open(keyfile, 'w').write(key)
    print('wrote', a.out, '%.1f MB; %d trees, %d bare roots in %s' % (os.path.getsize(a.out) / 1e6, int(live.sum()), bare, a.region))


if __name__ == '__main__':
    main()
