"""Check screenshot cameras against the blocks of every world they will shoot, and move the ones that sit inside a
block or look straight into one, so before and after frames come from one clear camera.

usage: camfix.py <spots.json> <out.json> --world NAME=REGION_DIR [--world NAME=REGION_DIR ...] [--report report.json]

A camera passes in a world when its own block is air and the view is open: of 15 rays spread over the frame, at most
3 stop within `near` blocks (4 standing, 10 from the air) and the centre ray does not; an air camera also sits 3 blocks
above the highest tree block in its view out to 80 blocks, so it looks over the canopy rather than in among the trunks.
A failing camera is moved,
with the same yaw and pitch, to the nearest spot that passes in every world: standing cameras go to ground level
(feet on the first solid non-tree block), air cameras keep their height or rise up to 40. The report lists, per camera and
world, the centre and median clear distance, how many rays stop short, and the share that end on a tree.
Spot names ending in -v2 lose the suffix: there is one camera per view now.
"""
import argparse
import json
import math
import re
import struct
import zlib
from pathlib import Path

from region import parse_nbt, section_blocks

EYE = 1.62                                                  # spectator eye height above the feet
SEE = re.compile(r':(air|cave_air|void_air|light|short_grass|tall_grass|fern|large_fern|dead_bush|seagrass|tall_seagrass|kelp|kelp_plant|'
                 r'water|snow|vine|glow_lichen|leaf_litter|wildflowers|pink_petals|sweet_berry_bush|torch|wall_torch)$|'
                 r'flower|tulip|poppy|dandelion|orchid|allium|bluet|daisy|lily_of_the_valley|sapling|_carpet$|_button$|pressure_plate|rail$')
TREE = re.compile(r'_leaves$|_log$|_wood$|_branch$|rooty|_stem$|_hyphae$')
RAYS = [(dh, dv) for dv in (-22, 0, 22) for dh in (-44, -22, 0, 22, 44)]   # degrees off the view centre, inside a 70° vertical field


class World:
    """Block names straight from a region dir, one chunk read and cached at a time."""

    def __init__(self, region_dir):
        self.dir = Path(region_dir); self.chunks = {}; self.files = {}

    def chunk(self, cx, cz):
        k = (cx, cz)
        if k not in self.chunks:
            self.chunks[k] = None
            rx, rz = cx >> 5, cz >> 5
            path = self.dir / ('r.%d.%d.mca' % (rx, rz))
            if path not in self.files: self.files[path] = path.read_bytes() if path.exists() else b''
            raw = self.files[path]
            if len(raw) >= 8192:
                off = struct.unpack_from('>I', raw, ((cx & 31) + (cz & 31) * 32) * 4)[0]
                if off >> 8:
                    p = (off >> 8) * 4096; ln, comp = struct.unpack_from('>IB', raw, p)
                    if comp == 2:
                        c = parse_nbt(zlib.decompress(raw[p + 5:p + 4 + ln]))
                        if c.get('Status') == 'minecraft:full':
                            self.chunks[k] = {sec['Y']: section_blocks(sec) for sec in c.get('sections', []) if section_blocks(sec)[0]}
        return self.chunks[k]

    def block(self, x, y, z):
        x, y, z = math.floor(x), math.floor(y), math.floor(z)
        secs = self.chunk(x >> 4, z >> 4)
        if secs is None: return None                         # not generated, or not readable: unknown
        s = secs.get(y >> 4)
        if not s: return 'minecraft:air'
        names, idx = s
        return names[0] if idx is None else names[int(idx[((y & 15) << 8) | ((z & 15) << 4) | (x & 15)])]

    def ground(self, x, z, top):
        """Feet height on the first solid block that is not part of a tree, searching down from `top`."""
        for y in range(int(top), -60, -1):
            b = self.block(x, y, z)
            if b is None: return None
            if not SEE.search(b) and not TREE.search(b): return y + 1
        return None


def direction(yaw, pitch):
    y, p = math.radians(yaw), math.radians(pitch)
    return -math.sin(y) * math.cos(p), -math.sin(p), math.cos(y) * math.cos(p)


def ray(w, eye, yaw, pitch, far=96.0, step=0.25):
    """(distance to the first solid block, its name) or (far, None) for open view; None for unknown terrain."""
    dx, dy, dz = direction(yaw, pitch); d = step
    while d < far:
        b = w.block(eye[0] + dx * d, eye[1] + dy * d, eye[2] + dz * d)
        if b is None: return None
        if not SEE.search(b): return d, b
        d += step
    return far, None


