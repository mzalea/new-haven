"""Draw before/after maps of what trees drop, limited to where players have been.

usage: render.py <trees.npz> <resolved.npz> <hubs.json> <out dir> [--played-ticks 1200] [--zoom-blocks 6000]

One pixel per chunk. Each chunk takes the colour of its most common log.
Generated but unplayed chunks are dark grey, played chunks without a source
tree are light grey. Writes whole-world and per-hub pairs plus one density
map per species.
"""
import argparse
import colorsys
import json
import os
import zlib

import numpy as np
from PIL import Image, ImageDraw

SKIP = ('(no trunk)',)
FIXED = {
    'minecraft:oak_log': (176, 140, 84), 'minecraft:spruce_log': (92, 62, 32), 'minecraft:birch_log': (236, 232, 200),
    'minecraft:jungle_log': (60, 170, 60), 'minecraft:acacia_log': (232, 112, 40), 'minecraft:dark_oak_log': (70, 40, 20),
    'minecraft:mangrove_log': (150, 40, 40), 'minecraft:cherry_log': (255, 140, 190),
    '(drops nothing)': (255, 0, 0),
}
UNPLAYED, PLAYED, VOID = (38, 38, 38), (96, 96, 96), (0, 0, 0)


def colour(name):
    if name in FIXED: return FIXED[name]
    h = zlib.crc32(name.encode()) % 360
    return tuple(int(v * 255) for v in colorsys.hsv_to_rgb(h / 360.0, 0.75, 0.95))


