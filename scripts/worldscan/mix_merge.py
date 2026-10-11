"""Merge the arborist's and the geographer's per-biome proposals into one matrix, marking where they disagree.

usage: mix_merge.py <proposal-arborist.json> <proposal-geographer.json> <out matrix.json> [--html matrix.html]

Each proposal: biome -> {canopy: [[key, w]], edge: [[key, w]], water_edge: [key], signature: key, density, chance,
forestness, notes, wishlist: [{name, why, stand_in}]}.

Decision rule: the arborist's canopy and edge when both name the same signature tree, the geographer's density and
chance always (they come from today's tree counts per chunk). A biome is contested when the signatures differ or a
weight-3+ species is on one side only; those rows start from the arborist's mix and carry both views for the
editor to settle (edit `decision` and `why` in matrix.json, set `contested` false). Wishlist species are kept on
the row with their stand-in; biomemix.py gives the stand-in the weight.
"""
import argparse
import html
import json


def merge(arb, geo):
    out = {}
    for biome in sorted(set(arb) | set(geo)):
        a, g = arb.get(biome), geo.get(biome)
        if not a or not g:
            side = a or g
            out[biome] = dict(arborist=a, geographer=g, decision=dict(side), contested=True,
                              why='only the %s proposed a mix here' % ('arborist' if a else 'geographer'))
            continue
        wa = {k: w for k, w in a.get('canopy', []) + a.get('edge', [])}; wg = {k: w for k, w in g.get('canopy', []) + g.get('edge', [])}
        only = sorted(k for k in set(wa) ^ set(wg) if max(wa.get(k, 0), wg.get(k, 0)) >= 3)
        contested = a.get('signature') != g.get('signature') or bool(only)
        decision = dict(canopy=a.get('canopy', []), edge=a.get('edge', []), water_edge=a.get('water_edge') or g.get('water_edge') or [],
                        signature=a.get('signature'), density=g.get('density', a.get('density', 'noise() * 0.5')),
                        chance=g.get('chance', a.get('chance', 1.0)), forestness=g.get('forestness', a.get('forestness')),
                        wishlist=(a.get('wishlist') or []) + (g.get('wishlist') or []))
        why = 'both agree on %s' % a.get('signature') if not contested else (
            'signature differs: arborist %s, geographer %s' % (a.get('signature'), g.get('signature')) if a.get('signature') != g.get('signature')
            else 'one side only: ' + ', '.join(only))
        out[biome] = dict(arborist=a, geographer=g, decision=decision, contested=contested, why=why)
    return out


def mix_text(d):
    if not d: return ''
    parts = ['%s %d' % (k, w) for k, w in d.get('canopy', [])]
    if d.get('edge'): parts.append('edge: ' + ', '.join('%s %d' % (k, w) for k, w in d['edge']))
    if d.get('water_edge'): parts.append('water: ' + ', '.join(d['water_edge']))
    if d.get('wishlist'): parts.append('wish: ' + ', '.join(w['name'] for w in d['wishlist']))
    return '; '.join(parts)


def render(matrix, census=None):
    rows = []
    chunks = {r['biome']: r for r in (census or {}).get('rows', [])}
    for biome, e in sorted(matrix.items(), key=lambda kv: -chunks.get(kv[0], {}).get('wild_chunks', 0)):
        c = chunks.get(biome, {})
        rows.append('<tr class="%s"><td>%s<br><small>%s chunks, %s trees/chunk, T %s / rain %s</small></td><td>%s<br><small>%s</small></td><td>%s<br><small>%s</small></td><td><b>%s</b><br><small>%s</small></td></tr>' % (
            'contested' if e['contested'] else 'agreed', biome.replace('still_life:', ''), c.get('wild_chunks', '?'), c.get('trees_per_wild_chunk', '?'),
            c.get('temperature', '?'), c.get('downfall', '?'),
            html.escape(mix_text(e['arborist'])), html.escape((e['arborist'] or {}).get('notes', '')),
            html.escape(mix_text(e['geographer'])), html.escape((e['geographer'] or {}).get('notes', '')),
            html.escape(mix_text(e['decision'])), html.escape(e['why'])))
    return ('<!doctype html><meta charset="utf-8"><title>Trees by biome</title><style>body{font:14px system-ui;margin:20px;color:#222}'
            'table{border-collapse:collapse;width:100%%}td{border-top:1px solid #ddd;padding:6px 8px;vertical-align:top;width:25%%}'
            'tr.contested td:first-child{border-left:4px solid #c62}small{color:#666}th{text-align:left;padding:6px 8px}</style>'
            '<h1>Trees by biome</h1><p>%d biomes, %d contested (orange bar). Columns: biome, arborist, geographer, decision.</p>'
            '<table><tr><th>Biome</th><th>Arborist</th><th>Geographer</th><th>Decision</th></tr>%s</table>' % (
                len(matrix), sum(1 for e in matrix.values() if e['contested']), '\n'.join(rows)))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('arborist'); ap.add_argument('geographer'); ap.add_argument('out'); ap.add_argument('--html'); ap.add_argument('--census')
    a = ap.parse_args()
    m = merge(json.load(open(a.arborist)), json.load(open(a.geographer)))
    json.dump(m, open(a.out, 'w'), indent=1)
    print('biomes', len(m), 'contested', sum(1 for e in m.values() if e['contested']), ':', ', '.join(b.replace('still_life:', '') for b, e in m.items() if e['contested']))
    if a.html: open(a.html, 'w').write(render(m, json.load(open(a.census)) if a.census else None))


if __name__ == '__main__':
    main()
