"""Keep every version of every tree: what it looked like, what it measured, what changed and why.

usage:
  tree_versions.py import-book <book dir> --summary TEXT [--only a,b] [--map old=new,...] [--status S] [--notes-json FILE]
  tree_versions.py add <species key> --shapes <shapes.json> --id <ns:species> --summary TEXT
                       [--seen TEXT] [--changed TEXT] [--result TEXT] [--status S]
  tree_versions.py set-status <species key> <n> <current|alternate|superseded|rejected>
  tree_versions.py drop <species key> <n> [<n> ...]     remove versions and renumber the rest
  tree_versions.py rebuild            rewrite the index, the viewer page and every history picture

The store is <world copy>/tree-versions/ (paths.WORLD) and the viewer is <world copy>/tree-viewer.html.
A version is one set of trees that was really grown and read back out of a world:
  <key>/v<N>.js        the sample trees, numbers, targets and notes, loaded by the viewer
  <key>/v<N>/recipe/   the treepack files that made it
  <key>/v<N>/shots/    side view, bare, in terrain, eye level
  <key>/history.png    the middle-sized tree of every version at one scale
Marking a version current moves the previous current one to superseded.
"""
import argparse
import datetime
import glob
import json
import os
import re
import shutil
import subprocess
import sys

import paths
import textures
import treebook
import treetargets
from treeviewer import bark_ref, mean_colour, raw_rgba

STORE = os.path.join(paths.WORLD, 'tree-versions')
VIEWER = os.path.join(paths.WORLD, 'tree-viewer.html')
HERE = os.path.dirname(os.path.abspath(__file__))
STATUSES = ('current', 'alternate', 'superseded', 'rejected')


def load(name, default):
    p = os.path.join(STORE, name)
    return json.load(open(p)) if os.path.isfile(p) else default


def save(name, obj, call):
    """Plain JSON for tools, plus a .js twin the page can load from file://."""
    os.makedirs(STORE, exist_ok=True)
    json.dump(obj, open(os.path.join(STORE, name + '.json'), 'w'), indent=1)
    open(os.path.join(STORE, name + '.js'), 'w').write('TREEVER.%s(%s);\n' % (call, json.dumps(obj, separators=(',', ':'))))


def species_key(sid):
    ns, path = sid.split(':')
    return 'static_' + path if ns == 'static' else re.sub(r'^nh_', '', path)


def payload(sid, d, tnames, tex):
    """One species from a shapes.json as the viewer wants it; fills tex with any texture it needs."""
    names = []
    def nid(n):
        if n not in names:
            names.append(n)
            if n not in tex:
                ref = bark_ref(n) if n.endswith('_branch') else textures.leaf_texture_ref(n)
                tex[n] = raw_rgba(textures.texture(ref)) if ref else None
        return names.index(n)
    kinds, kind_ix = [], {}
    def kid(i):                                   # terrain block id -> compact per-version id
        if i not in kind_ix:
            key = tnames[i]; n = key.split('|')[0]
            if n.endswith('_branch') and n.startswith('dynamictrees:'): k = ['b', nid(n), int(key.split('|')[1])]
            elif n.endswith('_leaves'): k = ['l', nid(n)]
            else: k = ['c'] + list(mean_colour(n) or (120, 120, 120))
            kind_ix[i] = len(kinds); kinds.append(k)
        return kind_ix[i]
    trees = []
    for t in d['trees']:
        row = dict(x=t['x'], y=t['y'], z=t['z'], height=t['height'], width=t['width'], logs=t['logs'], base=t['base'],
                   b=[[bx, by, bz, r, nid(n)] for bx, by, bz, r, n in t['branches']],
                   l=[[lx, ly, lz, nid(n)] for lx, ly, lz, n in t['leaves']])
        if 'terrain' in t:
            T = t['terrain']
            row['terrain'] = dict(R=T['R'], eye=T['eye'], stand=T['stand'], blocks=[[b[0], b[1], b[2], kid(b[3])] for b in T['blocks']])
        trees.append(row)
    return dict(id=sid, names=names, kinds=kinds, trees=trees, stats=d['stats'], sampled=d['sampled'],
                world=d.get('world', 0), biomes=d.get('biomes', []))


