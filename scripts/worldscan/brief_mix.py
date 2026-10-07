"""Add the fourth column, "with biome mix", to the tree brief's sixteen habitat sections: the frames from a
fresh shot run, a fourth row in the same-chunks numbers table, a third kinds-of-tree strip, the legend counts,
the "Trees by biome" section with the map and the table, and the wording that the mix changes.

usage: brief_mix.py <brief_dir> <shots_dir> <world-after-mix.json> --matrix matrix.json --census biome-census.json
                    --map biome-map.png [--regen-shots DIR] [--planted wild-mix-planted.json] [--publish-copy DIR]
Run it on the v18 page (before any mix column); writes <brief_dir>/index.html in place and files-mix.json beside it.
Frames named hab-<patch>-<view>-v2.png are "clearer camera" frames: they go in an extra row, with the regen frame
of the same name from --regen-shots beside them.
"""
import argparse
import json
import os
import re
import shutil
import subprocess
from collections import Counter

LABEL = 'With biome mix (arborist and geographer table)'


def nice(k):
    return k.replace('_', ' ')


def strip_chart(kind, tot, title):
    rows = []; y = 0
    for k, n in kind[:14]:
        pc = n / tot * 100
        rows.append('<g transform="translate(0,%d)"><text x="-6" y="11" text-anchor="end">%s</text><rect x="0" y="0" width="%.1f" height="13" fill="var(--new)"/><text x="%.1f" y="11">%.1f%%</text></g>' % (y, k, pc * 9, pc * 9 + 6, pc)); y += 15
    rest = tot - sum(n for _, n in kind[:14])
    if rest > 0:
        rows.append('<g transform="translate(0,%d)"><text x="-6" y="11" text-anchor="end">%d others</text><rect x="0" y="0" width="%.1f" height="13" fill="var(--old)"/><text x="%.1f" y="11">%.1f%%</text></g>' % (y, len(kind) - 14, rest / tot * 900, rest / tot * 900 + 6, rest / tot * 100)); y += 15
    return '<div class="chart"><h3>%s</h3><svg viewBox="0 0 640 %d" width="100%%" role="img"><g transform="translate(130,6)" font-size="12">%s</g></svg></div>' % (title, y + 12, '\n'.join(rows))


def biome_section(matrix, census, sampled):
    """The world's biomes from the census, and what stands in each under the new table. Every sampled patch biome is
    in the table whatever its size."""
    rows = [r for r in census['rows'] if not r['is_water'] and (r['wild_chunks'] >= 500 or r['biome'] in sampled)]
    out = []
    for r in rows[:40]:
        e = matrix.get(r['biome'])
        if not e:
            mix = 'no trees'
        else:
            d = e['decision']; sig = d['signature']
            rest = [nice(k) for k, _ in d['canopy'] if k != sig]; edge = [nice(k) for k, _ in d['edge']]
            mix = '<b>%s</b>%s%s' % (nice(sig), ', ' + ', '.join(rest) if rest else '', ' <small>rare: ' + ', '.join(edge) + '</small>' if edge else '')
            if d.get('regrow') is not None: mix += ' <small>· bare roots regrown: %s</small>' % {0.0: 'none', 0.25: 'a quarter', 0.5: 'half'}.get(d['regrow'], d['regrow'])
        why = (e['arborist'] or {}).get('notes', '') if e and e['why'].startswith('both agree') else (e or {}).get('why', '')
        out.append('<tr><td>%s%s</td><td class="n">%.1f%%</td><td class="n">%.1f</td><td>%s</td><td><small>%s</small></td></tr>' % (
            nice(r['biome'][11:]), ' <small>(sampled below)</small>' if r['biome'] in sampled else '', r['land_pct'],
            r['trees_per_wild_chunk'] + r['bare_per_wild_chunk'], mix, why))
    return ('<h2>Trees by biome</h2>\n'
            '<p>This is the live world, every chunk anyone has generated, one pixel per chunk, coloured by the biome at the surface (%s land chunks, '
            '%d biomes). It is the first count of what the world actually contains: one continent with a Mediterranean north, a warm temperate '
            'heartland, a glacier in the south with rings of tundra and taiga around it, rainforest in the east, savanna and mangroves in the west, '
            'and beaches on a quarter of the land. The white boxes are the sixteen wild patches below; the yellow rings are the bases.</p>\n'
            '<figure><img src="img/biome-map.png" alt="Surface biome of every chunk in the live world"><figcaption>Surface biome per chunk, with the legend in order of size</figcaption></figure>\n'
            '<p>Which trees stand together in each biome was decided from this map and the biome\'s climate, by an arborist\'s pass (what grows '
            'together in that climate) and a geographer\'s pass (which belt it sits in, what it borders, how high it is), merged so that no two '
            'neighbouring biomes share their signature tree. Each biome gets one signature tree, two or three companions, and one or two rare ones; '
            'the signatures will only read on sight once the recipes give them their own shapes, which is listed under not done. '
            'Spruce was in 25 biomes before; nothing is in more than 13 now. The table also says how much of each biome\'s bare half grows back: '
            'none in open country (clearings, steppe, savanna, tundra, beaches), a quarter in light woods and broadleaf forest, half in the taigas, which stand almost empty today. '
            'Canopy trees count double against the rare ones, so a rare tree is about one in twenty of a stand.</p>\n'
            '<table><tr><th>biome</th><th class="n">share of land</th><th class="n">trees per chunk today (standing + bare)</th><th>signature, then companions</th><th>why</th></tr>\n%s\n</table>\n'
            '<p class="note">Five trees the experts asked for do not exist yet (holm oak, stone pine, sweet chestnut, teak, alder); the table names a stand-in for each until it does. '
            'Mangrove and white mangrove have a row but no working recipe yet (the fork\'s mangrove collapses seconds after it is placed), so the planner leaves every one of prod\'s mangroves standing for now. '
            'Jungle and big jungle use the stock Dynamic Trees shapes, which copy the vanilla jungle trees; the tall pole form from the arborist\'s first pass was dropped (7 October).</p>\n'
            % ('{:,}'.format(census['land_chunks']), sum(1 for r in census['rows'] if not r['is_water']), '\n'.join(out)))


