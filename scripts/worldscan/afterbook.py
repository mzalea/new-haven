"""The tree book of what the server will hold: every Dynamic Trees species in the version that ships
(the "After" tab of tree-viewer.html), written for a reader who does not know the game.

usage: afterbook.py [out dir]        default: <world copy>/tree-book-after

Reads the version store (tree_versions.py). Retakes the pictures of a species only when its trees, its
textures or the page code changed; NH_WORKERS sets how many browsers run at once (default 3).
Writes one page per tree, an introduction, a roster, tree-book.pdf, book.md and book.json.
"""
import datetime
import hashlib
import json
import os
import sys
from concurrent.futures import ThreadPoolExecutor

from PIL import Image, ImageDraw

import paths
import textures
import tree_versions as tv
import treebook
import treetargets
from treebook import BG, INK, MUTED, PAD, RULE, W, font, text_block
from treeviewer import bark_ref, raw_rgba

ORDER = ('redone', 'new', '', 'fixed')
STATE = {'redone': 'Redesigned', 'new': 'New', '': 'Not reworked yet', 'fixed': 'Not reworked yet'}
STATE_LONG = {'redone': 'Redesigned at real size; grown on the test server',
              'new': 'New growing tree, fixed-shape scenery until now; grown on the test server',
              '': 'As it stands in the world today (%s standing); shape not reworked yet',
              'fixed': 'Missing from the world today because of a fault; this is how it returns once fixed; shape not reworked yet'}
PALMS = ('palm', 'coconut')


def refresh_textures(index, tex):
    """Look every texture up again, so a fix to the lookup reaches trees recorded before it."""
    for key, entry in index.items():
        for x in entry['versions']:
            meta = json.load(open(os.path.join(tv.STORE, key, 'v%d.json' % x['v'])))
            textures.add_pack((meta.get('source') or {}).get('pack'))
    for n in tex:
        ref = bark_ref(n) if n.endswith('_branch') else textures.leaf_texture_ref(n)
        tex[n] = raw_rgba(textures.texture(ref)) if ref else None


def payload(key, n):
    js = open(os.path.join(tv.STORE, key, 'v%d.js' % n)).read()
    return json.loads(js[js.index('{'):js.rindex(')')])


_rules = None


def placement(sid):
    """Where the worldgen table in the treepack puts a species, by biome name, so placement changes show on the page."""
    global _rules
    if _rules is None:
        # the table being edited for the overhaul comes first, then whatever treepack paths.py points at
        for cand in (os.path.expanduser('~/worktrees/new-haven/trees-realsize/mods/newhaven-trees/src/trees/newhaven/world_gen/default.json'),
                     os.path.join(paths.PACK_SRC, 'trees', 'newhaven', 'world_gen', 'default.json')):
            if os.path.isfile(cand): _rules = json.load(open(cand)); break
        else: _rules = []
    hits = []
    for rule in _rules:
        sp = (rule.get('apply') or {}).get('species')
        names = list(sp['random']) if isinstance(sp, dict) and 'random' in sp else [sp] if isinstance(sp, str) else []
        if sid not in names: continue
        sel = rule.get('select'); sel = sel.get('name') if isinstance(sel, dict) else sel        # a rule selects by a name, a list of names, or a tag
        for n in (sel if isinstance(sel, list) else [sel] if sel else []):
            hits.append(n.split(':')[-1].replace('_', ' ').replace('.*', '...'))
    return ', '.join(hits)


