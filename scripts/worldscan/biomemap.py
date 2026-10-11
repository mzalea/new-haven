"""Read-only: the surface biome of every full chunk in a world, and what that says about the world's biomes.

usage: biomemap.py scan <region_dir> <out biomes.npz>        (NH_WORKERS caps the pool, default 3)
       biomemap.py report <biomes.npz> <trees.npz> <still_life.zip> <out_dir> [--table world_gen/default.json]
                          [--hubs hubs.json] [--patches wild.json] [--claim claim.json]

scan   one row per full chunk: cx, cz, surface biome, surface y, water share, purity. The biome is sampled at the
       MOTION_BLOCKING_NO_LEAVES surface of 16 columns, so cave biomes stacked under a hillside do not count and
       the sample point is the one treemap.py uses for tree roots (y+1 over the soil).
report joins the scan with trees.npz (visit time, roots) and the Still Life biome JSONs (climate) and writes
       biome-census.json, biome-adjacency.json, sl-climate.json and biome-map.png.
"""
import argparse
import glob
import io
import json
import os
import re
import sys
import zipfile
from collections import Counter, defaultdict
from multiprocessing import Pool

import numpy as np

from region import iter_chunks, section_biomes, unpack

COLS = [(4 * i + 2, 4 * j + 2) for i in range(4) for j in range(4)]       # one column per 4x4 biome cell


