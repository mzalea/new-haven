"""Predict what every existing tree drops under a treepack, before and after a change.

usage: coverage.py <trees.npz> <logs.json> <dynamictrees.jar> <before src dir> <after src dir> <out dir>
       [--played-ticks 1200] [--min-trees 50] [--min-blocks 500] [--hubs 6]

Re-implements the Dynamic Trees 1.7.2 lookup from its bytecode:
  species  = root block entity species, when its family matches the trunk;
             else the first species of the trunk's family whose common_override
             biome pattern matches; else the family's common species
  table    = <family ns>:trees/branches/<family>/<species ns>/<species path>,
             else <family ns>:trees/branches/<family>
This is a model. ingame-test.sh checks it against a running server.

A log counts as obtainable in the played world when it has at least
--min-trees source trees or --min-blocks placed log blocks in chunks players
have spent --played-ticks near. Exit status 1 when any in-scope log fails.
"""
import argparse
import glob
import json
import os
import re
import sys
import zipfile
from collections import Counter, defaultdict

import numpy as np

NO_TREE = '(no trunk)'
NO_DROP = '(drops nothing)'


def rl(s, default_ns):
    return s if ':' in s else default_ns + ':' + s


class Pack:
    """Families, species and branch loot tables from the DT jar plus one treepack dir."""

    def __init__(self, dt_jar, src):
        self.families, self.species, self.tables, self.warnings = {}, {}, {}, []
        with zipfile.ZipFile(dt_jar) as z:
            for n in z.namelist():
                if n.endswith('.json'): self._add(n, lambda n=n: z.read(n))
        for p in glob.glob(os.path.join(src, '**', '*.json'), recursive=True):
            self._add(os.path.relpath(p, src).replace(os.sep, '/'), lambda p=p: open(p, 'rb').read())
        self.by_family = defaultdict(list)
        for sid, s in sorted(self.species.items()):
            self.by_family[s['family']].append(sid)
        self.family_by_path = {}
        for fid in self.families:
            self.family_by_path.setdefault(fid.split(':')[1], fid)

    def _add(self, name, read):
        m = re.match(r'trees/([^/]+)/(families|species)/([^/]+)\.json$', name)
        t = re.match(r'data/([^/]+)/loot_table/trees/branches/(.+)\.json$', name)
        if not m and not t: return
        try:
            doc = json.loads(read())
        except (json.JSONDecodeError, UnicodeDecodeError) as e:
            self.warnings.append('unreadable %s: %s' % (name, e)); return
        if t:
            self.tables[t.group(1) + ':' + t.group(2)] = doc
        elif m.group(2) == 'families':
            fid = m.group(1) + ':' + m.group(3)
            doc['common_species'] = rl(doc.get('common_species', m.group(3)), m.group(1))
            self.families[fid] = doc
        else:
            if 'family' not in doc: return
            doc['family'] = rl(doc['family'], m.group(1))
            self.species[m.group(1) + ':' + m.group(3)] = doc

    def trunk_family(self, trunk):
        m = re.match(r'dynamictrees:(?:stripped_)?(.+)_branch$', trunk)
        return self.family_by_path.get(m.group(1)) if m else None

    def resolve_species(self, stored, trunk, biome):
        fam = self.trunk_family(trunk)
        if stored and stored in self.species:
            sfam = self.species[stored]['family']
            # TreeLogMigration (newhaven-core) rebuilds a mismatched trunk into
            # the stored species' family on chunk load.
            if fam and sfam != fam: return stored, sfam, 'migrated'
            if fam: return stored, fam, 'stored'
        if not fam: return None, None, 'no trunk'
        hits = []
        for sid in self.by_family[fam]:
            ov = self.species[sid].get('common_override')
            pat = ov.get('name') if isinstance(ov, dict) else None
            if pat and re.fullmatch(pat, biome): hits.append(sid)
        if len(hits) > 1:
            self.warnings.append('%s: %s all claim biome %s; first by id is used' % (fam, hits, biome))
        if hits: return hits[0], fam, 'biome override'
        return self.families[fam]['common_species'], fam, 'common'

    def logs_for(self, species, family):
        ns, path = family.split(':')
        sns, spath = species.split(':')
        table = self.tables.get('%s:%s/%s/%s' % (ns, path, sns, spath)) or self.tables.get('%s:%s' % (ns, path))
        if table is None: return []
        out = []
        for pool in table.get('pools', []):
            for e in pool.get('entries', []):
                if not any(f.get('function') == 'dynamictrees:multiply_logs_count' for f in e.get('functions', [])):
                    continue
                if not all(self._passes(c, species) for c in e.get('conditions', []) + pool.get('conditions', [])):
                    continue
                if e.get('type') == 'dynamictrees:item_by_species':
                    item = e.get('name_by_species', {}).get(species)
                    if item: out.append(rl(item, 'minecraft'))
                elif e.get('type') == 'minecraft:item':
                    out.append(rl(e['name'], 'minecraft'))
                else:
                    self.warnings.append('entry type %s not modelled' % e.get('type'))
        return out

    def _passes(self, cond, species):
        c = cond.get('condition')
        if c == 'dynamictrees:species_matches': return re.fullmatch(cond.get('name', ''), species) is not None
        self.warnings.append('condition %s not modelled, treated as true' % c)
        return True