class Grid:
    def __init__(self, chunks, played_ticks):
        full = chunks[chunks[:, 3] == 1]
        self.x0, self.z0 = int(full[:, 0].min()), int(full[:, 1].min())
        self.w, self.h = int(full[:, 0].max()) - self.x0 + 1, int(full[:, 1].max()) - self.z0 + 1
        self.base = np.zeros((self.h, self.w, 3), np.uint8)
        self.base[:] = VOID
        px, pz = full[:, 0] - self.x0, full[:, 1] - self.z0
        self.played = np.zeros((self.h, self.w), bool)
        self.played[pz, px] = full[:, 2] >= played_ticks
        self.base[pz, px] = UNPLAYED
        self.base[self.played] = PLAYED

    def cells(self, x, z):
        return (x >> 4) - self.x0, (z >> 4) - self.z0

    def dominant(self, x, z, labels):
        """Image with each played chunk coloured by its most common label."""
        img = self.base.copy()
        names, idx = np.unique(labels, return_inverse=True)
        keep = ~np.isin(names, SKIP)[idx]
        cx, cz = self.cells(x[keep], z[keep])
        idx = idx[keep]
        inside = (cx >= 0) & (cx < self.w) & (cz >= 0) & (cz < self.h)
        cx, cz, idx = cx[inside], cz[inside], idx[inside]
        on = self.played[cz, cx]
        cx, cz, idx = cx[on], cz[on], idx[on]
        cell = cz.astype(np.int64) * self.w + cx
        key = cell * len(names) + idx
        uk, n = np.unique(key, return_counts=True)
        order = np.lexsort((n, uk // len(names)))
        uk, n = uk[order], n[order]
        last = np.r_[np.flatnonzero(np.diff(uk // len(names))), len(uk) - 1] if len(uk) else np.array([], int)
        used = set()
        for k in uk[last]:
            c, i = divmod(int(k), len(names))
            img[c // self.w, c % self.w] = colour(str(names[i])); used.add(str(names[i]))
        return img, sorted(used)

    def density(self, x, z):
        img = self.base.copy()
        cx, cz = self.cells(x, z)
        cnt = np.zeros((self.h, self.w), np.int32)
        np.add.at(cnt, (cz, cx), 1)
        v = np.clip(np.log1p(cnt) / np.log1p(max(8, cnt.max())), 0, 1)
        m = cnt > 0
        img[m] = np.stack([60 + 195 * v[m], 255 * v[m] ** 0.5, 40 + 0 * v[m]], -1).astype(np.uint8)
        return img


def legend(names, width):
    rows = (len(names) + 2) // 3 + 1
    im = Image.new('RGB', (width, rows * 16 + 8), (20, 20, 20))
    d = ImageDraw.Draw(im)
    col = max(1, width // 3)
    for i, n in enumerate(names + ['played, no source tree', 'generated, not played']):
        c = colour(n) if i < len(names) else (PLAYED if n.startswith('played') else UNPLAYED)
        x, y = (i % 3) * col + 6, (i // 3) * 16 + 6
        d.rectangle([x, y, x + 10, y + 10], fill=c)
        d.text((x + 16, y - 1), n, fill=(230, 230, 230))
    return im


def pair(a, b, names, hubs, grid, scale, box=None, title=('before', 'after')):
    ims = []
    for arr, t in ((a, title[0]), (b, title[1])):
        if box: arr = arr[box[1]:box[3], box[0]:box[2]]
        im = Image.fromarray(arr).resize((arr.shape[1] * scale, arr.shape[0] * scale), Image.NEAREST)
        d = ImageDraw.Draw(im)
        for i, h in enumerate(hubs):
            hx, hz = grid.cells(np.array([h['x']]), np.array([h['z']]))
            px = (int(hx[0]) - (box[0] if box else 0)) * scale
            pz = (int(hz[0]) - (box[1] if box else 0)) * scale
            if 0 <= px < im.width and 0 <= pz < im.height:
                d.ellipse([px - 9, pz - 9, px + 9, pz + 9], outline=(255, 255, 255), width=2)
                d.text((px + 12, pz - 6), 'hub %d' % (i + 1), fill=(255, 255, 255))
        d.text((8, 6), t, fill=(255, 255, 255))
        ims.append(im)
    w = ims[0].width * 2 + 8
    lg = legend(names, w)
    out = Image.new('RGB', (w, ims[0].height + lg.height), (20, 20, 20))
    out.paste(ims[0], (0, 0)); out.paste(ims[1], (ims[0].width + 8, 0)); out.paste(lg, (0, ims[0].height))
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for a in ('trees', 'resolved', 'hubs', 'out'): ap.add_argument(a)
    ap.add_argument('--played-ticks', type=int, default=1200)
    ap.add_argument('--zoom-blocks', type=int, default=6000)
    a = ap.parse_args()
    t, r, hubs = np.load(a.trees), np.load(a.resolved), json.load(open(a.hubs))
    os.makedirs(os.path.join(a.out, 'species'), exist_ok=True)
    g = Grid(t['chunks'], a.played_ticks)
    x, z = r['x'], r['z']

    for what in ('log', 'species'):
        b, nb = g.dominant(x, z, r['before_' + what])
        af, na = g.dominant(x, z, r['after_' + what])
        names = sorted(set(nb) | set(na))
        pair(b, af, names, hubs, g, 1).save(os.path.join(a.out, '%s_compare.png' % what))
        half = a.zoom_blocks // 32
        for i, h in enumerate(hubs):
            hx, hz = g.cells(np.array([h['x']]), np.array([h['z']]))
            box = (max(0, int(hx[0]) - half), max(0, int(hz[0]) - half), min(g.w, int(hx[0]) + half), min(g.h, int(hz[0]) + half))
            pair(b, af, names, hubs, g, 2, box).save(os.path.join(a.out, 'hub%d_%s_compare.png' % (i + 1, what)))

    sp = r['before_species']
    for name in np.unique(sp):
        m = (sp == name) & (r['before_log'] != '(no trunk)')
        if not m.any(): continue
        im = Image.fromarray(g.density(x[m], z[m]))
        ImageDraw.Draw(im).text((8, 6), '%s  %s trees' % (name, format(int(m.sum()), ',')), fill=(255, 255, 255))
        im.save(os.path.join(a.out, 'species', str(name).replace(':', '_') + '.png'))
    print('wrote maps to', a.out)


if __name__ == '__main__':
    main()