def facts_for(key, entry, targets):
    x = [v for v in entry['versions'] if v['v'] == entry['after_v']][0]
    meta = json.load(open(os.path.join(tv.STORE, key, 'v%d.json' % x['v'])))
    p = payload(key, x['v'])
    grown = x['id'].startswith('newhaven:nh_')          # one tree with its younger stages, not a sample from a world
    target = treetargets.target_for(key, targets)
    notes = []
    if target: notes.append(('Our aim', target['form'].split('; becomes')[0]))
    if meta['notes'].get('result'): notes.append(('Where it stands', meta['notes']['result']))
    if key in PALMS: notes.append(('Not drawn correctly', 'the crown is shown as a small block of leaves; in the game it is a ring of fronds several metres across'))
    placed = placement(entry['versions'][0]['id'])
    if placed: notes.append(('Placed by worldgen in', placed))
    fresh = treetargets.verdicts(key, meta['stats'], targets, 4 if grown else 2)                         # against today's targets, not those of the day it was recorded
    verdicts = {k: v for k, v in fresh.items() if not (key in PALMS and k == 'width')}                   # the fronds are not in the measured width
    state = STATE_LONG[entry['change']]
    if '%s' in state: state %= format(p.get('world', 0), ',')
    where = 'on the flat test ground' if grown else 'in its real surroundings'
    return dict(key=key, title=entry['label'].title(), state=STATE[entry['change']], change=entry['change'], grown=grown, version=x['v'],
                subtitle='%s.    Wood: %s' % (state, ', '.join(x['drops'])), wood=x['drops'], notes=notes,
                world=p.get('world', 0), sampled=p['sampled'], biomes=[] if grown else p.get('biomes', []), stats=meta['stats'],
                verdicts=verdicts, targets_met=treetargets.met(verdicts), target=target,
                real=treetargets.real_for(key), ratio=treetargets.size_ratio(key, x['height']),
                height=x['height'], width=x['width'], trunk=x['trunk'], full_height=x['height'], full='full grown' if grown else 'typical',
                cols=('youngest', 'mid growth', 'full grown') if grown else None,
                captions=dict(lineup=('Side view: youngest to full grown. The last two are two full-grown trees of the same recipe, so they differ a little.' if grown else 'Side view: six trees, smallest to largest.') +
                              ' Grey lines every 5 m. The small figure is a person, 1.8 m tall.',
                              quads=['%s %s' % ('Youngest stage' if grown else 'Smallest tree', where), 'The same, from a person standing nearby',
                                     '%s %s' % ('Full grown' if grown else 'Largest tree', where), 'The same, from a person standing nearby']),
                samples=meta['samples'], page='%s.png' % key)


def intro(counts, out, places=0):
    """The first page: what the book is, what we ask, and how to read it."""
    blocks = [
        ('What this is', [
            'New Haven is a shared Minecraft world. Everything in it is built from cubes one metre on a side, called blocks, and a player stands 1.8 m tall. '
            'Its trees grow over time from a seed: the trunk thickens, the branches lengthen, and a felled tree gives logs in proportion to its wood.',
            'We are rebuilding these trees so that each one stands at close to its real height and can be told from the others by its outline alone. '
            'This book shows the %d growing trees the world will hold once that work is merged, in their current state.' % sum(counts.values())]),
        ('What we would like from you', [
            '1.  Outline. Is each tree recognisable as its species? Trunk against crown, the height where the branches start, the shape of the crown.',
            '2.  Size. Are height, crown width and trunk width believable for a mature tree? Do the younger stages look like younger trees of that species?',
            '3.  Model species. Each page names the real tree we compared against. Tell us where that choice is wrong or too vague.',
            '4.  The set as a whole. Trees that look too alike, and trees you would expect in these woods that are missing.']),
        ('The three states in this book', [
            'Redesigned (%d). Rebuilt at real size and grown on a test server. These show what we are aiming for.' % counts['redone'],
            'New (%d). Fruit trees, a riverbank tree and two palms that were fixed-shape scenery until now, rebuilt as growing trees.' % counts['new'],
            'Not reworked yet (%d). Shown as they are today: %d stand in the world now, and %d are missing from it because of a fault and return with their '
            'old shape once it is fixed. Expect most of these to be too small. They are next, and your notes on them are just as useful.'
            % (counts[''] + counts['fixed'], counts[''], counts['fixed'])]),
        ('Limits of the medium', [
            'A trunk can be 1, 2 or 3 m wide at the base, no more. Branches thin in steps of an eighth of a metre.',
            'Crowns much wider than about 25 m are not possible. The tallest tree we have grown so far is 51 m.',
            'Leaves are 1 m cubes. Outline and mass can be shown; needles, twigs and drooping foliage cannot.']),
    ] + ([('The world the trees stand in', [
            'After the list of trees come %d real places from the world, each drawn beside the redesigned trees at one scale: '
            'buildings players have put up, a rock face, a shoreline and the tallest trees standing today. They are there so a tree '
            'can be judged against what will stand next to it.' % places])] if places else []) + [
        ('How to read a page', [
            'Side view. Six trees at true scale beside a 1.8 m person. For redesigned and new trees they run from young to full grown, ending with two full-grown trees; for the rest, six different trees from the world.',
            'Leaves removed. The same six, showing trunk thickness and branch structure.',
            'In its surroundings, and from a person standing nearby. The second is taken at eye height, 1.62 m.',
            'The table gives the measured figures. "Our target" is what we were aiming for: green is on target, red is off.',
            'The real-tree figures are our own rough numbers and are part of what we ask you to check.']),
        ('Not drawn correctly here', [
            'Palm crowns are drawn as a small block of leaves. In the game they are a ring of fronds several metres across.',
            'Fruit is not drawn. Apple, cherry and walnut grow fruit among the leaves; coconuts hang from the trunk.']),
    ]
    im = Image.new('RGB', (W, 2600), BG); dr = ImageDraw.Draw(im); y = PAD
    dr.text((PAD, y), 'New Haven tree book', font=font(52, 'Bold'), fill=INK); y += 74
    dr.text((PAD + 3, y), 'The %d growing trees planned for the server. Review copy, %s.' % (sum(counts.values()),
            datetime.date.today().strftime('%-d %B %Y')), font=font(24), fill=MUTED); y += 60
    for head, paras in blocks:
        dr.text((PAD, y), head, font=font(26, 'Bold'), fill=INK); y += 44
        for para in paras:
            y = text_block(dr, (PAD, y), para, font(22), INK, 1500) + 10
        y += 22
    im.crop((0, 0, W, y + PAD)).save(os.path.join(out, '00-introduction.png'))
    return blocks


