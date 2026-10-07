"""Check a zoned replant against the Stage 0 rules, from the plan and the saved world.

usage: verify_zones.py <area.json> <old-heights.json> <static.json> <planted.json> <zones.json> --region DIR [--out report.json]

- every planted tree stands: its root block is rooty soil and the block above is a branch (read from the region files)
- claim and ring: each new tree is the same kind as the old tree on its spot (replant.KIND), never a cousin
- played and claim/ring: no tree is planted where none stood (bare roots stay bare)
Counts per zone: old standing trees, old bare roots, new trees, and how many stand in the world.
"""
import argparse
import json
from collections import Counter, defaultdict

from camfix import World
import replant


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('area'); ap.add_argument('old'); ap.add_argument('static'); ap.add_argument('planted'); ap.add_argument('zones')
    ap.add_argument('--region', required=True); ap.add_argument('--out')
    a = ap.parse_args()
    z = json.load(open(a.zones)); Z = {tuple(c): k for k in ('played', 'ring', 'claim') for c in z[k]}
    zone = lambda x, zz: Z.get((x >> 4, zz >> 4), 'wild')
    old = json.load(open(a.old)); kept = json.load(open(a.planted))['kept']
    by_spot = {(q['x'], q['z']): q for q in old}
    for t in json.load(open(a.static)):                    # fixed-shape trees stood too: same kind is their own kind
        if replant.cut(t): by_spot[(t['x'], t['z'])] = dict(x=t['x'], z=t['z'], trunk=t['species'], height=t['height'])
    w = World(a.region)
    stats = defaultdict(Counter); problems = []
    for q in old: stats[zone(q['x'], q['z'])]['old standing' if q['height'] > 0 else 'old bare'] += 1
    for s in kept:
        zn = zone(s['x'], s['z']); st = stats[zn]; st['new'] += 1
        root, above = w.block(s['x'], s['y'], s['z']) or '', w.block(s['x'], s['y'] + 1, s['z']) or ''
        if 'rooty' in root and (above.endswith('_branch') or 'trunk' in above): st['standing'] += 1
        else: st['not standing'] += 1; problems.append(dict(s, problem='not standing', zone=zn, root=root, above=above))
        q = by_spot.get((s['x'], s['z']))
        if zn in ('claim', 'ring', 'played') and (q is None or q['height'] == 0):
            st['planted where no tree stood'] += 1; problems.append(dict(s, problem='planted where no tree stood', zone=zn))
        if zn in ('claim', 'ring') and q is not None and q['height'] > 0:
            was = replant.KIND.get(q['trunk']) or replant.KIND.get(q['trunk'].split('_with_')[0])
            if was and was != s['key']: st['kind changed'] += 1; problems.append(dict(s, problem='kind changed', zone=zn, was=was))
            else: st['same kind'] += 1
    rep = dict(zones={k: dict(v) for k, v in stats.items()}, problems=problems, problem_count=len(problems))
    for k in ('claim', 'ring', 'played', 'wild'):
        if k in stats: print('%-7s %s' % (k, dict(stats[k])))
    print('problems: %d' % len(problems))
    if a.out: json.dump(rep, open(a.out, 'w'), indent=1)


if __name__ == '__main__':
    main()