def resolve_all(pack, t):
    """Per-tree (species, log) under one pack, resolved once per distinct combination."""
    combo = t['species'].astype(np.int64) * 1000003 + t['trunk'].astype(np.int64) * 1009 + t['biome']
    uniq, first, inv = np.unique(combo, return_index=True, return_inverse=True)
    sp_out, log_out, how_out = [], [], []
    for i in first:
        stored = str(t['species_names'][t['species'][i]])
        trunk = str(t['trunk_names'][t['trunk'][i]])
        biome = str(t['biome_names'][t['biome'][i]])
        sp, fam, how = pack.resolve_species(stored, trunk, biome)
        if how == 'migrated' and not re.match(r'dynamictrees:.*_branch$', trunk): sp = None
        if sp is None:
            sp_out.append(stored or NO_TREE); log_out.append(NO_TREE); how_out.append('no trunk'); continue
        logs = pack.logs_for(sp, fam)
        sp_out.append(sp); log_out.append(logs[0] if logs else NO_DROP); how_out.append(how)
        if len(logs) > 1: pack.warnings.append('%s drops several logs %s; first is mapped' % (sp, logs))
    return np.array(sp_out)[inv], np.array(log_out)[inv], np.array(how_out)[inv]


def find_hubs(chunks, n, radius=1500, min_ticks=72000):
    """Greedy clusters of chunks with over an hour of play, heaviest first."""
    c = chunks[(chunks[:, 3] == 1) & (chunks[:, 2] >= min_ticks)]
    x, z, w = c[:, 0] * 16 + 8, c[:, 1] * 16 + 8, c[:, 2].astype(float)
    hubs, free = [], np.ones(len(c), bool)
    while free.any() and len(hubs) < n:
        i = np.flatnonzero(free)[np.argmax(w[free])]
        near = free & (np.hypot(x - x[i], z - z[i]) <= radius)
        hubs.append(dict(x=int(np.average(x[near], weights=w[near])), z=int(np.average(z[near], weights=w[near])),
                         hours=round(float(w[near].sum()) / 72000, 1), chunks=int(near.sum())))
        free &= ~near
    return sorted(hubs, key=lambda h: -h['hours'])


def nearest(x, z, mask, hub):
    if not mask.any(): return None
    return int(np.hypot(x[mask] - hub['x'], z[mask] - hub['z']).min())


