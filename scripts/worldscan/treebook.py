"""Compile the tree book: one page per species with pictures taken from tree-viewer.html plus the
measured numbers, as PNG pages, one PDF, and a book.json / book.md an agent can read.

usage: treebook.py <shapes.json> <tree-viewer.html> <out dir>
Needs firefox (headless) for the pictures. Only species whose trees or look changed are re-drawn;
NH_WORKERS sets how many browsers run at once (default 3).
"""
import hashlib
import re
import json
import os
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor

from PIL import Image, ImageDraw, ImageFont

import treetargets

FONT = '/usr/share/fonts/google-noto/NotoSans-%s.ttf'
W, PAD = 1800, 40
INK, MUTED, RULE, BG = (24, 26, 30), (98, 104, 114), (214, 218, 224), (255, 255, 255)
GOOD, BAD = (26, 127, 68), (190, 58, 46)
ROWS = (('Height above the soil', 'height', ' blocks'), ('Canopy width', 'width', ' blocks'), ('Trunk width at the base', 'base', ' blocks'),
        ('Logs when felled', 'logs', ''), ('Leaf blocks', 'leaves', ''), ('Leaf blocks per log', 'leaves_per_log', ''))

def font(size, weight='Regular'):
    return ImageFont.truetype(FONT % weight, size)


def shoot_sheet(html, name, views, shots_dir, extra='', prefix=None):
    """One headless browser run draws every picture of a species stacked in one page; cut it apart here."""
    spec = ','.join('%s:%dx%d:%d:%d' % (mode, w, h, tree, bare) for _, mode, (w, h), tree, bare in views)
    width, height = max(v[2][0] for v in views), sum(v[2][1] for v in views)
    with tempfile.TemporaryDirectory() as tmp:
        png = os.path.join(tmp, 'sheet.png')
        subprocess.run(['firefox', '--headless', '--no-remote', '--profile', tmp, '--window-size', '%d,%d' % (width, height),
                        '--screenshot', png, 'file://%s?species=%s&sheet=%s%s' % (html, name, spec, extra)],
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=300, check=True)
        sheet = Image.open(png).convert('RGB')
    if sheet.size[1] < height: raise RuntimeError('%s: sheet came back %dx%d, expected height %d' % (name, *sheet.size, height))
    shots, y = {}, 0
    for key, _, (w, h), _, _ in views:
        shots[key] = sheet.crop((0, y, w, y + h)); y += h
        shots[key].save(os.path.join(shots_dir, '%s%s.png' % (name + '_' if prefix is None else prefix, key)))
    return shots


def fit(im, width):
    return im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)


def text_block(d, xy, text, f, fill, width):
    """Draw wrapped text, return the y after it."""
    x, y = xy
    words, line = text.split(), ''
    for w in words:
        trial = (line + ' ' + w).strip()
        if d.textlength(trial, font=f) > width and line:
            d.text((x, y), line, font=f, fill=fill); y += f.size + 7; line = w
        else: line = trial
    if line: d.text((x, y), line, font=f, fill=fill); y += f.size + 7
    return y