def roster(book, out):
    """The second page: every tree on one table."""
    cols = [('Tree', 250), ('State', 200), ('Real tree compared against', 540), ('Real height', 170), ('Height', 100), ('Crown', 100), ('Trunk', 100), ('Wood', 0)]
    im = Image.new('RGB', (W, 140 + 36 * (len(book) + 2) + 2 * PAD), BG); dr = ImageDraw.Draw(im); y = PAD
    dr.text((PAD, y), 'The trees at a glance', font=font(40, 'Bold'), fill=INK); y += 62
    dr.text((PAD + 2, y), 'Height, crown and trunk are in metres as measured in the game: the full-grown tree for redesigned and new trees, the typical tree for the rest.',
            font=font(20), fill=MUTED); y += 48
    x = PAD
    for label, cw in cols:
        dr.text((x, y), label, font=font(18, 'Bold'), fill=MUTED); x += cw
    y += 30; dr.line((PAD, y, W - PAD, y), fill=RULE, width=2); y += 8
    for f in book:
        cells = [f['title'], f['state'], f['real']['species'].split(';')[0].split(', for example')[0], f['real']['mature_height'].split(' tall')[0].split(',')[0],
                 '%g' % f['height'], 'fronds' if f['key'] in PALMS else '%g' % f['width'], '%.3g' % f['trunk'], ', '.join(f['wood'])]
        x = PAD
        for i, (cell, (_, cw)) in enumerate(zip(cells, cols)):
            dr.text((x, y), cell, font=font(19, 'Bold' if i == 0 else 'Regular'), fill=INK if i != 1 or f['change'] in ('redone', 'new') else MUTED); x += cw
        y += 36
    im.crop((0, 0, W, y + PAD)).save(os.path.join(out, '01-roster.png'))