def fmt(v):
    return '-' if v is None else format(v, ',')


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for a in ('trees', 'logs', 'dt_jar', 'before', 'after', 'out'): ap.add_argument(a)
    ap.add_argument('--played-ticks', type=int, default=1200)
    ap.add_argument('--min-trees', type=int, default=50)
    ap.add_argument('--min-blocks', type=int, default=500)
    ap.add_argument('--hubs', type=int, default=6)
    a = ap.parse_args()
    t = np.load(a.trees)
    scope = [r['id'] for r in json.load(open(a.logs))['logs']
             if r['id'].endswith('_log') and ':stripped_' not in r['id'] and not r['nether']]
    os.makedirs(a.out, exist_ok=True)
    x, z = t['x'], t['z']
    played = t['inhabited'] >= a.played_ticks
    hubs = find_hubs(t['chunks'], a.hubs)

    res = {}
    for label, src in (('before', a.before), ('after', a.after)):
        pack = Pack(a.dt_jar, src)
        sp, log, how = resolve_all(pack, t)
        res[label] = dict(species=sp, log=log, how=how, pack=pack)

    # placed log blocks, per chunk
    visit = {(int(c[0]), int(c[1])): int(c[2]) for c in t['chunks']}
    lc = t['log_chunks']
    lplayed = np.array([visit.get((int(r[0]), int(r[1])), 0) >= a.played_ticks for r in lc], bool)
    lname = t['log_names'][t['log']]
    lx, lz = lc[:, 0] * 16 + 8, lc[:, 1] * 16 + 8

    md = ['# Tree drops, before and after', '',
          'Played world = chunks with at least %d ticks of player time. %s of %s trees are in it.'
          % (a.played_ticks, fmt(int(played.sum())), fmt(len(x))), '',
          '## Hubs', '', '| Hub | Block x, z | Play hours | Chunks over 1 h |', '|---|---|---:|---:|']
    for i, h in enumerate(hubs):
        md.append('| %d | %d, %d | %s | %d |' % (i + 1, h['x'], h['z'], h['hours'], h['chunks']))

    failed = []
    md += ['', '## Logs, played world', '',
           '| Log | Placed blocks | Trees before | Trees after | Result | '
           + ' | '.join('Hub %d nearest before / after' % (i + 1) for i in range(len(hubs))) + ' |',
           '|---|---:|---:|---:|---|' + '---:|' * len(hubs)]
    rows_world = []
    for lg in scope:
        mb, ma = res['before']['log'] == lg, res['after']['log'] == lg
        pl = lname == lg
        blocks = int(lc[pl & lplayed, 2].sum())
        nb, na = int((mb & played).sum()), int((ma & played).sum())
        ok = na >= a.min_trees or blocks >= a.min_blocks
        if not ok: failed.append(lg)
        cells = []
        for h in hubs:
            pb = nearest(lx, lz, pl, h)
            db = [d for d in (nearest(x, z, mb, h), pb) if d is not None]
            da = [d for d in (nearest(x, z, ma, h), pb) if d is not None]
            cells.append('%s / %s' % (fmt(min(db) if db else None), fmt(min(da) if da else None)))
        md.append('| %s | %s | %s | %s | %s | %s |' % (lg, fmt(blocks), fmt(nb), fmt(na), 'ok' if ok else 'MISSING', ' | '.join(cells)))
        rows_world.append('| %s | %s | %s | %s |' % (lg, fmt(int(lc[pl, 2].sum())), fmt(int(mb.sum())), fmt(int(ma.sum()))))
    md += ['', 'Nearest = blocks from the hub to the closest source (tree or placed log).', '',
           '## Logs, whole world', '', '| Log | Placed blocks | Trees before | Trees after |', '|---|---:|---:|---:|'] + rows_world

    md += ['', '## Species, played world / whole world', '',
           '| Species | Drops before | Drops after | Trees played | Trees world |', '|---|---|---|---:|---:|']
    pair = Counter(); pair_p = Counter()
    keys = np.char.add(np.char.add(np.char.add(res['after']['species'], '|'), np.char.add(res['before']['log'], '|')), res['after']['log'])
    for k, n in zip(*np.unique(keys, return_counts=True)): pair[str(k)] = int(n)
    for k, n in zip(*np.unique(keys[played], return_counts=True)): pair_p[str(k)] = int(n)
    for k, n in sorted(pair.items(), key=lambda kv: -kv[1]):
        s, b, af = k.split('|')
        md.append('| %s | %s | %s | %s | %s |' % (s, b, af, fmt(pair_p.get(k, 0)), fmt(n)))

    warns = sorted(set(res['before']['pack'].warnings + res['after']['pack'].warnings))
    pk = res['after']['pack']
    for fid in sorted(pk.families):
        ns, path = fid.split(':')
        if '%s:stripped_%s' % (ns, path) not in pk.tables:
            warns.append('no loot table %s:trees/branches/stripped_%s; stripped trunk sections drop nothing' % (ns, path))
    if warns: md += ['', '## Warnings', ''] + ['- ' + w for w in warns]
    md += ['', '## Result', '', ('FAIL, missing in the played world: ' + ', '.join(failed)) if failed else 'PASS, every in-scope log has a source in the played world.']

    open(os.path.join(a.out, 'compare.md'), 'w').write('\n'.join(md) + '\n')
    json.dump(hubs, open(os.path.join(a.out, 'hubs.json'), 'w'), indent=1)
    np.savez_compressed(os.path.join(a.out, 'resolved.npz'), x=x, y=t['y'], z=z, inhabited=t['inhabited'],
                        **{'%s_%s' % (l, k): res[l][k] for l in res for k in ('species', 'log', 'how')})
    print('\n'.join(md[-1:]))
    print('wrote', os.path.join(a.out, 'compare.md'))
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
