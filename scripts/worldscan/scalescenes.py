"""Real places from the world, to judge tree sizes against: player builds at the busiest spots and a few
pieces of plain terrain, each drawn with a 1.8 m person and with our trees beside it at the same scale.

usage: scalescenes.py [out dir] [--rescan]        default out dir: <world copy>/scale-scenes

1. Scans the chunks around each hub (baseline/hubs.json) once: surface height, water, built blocks.
2. Picks one build per hub, plus the steepest ground, a river bank and a stretch of open flat ground.
3. Draws each place twice: as a side elevation on a 5 m grid next to the full-grown redesigned trees,
   and (through the tree viewer) from above and from a person's eye.
Read-only on the world. NH_WORKERS caps the pool (default 3). No coordinates or names go into the pictures.
"""
import argparse
import json
import os
import subprocess
import sys
from multiprocessing import Pool

import numpy as np
from PIL import Image, ImageDraw

import paths
import textures
import treebook
import treeshapes
import tree_versions as tv
from treebook import BG, INK, MUTED, PAD, RULE, W, font, text_block
from treeshapes import AIR, THIN, TREE, box_ids, diorama, use_region
from treeviewer import SPECIAL, bark_ref, decode, mean_colour

HERE = os.path.dirname(os.path.abspath(__file__))
REACH = 10                      # chunks scanned each way from a hub
BUILT = ('planks', 'bricks', 'glass', 'stairs', 'slab', 'fence', 'door', 'wall', 'lantern', 'wool', 'concrete', 'shingle',
         'trapdoor', 'copycat', 'casing', 'chest', 'barrel', 'bookshelf', 'polished', 'cut_', 'smooth_', 'tiles', 'pane', 'beam')
NATURAL = ('grass_block', 'dirt', 'stone', 'sand', 'gravel', 'deepslate', 'podzol', 'mud', 'clay', 'water', 'andesite', 'diorite',
           'granite', 'tuff', 'calcite', 'moss_block', 'mycelium', 'ice', 'snow_block')
CELL = 10                       # pixels per block in the elevations
# full-grown trees drawn beside every place: (species key in the version store, which sample; -1 = largest)
# What each picked place is, written after looking at it (prod copy of 2026-09-29). Keyed by id and position: a place
# picked somewhere else gets a plain title until someone looks at it and adds a line here. None = leave it out.
TEXT = {
    ('build1', -14539, -3093): ('A house by the water', 'A timber house and stone works at the busiest spot in the world. The house stands about 10 m to its roof; the trees around it today reach 12 to 17 m.'),
    ('build2', -23134, -7983): ('A beach', 'A sandy shore near the second-busiest spot, with a low stone wall along the water. The dune behind it rises about 8 m.'),
    ('build3', -10280, 5624): None,
    ('build4', -14056, -5347): ('A four-storey hall on a hill', 'One of the larger buildings players have put up. Its roof tops out about 20 m above the lower ground in front of it, well above today\'s trees beside it.'),
    ('build5', -6297, -8310): ('A stone tower under giant trees', 'A stone tower about 22 m tall. The fixed-shape jungle trees over it reach 60 m, taller than anything we have redesigned. We have not checked whether players built the tower or it came with the world.'),
    ('steep', -14168, -5480): ('A rock face', 'A cut in a hillside, about 15 m from the floor to the trees on top.'),
    ('tallest', -6472, -8296): ('The tallest trees standing today', 'Fixed-shape jungle giants, up to 55 m with trunks 2 m wide. They do not grow or regrow. This is the upper end of what the world already holds.'),
    ('water', -14680, -3080): ('A shoreline', 'Open water meeting woodland, with today\'s trees along the bank.'),
    ('flat', -10168, 5352): ('Flat woodland', 'Today\'s oaks on level ground: 10 to 15 m tall, the forest most players walk through.'),
}
BESIDE = (('oak', 'now', 'oak today'), ('oak', 'after', 'oak'), ('dark_oak', 'after', 'dark oak'), ('birch', 'after', 'birch'),
          ('pine', 'after', 'pine'), ('spruce', 'after', 'spruce'), ('mega_spruce', 'after', 'mega spruce'))


