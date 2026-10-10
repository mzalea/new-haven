"""Fell one tree of every species on the scratch server and record its name and what it drops.

usage: droptest.py <treepack src> <out.json> [--only a,b] [--z0 0] [--tries 3] [--y 200] [--spacing 64] [--wait 15]
                   [--port 25696] [--password treestest]

The server must already be up with that treepack (ingame-test.sh <pack> none none up). For every
species in the treepack, and every stock Dynamic Trees species that grows in the overworld, two
trees are planted from the species' largest worldgen shape: one as it grows, and one with every
trunk and branch block swapped for the stripped block (what an axe does). An end crystal beside each
trunk is set off, and the items lying around afterwards are counted.

A species passes when the plain tree drops its family's log and the stripped tree drops the family's
stripped log. Those two logs are also the ones Jade shows as the drop, because Jade reads them from
the family and the server reads them from the loot table. The name the server prints for the species
is recorded too: a raw key such as species.newhaven.beech means the name is missing.

The scratch server multiplies drops by 16 and an explosion destroys part of them, so the counts say
"some" or "none", not how many logs a player gets.
A blast sometimes leaves no logs from a healthy tree, so a tree that dropped none is planted and felled
again, up to --tries times. The two undergrowth bushes are a single thin stem and drop sticks, not logs.
"""
import argparse
import json
import os
import re
import time
import zipfile

import paths
from garden import Rcon

SKIP = ('crimson', 'warped', 'mega_crimson', 'mega_warped')        # nether fungus


def rl(name, ns='minecraft'):
    return name if ':' in name else ns + ':' + name


def species_table(src):
    """{species id: (family id, log, stripped log, shape code or '')} for the treepack and the stock overworld species."""
    jar = zipfile.ZipFile(paths.dt_jar())
    def read(ns, kind, name, ext='.json'):
        p = os.path.join(src, 'trees', ns, kind, name + ext)
        if os.path.isfile(p): return open(p).read()
        try: return jar.read('trees/%s/%s/%s%s' % (ns, kind, name, ext)).decode()
        except KeyError: return None
    ids = ['dynamictrees:' + n.split('/')[-1][:-5] for n in jar.namelist()
           if n.startswith('trees/dynamictrees/species/') and n.endswith('.json') and n.split('/')[-1][:-5] not in SKIP]
    ids += ['newhaven:' + f[:-5] for f in sorted(os.listdir(os.path.join(src, 'trees/newhaven/species')))]
    out = {}
    for sid in ids:
        ns, name = sid.split(':')
        fam = rl(json.loads(read(ns, 'species', name))['family'], ns)
        f = json.loads(read(fam.split(':')[0], 'families', fam.split(':')[1]))
        codes = read(ns, 'jo_codes', name, '.txt') or ''
        best = max((l.split(':', 1) for l in codes.split() if ':' in l), key=lambda rc: int(re.sub(r'\D', '', rc[0]) or 0), default=(0, ''))[1]      # stock files mark some sizes with a star
        out[sid] = (fam, rl(f['primitive_log']), rl(f['primitive_stripped_log']), best)
    return out


