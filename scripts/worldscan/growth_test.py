"""How fast trees grow with the live settings, on the SCRATCH server: young trees planted on a platform in each species'
home biome, a player standing by (random ticks need one within 128 blocks), the server sprinted through game time with
/tick sprint, heights read from the saved region files after every step.

usage: growth_test.py <out.json> --species key:biome [key:biome ...] [--season mid_spring] [--steps 4] [--step-days 4]
                      [--per 6] [--region ~/.cache/nh-tree-shapes/run/data/world/region]

Every tree starts as Dynamic Trees' one-block start ("JP") with fertility 15, as a sapling a player plants. One field at
a time: the player (SmokeBot, creative so it counts for ticking) is moved there, the season is set, and each step
sprints --step-days game days (one day is 36,000 ticks here: Better Days 25 + 5 minutes, so a day is 30 minutes of play
near the tree). Growth uses whatever the server runs: Dynamic Trees' growth multiplier, Tempo's tree multiplier, seasons.
The fields are removed afterwards; force-loads are only the fields' own. The resident shot client is the player; it is
started if needed and kept from idling out.
"""
import argparse
import json
import math
import os
import re
import subprocess
import time

import numpy as np
from pathlib import Path

from camfix import World
from garden import Rcon

HERE = os.path.dirname(os.path.abspath(__file__))
DAY = 36000
Y = 200


def home(biomes, biome, avoid, near):
    """A chunk of this biome, 300 to 2,000 blocks from every spot in `avoid`, nearest to `near`."""
    d = np.load(biomes)
    names = [str(n) for n in d['biome_names']]
    if biome not in names: raise SystemExit('biome %s not in %s' % (biome, biomes))
    m = (d['biome'] == names.index(biome)) & (d['purity'] >= 230) & (d['water'] == 0)      # well inside the biome, on land
    cand = list(zip(d['cx'][m].tolist(), d['cz'][m].tolist()))
    best = None
    for cx, cz in cand:
        x, z = cx * 16 + 8, cz * 16 + 8
        dmin = min(math.hypot(x - a[0], z - a[1]) for a in avoid)
        if not 300 <= dmin <= 2000: continue
        dn = math.hypot(x - near[0], z - near[1])
        if best is None or dn < best[0]: best = (dn, x, z)
    if best is None: raise SystemExit('no %s chunk 300 to 2000 blocks from the patches' % biome)
    return best[1], best[2]