def chunk_stats(job):
    """Surface height range, share of water and count of built blocks for one chunk."""
    cx, cz = job
    ids = box_ids(cx * 16, cx * 16 + 15, 40, 230, cz * 16, cz * 16 + 15)
    if (ids < 0).all(): return None
    names = np.array(treeshapes._names + [''])[ids]
    base = np.char.partition(names, '|')[..., 0]
    solid = (ids >= 0) & ~np.isin(base, list(AIR))
    tree = np.zeros(ids.shape, bool)
    for pat in TREE + THIN: tree |= np.char.find(base, pat) >= 0
    ground = solid & ~tree
    built = np.zeros(ids.shape, bool)
    for pat in BUILT: built |= np.char.find(base, pat) >= 0
    has = ground.any(0)
    if not has.any(): return None
    top = ground.shape[0] - 1 - np.argmax(ground[::-1], 0)             # (Z, X) index of the highest ground block
    top_name = np.take_along_axis(base, top[None], 0)[0]
    water = float((top_name == 'minecraft:water')[has].mean())
    top = top[has]
    built[:max(0, int(top.min()) - 2)] = False                         # mineshafts and the like under the surface do not count
    by, bz, bx = np.nonzero(built)
    nat = np.zeros(ids.shape, bool)                                    # the land itself: what relief is measured on
    for pat in NATURAL: nat |= np.char.find(base, pat) >= 0
    nat &= ~built
    land = (nat.shape[0] - 1 - np.argmax(nat[::-1], 0))[nat.any(0)]
    p10, p90 = (np.percentile(land, [10, 90]) + 40).tolist() if len(land) else (0, 0)
    canopy = int(np.nonzero(solid.any((1, 2)))[0].max()) + 40          # the highest block of any kind
    return dict(cx=cx, cz=cz, lo=int(top.min()) + 40, hi=int(top.max()) + 40, p10=p10, p90=p90, canopy=canopy, water=water, built=int(built.sum()),
                bx=float(bx.mean()) + cx * 16 if len(bx) else 0, bz=float(bz.mean()) + cz * 16 if len(bz) else 0,
                trees=int(np.char.endswith(base, '_branch').sum()))