def copy_recipe(sid, pack, dest):
    """The treepack files behind a species, so an old version can be rebuilt."""
    os.makedirs(dest, exist_ok=True)
    path = sid.split(':')[1]
    found = []
    def take(pattern):
        for f in glob.glob(os.path.join(pack, 'trees', '*', pattern)):
            rel = os.path.relpath(f, pack)
            os.makedirs(os.path.dirname(os.path.join(dest, rel)), exist_ok=True)
            shutil.copy(f, os.path.join(dest, rel)); found.append(f)
    take('species/%s.json' % path); take('jo_codes/%s.txt' % path)
    for f in list(found):
        if f.endswith('.json') and '/species/' in f:
            sp = json.load(open(f))
            take('families/%s.json' % sp.get('family', ':').split(':')[-1])
            take('leaves_properties/%s.json' % sp.get('leaves_properties', ':').split(':')[-1])
    if not found:
        open(os.path.join(dest, 'README.txt'), 'w').write(
            '%s is defined by the Dynamic Trees mod itself (stock species), not by a treepack file.\nTreepack in use: %s\n' % (sid, pack))


def write_viewer():
    subprocess.run([sys.executable, os.path.join(HERE, 'versionviewer.py'), VIEWER], check=True, stdout=subprocess.DEVNULL)


def shoot(key, n, d):
    shots = os.path.join(STORE, key, 'v%d' % n, 'shots'); os.makedirs(shots, exist_ok=True)
    treebook.shoot_sheet(VIEWER, key, treebook.views_for(d), shots, extra='&v=%d' % n, prefix='')


def shoot_history(key):
    treebook.shoot_sheet(VIEWER, key, [('history', 'history', (1800, 720), -1, 0)], os.path.join(STORE, key), prefix='')


def add_version(index, tex, targets, key, sid, d, tnames, source, summary, notes, status, which=2):
    entry = index.setdefault(key, dict(label=key.replace('_', ' '), versions=[]))
    n = (entry['versions'][-1]['v'] + 1) if entry['versions'] else 1
    textures.add_pack(source.get('pack'))
    p = payload(sid, d, tnames, tex)
    name = sid.split(':')[1]
    verdicts = treetargets.verdicts(key, d['stats'], targets, which) or treetargets.verdicts(name, d['stats'], targets, which)
    p.update(verdicts=verdicts, targets_met=treetargets.met(verdicts), ratio=treetargets.size_ratio(key, d['stats']['height'][2]),
             real=treetargets.real_for(key), notes=notes, source=source)
    os.makedirs(os.path.join(STORE, key), exist_ok=True)
    open(os.path.join(STORE, key, 'v%d.js' % n), 'w').write('TREEVER.add(%s,%d,%s);\n' % (json.dumps(key), n, json.dumps(p, separators=(',', ':'))))
    json.dump(dict(species=sid, source=source, stats=d['stats'], verdicts=verdicts, notes=notes, summary=summary,
                   samples=[dict(n=i + 1, x=t['x'], y=t['y'], z=t['z'], height=t['height'], width=t['width'], logs=t['logs'],
                                 leaves=len(t['leaves']), base_radius=t['base']) for i, t in enumerate(d['trees'])]),
              open(os.path.join(STORE, key, 'v%d.json' % n), 'w'), indent=1)
    if source.get('pack'): copy_recipe(sid, source['pack'], os.path.join(STORE, key, 'v%d' % n, 'recipe'))
    if status == 'current':
        for x in entry['versions']:
            if x['status'] == 'current': x['status'] = 'superseded'
    entry['versions'].append(dict(v=n, status=status, date=datetime.date.today().isoformat(), summary=summary, id=sid,
                                  targets_met=p['targets_met'], height=d['stats']['height'][which], width=d['stats']['width'][which],
                                  trunk=d['stats']['base'][which] / 8.0, logs=d['stats']['logs'][which], leaves=d['stats']['leaves'][which]))
    return n


def drop(index, key, numbers):
    """Remove versions and close the gaps, so what is left is v1, v2, ... with no holes."""
    entry = index[key]
    for n in numbers:
        if not any(x['v'] == n for x in entry['versions']): sys.exit('%s has no v%d' % (key, n))
        entry['versions'] = [x for x in entry['versions'] if x['v'] != n]
        for f in ('v%d.js' % n, 'v%d.json' % n): os.remove(os.path.join(STORE, key, f))
        shutil.rmtree(os.path.join(STORE, key, 'v%d' % n), ignore_errors=True)
    for new, x in enumerate(sorted(entry['versions'], key=lambda x: x['v']), 1):
        old = x['v']
        if old == new: continue
        js = open(os.path.join(STORE, key, 'v%d.js' % old)).read()
        head = 'TREEVER.add(%s,%d,' % (json.dumps(key), old)
        if not js.startswith(head): sys.exit('unexpected start of %s/v%d.js' % (key, old))
        open(os.path.join(STORE, key, 'v%d.js' % new), 'w').write('TREEVER.add(%s,%d,' % (json.dumps(key), new) + js[len(head):])
        os.remove(os.path.join(STORE, key, 'v%d.js' % old))
        os.rename(os.path.join(STORE, key, 'v%d.json' % old), os.path.join(STORE, key, 'v%d.json' % new))
        if os.path.isdir(os.path.join(STORE, key, 'v%d' % old)): os.rename(os.path.join(STORE, key, 'v%d' % old), os.path.join(STORE, key, 'v%d' % new))
        x['v'] = new
    if entry['versions'] and not any(x['status'] == 'current' for x in entry['versions']): entry['versions'][-1]['status'] = 'current'
    if not entry['versions']:
        del index[key]; shutil.rmtree(os.path.join(STORE, key), ignore_errors=True)


