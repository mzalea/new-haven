"""Add the fourth column, "with biome mix", to the tree brief's sixteen habitat sections: the frames from a
fresh shot run, a fourth row in the same-chunks numbers table, a third kinds-of-tree strip, and the legend count.

usage: brief_mix.py <brief_dir> <shots_dir> <world-after-mix.json> [--publish-copy DIR]
Writes <brief_dir>/index.html in place (keep a copy first) and files-mix.json beside it listing the new images.
"""
import argparse
import json
import os
import re
import shutil
import subprocess

LABEL = 'With biome mix (arborist and geographer table)'


def strip_chart(kind, tot, title):
    rows = []; y = 0
    for k, n in kind[:14]:
        pc = n / tot * 100
        rows.append('<g transform="translate(0,%d)"><text x="-6" y="11" text-anchor="end">%s</text><rect x="0" y="0" width="%.1f" height="13" fill="var(--new)"/><text x="%.1f" y="11">%.1f%%</text></g>' % (y, k, pc * 9, pc * 9 + 6, pc)); y += 15
    rest = tot - sum(n for _, n in kind[:14])
    if rest > 0:
        rows.append('<g transform="translate(0,%d)"><text x="-6" y="11" text-anchor="end">%d others</text><rect x="0" y="0" width="%.1f" height="13" fill="var(--old)"/><text x="%.1f" y="11">%.1f%%</text></g>' % (y, len(kind) - 14, rest / tot * 900, rest / tot * 900 + 6, rest / tot * 100)); y += 15
    return '<div class="chart"><h3>%s</h3><svg viewBox="0 0 640 %d" width="100%%" role="img"><g transform="translate(130,6)" font-size="12">%s</g></svg></div>' % (title, y + 12, '\n'.join(rows))


def nice(k):
    return k.replace('_', ' ')