def heightmap(c, name):
    longs = c['Heightmaps'][name]
    per = -(-256 // len(longs)); bits = 64 // per
    assert len(longs) == -(-256 // (64 // bits)), 'heightmap %s: %d longs' % (name, len(longs))
    return unpack(longs, bits, 256)


def do_region(path):
    rows, problems = [], Counter()
    try:
        it = list(iter_chunks(path))
    except OSError as e:
        return rows, Counter({'unreadable region: %s' % e: 1})
    for c, err in it:
        if c is None: problems[err.split(':')[0]] += 1; continue
        if c.get('Status') != 'minecraft:full' or 'Heightmaps' not in c: continue
        try:
            top = heightmap(c, 'MOTION_BLOCKING_NO_LEAVES'); floor = heightmap(c, 'OCEAN_FLOOR')
        except (KeyError, AssertionError) as e:
            problems['heightmap: %s' % e] += 1; continue
        miny = c['yPos'] * 16
        bios = {s['Y']: section_biomes(s) for s in c.get('sections', [])}
        names = []
        for x, z in COLS:
            y = miny + int(top[z * 16 + x]) - 1
            s = bios.get(y >> 4)
            if not s: names.append('?'); continue
            pal, idx = s
            names.append(pal[0] if idx is None else pal[int(idx[((y & 15) >> 2) * 16 + (z >> 2) * 4 + (x >> 2)])])
        mode, n = Counter(names).most_common(1)[0]
        rows.append((c['xPos'], c['zPos'], mode, int(miny + np.median(top) - 1), int(round(255 * np.mean(top > floor))), int(round(255 * n / 16))))
    return rows, problems


def scan(a):
    files = sorted(glob.glob(os.path.join(a.region_dir, 'r.*.mca')))
    if not files: sys.exit('no region files in ' + a.region_dir)
    rows, problems = [], Counter()
    with Pool(int(os.environ.get('NH_WORKERS', 3))) as p:
        for r, pr in p.imap_unordered(do_region, files, chunksize=4):
            rows.extend(r); problems.update(pr)
    names = sorted({r[2] for r in rows}); ix = {n: i for i, n in enumerate(names)}
    np.savez_compressed(a.out, cx=np.array([r[0] for r in rows], np.int32), cz=np.array([r[1] for r in rows], np.int32),
                        biome=np.array([ix[r[2]] for r in rows], np.int16), surface_y=np.array([r[3] for r in rows], np.int16),
                        water=np.array([r[4] for r in rows], np.uint8), purity=np.array([r[5] for r in rows], np.uint8),
                        biome_names=np.array(names))
    print('regions', len(files), 'full chunks', len(rows), 'biomes', len(names))
    if problems: print('problems:', dict(problems))


# ---------------------------------------------------------------- report

def sl_biomes(zip_path):
    """still_life:<name> -> biome json (the datapack has trailing commas), plus its beach/river/ocean tags."""
    out, tags = {}, {}
    with zipfile.ZipFile(zip_path) as z:
        for n in z.namelist():
            m = re.match(r'data/still_life/worldgen/biome/(.+)\.json$', n)
            if m:
                out['still_life:' + m.group(1)] = json.loads(re.sub(r',(\s*[\]}])', r'\1', z.read(n).decode()))
            m = re.match(r'data/(minecraft|c)/tags/worldgen/biome/(is_beach|is_river|is_ocean|is_deep_ocean)\.json$', n)
            if m:
                tags.setdefault(m.group(2), set()).update(v for v in json.loads(re.sub(r',(\s*[\]}])', r'\1', z.read(n).decode()))['values'] if isinstance(v, str))
    return out, tags


# a biome's family, from its name; the order matters (first match wins)
FAMILIES = [('ocean', ('ocean',)), ('river', ('river',)), ('beach', ('beach', 'shore', 'coast')),
            ('cave', ('cave', 'deep_dark', 'dripstone')), ('ice', ('arctic', 'snowy', 'glacier', 'frozen', 'ice')),
            ('wetland', ('swamp', 'marsh', 'bog', 'fen', 'mire', 'wetland', 'mangrove')),
            ('boreal', ('taiga', 'boreal', 'alpine', 'pine_woods', 'larch', 'tundra')),
            ('mountain', ('highland', 'peak', 'mountain', 'crag', 'plateau')),
            ('tropical', ('tropical', 'monsoon', 'rainforest', 'jungle')),
            ('savanna', ('savanna',)), ('dry', ('desert', 'arid', 'xeric', 'semiarid', 'steppe', 'shrubland', 'badland')),
            ('mediterranean', ('mediterranean',)), ('warm_temperate', ('warm_temperate',)),
            ('temperate', ('temperate', 'birch', 'mixed', 'forest', 'woodland', 'meadow', 'grassland', 'plains', 'heath'))]
FAMILY_RGB = {'ocean': (28, 52, 96), 'river': (60, 110, 180), 'beach': (222, 206, 160), 'cave': (200, 40, 200),
              'ice': (205, 215, 225), 'wetland': (60, 130, 120), 'boreal': (34, 88, 62), 'mountain': (130, 128, 120),
              'tropical': (20, 110, 70), 'savanna': (200, 150, 60), 'dry': (196, 170, 110), 'mediterranean': (140, 150, 60),
              'warm_temperate': (120, 170, 60), 'temperate': (70, 150, 60), 'other': (160, 160, 160)}


def family(name):
    short = name.split(':')[-1]
    for fam, words in FAMILIES:
        if any(w in short for w in words): return fam
    return 'other'


def shade(rgb, k):
    return tuple(max(0, min(255, int(c * k))) for c in rgb)


def report(a):
    os.makedirs(a.out_dir, exist_ok=True)
    b = np.load(a.biomes); t = np.load(a.trees)
    names = [str(s) for s in b['biome_names']]; cx, cz, bi = b['cx'], b['cz'], b['biome']
    key = lambda x, z: (x.astype(np.int64) << 32) ^ (z.astype(np.int64) & 0xffffffff)
    k = key(cx, cz)
    # visit time per chunk from trees.npz
    ch = t['chunks']; inh = dict(zip(key(ch[:, 0], ch[:, 1]).tolist(), ch[:, 2].tolist()))
    inhabited = np.array([inh.get(int(v), 0) for v in k], np.int64)
    wild = inhabited == 0
    # roots per chunk
    tr = [str(s) for s in t['trunk_names']]; air = tr.index('minecraft:air') if 'minecraft:air' in tr else -1
    rk = key(t['x'] >> 4, t['z'] >> 4); bare = t['trunk'] == air
    standing = Counter(rk[~bare].tolist()); bare_c = Counter(rk[bare].tolist())
    st = np.array([standing.get(int(v), 0) for v in k]); ba = np.array([bare_c.get(int(v), 0) for v in k])
    # root biome vs chunk biome agreement (both sampled at the soil surface)
    rb = [str(s) for s in t['biome_names']]; chunk_biome = dict(zip(k.tolist(), bi.tolist()))
    agree = sum(1 for kk, rbi in zip(rk.tolist(), t['biome'].tolist()) if kk in chunk_biome and names[chunk_biome[kk]] == rb[rbi])
    print('root biome == chunk biome: %.1f%% of %d roots' % (100 * agree / len(rk), len(rk)))

    sl, tags = sl_biomes(a.still_life)
    table = set()
    if a.table:
        for e in json.load(open(a.table)):
            if isinstance(e.get('select'), str): table.add(e['select'])
    water = {n for n in names if n in tags.get('is_ocean', ()) or n in tags.get('is_river', ()) or n in tags.get('is_deep_ocean', ()) or family(n) in ('ocean', 'river')}
    land = np.array([names[i] not in water for i in bi])
    land_total = int(land.sum())
    rows = []
    for i, n in enumerate(names):
        m = bi == i
        if not m.any(): continue
        j = sl.get(n, {}); w = m & wild
        rows.append(dict(biome=n, family=family(n), chunks=int(m.sum()), land_pct=round(100 * m.sum() / land_total, 2) if n not in water else 0.0,
                         wild_chunks=int(w.sum()), played_chunks=int((m & (inhabited >= 72000)).sum()),
                         trees_per_wild_chunk=round(float(st[w].mean()), 2) if w.any() else 0.0,
                         bare_per_wild_chunk=round(float(ba[w].mean()), 2) if w.any() else 0.0,
                         roots_total=int(st[m].sum() + ba[m].sum()), median_surface_y=int(np.median(b['surface_y'][m])),
                         elevation_p10_p90=[int(np.percentile(b['surface_y'][m], 10)), int(np.percentile(b['surface_y'][m], 90))],
                         water_share=round(float(b['water'][m].mean()) / 255, 3), purity=round(float(b['purity'][m].mean()) / 255, 3),
                         temperature=j.get('temperature'), downfall=j.get('downfall'), has_precipitation=j.get('has_precipitation'),
                         in_table=n in table, is_water=n in water))
    rows.sort(key=lambda r: -r['chunks'])
    json.dump(dict(land_chunks=land_total, full_chunks=len(k), rows=rows), open(os.path.join(a.out_dir, 'biome-census.json'), 'w'), indent=1)
    json.dump({n: dict(temperature=j.get('temperature'), downfall=j.get('downfall'), has_precipitation=j.get('has_precipitation'),
                       grass_color=(j.get('effects') or {}).get('grass_color'), foliage_color=(j.get('effects') or {}).get('foliage_color'),
                       family=family(n)) for n, j in sorted(sl.items())}, open(os.path.join(a.out_dir, 'sl-climate.json'), 'w'), indent=1)
    cave_surface = sum(r['chunks'] for r in rows if r['family'] == 'cave')
    print('full chunks', len(k), 'land', land_total, 'biomes', len(rows), 'cave at surface %.3f%%' % (100 * cave_surface / len(k)))

    # grid: 1 px per chunk
    x0, z0 = int(cx.min()), int(cz.min()); W, H = int(cx.max()) - x0 + 1, int(cz.max()) - z0 + 1
    grid = np.full((H, W), -1, np.int16); grid[cz - z0, cx - x0] = bi
    adj = Counter()
    for ga, gb in ((grid[:, :-1], grid[:, 1:]), (grid[:-1, :], grid[1:, :])):
        m = (ga >= 0) & (gb >= 0) & (ga != gb)
        for p, q in zip(ga[m].tolist(), gb[m].tolist()): adj[(min(p, q), max(p, q))] += 1
    neigh = defaultdict(Counter)
    for (p, q), n in adj.items(): neigh[names[p]][names[q]] += n; neigh[names[q]][names[p]] += n
    ocean_px = np.isin(grid, [i for i, n in enumerate(names) if n in water])
    near = ocean_px.copy()
    for d in range(1, 3):
        near[:, d:] |= ocean_px[:, :-d]; near[:, :-d] |= ocean_px[:, d:]; near[d:, :] |= ocean_px[:-d, :]; near[:-d, :] |= ocean_px[d:, :]
    coast = {}
    for i, n in enumerate(names):
        m = grid == i
        if m.any() and n not in water: coast[n] = round(float((m & near).sum() / m.sum()), 3)
    json.dump(dict(neighbours={n: [[q, c, round(c / sum(cs.values()), 3)] for q, c in cs.most_common(6)] for n, cs in neigh.items()},
                   coast_share=coast), open(os.path.join(a.out_dir, 'biome-adjacency.json'), 'w'), indent=1)

    from PIL import Image, ImageDraw
    img = np.zeros((H, W, 3), np.uint8); img[:] = (14, 16, 20)
    colour = {}
    for i, n in enumerate(names):
        fam = family(n); base = FAMILY_RGB[fam]
        g = (sl.get(n, {}).get('effects') or {}).get('grass_color')
        kf = 0.75 + 0.5 * (((g or 0x7fbf5f) & 0xff) / 255) if fam not in ('ocean', 'river') else 1.0
        rgb = shade(base, kf)
        if n in water and fam != 'river': rgb = shade(base, 0.6)
        colour[n] = rgb; img[grid == i] = rgb
    im = Image.fromarray(img); legend_w = 360
    out = Image.new('RGB', (W + legend_w, H), (14, 16, 20)); out.paste(im, (0, 0)); d = ImageDraw.Draw(out)
    marks = []
    if a.hubs and os.path.exists(a.hubs):
        for h in json.load(open(a.hubs)):
            if isinstance(h, dict) and 'x' in h: marks.append((h['x'] >> 4, h['z'] >> 4, 'hub ' + str(h.get('name', ''))))
    if a.claim and os.path.exists(a.claim):
        cl = json.load(open(a.claim)); pts = cl if isinstance(cl, list) else cl.get('chunks') or cl.get('area') or []
        for p in pts:
            if 0 <= p[1] - z0 < H and 0 <= p[0] - x0 < W: out.putpixel((p[0] - x0, p[1] - z0), (255, 80, 80))
    if a.patches and os.path.exists(a.patches):
        # wild.json blocks: biome -> [x, z] block origin of an 8 x 8 chunk patch
        for name, (px, pz) in json.load(open(a.patches)).get('blocks', {}).items():
            gx, gz = (px >> 4) - x0, (pz >> 4) - z0
            d.rectangle([gx - 1, gz - 1, gx + 8, gz + 8], outline=(255, 255, 255))
            d.text((gx + 10, gz - 2), name, fill=(255, 255, 255))
    for mx, mz, label in marks:
        d.ellipse([mx - x0 - 4, mz - z0 - 4, mx - x0 + 4, mz - z0 + 4], outline=(255, 220, 0), width=2); d.text((mx - x0 + 6, mz - z0 - 6), label, fill=(255, 220, 0))
    y = 8; d.text((W + 10, y), 'surface biome per chunk, %d x %d chunks' % (W, H), fill=(230, 230, 230)); y += 18
    for r in rows:
        if y > H - 14: break
        d.rectangle([W + 10, y, W + 22, y + 10], fill=colour[r['biome']])
        d.text((W + 28, y - 2), '%s  %d' % (r['biome'].replace('still_life:', ''), r['chunks']), fill=(220, 220, 220)); y += 13
    out.save(os.path.join(a.out_dir, 'biome-map.png'))
    print('wrote', a.out_dir, 'map %dx%d' % (W + legend_w, H))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest='cmd', required=True)
    s = sub.add_parser('scan'); s.add_argument('region_dir'); s.add_argument('out')
    r = sub.add_parser('report'); r.add_argument('biomes'); r.add_argument('trees'); r.add_argument('still_life'); r.add_argument('out_dir')
    r.add_argument('--table'); r.add_argument('--hubs'); r.add_argument('--patches'); r.add_argument('--claim')
    a = ap.parse_args()
    scan(a) if a.cmd == 'scan' else report(a)


if __name__ == '__main__':
    main()
