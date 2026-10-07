"""Write the Dynamic Trees worldgen table from the biome matrix (which trees stand together in each biome).

usage: biomemix.py <matrix.json> --out world_gen/default.json [--ids after-stages-h.json] [--check]

matrix.json  biome -> {decision: {canopy: [[key, w]], edge: [[key, w]], water_edge: [key], signature, density,
             chance, forestness, wishlist: [{name, stand_in}]}, why: str, contested: bool}
             (the merged file mix_merge.py writes; a plain proposal with those fields at the top level also works).
--ids        map planner keys to today's trial species ids (after-stages-h.json: key -> {id}) so the table can run
             on the scratch server before the Stage 1 rename. Without it the ids are newhaven:<key>, the names the
             renamed pack will carry.
--check      only validate: every key one of the 34, weights > 0, no empty rows.

The two pattern entries come first (rivers, oceans and beaches get no tree; then the overworld catch-all), so an
explicit biome row always wins whichever way Dynamic Trees orders its entries. Beaches with a row of their own
(tropical, savanna, mediterranean) are listed after the patterns like any other biome.
"""
import argparse
import json
import sys

from replant import KEYS

PATTERNS = [
    {'_comment': 'no Dynamic Trees tree on rivers, oceans and beaches unless a row below says otherwise',
     'select': {'name': 'still_life:.*', 'tags_or': ['#minecraft:is_river', '#minecraft:is_ocean', '#minecraft:is_beach']},
     'apply': {'species': 'null'}},
    {'_comment': 'overworld catch-all: biomes without a row below grow nothing',
     'select': {'name': 'still_life:.*', 'tag': '#minecraft:is_overworld'}, 'apply': {'species': 'null'}}]
# canopy weights count double against the edge (rare) ones: a rare at 1 beside a 6-3 canopy is then one tree in
# about twenty, not one in eleven (owner, 2026-10-07: "rare" read as a tenth of the stand on screen)
CANOPY_X = 2


def row_of(entry):
    return entry.get('decision', entry)


def validate(matrix):
    bad = []
    for biome, e in matrix.items():
        d = row_of(e); seen = {}
        for part in ('canopy', 'edge'):
            for k, w in d.get(part, []):
                if k not in KEYS: bad.append('%s: unknown key %s' % (biome, k))
                if not isinstance(w, int) or w <= 0: bad.append('%s: weight %r for %s' % (biome, w, k))
                seen[k] = seen.get(k, 0) + w
        for k in d.get('water_edge', []):
            if k not in KEYS: bad.append('%s: unknown water-edge key %s' % (biome, k))
        if not seen: bad.append('%s: no species' % biome)
        if d.get('signature') and d['signature'] not in seen: bad.append('%s: signature %s not in its own mix' % (biome, d['signature']))
    return bad


def convert(matrix, ids=None):
    out = list(PATTERNS)
    for biome, e in sorted(matrix.items()):
        d = row_of(e); weights = {}
        for part in ('canopy', 'edge'):
            for k, w in d.get(part, []): weights[k] = weights.get(k, 0) + w * (CANOPY_X if part == 'canopy' else 1)
        sid = lambda k: ids[k]['id'] if ids else 'newhaven:' + k
        entry = {'_comment': (e.get('why') or d.get('notes') or '').strip()}
        if d.get('wishlist'): entry['_wishlist'] = d['wishlist']
        if d.get('water_edge'): entry['_water_edge'] = d['water_edge']
        if d.get('regrow') is not None: entry['_regrow'] = d['regrow']      # share of bare roots the planner regrows here
        entry['select'] = biome if biome.startswith('still_life:') else 'still_life:' + biome
        entry['apply'] = {'species': {'random': {sid(k): w for k, w in weights.items()}},
                          'density': d.get('density', 'noise() * 0.5'), 'chance': d.get('chance', 1.0)}
        if d.get('forestness') is not None: entry['apply']['forestness'] = d['forestness']
        out.append(entry)
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('matrix'); ap.add_argument('--out'); ap.add_argument('--ids'); ap.add_argument('--check', action='store_true')
    a = ap.parse_args()
    matrix = json.load(open(a.matrix))
    bad = validate(matrix)
    if bad: sys.exit('matrix problems:\n  ' + '\n  '.join(bad))
    print('matrix ok: %d biomes' % len(matrix))
    if a.check or not a.out: return
    ids = json.load(open(a.ids)) if a.ids else None
    if ids:
        missing = sorted({k for e in matrix.values() for part in ('canopy', 'edge') for k, _ in row_of(e).get(part, [])} - set(ids))
        if missing: sys.exit('no trial id for: ' + ', '.join(missing))
    table = convert(matrix, ids)
    json.dump(table, open(a.out, 'w'), indent=2)
    print('wrote', a.out, len(table), 'entries')


if __name__ == '__main__':
    main()