def page(sid, d, shots, facts):
    """facts may carry title, subtitle, cols (names of the three figure columns), full (the word for the
    figure compared with the real tree), notes [(label, text)] and captions; the after-book uses them."""
    name = sid.split(':')[1]
    inner = W - 2 * PAD
    half = (inner - 20) // 2
    lineup, bare = fit(shots['lineup'], inner), fit(shots['bare'], inner)
    quads = [fit(shots[k], half) for k in ('terrain_small', 'eye_small', 'terrain_large', 'eye_large') if k in shots]
    qh = quads[0].height if quads else 0
    rows = (len(quads) + 1) // 2
    H = 520 + lineup.height + bare.height + rows * (qh + 56) + 120
    im = Image.new('RGB', (W, H), BG); dr = ImageDraw.Draw(im)
    y = PAD
    dr.text((PAD, y), facts.get('title') or name.replace('_', ' ').title(), font=font(46, 'Bold'), fill=INK)
    dr.text((PAD + 4, y + 62), facts.get('subtitle') or '%s    %s trees in the world    sample of %d measured%s' % (sid, format(facts['world'], ','),
            facts['sampled'], '    targets met: ' + facts['targets_met'] if facts['targets_met'] else ''),
            font=font(20), fill=MUTED)
    y += 104
    for label, text in facts.get('notes', []):
        y = text_block(dr, (PAD, y), label + ': ' + text, font(20), INK, inner)
    if facts['biomes']:
        y = text_block(dr, (PAD, y), 'Grows in: ' + ', '.join('%s (%s)' % (b.replace('_', ' '), format(n, ',')) for b, n in facts['biomes']), font(20), INK, inner)
    y += 8
    # measured numbers, with the target and a verdict where one is set
    names3 = facts.get('cols') or ('smallest', 'typical (median)', 'largest')
    cols = [('', 270), (names3[0], 125), (names3[1], 190), (names3[2], 125), ('our target', 250)]
    table_top = y
    x = PAD
    for label, cw in cols:
        dr.text((x, y), label, font=font(17, 'Bold'), fill=MUTED); x += cw
    y += 30; dr.line((PAD, y, PAD + 960, y), fill=RULE, width=2); y += 8
    for label, key, unit in ROWS:
        q = facts['stats'][key]; x = PAD
        scale = 1 / 8.0 if key == 'base' else 1
        cells = [label] + [('%d' % round(q[i] * scale) if q[i] * scale >= 1000 else '%.3g' % (q[i] * scale)) + unit for i in (0, 2, 4)]
        for i, (v, (_, cw)) in enumerate(zip(cells, cols)):
            dr.text((x, y), v, font=font(20, 'Bold' if i == 2 else 'Regular'), fill=INK); x += cw
        v = facts['verdicts'].get(key)
        if v: dr.text((x, y), '%s   %s' % (v['want'], v['verdict']), font=font(20, 'Bold'), fill=GOOD if v['ok'] else BAD)
        y += 32
    # real-world reference, right of the table
    ry = table_top
    if facts['real']['species']:
        real, height, form = facts['real']['species'], facts['real']['mature_height'], facts['real']['form']
        rx, rw = PAD + 1010, inner - 1010
        dr.text((rx, ry), 'Real tree for comparison (approximate)', font=font(17, 'Bold'), fill=MUTED); ry += 32
        ry = text_block(dr, (rx, ry), real, font(22, 'Bold'), INK, rw)
        if height: ry = text_block(dr, (rx, ry), 'Mature height: ' + height + '. In game: %g blocks %s, so about %s if one block is one metre.'
                                   % (facts.get('full_height', facts['stats']['height'][2]), facts.get('full', 'typical'), facts['ratio']), font(20), INK, rw)
        if form: ry = text_block(dr, (rx, ry), 'Form: ' + form + '.', font(20), INK, rw)
    y = max(y, ry) + 26

    def caption(t):
        nonlocal y
        dr.text((PAD, y), t, font=font(19, 'Bold'), fill=INK); y += 32
    cap = facts.get('captions', {})
    caption(cap.get('lineup') or 'Side view, smallest to largest. Grey lines every 5 blocks. The small figure is a player, 1.8 blocks tall.')
    im.paste(lineup, (PAD, y)); y += lineup.height + 22
    caption('Same trees with the leaves removed: trunk thickness and branch structure.')
    im.paste(bare, (PAD, y)); y += bare.height + 22
    titles = cap.get('quads') or ['Smallest sampled tree in its real surroundings', 'Smallest, from a player standing nearby', 'Largest sampled tree in its real surroundings', 'Largest, from a player standing nearby']
    for i, q in enumerate(quads):
        cx = PAD + (i % 2) * (half + 20)
        dr.text((cx, y), titles[i] if len(quads) == 4 else titles[i + 2], font=font(19, 'Bold'), fill=INK)
        im.paste(q, (cx, y + 32))
        if i % 2 == 1 or i == len(quads) - 1: y += qh + 56
    return im.crop((0, 0, W, y + PAD))


def views_for(d):
    """(key, mode, size, sample index, leaves off) for each picture on a species page."""
    v = [('lineup', 'lineup', (1800, 620), -1, 0), ('bare', 'lineup', (1800, 620), -1, 1)]
    have = [i for i, t in enumerate(d['trees']) if 'terrain' in t]
    if have:
        small, large = have[0], have[-1]
        if small != large:
            v += [('terrain_small', 'terrain', (1280, 860), small, 0), ('eye_small', 'eye', (1280, 860), small, 0)]
        v += [('terrain_large', 'terrain', (1280, 860), large, 0), ('eye_large', 'eye', (1280, 860), large, 0)]
    return v


