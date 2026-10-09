"""Grow trees on the scratch server and capture their shapes.

usage: garden.py <run dir> <out.json> --species ns:a,ns:b,... [--copies 2] [--spacing 40] [--y 200]
                 [--rounds 80] [--pulses 150] [--settle 8] [--port 25696] [--password treestest]

The server must already be up (ingame-test.sh <pack> none none up) with <run dir> as its scratch dir.
Builds a dirt platform high above the terrain, plants every species --copies times as a sapling,
then feeds fertility and growth pulses until no tree has changed shape for --settle rounds. Along
the way it remembers every shape each tree passes through. At the end it plants six of those shapes
again beside the tree, from sapling size to full size: the growth stages, which are also the shapes
worldgen needs for its sizes 2 to 8 (written to the output as jo_lines). Ends with a save.

Seasonal growth scaling is switched off in the run dir's Dynamic Trees config first (with it on,
growth pulses do nothing on an empty test server), and so is biome suitability scaling unless
--biome-scaling is given, so every tree grows as it would in its ideal biome. Both are put back when the run ends.
"""
import argparse
import json
import math
import os
import re
import socket
import struct
import sys
import time

import paths

for cand in (os.path.dirname(paths.PACK_SRC), os.path.expanduser('~/worktrees/new-haven/trees-realsize/mods/newhaven-trees')):
    if os.path.isfile(os.path.join(cand, 'jocode.py')):
        sys.path.insert(0, cand); break
import jocode  # noqa: E402  (lives with the treepack)


# how far along (by branch blocks) each planted growth stage is; the last is the full tree
STAGES = (0.05, 0.14, 0.28, 0.48, 0.72, 1.0)
# the planted ages, by share of full height (written as `stages`; the by-volume picks above go to `stages_volume`)
HEIGHTS = (0.6, 0.7, 0.8, 0.9, 1.0)


class Rcon:
    """Minimal Source RCON client; one connection for the whole run."""

    def __init__(self, port, password, host='127.0.0.1'):
        self.sock = socket.create_connection((host, port), timeout=120)
        self.n = 0
        if self._send(3, password)[0] == -1: raise RuntimeError('RCON login refused')

    def _send(self, kind, body):
        self.n += 1
        data = struct.pack('<ii', self.n, kind) + body.encode() + b'\0\0'
        self.sock.sendall(struct.pack('<i', len(data)) + data)
        size = struct.unpack('<i', self._read(4))[0]
        raw = self._read(size)
        return struct.unpack('<i', raw[:4])[0], raw[8:-2].decode('utf-8', 'replace')

    def _read(self, n):
        buf = b''
        while len(buf) < n:
            chunk = self.sock.recv(n - len(buf))
            if not chunk: raise RuntimeError('RCON connection closed')
            buf += chunk
        return buf

    def cmd(self, text):
        return re.sub(r'§.', '', self._send(2, text)[1]).strip()


def set_config(run_dir, name, key, value):
    """Change one key in a Dynamic Trees config in the run dir; the server reloads it by itself. Returns the old value."""
    path = os.path.join(run_dir, 'data', 'config', name)
    text = open(path).read()
    m = re.findall(r'(?m)^\s*%s = (.*)$' % re.escape(key), text)
    if len(m) != 1: raise RuntimeError('%s not found once in %s' % (key, path))
    if m[0] != value: open(path, 'w').write(re.sub(r'(?m)^(\s*%s = ).*$' % re.escape(key), r'\g<1>%s' % value, text))
    return m[0]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('run_dir'); ap.add_argument('out')
    ap.add_argument('--species', required=True)
    ap.add_argument('--copies', type=int, default=2); ap.add_argument('--spacing', type=int, default=40)
    ap.add_argument('--y', type=int, default=200); ap.add_argument('--rounds', type=int, default=80)
    ap.add_argument('--pulses', type=int, default=150); ap.add_argument('--settle', type=int, default=8)
    ap.add_argument('--port', type=int, default=25696); ap.add_argument('--password', default='treestest')
    ap.add_argument('--origin', type=int, nargs=2, default=(0, 0), metavar=('X', 'Z'), help='corner of the platform; move it to plant a second batch')
    ap.add_argument('--biome-scaling', action='store_true', help='leave biome suitability scaling on (default: off, every biome counts as ideal)')
    a = ap.parse_args()
    species = [s for s in a.species.split(',') if s]
    # Season and biome both scale growth; on an empty test world that leaves trees stunted or frozen.
    # Grow at full strength instead: the result is the tree at its best, in the middle of its season.
    # The live values come back at the end, so later runs on this server (growth timing) see the real settings.
    full = [('dynamictrees-common.toml', 'enableSeasonalGrowthFactor', 'false'),
            ('dynamictrees-common.toml', 'enableSeasonalFruitProductionFactor', 'false')]
    if not a.biome_scaling: full.append(('dynamictrees-server.toml', 'scaleBiomeGrowthRate', '1.0'))
    was = [(name, key, set_config(a.run_dir, name, key, value)) for name, key, value in full]
    time.sleep(6)                                # the config watcher picks the change up
    a.boxes = []
    try:
        grow(a, species)
    finally:
        for name, key, value in was: set_config(a.run_dir, name, key, value)
        if a.boxes:                              # exactly the boxes this run added, after the final save
            r = Rcon(a.port, a.password)
            for box in a.boxes: r.cmd('forceload remove %d %d %d %d' % box)