def items_near(r, x, y, z):
    out = r.cmd('execute as @e[type=item,x=%d,y=%d,z=%d,distance=..28] run data get entity @s Item' % (x, y, z))
    counts = {}
    for obj in re.findall(r'\{[^{}]*\}', out):
        m, c = re.search(r'id: "([^"]+)"', obj), re.search(r'count: (\d+)', obj)
        if m: counts[m.group(1)] = counts.get(m.group(1), 0) + (int(c.group(1)) if c else 1)
    return counts


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('src'); ap.add_argument('out')
    ap.add_argument('--only', default='')
    ap.add_argument('--z0', type=int, default=0, help='move the whole grid along z, for a second run in the same world')
    ap.add_argument('--y', type=int, default=200); ap.add_argument('--spacing', type=int, default=64); ap.add_argument('--wait', type=int, default=15)
    ap.add_argument('--tries', type=int, default=3)
    ap.add_argument('--port', type=int, default=25696); ap.add_argument('--password', default='treestest')
    a = ap.parse_args()
    table = species_table(a.src)
    only = {s for s in a.only.split(',') if s}
    todo = [s for s in sorted(table) if not only or s in only or s.split(':')[1] in only]
    r = Rcon(a.port, a.password)
    y, cols, slot = a.y, 16, 0
    rows = [dict(species=sid, family=table[sid][0], expect_log=table[sid][1], expect_stripped=table[sid][2],
                 bush=len(table[sid][3]) <= 1, trees=[]) for sid in todo]

    def plant(row, kind):
        nonlocal slot
        fam, code = row['family'], table[row['species']][3]
        branch = 'dynamictrees:%s_branch' % fam.split(':')[1]
        x, z = (slot % cols) * a.spacing, a.z0 + (slot // cols) * a.spacing; slot += 1
        r.cmd('forceload add %d %d %d %d' % (x - 24, z - 24, x + 24, z + 24))
        time.sleep(1.5)
        # obsidian floor so the blast leaves somewhere for the drops to land; one layer of dirt for the root
        r.cmd('fill %d %d %d %d %d %d minecraft:obsidian' % (x - 24, y - 1, z - 24, x + 24, y - 1, z + 24))
        r.cmd('fill %d %d %d %d %d %d minecraft:dirt' % (x - 3, y, z - 3, x + 3, y, z + 3))
        planted = r.cmd(('dt settree %d %d %d %s %s' % (x, y, z, row['species'], code)).strip())
        seen = re.search(r'Species:\s*(.+?)\s+JoCode:', r.cmd('dt gettree %d %d %d' % (x, y, z)))
        tree = dict(kind=kind, x=x, z=z, planted='Successfully' in planted, name=seen.group(1) if seen else None, swapped=0)
        if kind == 'stripped':
            for radius in range(1, 25):
                for y0, y1 in ((y + 1, y + 24), (y + 25, y + 48)):       # a fill takes at most 32768 blocks
                    reply = r.cmd('fill %d %d %d %d %d %d dynamictrees:stripped_%s[radius=%d] replace %s[radius=%d]' % (
                        x - 16, y0, z - 16, x + 16, y1, z + 16, branch.split(':')[1], radius, branch, radius))
                    m = re.search(r'filled (\d+) block', reply)
                    if m: tree['swapped'] += int(m.group(1))
        row['trees'].append(tree)
        return tree

    def good(row, kind):
        want = row['expect_log'] if kind == 'plain' else row['expect_stripped']
        return any(t['kind'] == kind and t.get('dropped', {}).get(want, 0) > 0 for t in row['trees'])

    # A blast sometimes leaves no logs from a healthy tree, so a tree that dropped none is tried again,
    # three times in all. A missing loot table drops none every time.
    for attempt in range(a.tries):
        batch = [(row, kind, plant(row, kind)) for row in rows for kind in ('plain', 'stripped') if not good(row, kind)]
        if not batch: break
        print('attempt %d: %d trees planted' % (attempt + 1, len(batch)), flush=True)
        for row, kind, t in batch:
            r.cmd('kill @e[type=item,x=%d,y=%d,z=%d,distance=..28]' % (t['x'], y, t['z']))
            r.cmd('summon minecraft:end_crystal %d %d %d {ShowBottom:0b}' % (t['x'] + 1, y + 2, t['z']))
            r.cmd('damage @e[type=minecraft:end_crystal,limit=1,sort=nearest,x=%d,y=%d,z=%d] 50 minecraft:generic' % (t['x'] + 1, y + 2, t['z']))
        time.sleep(a.wait)                      # felled trees are entities until they land
        for row, kind, t in batch: t['dropped'] = items_near(r, t['x'], y, t['z'])
    for row in rows:
        row['name'] = row['trees'][0]['name']
        row['raw_name'] = bool(row['name']) and row['name'].startswith('species.')
        row['plain_ok'], row['stripped_ok'] = good(row, 'plain'), good(row, 'stripped')
    json.dump(rows, open(a.out, 'w'), indent=1)

    def shown(row, kind):
        best = max((t for t in row['trees'] if t['kind'] == kind), key=lambda t: sum(v for k, v in t.get('dropped', {}).items() if k.endswith(('_log', '_wood'))))
        logs = ', '.join('%s x%d' % (k.split(':')[1], v) for k, v in sorted(best['dropped'].items()) if k.endswith(('_log', '_wood')))
        tries = sum(1 for t in row['trees'] if t['kind'] == kind)
        if row['bush'] and not logs: return 'bush  ' + (', '.join(sorted(k.split(':')[1] for k in best['dropped'] if 'dirt' not in k)) or 'nothing')
        return ('ok    ' if good(row, kind) else 'FAIL  ') + (logs or 'no logs') + (' (try %d)' % tries if good(row, kind) and tries > 1 else '')

    print('\n%-32s %-30s %-38s %s' % ('species', 'name on the server', 'plain tree drops', 'stripped tree drops'))
    for row in rows:
        print('%-32s %-30s %-38s %s' % (row['species'], row['name'], shown(row, 'plain'), shown(row, 'stripped')))
    bad = [row['species'] for row in rows if not row['bush'] and not (row['plain_ok'] and row['stripped_ok'])]
    raw = [row['species'] for row in rows if row['raw_name']]
    print('\n%d species; drops wrong for %d (%s); name missing for %d (%s)' % (len(rows), len(bad), ', '.join(bad) or 'none', len(raw), ', '.join(raw) or 'none'))


if __name__ == '__main__':
    main()