def main():
    shapes_path, html, out = sys.argv[1], os.path.abspath(sys.argv[2]), os.path.abspath(sys.argv[3])   # firefox wants absolute paths
    shots_dir = os.path.join(out, 'shots'); os.makedirs(shots_dir, exist_ok=True)
    whole = json.load(open(shapes_path))
    doc, source = whole['species'], whole.get('source', {})
    look = open(html + '.key').read() if os.path.isfile(html + '.key') else ''
    me = hashlib.sha1(open(os.path.abspath(__file__), 'rb').read()).hexdigest()
    cache_path = os.path.join(out, '.pages.json')
    cache = json.load(open(cache_path)) if os.path.isfile(cache_path) else {}
    targets = treetargets.load_targets()
    order = sorted(doc, key=lambda s: -doc[s].get('world', 0))

    def facts_for(sid):
        d = doc[sid]; name = sid.split(':')[1]
        verdicts = treetargets.verdicts(name, d['stats'], targets)
        return dict(id=sid, world=d.get('world', 0), sampled=d['sampled'], biomes=d.get('biomes', []), stats=d['stats'],
                    ratio=treetargets.size_ratio(name, d['stats']['height'][2]),
                    target=treetargets.target_for(name, targets), verdicts=verdicts, targets_met=treetargets.met(verdicts),
                    real=treetargets.real_for(name),
                    samples=[dict(n=i + 1, x=t['x'], y=t['y'], z=t['z'], height=t['height'], width=t['width'], logs=t['logs'],
                                  leaves=len(t['leaves']), base_radius=t['base']) for i, t in enumerate(d['trees'])],
                    page='%s.png' % name, shots={v[0]: 'shots/%s_%s.png' % (name, v[0]) for v in views_for(d)})

    def one(sid):
        d = doc[sid]; name = sid.split(':')[1]
        key = hashlib.sha1((json.dumps(d, sort_keys=True) + look + me + json.dumps(treetargets.target_for(name, targets), sort_keys=True)).encode()).hexdigest()
        page_path = os.path.join(out, '%s.png' % name)
        if cache.get(sid) == key and os.path.isfile(page_path): return sid, key, False
        shots = shoot_sheet(html, name, views_for(d), shots_dir)
        page(sid, d, shots, facts_for(sid)).save(page_path)
        return sid, key, True

    with ThreadPoolExecutor(int(os.environ.get('NH_WORKERS', 3))) as ex:
        results = list(ex.map(one, order))
    redrawn = [sid.split(':')[1] for sid, _, did in results if did]
    cache = {sid: key for sid, key, _ in results}
    # pages for species that no longer exist would be stale: remove them
    keep = {'%s.png' % s.split(':')[1] for s in order}
    for f in os.listdir(out):
        if f.endswith('.png') and f not in keep: os.remove(os.path.join(out, f))
    book = [facts_for(sid) for sid in order]
    if redrawn or not os.path.isfile(os.path.join(out, 'tree-book.pdf')):
        pages = [Image.open(os.path.join(out, f['page'])).convert('RGB') for f in book]
        pages[0].save(os.path.join(out, 'tree-book.pdf'), save_all=True, append_images=pages[1:], resolution=150)
    json.dump(dict(scale='1 block = 1 metre; the player figure is 1.8 blocks tall', stats_order='min, 25th percentile, median, 75th percentile, max',
                   note='Trees are real blocks read from a world. Real-tree figures are approximate, from general knowledge.',
                   source=source, species=book), open(os.path.join(out, 'book.json'), 'w'), indent=1)
    md = ['# New Haven tree book', '',
          'Every Dynamic Trees species standing in this world, as it really is: the blocks were read from its region files.']
    if source:
        md += ['', 'World: `%s`  ' % source.get('region', ''), 'Treepack: `%s`  ' % source.get('pack', ''),
               '%s trees, %s bare roots (a root block with no tree on it).' % (format(source.get('trees', 0), ','), format(source.get('bare_roots', 0), ','))]
    md += ['', 'One page per species (`<name>.png`), all pages in `tree-book.pdf`, numbers in `book.json`, single pictures in `shots/`.', '',
          '## How to read a page', '',
          '- **Side view**: six real trees from smallest to largest at true scale. Grey lines are every 5 blocks. One block is one metre. The small figure is a player, 1.8 blocks tall.',
          '- **Leaves removed**: the same trees, showing trunk thickness (radius 1 to 8, where 8 is a full block) and branching.',
          '- **In its real surroundings**: the tree with the actual terrain and neighbouring trees around it. Ground is drawn as flat-coloured cubes.',
          '- **From a player standing nearby**: camera at eye height (1.62 blocks) with the game field of view of 70 degrees.',
          '- The table gives smallest, median and largest over the measured sample. Real-tree figures are approximate.',
          '- **Target** is what the species should measure (`scripts/worldscan/tree-targets.json`); green is on target, red is off.', '',
          '## Species', '', '| Species | Trees in world | Typical height | Typical width | Trunk width | Typical logs | Typical leaves | Targets met | Real tree | Real height |', '|---|---:|---:|---:|---:|---:|---:|---|---|---|']
    for f in book:
        st = f['stats']
        md.append('| [%s](%s) | %s | %g | %g | %.3g | %g | %g | %s | %s | %s |' % (f['id'].split(':')[1].replace('_', ' '), f['page'], format(f['world'], ','),
                  st['height'][2], st['width'][2], st['base'][2] / 8.0, st['logs'][2], st['leaves'][2], f['targets_met'] or '-', f['real']['species'], f['real']['mature_height']))
    open(os.path.join(out, 'book.md'), 'w').write('\n'.join(md) + '\n')
    json.dump(cache, open(cache_path, 'w'))
    print('%d species; redrew %d (%s); %s' % (len(order), len(redrawn), ', '.join(redrawn) or 'nothing changed', out))


if __name__ == '__main__':
    main()