def canopy_top(w, s, top):
    """Highest tree block under the view, sampled every 4 blocks out to 80 and 30 degrees either side; None if unknown."""
    best = -64
    for d in range(4, 81, 4):
        for dh in (-30, -15, 0, 15, 30):
            yaw = math.radians(s['yaw'] + dh)
            x, z = s['x'] - math.sin(yaw) * d, s['z'] + math.cos(yaw) * d
            for y in range(top, best, -1):
                b = w.block(x, y, z)
                if b is None: return None
                if TREE.search(b): best = y; break
    return best


def judge(w, s, air):
    eye = (s['x'], s['y'] + EYE, s['z'])
    cell = w.block(*eye)
    if cell is None: return dict(ok=False, why='unknown terrain')
    near = 10.0 if air else 4.0
    hits = [ray(w, eye, s['yaw'] + dh, s['pitch'] + dv) for dh, dv in RAYS]
    if any(h is None for h in hits): return dict(ok=False, why='unknown terrain')
    dist = sorted(h[0] for h in hits); centre = hits[7]
    short = sum(1 for d in dist if d < near)
    trees = sum(1 for d, b in hits if b and TREE.search(b) and d < 80)
    canopy = canopy_top(w, s, int(eye[1]) + 40) if air else -64
    if canopy is None: return dict(ok=False, why='unknown terrain')
    why = 'camera inside %s' % cell if not SEE.search(cell) or 'water' in cell else \
          'eye at %.0f, canopy top in view at %d' % (eye[1], canopy) if eye[1] < canopy + 3 else \
          'looks into %s at %.1f' % (centre[1], centre[0]) if centre[0] < near else \
          '%d of 15 rays stop within %g blocks' % (short, near) if short > 3 else None
    return dict(ok=why is None, why=why, centre=round(centre[0], 1), centre_block=centre[1], median=round(dist[7], 1),
                short=short, tree_share=round(trees / len(hits), 2))


def candidates(s, air, ground_world):
    """Same yaw and pitch, nearest first: air cameras up to 40 higher and up to 24 back or aside, standing cameras on
    the ground within 24 blocks."""
    out = []
    for r in range(0, 25, 2):
        ring = [(dx, dz) for dx in range(-r, r + 1, 2) for dz in range(-r, r + 1, 2) if max(abs(dx), abs(dz)) == r]
        for dx, dz in ring:
            x, z = s['x'] + dx, s['z'] + dz
            if air:
                for dy in range(0, 41, 4): out.append((math.hypot(dx, dz) + dy, dict(s, x=x, y=s['y'] + dy, z=z)))
            else:
                g = ground_world.ground(x, z, s['y'] + 8)
                if g is not None: out.append((math.hypot(dx, dz) + abs(g - s['y']) * 0.5, dict(s, x=x, y=g, z=z)))
    return [c for _, c in sorted(out, key=lambda t: t[0])]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('spots'); ap.add_argument('out'); ap.add_argument('--report')
    ap.add_argument('--world', action='append', required=True, metavar='NAME=REGION_DIR')
    a = ap.parse_args()
    worlds = {k: World(v) for k, v in (w.split('=', 1) for w in a.world)}
    first = next(iter(worlds.values()))
    fixed, report = [], []
    for s in json.load(open(a.spots)):
        s = dict(s, name=re.sub(r'-v2$', '', s['name'])); air = s['name'].endswith('-air')
        before = {k: judge(w, s, air) for k, w in worlds.items()}
        row = dict(name=s['name'], was=dict(x=s['x'], y=s['y'], z=s['z']), before=before)
        if all(v['ok'] for v in before.values()):
            fixed.append(s); row['moved'] = 0
        else:
            for c in candidates(s, air, first):
                after = {k: judge(w, c, air) for k, w in worlds.items()}
                if all(v['ok'] for v in after.values()):
                    fixed.append(c); row.update(now=dict(x=c['x'], y=c['y'], z=c['z']), after=after,
                                                moved=round(math.dist((s['x'], s['y'], s['z']), (c['x'], c['y'], c['z'])), 1)); break
            else:
                fixed.append(s); row['moved'] = None; row['unfixed'] = True
        report.append(row)
        why = '; '.join('%s: %s' % (k, v['why']) for k, v in before.items() if not v['ok'])
        print('%-44s %s' % (s['name'], 'ok' if row['moved'] == 0 else 'NOT FIXED (%s)' % why if row.get('unfixed')
                            else 'moved %.1f blocks (%s)' % (row['moved'], why)))
    json.dump(fixed, open(a.out, 'w'), indent=1)
    if a.report: json.dump(report, open(a.report, 'w'), indent=1)


if __name__ == '__main__':
    main()