# Fixed-shape trees after the overhaul: the Dynamic Trees species that replaces each, or why it stays.
STATIC_AFTER = {'birch': 'birch', 'spruce': 'spruce', 'mangrove': 'mangrove', 'dark_oak_with_acacia_leaves': 'dark_oak',
                'apple': 'apple', 'dark_cherry': 'dark_cherry', 'walnut': 'walnut', 'palm': 'palm', 'river': 'river',
                'jungle': 'kept: taller and wider than a Dynamic Tree can grow',
                'acacia': 'kept as undergrowth', 'oak': 'kept as undergrowth', 'oak_with_birch_leaves': 'kept as undergrowth',
                'cherry_with_mangrove_leaves': 'kept as undergrowth'}


def annotate(index):
    """What a player meets: the name Jade shows when looking at the tree, what it drops, and whether the tree is
    in prod today (now) and after the overhaul (after)."""
    from coverage import Pack
    packs = {}
    for key, entry in index.items():
        first_world = 0
        for x in entry['versions']:
            meta = json.load(open(os.path.join(STORE, key, 'v%d.json' % x['v'])))
            js = open(os.path.join(STORE, key, 'v%d.js' % x['v'])).read()
            p = json.loads(js[js.index('{'):js.rindex(')')])
            if x['v'] == entry['versions'][0]['v']: first_world = p.get('world', 0)
            sid, src = meta['species'], (meta.get('source') or {}).get('pack') or paths.PACK_SRC
            textures.add_pack(src)
            if sid.startswith('static:'):
                logs = sorted({n for n in p['names'] if n.endswith(('_log', '_wood'))})
                x['jade_block'] = ' / '.join(textures.display_name('block', n) or n for n in logs)
                x['jade_species'] = ''
                x['drops'] = [textures.display_name('block', n) or n for n in logs if n.endswith('_log')] or [x['jade_block']]
                continue
            pack = packs.setdefault(src, Pack(paths.dt_jar(), src))
            fam = pack.species.get(sid, {}).get('family', '')
            branch = 'dynamictrees:%s_branch' % fam.split(':')[-1]
            x['jade_block'] = textures.display_name('block', branch) or branch
            x['jade_species'] = textures.display_name('species', sid) or 'species.%s.%s' % tuple(sid.split(':'))
            drops = pack.logs_for(sid, fam) if fam else []
            x['drops'] = [textures.display_name('block', d) or textures.display_name('item', d) or d for d in drops] or ['nothing']
        v1, last = entry['versions'][0], [x for x in entry['versions'] if x['status'] != 'rejected'][-1]
        for f in ('state', 'why'): entry.pop(f, None)
        # now: what stands in prod today. after: what the server holds once the overhaul is merged.
        entry['now_v'], entry['after_v'], entry['change'] = v1['v'], last['v'], ''
        if key.startswith('static_'):
            twin = STATIC_AFTER[key[len('static_'):]]
            entry['now'], entry['now_why'] = 'static', 'placed once at world generation; does not regrow'
            if twin in index: entry['after'], entry['after_why'] = 'gone', 'replaced by the Dynamic Trees ' + index[twin]['label']
            else: entry['after'], entry['after_why'] = 'static', twin
        elif v1['id'].startswith('newhaven:nh_'):
            entry['now'], entry['now_why'] = '', 'not in prod'
            entry['after'], entry['after_why'], entry['change'] = 'dt', 'new Dynamic Tree', 'new'
        else:
            from_prod = v1['summary'].startswith('as it stands in the prod world')
            if not from_prod: entry['now'], entry['now_why'] = 'missing', 'defined, but none stand in the world'
            elif first_world < 1000:
                entry['now'], entry['now_why'] = 'broken', 'only %s standing in the world; the rest rot away at generation' % format(first_world, ',')
            else: entry['now'], entry['now_why'] = 'dt', '%s standing in the world' % format(first_world, ',')
            entry['after'] = 'dt'
            if last['id'].startswith('newhaven:nh_'): entry['after_why'], entry['change'] = last['summary'], 'redone'
            elif entry['now'] != 'dt': entry['after_why'], entry['change'] = 'stands again once the leaf bug is fixed; shape not reworked yet', 'fixed'
            else: entry['after_why'] = 'same shape as today; not reworked yet'


