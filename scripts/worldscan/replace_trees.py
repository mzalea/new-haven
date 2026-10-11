"""Re-place trees that a replant put down, with the species' current settings (e.g. a new tapering), same shape and spot.

usage: replace_trees.py <planted.json> [--port 25696] [--password treestest] [--block 8]

Works through the area a block of chunks at a time: force-load the block, kill each tree at its root, set it again
from its stored shape, restore its soil fertility, clear any dropped items in the block, release the block. Block
drops are off for the whole pass (killing a tree otherwise scatters its seeds and sticks over the area, where they
lie frozen in unloaded chunks). Memory stays flat however large the area is. Scratch servers only.
"""
import argparse
import json
import re
import time
from collections import defaultdict

from garden import Rcon


def ground(r, s, keep_water=False):
    """Solid ground under a trunk's whole 3x3 footprint, so a wide trunk never overhangs a hole. Fills anything
    replaceable (air, grass, flowers, water), not just air: a pit holding short grass is still a pit.
    keep_water: a shore tree (palm, coconut, willow) stands at the water's edge; fill air only, never the water."""
    x, y, z = s['x'], s['y'], s['z']
    what = 'minecraft:air' if keep_water else '#minecraft:replaceable'
    r.cmd('fill %d %d %d %d %d %d minecraft:dirt replace %s' % (x - 1, y - 3, z - 1, x + 1, y - 1, z + 1, what))
    r.cmd('fill %d %d %d %d %d %d minecraft:grass_block replace %s' % (x - 1, y, z - 1, x + 1, y, z + 1, what))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('planted'); ap.add_argument('--port', type=int, default=25696); ap.add_argument('--password', default='treestest')
    ap.add_argument('--block', type=int, default=8, help='chunks per side of each force-loaded block')
    ap.add_argument('--ground-only', action='store_true', help='only fill the ground under each trunk; trees untouched')
    ap.add_argument('--stages', default=None, help='stages.json, for the species id of each key (default: next to planted.json, after-stages.json)')
    a = ap.parse_args()
    kept = json.load(open(a.planted))['kept']
    stages = json.load(open(a.stages or a.planted.rsplit('/', 1)[0] + '/after-stages.json'))
    groups = defaultdict(list)
    for s in kept: groups[((s['x'] >> 4) // a.block, (s['z'] >> 4) // a.block)].append(s)
    r = Rcon(a.port, a.password); t0 = time.time(); done = failed = cleared = 0
    drops = 'true' in r.cmd('gamerule doTileDrops')
    r.cmd('gamerule doTileDrops false')
    try:
        done, failed, cleared = replace(r, groups, stages, a, t0)
    finally:
        if drops: r.cmd('gamerule doTileDrops true')
    r.cmd('save-all')
    print('re-placed %d trees (%d failed), cleared %d dropped items, in %.0f s' % (done, failed, cleared, time.time() - t0))


def replace(r, groups, stages, a, t0):
    done = failed = cleared = 0
    for n, ((bx, bz), trees) in enumerate(sorted(groups.items())):
        x0, z0 = bx * a.block * 16, bz * a.block * 16
        x1, z1 = x0 + a.block * 16 - 1, z0 + a.block * 16 - 1
        r.cmd('forceload add %d %d %d %d' % (x0, z0, x1, z1)); time.sleep(1.5)
        for s in trees:
            if a.ground_only:
                ground(r, s); done += 1; continue
            r.cmd('dt killtree %d %d %d' % (s['x'], s['y'], s['z']))
            reply = r.cmd('dt settree %d %d %d %s %s' % (s['x'], s['y'], s['z'], stages[s['key']]['id'], s['code']))
            if 'Successfully' not in reply: failed += 1; continue
            fert = s['fertility'] if 'fertility' in s else {0: 15, 1: 15, 2: 12, 3: 10, 4: 4, 5: 2}[min(s['stage'], 5)]
            r.cmd('dt fertility %d %d %d %d' % (s['x'], s['y'], s['z'], fert)); done += 1
            ground(r, s)
        m = re.search(r'Killed (\d+)', r.cmd('kill @e[type=minecraft:item,x=%d,y=-64,z=%d,dx=%d,dy=384,dz=%d]' % (x0, z0, x1 - x0, z1 - z0)))
        cleared += int(m.group(1)) if m else 0
        r.cmd('forceload remove %d %d %d %d' % (x0, z0, x1, z1))
        if n % 10 == 0: print('%d/%d blocks, %d trees, %.0f s' % (n + 1, len(groups), done, time.time() - t0), flush=True)
    return done, failed, cleared


if __name__ == '__main__':
    main()
