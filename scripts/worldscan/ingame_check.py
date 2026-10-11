"""Ask the scratch server what each sample tree is and what it drops.

usage: ingame_check.py <plan.json> <container> <result.md> [--fell] [--batch 8]

Per sample tree: `dt gettree` must report the species coverage.py predicted.
With --fell, an end crystal beside the trunk is damaged so it explodes (no
entity ticking needed to set it off), and the item types lying within 24
blocks afterwards are listed. Neighbouring trees fall too, so the check is
"the predicted log is among the drops", not "only that log". Commands go in small batches with a pause
between them so the server tick stays healthy (large probe bursts have tripped
the watchdog before).
"""
import argparse
import json
from collections import Counter
import re
import subprocess
import sys
import time


def rcon(container, cmd):
    # one string after "--": rcon-cli would otherwise read negative coordinates as flags
    p = subprocess.run(['docker', 'exec', container, 'rcon-cli', '--', cmd], capture_output=True, text=True, timeout=60)
    if p.returncode != 0:
        raise RuntimeError('rcon %s failed: %s' % (cmd, p.stderr.strip() or p.stdout.strip()))
    return re.sub(r'\x1b\[[0-9;]*m|§.', '', p.stdout).strip()


def species_id(display):
    """gettree prints the display name: a lang key for treepack species, a title for stock ones."""
    if display is None: return None
    m = re.match(r'species\.([a-z_]+)\.([a-z_]+)$', display)
    if m: return '%s:%s' % (m.group(1), m.group(2))
    return 'dynamictrees:' + display.strip().lower().replace(' ', '_')


def items_near(container, x, y, z):
    out = rcon(container, 'execute as @e[type=item,x=%d,y=%d,z=%d,distance=..24] run data get entity @s Item' % (x, y, z))
    return dict(Counter(re.findall(r'id: "([^"]+)"', out)))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('plan'); ap.add_argument('container'); ap.add_argument('out')
    ap.add_argument('--fell', action='store_true')
    ap.add_argument('--batch', type=int, default=8)
    a = ap.parse_args()
    plan = json.load(open(a.plan))
    rows, raw = [], []
    for i, s in enumerate(plan['samples']):
        x, y, z = s['x'], s['y'], s['z']
        rcon(a.container, 'forceload add %d %d' % (x, z))
        time.sleep(1)
        got = rcon(a.container, 'dt gettree %d %d %d' % (x, y, z))
        raw.append('%d,%d,%d gettree -> %s' % (x, y, z, got.splitlines()[0] if got else ''))
        m = re.search(r'Species:\s*(.+?)\s+JoCode:', got)
        seen = species_id(m.group(1)) if m else None
        row = dict(**s, seen_species=seen, species_ok=(seen == s['species']))
        if a.fell:
            rcon(a.container, 'kill @e[type=item,x=%d,y=%d,z=%d,distance=..24]' % (x, y, z))
            rcon(a.container, 'summon minecraft:end_crystal %d %d %d {ShowBottom:0b}' % (x + 1, y + 2, z))
            rcon(a.container, 'damage @e[type=minecraft:end_crystal,limit=1,sort=nearest,x=%d,y=%d,z=%d] 50 minecraft:generic' % (x + 1, y + 2, z))
            time.sleep(7)          # felled trees are entities until they land
            counts = items_near(a.container, x, y, z)
            row['dropped'] = {k: v for k, v in counts.items() if k.endswith('_log') or k.endswith('_wood') or k.endswith('_seed')}
            row['drop_ok'] = s['log'] in counts
        rows.append(row)
        rcon(a.container, 'forceload remove %d %d' % (x, z))
        if (i + 1) % a.batch == 0: time.sleep(3)
    ok_sp = sum(r['species_ok'] for r in rows)
    md = ['# In-game check', '', 'Species matched for %d of %d sample trees.' % (ok_sp, len(rows)), '']
    if a.fell:
        md += ['Drop matched for %d of %d.' % (sum(r.get('drop_ok', False) for r in rows), len(rows)), '']
    md += ['| x y z | Predicted species | Seen | How | Predicted log | Dropped |', '|---|---|---|---|---|---|']
    for r in rows:
        md.append('| %d %d %d | %s | %s | %s | %s | %s |' % (r['x'], r['y'], r['z'], r['species'], r['seen_species'], r['how'],
                                                          r['log'], json.dumps(r.get('dropped', '')) if a.fell else '-'))
    md += ['', '## Raw', ''] + ['    ' + l for l in raw]
    open(a.out, 'w').write('\n'.join(md) + '\n')
    print('\n'.join(md[:5]))
    return 0 if ok_sp == len(rows) and (not a.fell or all(r['drop_ok'] for r in rows)) else 1


if __name__ == '__main__':
    sys.exit(main())