WORDING = [
    # the plan is regen plus the mix, not one for one
    ('The forests get replaced with the same number of trees in the same places, drawn and grown by a reworked tree mod:',
     'The forests get replanted, drawn and grown by a reworked tree mod: one new tree where each old one stands, young trees on part of the bare roots in the woods, and the kinds chosen per biome from a census of the whole world;'),
    ('<div class="kpi"><b>1 : 1</b><span>new trees for old, same spots (4,677 for 4,729 around the four bases)</span></div>',
     '<div class="kpi"><b>1 : 1 + regen</b><span>a new tree where each old one stands, plus young trees on part of the bare roots (half in taiga, a quarter in other woods, none in open country)</span></div>'),
    ('Your claim, everything within two chunks of it, and anywhere you have spent an hour or more are left exactly as they are.',
     'Inside your claim and the two chunks around it, every tree comes back as the same kind in the same spot. Where you have spent an hour or more, only the trees still standing are replaced; the spots you cleared stay clear.'),
    ('Trees inside player claims, the 2-chunk ring around them, and chunks where a player has spent about an hour are unaffected by this change.',
     'Inside player claims and the 2-chunk ring around them the trees come back as the same kind, same spot. In chunks where a player has spent about an hour, only standing trees are replaced and cleared ground stays clear. Prod\'s giant jungle trees, beach palms and (for now) mangroves stay exactly as they are everywhere.'),
    ('<tr><td>Your base and claim</td><td colspan="2">Untouched. Claimed chunks plus a 2-chunk ring around them, and any chunk you have spent about an hour in, keep every tree exactly as it stands. Tree farms, orchards and decorative trees are safe.</td></tr>',
     '<tr><td>Your base and claim</td><td>Whatever stands there now.</td><td>Claimed chunks plus a 2-chunk ring around them get every tree back as the same kind in the same spot, redrawn by the new mod. Any chunk you have spent about an hour in keeps its layout: standing trees are replaced one for one, and ground you cleared stays clear. Tree farms, orchards and decorative trees keep their place and kind.</td></tr>'),
    ('<td>One new tree per old tree in the same spot, matched by kind where it has one. Ages mixed: about half mature, a third middle-aged, a few full-grown veterans.</td>',
     '<td>One new tree per old tree in the same spot, of the kinds the biome table gives that biome, plus young trees on part of the bare roots (half in taiga, a quarter in broadleaf forest and light woods, none in open country). Ages mixed: about half mature, a third middle-aged, a few full-grown veterans.</td>'),
    ('<li><b>Protection rule:</b> fix the one-hour check and replant the four bases again on the test copy, so played chunks really are left alone.</li>',
     '<li><b>Protection rule:</b> fix the one-hour check and replant the four bases again on the test copy under the decided rules (claims and ring: same kind, same spot; played chunks: standing trees only).</li>'),
    ('<p class="sub">Executive brief for the player review, 4 October 2026.', '<p class="sub">Executive brief for the player review, 4 October 2026, updated 7 October with the trees-by-biome table.'),
    ('three ways at the same camera: today on prod, the first one-for-one replant that left bare roots bare, and the regen replant that is now the plan.',
     'four ways at the same camera: today on prod, the first one-for-one replant that left bare roots bare, the regen replant, and regen with the biome mix (the species table the arborist and the geographer built from a census of the whole world), which is the plan. '
     'The count in each heading is the trees the replant planted in the patch\'s 64 chunks; "standing" is what the saved world shows afterwards, which misses trees the census cannot see (mangroves, shrubs). The one-for-one count counts bare roots left bare as zero, so it is lowest where the old forest was most rotten.'),
    ('<li><b>now</b> Player review on the test server.</li>',
     '<li><b>7 Oct</b> First census and map of the live world\'s biomes; a species table per biome from an arborist\'s and a geographer\'s pass; the sixteen patches replanted with it and shown as the fourth column. Decided: regen plus the biome mix. Found: the fork\'s mangrove recipe collapses after placement, so prod\'s mangroves stay for now. Review of the first mix frames: every prod mangrove now kept (the first run had lost them), jungle back to the vanilla shape, apple out of the beech wood, coconut only on the tropical beach, broadleaf forest regrows a quarter of its bare roots instead of half, rare trees halved.</li>\n  <li><b>now</b> Player review on the test server.</li>'),
    ('<tr><td>Tree recipes (treepack)</td>',
     '<tr><td>Trees by biome</td><td><code>mods/newhaven-trees/trials/biome-mix/</code> on <code>feat/trees-realsize</code>: census, map, both proposals, the matrix; <code>world_gen/default.json</code> written from it</td><td>Decided. The planner reads it; the pack still carries scratch species names, so the table names the final ones.</td></tr>\n<tr><td>Tree recipes (treepack)</td>'),
    ('<li><b>Mangroves</b> have not been seen growing with the fork.</li>',
     '<li><b>Mangroves:</b> the fork\'s mangrove (and white mangrove) collapses to a single block seconds after it is placed, on a bank, at the water line and on a mud island alike. Until the recipe is fixed the planner leaves prod\'s mangroves standing.</li>\n  <li><b>Signatures on sight:</b> kapok, beech, oak, larch, cypress and marula need shapes of their own (spreading kapok crown, pale beech bark, cypress as a column, an irregular oak crown, a few tall emergents per patch) before the biome table reads from the air. Recipe work per species.</li>'),
]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('brief'); ap.add_argument('shots'); ap.add_argument('after'); ap.add_argument('--publish-copy')
    ap.add_argument('--matrix', required=True); ap.add_argument('--census', required=True); ap.add_argument('--map', required=True)
    ap.add_argument('--regen-shots', help='the regen frames at the clearer cameras (hab-<patch>-<view>-v2.png)')
    ap.add_argument('--planted', help='wild-mix-planted.json, for the planted count and kinds per patch')
    a = ap.parse_args()
    img = os.path.join(a.brief, 'img', 'mix'); os.makedirs(img, exist_ok=True)
    have = set()
    for f in os.listdir(a.shots):
        if f.endswith('.png'): shutil.copy2(os.path.join(a.shots, f), os.path.join(img, f)); have.add(f[:-4])
    if a.regen_shots:
        os.makedirs(os.path.join(a.brief, 'img', 'regen'), exist_ok=True)
        for f in os.listdir(a.regen_shots):
            if f.endswith('-v2.png'): shutil.copy2(os.path.join(a.regen_shots, f), os.path.join(a.brief, 'img', 'regen', f)); have.add('regen/' + f[:-4])
    p = json.load(open(a.after)); matrix = json.load(open(a.matrix)); census = json.load(open(a.census))
    planted = json.load(open(a.planted))['kept'] if a.planted else []
    path = os.path.join(a.brief, 'index.html'); h = open(path).read()
    if '.grid4{' not in h:
        h = h.replace('.grid3{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}',
                      '.grid3{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}.grid4{display:grid;grid-template-columns:repeat(4,1fr);gap:10px}')
        h = h.replace('{.pair,.grid2,.grid3{grid-template-columns:1fr}', '{.pair,.grid2,.grid3,.grid4{grid-template-columns:1fr}')
    n_rows = n_legend = n_v2 = 0
    for name, patch in p['patches'].items():
        if name == '?': continue
        for view, word in (('air', 'from the air'), ('eye', 'standing in it')):
            spot = 'hab-%s-%s' % (name, view)
            if spot not in have: continue
            m = re.search(r'<div class="grid3">(<figure><img src="img/prod/%s\.png".*?)</div>' % re.escape(spot), h, re.S)
            if not m: continue
            alt = re.search(r'alt="([^"]*) today', m.group(1)).group(1)
            row = '<div class="grid4">%s<figure><img src="img/mix/%s.png" alt="%s after, %s, biome mix"><figcaption>%s, %s</figcaption></figure></div>' % (
                m.group(1), spot, alt, view, LABEL, word)
            v2 = spot + '-v2'
            if v2 in have:
                regen_v2 = '<figure><img src="img/regen/%s.png" alt="%s after, %s, regen, clearer camera"><figcaption>Regen, clearer camera</figcaption></figure>' % (v2, alt, view) if 'regen/' + v2 in have else ''
                row += ('<div class="grid2">%s<figure><img src="img/mix/%s.png" alt="%s after, %s, biome mix, clearer camera"><figcaption>%s, clearer camera (the first camera was inside the leaves)</figcaption></figure></div>'
                        % (regen_v2, v2, alt, view, LABEL)); n_v2 += 1
            h = h[:m.start()] + row + h[m.end():]; n_rows += 1
        planted_here = [q for q in planted if (q['x'] >> 4, q['z'] >> 4) in patch.get('chunks', [])] if patch.get('chunks') else []
        kinds = Counter(q['key'] for q in planted_here).most_common() if planted_here else patch['kinds']
        n_planted = sum(n for _, n in kinds)
        legend = (' · mix: %d planted (%s), %d standing in the save' % (n_planted, ', '.join('%s %d' % (nice(k), n) for k, n in kinds[:4]) + (', ...' if len(kinds) > 4 else ''), patch['trees'])
                  if n_planted else ' · mix: nothing planted, %d standing in the save' % patch['trees'])
        if patch.get('spared'): legend += ', %d old mangroves kept' % patch['spared']
        m = re.search(r'(<span class="legend">\d[\d,]* trees after in the 8 x 8 chunks)( · mix:[^<]*?)?( · <code>[^<]*</code></span></h3><div class="grid4"><figure><img src="img/prod/hab-%s-air)' % re.escape(name), h)
        if m: h = h[:m.start()] + m.group(1) + legend + m.group(3) + h[m.end():]; n_legend += 1
    # same-chunks table: a fourth row
    row = '<tr><td>With biome mix</td><td class="n">%d</td><td class="n">%d</td><td class="n">%s</td><td class="n">%d</td><td class="n">%s</td></tr>' % (
        p['after']['leaves']['median'], p['after']['leaves']['p95'], '{:,}'.format(p['after']['leaves']['total']), p['after']['wood']['median'], '{:,}'.format(p['after']['wood']['total']))
    h = re.sub(r'(<tr><td>After</td>.*?</tr>)(<tr><td>With biome mix</td>.*?</tr>)?', lambda m: m.group(1) + row, h, count=1, flags=re.S)
    before, mix = p['before']['leaves']['median'], p['after']['leaves']['median']
    h = re.sub(r'Leaf blocks per chunk rise about a third on untouched wild chunks with regen \([^)]*\), because the bare half of the forest comes back\.',
               'Leaf blocks per chunk rise on untouched wild chunks (%d against %d at the median with regen and the biome mix, %d against %d at the 95th percentile, about +%d%%), because part of the bare half of the forest comes back and the new crowns are fuller.' % (
                   mix, before, p['after']['leaves']['p95'], p['before']['leaves']['p95'], round(100 * (mix - before) / before)), h, count=1)
    h = h.replace('<div class="kpi"><b>262 &rarr; 357</b><span>leaf blocks per chunk on untouched wild chunks (regen fills the bare half)</span></div>',
                  '<div class="kpi"><b>%d &rarr; %d</b><span>leaf blocks per chunk on untouched wild chunks (regen plus the biome mix)</span></div>' % (before, mix))
    h = h.replace('The regen replant reported 2,483 trees planted; 129 of them are not standing in the saved world, and why has not been traced yet.',
                  'The regen replant reported 2,483 trees planted and 129 of them were not standing in the saved world: 122 were mangroves, whose fork recipe collapses after placement, and whose roots the census does not count anyway.')
    new_kind = [(nice(k), n) for k, n in p['new_kind']]; tot = sum(n for _, n in new_kind)
    chart = strip_chart(new_kind, tot, 'Kinds of tree with biome mix, wild patches')
    h = re.sub(r'<div class="chart"><h3>Kinds of tree with biome mix, wild patches</h3>.*?</div>', '', h, count=1, flags=re.S)
    m = re.search(r'<div class="chart"><h3>Kinds of tree after, wild patches</h3>.*?</svg></div>', h, re.S)
    if m: h = h[:m.end()] + '\n' + chart + h[m.end():]
    sampled = {'still_life:' + n for n in p['patches'] if n != '?'}
    shutil.copy2(a.map, os.path.join(a.brief, 'img', 'biome-map.png'))
    h = re.sub(r'<h2>Trees by biome</h2>.*?(?=<h2>)', '', h, count=1, flags=re.S)
    h = h.replace('<h2>The sixteen wild patches</h2>', biome_section(matrix, census, sampled) + '<h2>The sixteen wild patches</h2>', 1)
    missing = []
    for old, new in WORDING:
        if old in h: h = h.replace(old, new, 1)
        elif new not in h: missing.append(old[:60])
    # notes on two patches whose frames need a word
    h = h.replace('<h3>Tropical beach <span class="legend">', '<p class="note">Tropical beach: the beach palms you see today are kept on purpose, so the mix column only adds coconuts on the bare roots. The Dynamic Trees palm is left off this beach so it does not show three kinds of palm at once.</p>\n<h3>Tropical beach <span class="legend">', 1) if 'Tropical beach: the beach palms' not in h else h
    h = h.replace('<h3>Mangrove marsh <span class="legend">', '<p class="note">Mangrove marsh: every one of prod\'s 183 mangroves is left standing, because the fork\'s mangrove recipe collapses seconds after it is placed (see not done), so nothing new is planted there yet. Many of those mangroves are bare frames from the #336 rot, which is what players see there today. The marsh gets new mangroves when the recipe stands.</p>\n<h3>Mangrove marsh <span class="legend">', 1) if 'Mangrove marsh: every one' not in h else h
    if 'jungle-shapes-eye' in have and 'Jungle: two shapes' not in h:
        h = h.replace('<h3>Old-growth tropical rainforest <span class="legend">',
            '<p class="note">Jungle: two shapes. The mix uses the stock Dynamic Trees jungle and big jungle, which copy the vanilla jungle trees: '
            'branches from low on the trunk, a spreading crown and vines. The arborist\'s first pass gave jungle a tall bare pole with a small crown on top, '
            'which read as lollipops in the first mix frames. Both are shown below at full size on a platform, left to right: vanilla-shaped jungle, '
            'vanilla-shaped big jungle, pole jungle, pole big jungle. Vanilla-shaped is the default; the pole stays in the pack if you prefer it.</p>\n'
            '<div class="grid2"><figure><img src="img/mix/jungle-shapes-eye.png" alt="Four jungle trees side by side, eye level"><figcaption>Vanilla-shaped jungle and big jungle (left), pole jungle and pole big jungle (right), eye level</figcaption></figure>'
            '<figure><img src="img/mix/jungle-shapes-air.png" alt="Four jungle trees side by side, from above"><figcaption>The same four from above</figcaption></figure></div>\n'
            '<h3>Old-growth tropical rainforest <span class="legend">', 1)
    open(path, 'w').write(h)
    files = sorted('img/mix/%s.png' % n for n in have if not n.startswith('regen/')) + sorted('img/%s.png' % n for n in have if n.startswith('regen/')) + ['img/biome-map.png']
    json.dump({f: f for f in files}, open(os.path.join(a.brief, 'files-mix.json'), 'w'))
    if a.publish_copy: subprocess.run(['rsync', '-a', '--delete', a.brief.rstrip('/') + '/', a.publish_copy], check=True)
    print('habitat rows rebuilt', n_rows, 'legends', n_legend, 'clearer-camera rows', n_v2, 'mix files', len(files), 'wording not found:', missing or 'none')


if __name__ == '__main__':
    main()