def keep_client():
    """The player must stay: start the resident client if it is gone, and send it an empty request so its idle timer
    (10 minutes without a request) does not log it out in the middle of a long sprint."""
    import shot
    q = Path(shot.QUEUE)
    shot.ensure_client(q, 60, dict(trees=None, dt=None, fps=False, shaders=None, set=[], gpu=None))
    name = '%d-keepalive' % (time.time() * 1000)
    (q / (name + '.part')).write_text(json.dumps(dict(out=os.path.join(HERE, '__pycache__', 'keepalive'), spots=[])))
    (q / (name + '.part')).rename(q / (name + '.json'))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out'); ap.add_argument('--species', nargs='+', required=True, metavar='KEY:BIOME')
    ap.add_argument('--season', default='mid_spring'); ap.add_argument('--steps', type=int, default=4)
    ap.add_argument('--step-days', type=float, default=4); ap.add_argument('--per', type=int, default=6)
    ap.add_argument('--stages', default=os.path.expanduser('~/.cache/nh-tree-shapes/after-stages-m.json'))
    ap.add_argument('--biomes', default=os.path.expanduser('~/backups/new-haven-prod/full-region-2026-09-29/biomes.npz'))
    ap.add_argument('--spots', default=os.path.expanduser('~/backups/new-haven-prod/full-region-2026-09-29/fork-shots/23-reshoot/reshoot-spots.json'))
    ap.add_argument('--region', default=os.path.expanduser('~/.cache/nh-tree-shapes/run/data/world/region'))
    a = ap.parse_args()
    stages = json.load(open(a.stages))
    avoid = [(s['x'], s['z']) for s in json.load(open(a.spots))]
    keep_client()
    r = Rcon(25696, 'treestest')
    if 'SmokeBot' not in r.cmd('list'): raise SystemExit('the shot client did not come online')
    result = dict(season=a.season, step_days=a.step_days, day_ticks=DAY, fields=[])
    rule = r.cmd('gamerule randomTickSpeed'); result['randomTickSpeed'] = rule
    try:
        for i, spec in enumerate(a.species):
            key, biome = spec.split(':', 1)
            sid = stages[key]['id']
            x0, z0 = home(a.biomes, biome, avoid, avoid[0])
            box = (x0 - 16, z0 - 16, x0 + 16, z0 + 16)
            r.cmd('forceload add %d %d %d %d' % box)
            r.cmd('fill %d %d %d %d %d %d minecraft:stone' % (x0 - 10, Y - 3, z0 - 10, x0 + 10, Y - 3, z0 + 10))
            for yy in (Y - 2, Y - 1): r.cmd('fill %d %d %d %d %d %d minecraft:dirt' % (x0 - 10, yy, z0 - 10, x0 + 10, yy, z0 + 10))
            r.cmd('fill %d %d %d %d %d %d minecraft:grass_block' % (x0 - 10, Y - 1, z0 - 10, x0 + 10, Y - 1, z0 + 10))
            for yy in range(Y, Y + 40, 8): r.cmd('fill %d %d %d %d %d %d minecraft:air' % (x0 - 10, yy, z0 - 10, x0 + 10, min(yy + 7, Y + 39), z0 + 10))
            sites = [(x0 + dx, z0 + dz) for dx in (-6, 0, 6) for dz in (-6, 0, 6)][:a.per]
            for x, z in sites:
                rep = r.cmd('dt settree %d %d %d %s JP' % (x, Y - 1, z, sid))
                if 'Success' not in rep: print('settree failed', key, rep[:100])
                r.cmd('dt fertility %d %d %d 15' % (x, Y - 1, z))
            keep_client(); r.cmd('gamemode creative SmokeBot')
            r.cmd('tp SmokeBot %d %d %d' % (x0, Y + 12, z0))
            r.cmd('season set %s' % a.season)
            field = dict(key=key, id=sid, biome=biome, x=x0, z=z0, steps=[])
            for step in range(a.steps + 1):
                if step:
                    keep_client(); r.cmd('gamemode creative SmokeBot'); r.cmd('tp SmokeBot %d %d %d' % (x0, Y + 12, z0))
                    t = time.time(); since = int(t)
                    r.cmd('tick sprint %d' % int(a.step_days * DAY))
                    while True:                            # the server logs the end of a sprint with its rate
                        log = subprocess.run(['docker', 'logs', '--since', str(since), 'nh-dev-trees-b'], capture_output=True, text=True)
                        m = re.search(r'Sprint completed with ([\d,.]+) ticks per second', log.stdout + log.stderr)
                        if m: break
                        if time.time() - t > 3600: raise SystemExit('sprint did not finish within an hour')
                        time.sleep(3)
                    sprint_s = time.time() - t
                else:
                    sprint_s = 0
                r.cmd('save-all flush'); time.sleep(1)
                w = World(a.region)
                hs = []
                for x, z in sites:
                    top = 0
                    for yy in range(Y + 45, Y - 1, -1):
                        b = w.block(x, yy, z) or ''
                        if b.endswith('_branch') or 'trunk' in b: top = yy - Y + 1; break
                    hs.append(top)
                field['steps'].append(dict(days=round(step * a.step_days, 2), heights=hs, sprint_s=round(sprint_s, 1)))
                print('%-14s day %5.1f  trunk heights %s  (sprint %.0f s)' % (key, step * a.step_days, hs, sprint_s), flush=True)
            result['fields'].append(field)
            r.cmd('fill %d %d %d %d %d %d minecraft:air' % (x0 - 10, Y - 3, z0 - 10, x0 + 10, Y - 1, z0 + 10))
            for yy in range(Y, Y + 48, 8): r.cmd('fill %d %d %d %d %d %d minecraft:air' % (x0 - 12, yy, z0 - 12, x0 + 12, yy + 7, z0 + 12))
            r.cmd('forceload remove %d %d %d %d' % box)
    finally:
        r.cmd('tick sprint stop'); r.cmd('gamemode spectator SmokeBot')
        json.dump(result, open(a.out, 'w'), indent=1)
    print('wrote', a.out)


if __name__ == '__main__':
    main()