def main():
    out = os.path.abspath(sys.argv[1]) if len(sys.argv) > 1 else os.path.join(paths.WORLD, 'tree-book-after')
    os.makedirs(out, exist_ok=True)
    index, tex, targets = tv.load('index.json', {}), tv.load('textures.json', {}), treetargets.load_targets()
    tv.annotate(index)
    refresh_textures(index, tex)
    tv.save('index', index, 'index'); tv.save('textures', tex, 'textures'); tv.write_viewer()
    keys = sorted((k for k in index if index[k]['after'] == 'dt'), key=lambda k: (ORDER.index(index[k]['change']), k))
    book = [facts_for(k, index[k], targets) for k in keys]
    code = ''.join(hashlib.sha1(open(os.path.join(tv.HERE, f), 'rb').read()).hexdigest() for f in ('afterbook.py', 'treebook.py', 'versionviewer.py'))
    cache_path = os.path.join(out, '.pages.json')
    cache = json.load(open(cache_path)) if os.path.isfile(cache_path) else {}

    def one(f):
        key, n = f['key'], f['version']
        p = payload(key, n)
        stamp = hashlib.sha1((json.dumps(p, sort_keys=True) + json.dumps({k: tex.get(k) for k in p['names']}, sort_keys=True) + code +
                              json.dumps({k: v for k, v in f.items() if k != 'samples'}, sort_keys=True, default=str)).encode()).hexdigest()
        page_path = os.path.join(out, f['page'])
        if cache.get(key) == stamp and os.path.isfile(page_path): return key, stamp, False
        tv.shoot(key, n, p)
        shots_dir = os.path.join(tv.STORE, key, 'v%d' % n, 'shots')
        shots = {v[0]: Image.open(os.path.join(shots_dir, v[0] + '.png')).convert('RGB') for v in treebook.views_for(p)}
        treebook.page('newhaven:' + key, p, shots, f).save(page_path)
        return key, stamp, True

    with ThreadPoolExecutor(int(os.environ.get('NH_WORKERS', 3))) as ex:
        results = list(ex.map(one, book))
    redrawn = [k for k, _, did in results if did]
    counts = {c: sum(1 for f in book if f['change'] == c) for c in ORDER}
    # real places for scale (scalescenes.py), when they have been drawn
    scenes_dir, places = os.path.join(paths.WORLD, 'scale-scenes'), []
    if os.path.isfile(os.path.join(scenes_dir, 'scenes.json')):
        for i, s in enumerate(json.load(open(os.path.join(scenes_dir, 'scenes.json')))):
            name = '02-place-%d.png' % (i + 1)
            Image.open(os.path.join(scenes_dir, '%s.png' % s['id'])).save(os.path.join(out, name)); places.append((name, s['title']))
    text = intro(counts, out, len(places))
    roster(book, out)
    front = ['00-introduction.png', '01-roster.png'] + [name for name, _ in places]
    keep = {f['page'] for f in book} | set(front)
    for f in os.listdir(out):
        if f.endswith('.png') and f not in keep: os.remove(os.path.join(out, f))
    pages = [Image.open(os.path.join(out, f)).convert('RGB') for f in front + [f['page'] for f in book]]
    pages[0].save(os.path.join(out, 'tree-book.pdf'), save_all=True, append_images=pages[1:], resolution=150)
    json.dump(dict(scale='1 block = 1 metre; the person is 1.8 m tall', stats_order='min, 25th percentile, median, 75th percentile, max',
                   note='Real-tree figures are approximate, from general knowledge.', trees=book), open(os.path.join(out, 'book.json'), 'w'), indent=1)
    md = ['# New Haven tree book', '']
    for head, paras in text:
        md += ['## ' + head, ''] + [('- ' if len(paras) > 1 else '') + p for p in paras] + ['']
    if places: md += ['## Places for scale', ''] + ['- [%s](%s)' % (title, name) for name, title in places] + ['']
    md += ['## The trees', '', '| Tree | State | Real tree compared against | Real height | Height | Crown | Trunk | Wood |', '|---|---|---|---|---:|---:|---:|---|']
    for f in book:
        md.append('| [%s](%s) | %s | %s | %s | %g | %g | %.3g | %s |' % (f['title'], f['page'], f['state'], f['real']['species'], f['real']['mature_height'],
                  f['height'], f['width'], f['trunk'], ', '.join(f['wood'])))
    open(os.path.join(out, 'book.md'), 'w').write('\n'.join(md) + '\n')
    json.dump({k: s for k, s, _ in results}, open(cache_path, 'w'))
    print('%d trees; redrew %d (%s); %s' % (len(book), len(redrawn), ', '.join(redrawn) or 'nothing changed', os.path.join(out, 'tree-book.pdf')))


if __name__ == '__main__':
    main()