def scan(region, hubs, cache):
    if os.path.isfile(cache): return json.load(open(cache))
    jobs = sorted({(h['x'] // 16 + dx, h['z'] // 16 + dz) for h in hubs for dx in range(-REACH, REACH + 1) for dz in range(-REACH, REACH + 1)},
                  key=lambda j: (j[0] >> 5, j[1] >> 5, j))
    with Pool(int(os.environ.get('NH_WORKERS', 3)), initializer=use_region, initargs=(region,)) as p:
        rows = [r for r in p.imap(chunk_stats, jobs, chunksize=8) if r]
    json.dump(rows, open(cache, 'w'))
    return rows


def ground_at(x, z):
    """Height of the highest ground block (not tree, not plant) in one column."""
    ids = box_ids(x, x, 40, 230, z, z)[:, 0, 0]
    for y in range(len(ids) - 1, -1, -1):
        n = treeshapes._names[ids[y]].split('|')[0] if ids[y] >= 0 else 'minecraft:air'
        if n in AIR or n == 'minecraft:light' or any(p in n for p in TREE + THIN): continue
        return y + 40
    return 64


def pick(rows, hubs):
    """One build per hub (the 3 x 3 chunks with the most built blocks), then three pieces of plain terrain."""
    by = {(r['cx'], r['cz']): r for r in rows}
    def near(h, r): return abs(r['cx'] - h['x'] // 16) <= REACH and abs(r['cz'] - h['z'] // 16) <= REACH
    def around(r, f): return sum(f(by[(r['cx'] + dx, r['cz'] + dz)]) for dx in (-1, 0, 1) for dz in (-1, 0, 1) if (r['cx'] + dx, r['cz'] + dz) in by)
    scenes = []
    for i, h in enumerate(hubs):                 # up to six candidates per hub, most built first, not next to each other
        mine = sorted((r for r in rows if near(h, r) and r['p90'] - r['p10'] < 40), key=lambda r: -around(r, lambda q: q['built']))
        took = []
        for r in mine:
            if around(r, lambda q: q['built']) < 300 or len(took) == 6: break
            if any(abs(r['cx'] - t['cx']) <= 3 and abs(r['cz'] - t['cz']) <= 3 for t in took): continue
            took.append(r)
            scenes.append(dict(id='build%d' % (i + 1), kind='build', x=int(round(r['bx'] or r['cx'] * 16 + 8)), z=int(round(r['bz'] or r['cz'] * 16 + 8)), rank=len(took)))
    wild = [r for r in rows if around(r, lambda q: q['built']) < 20 and r['p90'] > 0]
    steep = max(wild, key=lambda r: r['p90'] - r['p10'])
    tall = max((r for r in wild if r['water'] < 0.2), key=lambda r: r['canopy'] - r['p90'])
    river = max((r for r in wild if 0.2 <= r['water'] <= 0.7 and r['p90'] - r['p10'] < 20), key=lambda r: around(r, lambda q: q['trees']), default=None)
    flat = max((r for r in wild if r['water'] == 0 and r['p90'] - r['p10'] <= 3), key=lambda r: around(r, lambda q: q['trees']), default=None)
    for sid, r in (('steep', steep), ('tallest', tall), ('water', river), ('flat', flat)):
        if r: scenes.append(dict(id=sid, kind='terrain', x=r['cx'] * 16 + 8, z=r['cz'] * 16 + 8))
    return scenes


_cells = {}


def cell(name):
    """A block's side texture at CELL x CELL pixels (RGBA), or a flat colour when it has none; None = draw nothing."""
    base = name.split('|')[0]
    if base not in _cells:
        im = None
        if base in AIR or base == 'minecraft:light' or any(p in base for p in THIN): pass
        elif base in SPECIAL: im = Image.new('RGBA', (CELL, CELL), tuple(SPECIAL[base]) + (255,))
        else:
            ref = (bark_ref(base) if base.endswith('_branch') else textures.leaf_texture_ref(base) if base.endswith('_leaves')
                   else textures.block_textures(base.replace('dynamictrees:rooty_', 'minecraft:'))[0]) if ':' in base else None
            uri = textures.texture(ref) if ref else None
            if uri:
                im = decode(uri).resize((CELL, CELL), Image.NEAREST)
                px = np.asarray(im).reshape(-1, 4); px = px[px[:, 3] > 32]
                back = Image.new('RGBA', (CELL, CELL), tuple(int(v * 0.6) for v in px[:, :3].mean(0)) + (255,)) if len(px) else None
                if back: back.paste(im, (0, 0), im); im = back          # holes in a leaf texture show darker leaf, not sky
            else:
                rgb = mean_colour(base)
                im = Image.new('RGBA', (CELL, CELL), tuple(rgb or (120, 120, 120)) + (255,)) if rgb or base.startswith('minecraft:') else None
        _cells[base] = im
    return _cells[base]


def drawable(ids):
    """True where a block of the box is drawn."""
    ok = np.zeros(len(treeshapes._names) + 1, bool)
    for i in np.unique(ids[ids >= 0]): ok[i] = cell(treeshapes._names[i]) is not None
    return ok[ids]


def nearest(ids, turn):
    """Looking north after `turn` quarter turns: per (y, x) the nearest drawn block's id (-1 for none) and its depth."""
    a = np.rot90(ids, turn, axes=(1, 2))
    rev = drawable(a)[:, ::-1, :]
    depth = np.argmax(rev, 1)
    hit = np.take_along_axis(a[:, ::-1, :], depth[:, None, :], 1)[:, 0, :]
    return np.where(rev.any(1), hit, -1), depth, a.shape[1]


def elevation(ids, turn):
    """Side view of a box of blocks (Y, Z, X): the nearest block wins and blocks further back are drawn darker.
    Returns an RGBA image, CELL pixels per block."""
    hit, depth, Z = nearest(ids, turn)
    Y, X = hit.shape
    out = Image.new('RGBA', (X * CELL, Y * CELL), (0, 0, 0, 0))
    for y in range(Y):
        for x in range(X):
            if hit[y, x] < 0: continue
            c = cell(treeshapes._names[hit[y, x]])
            shade = 1.0 - 0.5 * depth[y, x] / Z
            out.paste(Image.eval(c.convert('RGB'), lambda v, k=shade: int(v * k)), (x * CELL, (Y - 1 - y) * CELL))
    return out


def tree_image(key, sample):
    """One tree from the version store as the same kind of side view. Returns (image, height in blocks)."""
    index = tv.load('index.json', {})
    v = index[key]['now_v'] if sample == 'now' else index[key]['after_v']
    js = open(os.path.join(tv.STORE, key, 'v%d.js' % v)).read()
    p = json.loads(js[js.index('{'):js.rindex(')')])
    textures.add_pack((p.get('source') or {}).get('pack'))
    t = sorted(p['trees'], key=lambda t: t['height'])[len(p['trees']) // 2] if sample == 'now' else max(p['trees'], key=lambda t: (t['height'], t['width']))
    xs = [b[0] for b in t['b']] + [l[0] for l in t['l']]; zs = [b[2] for b in t['b']] + [l[2] for l in t['l']]
    x0, x1, z0, z1, top = min(xs), max(xs), min(zs), max(zs), t['height']
    im = Image.new('RGBA', ((x1 - x0 + 1) * CELL, (top + 1) * CELL), (0, 0, 0, 0))
    depth = z1 - z0 + 1
    things = [(l[2], 0, l[0], l[1], p['names'][l[3]], 8) for l in t['l']] + [(b[2], 1, b[0], b[1], p['names'][b[4]], b[3]) for b in t['b']]
    for z, _, x, y, name, r in sorted(things):                         # back to front
        c = cell(name)
        if c is None: continue
        shade = 1.0 - 0.4 * (z1 - z) / depth
        w = max(2, round(min(r, 24) / 8 * CELL)) if name.endswith('_branch') else CELL
        px = Image.eval(c.convert('RGB'), lambda v, k=shade: int(v * k)).resize((w, CELL), Image.NEAREST)
        im.paste(px, ((x - x0) * CELL + (CELL - w) // 2, (top - y) * CELL))
    return im, top


def person(dr, x, ground):
    """A 1.8 m figure, 0.6 m wide, standing with its feet on the ground line."""
    for y0, y1, colour in ((0, 0.75, (61, 79, 196)), (0.75, 1.5, (31, 181, 181)), (1.5, 1.8, (210, 154, 114))):
        dr.rectangle((x, ground - y1 * CELL, x + 0.5 * CELL, ground - y0 * CELL), fill=colour)


def sheet(scene, ids, turn):
    """The elevation of one place beside the trees, all on one ground line and one 5 m grid."""
    place = elevation(ids, turn)
    below = scene['base'] - scene['y0'] + 1                            # layers of the box under the ground line
    if below > 5: place = place.crop((0, 0, place.width, place.height - (below - 5) * CELL)); below = 5    # no need to show the rock under a hill
    trees = [(label,) + tree_image(key, sample) for key, sample, label in BESIDE]
    place = place.crop((0, place.getbbox()[1], place.width, place.height))
    tall = max([place.height // CELL - below] + [h for _, _, h in trees]) + 3
    gap = 3 * CELL
    width = place.width + sum(im.width + gap for _, im, _ in trees) + gap + 60
    scale = min(1.0, (W - 2 * PAD) / width)
    canvas = Image.new('RGB', (width, (tall + below + 4) * CELL), (228, 233, 239)); dr = ImageDraw.Draw(canvas)
    ground = (tall + 1) * CELL
    for h in range(0, tall, 5):
        dr.line((50, ground - h * CELL, width, ground - h * CELL), fill=(138, 146, 156) if h == 0 else (195, 202, 211), width=2 if h == 0 else 1)
        dr.text((4, ground - h * CELL - 12), '%d m' % h, font=font(max(12, round(17 / scale))), fill=(60, 67, 80))
    x = 60
    canvas.paste(place, (x, ground + below * CELL - place.height), place)
    person(dr, x + place.width + CELL, ground); x += place.width + gap
    for label, im, h in trees:
        canvas.paste(im, (x, ground - im.height + CELL), im)
        f = font(max(12, round(17 / scale)))
        dr.text((x + im.width / 2 - dr.textlength(label, font=f) / 2, ground + 8), label, font=f, fill=(24, 26, 30))
        person(dr, x - CELL, ground)
        x += im.width + gap
    if scale < 1: canvas = canvas.resize((round(canvas.width * scale), round(canvas.height * scale)), Image.LANCZOS)
    return canvas


def ground_tops(ids):
    """Per column the index of the highest block that is not part of a tree, and whether the column has one."""
    names = np.array(treeshapes._names + [''])[ids]
    base = np.char.partition(names, '|')[..., 0]
    tree = np.zeros(ids.shape, bool)
    for pat in TREE: tree |= np.char.find(base, pat) >= 0
    ground = drawable(ids) & ~tree
    return ground.shape[0] - 1 - np.argmax(ground[::-1], 0), ground.any(0)


def scene_box(s, R=20):
    """The blocks of one place as (Y, Z, X), from just under its lowest ground to just above its highest block.
    Sets y0 (world height of the bottom layer), low (lowest ground) and base (the ground line: where most of it lies)."""
    deep = s['y'] - 45
    ids = box_ids(s['x'] - R, s['x'] + R, deep, s['y'] + 85, s['z'] - R, s['z'] + R)
    top, has = ground_tops(ids)
    tops = top[has]
    bottom = max(0, int(tops.min()) - 3)
    used = np.nonzero(drawable(ids).any((1, 2)))[0]
    s['y0'], s['low'], s['base'] = deep + bottom, deep + int(tops.min()), deep + int(np.percentile(tops, 10))
    return ids[bottom:int(used.max()) + 2]


def is_built():
    built = np.zeros(len(treeshapes._names) + 1, bool)
    for i, n in enumerate(treeshapes._names): built[i] = any(p in n for p in BUILT)
    return built


def best_turn(ids):
    """The side of a build with the most built blocks facing the viewer, and how many show."""
    built = is_built()
    shows = [int(built[nearest(ids, t)[0]].sum()) for t in range(4)]
    return int(np.argmax(shows)), max(shows)


def viewpoint(ids, y0, ty, aim_up):
    """Where a person stands to look at the middle of a place, and where the figure in the picture stands: both on
    open ground that is not part of a build, the eye with as little as possible right in front of it. Positions are
    relative to the centre column at height ty, the way the tree viewer wants them."""
    R = ids.shape[2] // 2
    solid = drawable(ids)
    top, has = ground_tops(ids)
    top_id = np.take_along_axis(ids, top[None], 0)[0]
    free = has & ~is_built()[top_id]
    soft = np.zeros(len(treeshapes._names) + 1, bool)                              # earth a person would be standing on, not a stone roof
    for i, n in enumerate(treeshapes._names): soft[i] = any(p in n for p in ('grass_block', 'dirt', 'sand', 'podzol', 'mud', 'gravel', 'moss_block'))
    if (free & soft[top_id]).sum() > 40: free &= soft[top_id]
    wet = np.char.find(np.array(treeshapes._names + [''])[top_id], 'water') >= 0
    rel = top + y0 - ty                                                            # ground height relative to ty
    aim = np.array([0.5, 1 + aim_up, 0.5])
    best = None
    for ang in range(0, 360, 15):
        for d in (10, 13, 16, 18):
            dx, dz = int(round(d * np.cos(np.radians(ang)))), int(round(d * np.sin(np.radians(ang))))
            if not free[dz + R, dx + R]: continue
            eye = np.array([dx + 0.5, rel[dz + R, dx + R] + 1 + 1.62, dz + 0.5])
            f = aim - eye; f /= np.linalg.norm(f)
            right = np.cross(f, [0, 1, 0]); right /= np.linalg.norm(right); up = np.cross(right, f)
            hits = 0
            for t in np.arange(1, 9.1, 1.0):
                for a in (-0.5, -0.25, 0, 0.25, 0.5):
                    for b in (-0.15, 0.05, 0.25, 0.45):
                        p = eye + t * (f + a * right + b * up)
                        ix, iy, iz = int(np.floor(p[0])) + R, int(np.floor(p[1])) + ty - y0, int(np.floor(p[2])) + R
                        if 0 <= iy < solid.shape[0] and 0 <= iz < solid.shape[1] and 0 <= ix < solid.shape[2] and solid[iy, iz, ix]: hits += 1
            score = hits + (40 if wet[dz + R, dx + R] else 0) + abs(d - 16) + 3 * abs(eye[1] - aim[1]) / d      # not from far above or below
            if best is None or score < best[0]: best = (score, eye)
    eye = best[1]
    want = eye[[0, 2]] * 0.6                                                       # the figure: part of the way from the eye to the middle
    spots = [(abs(dx - want[0]) + abs(dz - want[1]), dx, dz) for dx in range(-R + 1, R) for dz in range(-R + 1, R)
             if free[dz + R, dx + R] and not wet[dz + R, dx + R]]
    _, dx, dz = min(spots) if spots else (0, 2, 0)
    return [round(float(v), 2) for v in eye], [int(dx), int(rel[dz + R, dx + R]) + 1, int(dz)]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out', nargs='?', default=os.path.join(paths.WORLD, 'scale-scenes'))
    ap.add_argument('--region', default=paths.WORLD + '/region')
    ap.add_argument('--rescan', action='store_true')
    ap.add_argument('--list', action='store_true', help='print the picked places and stop')
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    hubs = json.load(open(os.path.join(paths.WORLD, 'baseline', 'hubs.json')))
    cache = os.path.join(a.out, 'chunks.json')
    if a.rescan and os.path.isfile(cache): os.remove(cache)
    rows = scan(a.region, hubs, cache)
    use_region(a.region)
    scenes = pick(rows, hubs)
    for s in scenes:
        s['y'] = ground_at(s['x'], s['z'])
        print(s)
    if a.list: return
    # 1. the places as seen in the tree viewer: from above and from a person's eye
    shapes, keep = {}, {}
    for s in scenes:
        if s['y'] > 150: continue                                               # a platform in the sky says nothing about scale
        ids = scene_box(s)
        s['turn'], s['shows'] = best_turn(ids) if s['kind'] == 'build' else (0, 0)
        if s['id'] in keep and keep[s['id']]['shows'] >= s['shows']: continue   # per hub, the build that shows the most
        if s['kind'] == 'build' and s['shows'] < 40: continue                   # hidden in trees or underground
        s['tall'] = s['y0'] + ids.shape[0] - 2 - s['base']
        s['ids'] = ids; keep[s['id']] = s
    scenes = []
    for s in keep.values():
        text = TEXT.get((s['id'], s['x'], s['z']), ('A build at one of the busy spots' if s['kind'] == 'build' else 'A piece of the land', ''))
        if text is None: continue
        s['title'], s['note'] = text
        scenes.append(s)
    for s in scenes:
        ty = min(s['y'], s['low'] + 4)                                          # low enough that the viewer's box holds the lowest ground
        up = max(14, 2 * (s['y'] + 4 - ty)) if s['kind'] == 'build' else int(min(36, max(8, 0.5 * (s['y0'] + s['ids'].shape[0] - ty))))   # the viewer looks at half this height
        t = dict(x=s['x'], y=ty, z=s['z'], height=up, width=30, logs=0, base=8, branches=[], leaves=[])
        t['terrain'] = diorama(t)
        unseen = {i for i, n in enumerate(treeshapes._names) if n == 'minecraft:light'}       # invisible light sources
        t['terrain']['blocks'] = [b for b in t['terrain']['blocks'] if b[3] not in unseen]
        t['terrain']['eye'], t['terrain']['stand'] = viewpoint(s['ids'], s['y0'], ty, up * 0.5)
        shapes['scene:' + s['id']] = dict(sampled=1, world=0, biomes=[], trees=[t])
    shapes_path, html = os.path.join(a.out, 'shapes.json'), os.path.join(a.out, 'viewer.html')
    json.dump(dict(species=shapes, terrain_names=treeshapes._names, source={}), open(shapes_path, 'w'), separators=(',', ':'))
    subprocess.run([sys.executable, os.path.join(HERE, 'treeviewer.py'), shapes_path, html, '--title', 'Scale scenes'], check=True, stdout=subprocess.DEVNULL)
    views = [('above', 'terrain', (1280, 906), 0, 0), ('eye', 'eye', (1280, 906), 0, 0)]
    for s in scenes:
        shots = treebook.shoot_sheet(html, s['id'], views, a.out)
        # 2. the page: side elevation beside the trees, then the two pictures with their caption strip cut off (it names the spot)
        drawing = sheet(s, s.pop('ids'), s['turn'])
        half = (W - 2 * PAD - 20) // 2
        pics = [treebook.fit(shots[k].crop((0, 46, 1280, 906)), half) for k in ('above', 'eye')]
        page = Image.new('RGB', (W, 200 + drawing.height + pics[0].height + 3 * PAD), BG); dr = ImageDraw.Draw(page)
        dr.text((PAD, PAD), s.get('title', s['id']), font=font(40, 'Bold'), fill=INK)
        y = text_block(dr, (PAD, PAD + 62), s.get('note', ''), font(20), MUTED, W - 2 * PAD) + 12
        dr.text((PAD, y), 'Side view on a 5 m grid, with a 1.8 m person, beside our trees at the same scale.', font=font(19, 'Bold'), fill=INK); y += 32
        page.paste(drawing, (PAD, y)); y += drawing.height + 22
        dr.text((PAD, y), 'The same place from above', font=font(19, 'Bold'), fill=INK)
        dr.text((PAD + half + 20, y), 'From a person standing in it', font=font(19, 'Bold'), fill=INK); y += 32
        page.paste(pics[0], (PAD, y)); page.paste(pics[1], (PAD + half + 20, y)); y += pics[0].height
        page.crop((0, 0, W, y + PAD)).save(os.path.join(a.out, '%s.png' % s['id']))
        print('%s: %d blocks tall above the ground, turn %d' % (s['id'], s['tall'], s['turn']))
    json.dump(scenes, open(os.path.join(a.out, 'scenes.json'), 'w'), indent=1)
    pages = [Image.open(os.path.join(a.out, '%s.png' % s['id'])).convert('RGB') for s in scenes]
    pages[0].save(os.path.join(a.out, 'scale-scenes.pdf'), save_all=True, append_images=pages[1:], resolution=150)
    print('%d places; %s' % (len(scenes), os.path.join(a.out, 'scale-scenes.pdf')))


if __name__ == '__main__':
    main()