def biome_section(matrix, census):
    """The world's biomes from the census, and what stands in each under the new table."""
    rows = [r for r in census['rows'] if not r['is_water'] and r['wild_chunks'] >= 500]
    out = []
    for r in rows[:28]:
        e = matrix.get(r['biome'])
        if not e:
            mix = 'no trees'
        else:
            d = e['decision']; sig = d['signature']
            rest = [nice(k) for k, _ in d['canopy'] if k != sig]; edge = [nice(k) for k, _ in d['edge']]
            mix = '<b>%s</b>%s%s' % (nice(sig), ', ' + ', '.join(rest) if rest else '', ' <small>rare: ' + ', '.join(edge) + '</small>' if edge else '')
        out.append('<tr><td>%s</td><td class="n">%.1f%%</td><td class="n">%.1f</td><td>%s</td><td><small>%s</small></td></tr>' % (
            nice(r['biome'][11:]), r['land_pct'], r['trees_per_wild_chunk'] + r['bare_per_wild_chunk'], mix,
            (e['arborist'] or {}).get('notes', '') if e and e['why'].startswith('both agree') else (e or {}).get('why', '')))
    return ('<h2>Trees by biome</h2>\n'
            '<p>This is the live world, every chunk anyone has generated, one pixel per chunk, coloured by the biome at the surface (%s land chunks, '
            '%d biomes). It is the first count of what the world actually contains: one continent with a Mediterranean north, a warm temperate '
            'heartland, a glacier in the south with rings of tundra and taiga around it, rainforest in the east, savanna and mangroves in the west, '
            'and beaches on a quarter of the land. The white boxes are the sixteen wild patches below; the yellow rings are the bases.</p>\n'
            '<figure><img src="img/biome-map.png" alt="Surface biome of every chunk in the live world"><figcaption>Surface biome per chunk, with the legend in order of size</figcaption></figure>\n'
            '<p>Which trees stand together in each biome was decided from this map and the biome\'s climate, by an arborist\'s pass (what grows '
            'together in that climate) and a geographer\'s pass (which belt it sits in, what it borders, how high it is), merged so that no two '
            'neighbouring biomes share their signature tree. Each biome has one tree you can name on sight, two or three companions, and one or two rare ones. '
            'Spruce was in 25 biomes before; nothing is in more than 13 now. The biggest biomes:</p>\n'
            '<table><tr><th>biome</th><th class="n">share of land</th><th class="n">trees per chunk today</th><th>signature, then companions</th><th>why</th></tr>\n%s\n</table>\n'
            '<p class="note">Five trees the experts asked for do not exist yet (holm oak, stone pine, sweet chestnut, teak, alder); the table names a stand-in for each until it does.</p>\n'
            % ('{:,}'.format(census['land_chunks']), sum(1 for r in census['rows'] if not r['is_water']), '\n'.join(out)))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('brief'); ap.add_argument('shots'); ap.add_argument('after'); ap.add_argument('--publish-copy')
    ap.add_argument('--matrix'); ap.add_argument('--census'); ap.add_argument('--map')
    a = ap.parse_args()
    img = os.path.join(a.brief, 'img', 'mix'); os.makedirs(img, exist_ok=True)
    have = set()
    for f in os.listdir(a.shots):
        if f.endswith('.png'): shutil.copy2(os.path.join(a.shots, f), os.path.join(img, f)); have.add(f[:-4])
    p = json.load(open(a.after))
    path = os.path.join(a.brief, 'index.html'); h = open(path).read()
    if '.grid4{' not in h:
        h = h.replace('.grid3{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}',
                      '.grid3{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}.grid4{display:grid;grid-template-columns:repeat(4,1fr);gap:10px}')
        h = h.replace('{.pair,.grid2,.grid3{grid-template-columns:1fr}', '{.pair,.grid2,.grid3,.grid4{grid-template-columns:1fr}')
    n_rows = 0; n_legend = 0
    for name, patch in p['patches'].items():
        for view, word in (('air', 'from the air'), ('eye', 'standing in it')):
            spot = 'hab-%s-%s' % (name, view)
            if spot not in have: continue
            m = re.search(r'<div class="grid3">(<figure><img src="img/prod/%s\.png".*?)</div>' % re.escape(spot), h, re.S)
            if not m: continue
            alt = re.search(r'alt="([^"]*) today', m.group(1)).group(1)
            row = '<div class="grid4">%s<figure><img src="img/mix/%s.png" alt="%s after, %s, biome mix"><figcaption>%s, %s</figcaption></figure></div>' % (
                m.group(1), spot, alt, view, LABEL, word)
            h = h[:m.start()] + row + h[m.end():]; n_rows += 1
        kinds = ', '.join('%s %d' % (k.replace('_', ' '), n) for k, n in patch['kinds'][:4])
        m = re.search(r'(<span class="legend">\d[\d,]* trees after in the 8 x 8 chunks)( · mix:[^·<]*)?( · <code>[^<]*</code></span></h3><div class="grid4"><figure><img src="img/prod/hab-%s-air)' % re.escape(name), h)
        if m:
            h = h[:m.start()] + m.group(1) + ' · mix: %d trees (%s)' % (patch['trees'], kinds) + m.group(3) + h[m.end():]; n_legend += 1
    # same-chunks table: a fourth row
    row = '<tr><td>With biome mix</td><td class="n">%d</td><td class="n">%d</td><td class="n">%s</td><td class="n">%d</td><td class="n">%s</td></tr>' % (
        p['after']['leaves']['median'], p['after']['leaves']['p95'], '{:,}'.format(p['after']['leaves']['total']), p['after']['wood']['median'], '{:,}'.format(p['after']['wood']['total']))
    h = re.sub(r'(<tr><td>After</td>.*?</tr>)(<tr><td>With biome mix</td>.*?</tr>)?', lambda m: m.group(1) + row, h, count=1, flags=re.S)
    # kinds strip: a third chart after "Kinds of tree after, wild patches"
    new_kind = [(k.replace('_', ' '), n) for k, n in p['new_kind']]; tot = sum(n for _, n in new_kind)
    chart = strip_chart(new_kind, tot, 'Kinds of tree with biome mix, wild patches')
    h = re.sub(r'<div class="chart"><h3>Kinds of tree with biome mix, wild patches</h3>.*?</div>', '', h, count=1, flags=re.S)
    m = re.search(r'<div class="chart"><h3>Kinds of tree after, wild patches</h3>.*?</svg></div>', h, re.S)
    if m: h = h[:m.end()] + '\n' + chart + h[m.end():]
    if a.matrix and a.census and a.map:
        shutil.copy2(a.map, os.path.join(a.brief, 'img', 'biome-map.png'))
        h = re.sub(r'<h2>Trees by biome</h2>.*?(?=<h2>)', '', h, count=1, flags=re.S)
        h = h.replace('<h2>The sixteen wild patches</h2>', biome_section(json.load(open(a.matrix)), json.load(open(a.census))) + '<h2>The sixteen wild patches</h2>', 1)
    old_hab = 'three ways at the same camera: today on prod, the first one-for-one replant that left bare roots bare, and the regen replant that is now the plan.'
    new_hab = ('four ways at the same camera: today on prod, the first one-for-one replant that left bare roots bare, the regen replant, and regen with the '
               'biome mix (the species table the arborist and the geographer built from a census of the whole world).')
    h = h.replace(old_hab, new_hab)
    open(path, 'w').write(h)
    files = sorted('img/mix/%s.png' % n for n in have)
    json.dump({f: f for f in files}, open(os.path.join(a.brief, 'files-mix.json'), 'w'))
    if a.publish_copy: subprocess.run(['rsync', '-a', '--delete', a.brief.rstrip('/') + '/', a.publish_copy], check=True)
    print('habitat rows rebuilt', n_rows, 'legends', n_legend, 'mix files', len(files))


if __name__ == '__main__':
    main()