def grow(a, species):
    r = Rcon(a.port, a.password)

    # one row per species, --copies trees along it
    half = a.spacing // 2
    ox, oz = a.origin
    width, depth = (a.copies + len(STAGES)) * a.spacing, len(species) * a.spacing     # room for the stage row beside each tree
    for z0 in range(oz, oz + depth + 16, 128):           # forceload takes at most 256 chunks per call
        for x0 in range(ox, ox + width + 16, 128):
            box = (x0 - 16, z0 - 16, min(x0 + 127, ox + width + 15), min(z0 + 127, oz + depth + 15))
            r.cmd('forceload add %d %d %d %d' % box); a.boxes.append(box)
    time.sleep(8)
    for z0 in range(oz, oz + depth, 64):                 # fill is limited to 32768 blocks per call
        for x0 in range(ox, ox + width, 64):
            r.cmd('fill %d %d %d %d %d %d minecraft:dirt' % (x0, a.y, z0, min(x0 + 63, ox + width - 1), a.y, min(z0 + 63, oz + depth - 1)))
    trees = []
    for si, sp in enumerate(species):
        for c in range(a.copies):
            x, z = ox + c * a.spacing + half, oz + si * a.spacing + half
            reply = r.cmd('dt settree %d %d %d %s' % (x, a.y, z, sp))
            if 'Successfully' not in reply: raise RuntimeError('could not plant %s: %s' % (sp, reply))
            trees.append(dict(species=sp, x=x, y=a.y, z=z, code='', history=[], quiet=0))

    def shape(t):
        m = re.search(r'JoCode:\s*(\S+)', r.cmd('dt gettree %d %d %d' % (t['x'], t['y'], t['z'])))
        return m.group(1) if m else ''

    start = time.time()
    for rnd in range(1, a.rounds + 1):
        for t in trees:
            if t['quiet'] >= a.settle: continue
            r.cmd('dt fertility %d %d %d 15' % (t['x'], t['y'], t['z']))
            r.cmd('dt growpulse %d %d %d %d' % (t['x'], t['y'], t['z'], min(a.pulses, max(2, int(1.22 ** rnd)))))   # small steps first, so the young shapes are seen
            code = shape(t)
            if not code: t['quiet'] = a.settle; t['dead'] = True; continue      # the tree destroyed itself
            t['quiet'] = t['quiet'] + 1 if code == t['code'] else 0
            if code != t['code']: t['history'].append(code)
            t['code'] = code
        live = [t for t in trees if t['quiet'] < a.settle]
        if rnd % 5 == 0 or not live:
            print('round %d (%.0fs): %d still growing; heights %s' % (rnd, time.time() - start, len(live),
                  ' '.join(str(jocode.measure(t['code'])['height']) if t['code'] else 'x' for t in trees)), flush=True)
        if not live: break
    # Growth stages: the shapes one tree passed through on its way up, evenly spread by size, then
    # planted again from their codes beside it. That row is what worldgen would place at each size.
    grown = [t for t in trees if t['code'] and not t.get('dead')]
    for t in grown: t['measure'] = jocode.measure(t['code'])
    stage_rows, stage_volume, histories, copy_histories = {}, {}, {}, {}
    for si, sp in enumerate(species):
        mine = [t for t in grown if t['species'] == sp]
        if not mine: continue
        best = max(mine, key=lambda t: t['measure']['blocks'])
        sized = [(jocode.measure(c)['blocks'], c) for c in best['history']]
        final = sized[-1][0]
        picks = []
        for frac in STAGES:
            code = min(sized, key=lambda bc: abs(bc[0] - frac * final))[1]
            if code not in picks: picks.append(code)
        stage_volume[sp] = picks
        # by height: the first shape to reach each share of the full height, then the full tree, so the
        # middle and mature ages are trees of a believable height rather than full height with a thin trunk
        tall = [(jocode.measure(c)['height'], c) for c in best['history']]
        full = tall[-1][0]
        picks = []
        for frac in HEIGHTS:
            code = next(c for h, c in tall if h >= frac * full)
            if code not in picks: picks.append(code)
        if tall[-1][1] not in picks: picks.append(tall[-1][1])
        stage_rows[sp] = picks; histories[sp] = best['history']
        # every copy's growth, the best first: the replant draws among them so one species is not one tree
        copy_histories[sp] = [t['history'] for t in sorted(mine, key=lambda t: -t['measure']['blocks']) if t['history']]
        for k, code in enumerate(picks):
            x, z = ox + (a.copies + k) * a.spacing + half, oz + si * a.spacing + half
            reply = r.cmd('dt settree %d %d %d %s %s' % (x, a.y, z, sp, code))
            if 'Successfully' not in reply: print('stage %d of %s did not plant: %s' % (k + 1, sp, reply))
    r.cmd('save-all flush')
    for t in trees: t.pop('history', None)
    # one shape per worldgen size 2..8, smallest stage to the full tree
    jo_lines = {sp: ['%d:%s' % (size, picks[min(len(picks) - 1, round((size - 2) * (len(picks) - 1) / 6))]) for size in range(2, 9)]
                for sp, picks in stage_rows.items()}
    json.dump(dict(species=species, rounds=rnd, pulses=a.pulses, trees=trees, stages=stage_rows, stages_volume=stage_volume, histories=histories, copy_histories=copy_histories, jo_lines=jo_lines), open(a.out, 'w'), indent=1)
    for t in trees:
        m = t.get('measure', {})
        print('%-28s at %3d,%3d  %s' % (t['species'], t['x'], t['z'], 'DESTROYED ITSELF' if t.get('dead') else
              'height %d reach %d path %d tips %d, %d stages planted beside it' % (m['height'], m['reach'], m['path'], m['tips'],
              len(stage_rows.get(t['species'], [])))))


if __name__ == '__main__':
    main()
