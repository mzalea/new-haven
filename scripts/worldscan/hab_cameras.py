"""Clearer cameras for habitat patches whose frames were shot inside the leaves: the ground camera moves to the
spot in the patch farthest from any planned tree (a gap), looking toward the patch centre; the air camera goes
over the centre, well above the tallest planned tree, looking down at 40 degrees.

usage: hab_cameras.py <area.json> <plan.json> <out spots.json> --region DIR patch[:eye|air] ...
Spot names get a "-v2" suffix (hab-<patch>-eye-v2, hab-<patch>-air-v2) so the old frames stay.
"""
import argparse
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from replant import Ground, terrain


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('area'); ap.add_argument('plan'); ap.add_argument('out'); ap.add_argument('--region', required=True)
    ap.add_argument('patches', nargs='+', help='patch name, optionally :eye or :air (default both)')
    a = ap.parse_args()
    area = json.load(open(a.area)); plan = json.load(open(a.plan))['kept']
    from treeshapes import use_region; use_region(a.region)
    chunks = {tuple(c) for c in area['area']}
    ground = Ground(terrain(chunks, a.area.replace('.json', '-terrain.npz')))
    spots = []
    for spec in a.patches:
        name, _, which = spec.partition(':'); px, pz = area['blocks'][name]
        # blocks[] holds a point inside the patch; the patch itself is the 8-chunk-aligned block around it
        x0, z0 = ((px >> 7) << 7), ((pz >> 7) << 7); cx, cz = x0 + 64, z0 + 64
        trees = [(q['x'], q['z'], q.get('target', 12)) for q in plan if x0 <= q['x'] < x0 + 128 and z0 <= q['z'] < z0 + 128]
        # old trees the planner spares (mangroves) are not in the plan but still stand there
        trees += [(q['x'], q['z'], 10) for q in area.get('roots', []) if 'mangrove' in q.get('trunk', '') and x0 <= q['x'] < x0 + 128 and z0 <= q['z'] < z0 + 128]
        if which in ('', 'eye'):
            best = None
            for x in range(x0 + 12, x0 + 116, 2):
                for z in range(z0 + 12, z0 + 116, 2):
                    g = ground.at(x, z)
                    if not g or g[1] or not g[2] or ground.water_within(x, z, 2) is not None: continue   # water, built or not natural ground
                    d = min((math.hypot(x - tx, z - tz) for tx, tz, _ in trees), default=99)
                    if d > 14: d = 14 - (d - 14) * 0.5                       # not the middle of a bald patch either: a gap at the edge of a stand
                    if best is None or d > best[0]: best = (d, x, g[0], z)
            if best is None: sys.exit('%s: no dry natural spot found in the patch' % name)
            d, x, y, z = best
            yaw = math.degrees(math.atan2(-(cx - x), cz - z))               # Minecraft yaw: 0 = +z, -90 = +x
            spots.append(dict(name='hab-%s-eye-v2' % name, x=x, y=y + 2, z=z, yaw=round(yaw, 1), pitch=4.0))
            print('%s eye: gap %.1f blocks from the nearest tree at %d %d %d' % (name, d, x, y + 2, z))
        if which in ('', 'air'):
            top = max((ground.at(tx, tz)[0] + h for tx, tz, h in trees if ground.at(tx, tz)), default=80)
            spots.append(dict(name='hab-%s-air-v2' % name, x=cx - 40, y=top + 30, z=cz - 40, yaw=-45.0, pitch=38.0))
            print('%s air: over the centre at y %d (tallest tree top %d)' % (name, top + 30, top))
    json.dump(spots, open(a.out, 'w'), indent=1); print('wrote', a.out, len(spots), 'spots')


if __name__ == '__main__':
    main()