def finish(index, tex, todo):
    """Write index and textures, refresh the page, then take pictures for the versions just added."""
    annotate(index)
    save('index', index, 'index'); save('textures', tex, 'textures'); write_viewer()
    for key, n, d in todo:
        shoot(key, n, d)
    for key in sorted({k for k, _, _ in todo}):
        shoot_history(key)
    lines = ['# Tree versions', '', 'Open `../tree-viewer.html`. One row per version; pictures are in `<species>/v<N>/shots/`, the',
             'side-by-side history in `<species>/history.png`, the treepack files behind each in `<species>/v<N>/recipe/`.', '',
             '| Tree | Version | Status | Tall | Canopy | Trunk | Logs | Leaves | Targets | What it is |', '|---|---|---|---:|---:|---:|---:|---:|---|---|']
    for key in sorted(index):
        for x in index[key]['versions']:
            lines.append('| %s | v%d | %s | %g | %g | %.3g | %g | %g | %s | %s |' % (index[key]['label'], x['v'], x['status'], x['height'],
                         x['width'], x['trunk'], x['logs'], x['leaves'], x['targets_met'] or '-', x['summary']))
    open(os.path.join(STORE, 'README.md'), 'w').write('\n'.join(lines) + '\n')


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest='cmd', required=True)
    b = sub.add_parser('import-book'); b.add_argument('book'); b.add_argument('--summary', required=True)
    b.add_argument('--only'); b.add_argument('--map', default=''); b.add_argument('--status', default='current'); b.add_argument('--notes-json')
    a = sub.add_parser('add'); a.add_argument('key'); a.add_argument('--shapes', required=True); a.add_argument('--id', required=True)
    a.add_argument('--summary', required=True)
    for f in ('seen', 'changed', 'result'): a.add_argument('--' + f, default='')
    a.add_argument('--status', default='current')
    a.add_argument('--grown', action='store_true', help='the samples are one tree with its younger stages: score the largest, not the median')
    s = sub.add_parser('set-status'); s.add_argument('key'); s.add_argument('n', type=int); s.add_argument('status', choices=STATUSES)
    dr = sub.add_parser('drop'); dr.add_argument('key'); dr.add_argument('n', type=int, nargs='+')
    sub.add_parser('rebuild')
    args = ap.parse_args()
    index, tex, targets = load('index.json', {}), load('textures.json', {}), treetargets.load_targets()
    todo = []
    if args.cmd == 'import-book':
        doc = json.load(open(os.path.join(args.book, 'shapes.json')))
        rename = dict(m.split('=') for m in args.map.split(',') if m)
        only = set(args.only.split(',')) if args.only else None
        notes_by = json.load(open(args.notes_json)) if args.notes_json else {}
        for sid in sorted(doc['species'], key=lambda x: x.split(':')[1]):
            name = sid.split(':')[1]
            if only and name not in only: continue
            key = rename.get(name, species_key(sid))
            extra = notes_by.get(key, {})
            notes = dict(seen=extra.get('seen', ''), changed=extra.get('changed', ''), result=extra.get('result', ''))
            n = add_version(index, tex, targets, key, sid, doc['species'][sid], doc['terrain_names'], doc.get('source', {}),
                            extra.get('summary', args.summary), notes, extra.get('status', args.status))
            todo.append((key, n, doc['species'][sid])); print('%s v%d  (%s)' % (key, n, sid))
    elif args.cmd == 'add':
        doc = json.load(open(args.shapes))
        if args.id not in doc['species']: sys.exit('%s is not in %s (has: %s)' % (args.id, args.shapes, ', '.join(sorted(doc['species']))))
        notes = dict(seen=args.seen, changed=args.changed, result=args.result)
        n = add_version(index, tex, targets, args.key, args.id, doc['species'][args.id], doc['terrain_names'], doc.get('source', {}),
                        args.summary, notes, args.status, 4 if args.grown else 2)
        todo.append((args.key, n, doc['species'][args.id])); print('%s v%d  (%s)' % (args.key, n, args.id))
    elif args.cmd == 'drop':
        drop(index, args.key, args.n)
    elif args.cmd == 'set-status':
        for x in index[args.key]['versions']:
            if args.status == 'current' and x['status'] == 'current': x['status'] = 'superseded'
        hit = [x for x in index[args.key]['versions'] if x['v'] == args.n]
        if not hit: sys.exit('%s has no v%d' % (args.key, args.n))
        hit[0]['status'] = args.status
        todo = []
    finish(index, tex, todo)
    if args.cmd in ('set-status', 'rebuild', 'drop'):
        for key in (sorted(index) if args.cmd == 'rebuild' else [k for k in [args.key] if k in index]): shoot_history(key)
    print('store: %s   viewer: %s' % (STORE, VIEWER))


if __name__ == '__main__':
    main()
