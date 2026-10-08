"""Settle the contested rows of the biome matrix (editor's decisions, 2026-10-07) and the wishlist."""
import json
import sys
M = sys.argv[1] if len(sys.argv) > 1 else '/home/michael/.cache/nh-tree-shapes/mix/matrix.json'
m = json.load(open(M))
WISH = {'holm_oak': 'oak_forest', 'stone_pine': 'black_pine', 'sweet_chestnut': 'linden_forest', 'teak': 'dark_oak_forest', 'alder': 'river'}
WHY_WISH = {'holm_oak': 'the evergreen oak of every Mediterranean wood; oak_forest stands in',
            'stone_pine': 'the umbrella pine that makes a Mediterranean skyline; black_pine stands in',
            'sweet_chestnut': 'the warm-temperate heartland tree between oak and linden; linden_forest stands in',
            'teak': 'the monsoon forest tree; dark_oak_forest stands in',
            'alder': 'the tree of fens and stream banks in the cold belt; river stands in'}
# biome -> (canopy, edge, water_edge, signature, why, wishlist names)
D = {
 'warm_temperate_woodlands': ([('oak_forest', 6), ('linden_forest', 4), ('walnut', 2)], [('dark_cherry', 1)], ['river'], 'oak_forest',
    'the spawn heartland is an oak-linden wood (arborist); linden stays the companion until sweet chestnut exists', ['sweet_chestnut']),
 'temperate_forest': ([('beech', 6), ('oak_forest', 3), ('dark_cherry', 1)], [], ['river'], 'beech',
    'beech wood: cathedral trunks under a closed crown, the contrast to the oak heartland next door; apple is a clearing tree and read as a stand of saplings here (owner, 2026-10-07)', []),
 'old_growth_temperate_forest': ([('dark_oak_forest', 6), ('linden_forest', 3), ('beech', 3)], [('pale_oak', 1)], ['river'], 'dark_oak_forest',
    'the primeval wood: dark oak giants with linden and beech, pale oak rare on the wet ground; beech already signs temperate_forest', []),
 'temperate_mixed_forest': ([('spruce', 5), ('oak_forest', 3), ('pine', 2)], [('tall_birch', 1)], ['birch'], 'spruce',
    'the spruce-over-broadleaf ring between the oak country and the taiga (geographer); pine signs mire and pine_woods beside it', []),
 'mediterranean_forest': ([('black_pine', 6), ('oak_forest', 4), ('cypress', 2)], [('olive', 1)], ['river'], 'black_pine',
    'pine skyline over evergreen oak: stone pine stands in as black pine, holm oak as oak_forest; oak_forest already signs the heartland it borders', ['stone_pine', 'holm_oak']),
 'wooded_mediterranean_steppe': ([('oak', 6), ('olive', 3)], [('black_pine', 1)], ['river'], 'oak',
    'open dehesa: wide field oaks over grass with olive', ['holm_oak']),
 'mediterranean_steppe': ([('cypress', 6), ('olive', 2)], [('oak', 1)], ['palm'], 'cypress', 'cypress pencils on dry open ground', []),
 'shrub_steppe': ([('cedar', 5), ('olive', 3), ('cypress', 2)], [], ['river'], 'cedar', 'cedar on the dry slopes, olive below; olive already signs the shrubland', []),
 'humid_savanna': ([('marula', 6), ('acacia', 4), ('baobab', 1)], [('palm', 1)], ['palm'], 'marula',
    'the wet western parkland: round marula crowns, the densest savanna today; acacia signs the dry eastern savannas', []),
 'grassland_savanna': ([('acacia', 4), ('baobab', 3), ('marula', 1)], [], ['palm'], 'baobab',
    'open grass with lone baobabs you can see from far off; acacia fills between', []),
 'wooded_semiarid_desert': ([('oak', 5), ('acacia', 3), ('olive', 1)], [], ['palm'], 'oak',
    'oak savanna on the desert edge (geographer): field oaks over scrub', ['holm_oak']),
 'semiarid_desert': ([('acacia', 6), ('olive', 1)], [('baobab', 1)], ['palm'], 'acacia', 'acacia scrub, the dry band signature', []),
 'xeric_shrubland': ([('olive', 5), ('acacia', 3)], [('cypress', 1)], ['palm'], 'olive',
    'oleaster scrub: olive signs it so it reads apart from the acacia semi-desert it borders', []),
 'evergreen_taiga': ([('mega_spruce', 5), ('spruce', 5), ('fir', 2)], [('tall_birch', 1)], ['river'], 'mega_spruce',
    'wet coastal taiga (rain 0.9): the one home of the giant spruce; today 0.01 trees and 2.7 bare roots per chunk', []),
 'lush_tundra': ([('birch', 6), ('larch', 2)], [], ['river'], 'birch', 'the tree line: scattered mountain birch with a larch here and there, kept sparse; larch signs the wooded tundra below it', []),
 'bog': ([('spruce', 6), ('larch', 3), ('birch', 3)], [('pale_oak', 1)], ['river'], 'spruce', 'black-spruce bog; larch signs the tundra it borders', []),
 'taiga_beach': ([('pine', 6), ('birch', 3)], [('larch', 1)], [], 'pine', 'a few pines behind the cold shore, kept sparse', []),
 'cold_taiga_clearings': ([('pine', 5), ('birch', 3), ('larch', 2)], [], ['river'], 'pine', 'Scots pine in the openings of the spruce taiga; birch signs the tree line it borders', []),
 'fen': ([('river', 5), ('birch', 4), ('spruce', 2)], [('pale_oak', 1)], ['river'], 'river',
    'alder carr (river stands in for alder) with birch and rare pale oak; birch signs the taiga clearings it borders. The climate numbers for fen are a Still Life quirk, the geography is boreal', ['alder']),
 'cold_steppe': ([('birch', 3), ('oak', 2)], [], ['river'], 'birch', 'near-treeless cold grass with a few birches (geographer)', []),
 'monsoon_forest': ([('dark_oak_forest', 5), ('jungle', 3), ('marula', 2)], [('acacia', 1)], ['palm'], 'dark_oak_forest',
    'teak forest (dark oak stands in): deciduous and heavier than the savanna, lighter than the rainforest it borders', ['teak']),
 'tropical_dry_forest': ([('dark_oak_forest', 5), ('marula', 3), ('baobab', 2)], [], ['palm'], 'dark_oak_forest',
    'dry deciduous teak wood (dark oak stands in) with marula and baobab; marula signs the humid savanna it borders', ['teak']),
 'desert_wetlands': ([('river', 5), ('palm', 4), ('acacia', 1)], [], ['river', 'palm'], 'river',
    'oasis: willows on the water, palms behind; palm already signs the arid beach next door', []),
 'warm_temperate_clearings': ([('walnut', 5), ('oak', 4), ('beech_field', 1)], [('apple', 1), ('linden', 1)], ['river'], 'walnut',
    'wide walnuts in the openings (geographer); field oak signs the forest steppe it borders', []),
 'savanna_beach': ([('coconut', 3), ('baobab', 2)], [], ['coconut'], 'baobab',
    'baobabs on the savanna shore between the coconut beach and the palm beach, so all three coasts read apart; prod\'s fixed-shape palms already stand here, so no second palm silhouette (owner, 2026-10-07)', []),
 'tropical_beach': ([('coconut', 6)], [('white_mangrove', 1)], ['coconut'], 'coconut',
    'coconut on the sand, white mangrove where it meets the marsh; prod\'s fixed-shape palms stay, so the Dynamic Trees palm is left off this beach (three palm shapes on one beach, owner 2026-10-07)', []),
 'flooded_savanna': ([('palm', 6), ('marula', 3), ('acacia', 3)], [('baobab', 1)], ['palm'], 'palm', 'palms on the flooded ground', []),
 'tropical_highlands': ([('pine', 6), ('oak_forest', 3)], [('azalea', 2)], [], 'pine', 'montane pine-oak with an azalea layer, at y 216', []),
 'wooded_highlands': ([('fir', 6), ('spruce', 3)], [('larch', 1), ('beech', 1)], [], 'fir', 'fir on the high ground', []),
 'arid_highlands': ([('cedar', 4), ('cypress', 2), ('olive', 1)], [], [], 'cedar', 'cedar on dry mountains', []),
 'savanna_river': ([('acacia', 4), ('palm', 3), ('river', 2)], [], ['palm'], 'acacia', 'savanna riverbank', []),
 'mediterranean_highlands': ([('cedar', 6), ('cypress', 2)], [('olive', 1)], [], 'cedar', 'cedar of the mountains (not in the live census)', []),
 'mediterranean_wooded_highlands': ([('black_pine', 6), ('fir', 3)], [('cedar', 2)], [], 'black_pine', 'not in the live census', []),
 # agreed rows the editor adjusted
 'old_growth_tropical_rainforest': ([('jungle', 6), ('mega_jungle', 2)], [('azalea', 1), ('palm', 1)], ['palm'], 'mega_jungle',
    'kapok emergents over a jungle canopy: the kapok is the signature by sight, not by count (one in five); azalea is understory and must not outnumber it', []),
 # review of the first mix frames (2026-10-07): weights that did not read on screen
 'tropical_rainforest': ([('jungle', 6), ('palm', 2)], [('azalea', 2), ('mega_jungle', 1)], ['palm'], 'jungle', 'jungle with palms on the wet ground, a kapok now and then', []),
 'temperate_swamp': ([('river', 6), ('dark_oak_forest', 5), ('birch', 2)], [('oak_forest', 2), ('pale_oak', 1)], ['river'], 'river',
    'willows on the water, dark oak behind, white birch trunks for contrast; pale oak about one in sixteen', []),
 'warm_temperate_clearings': ([('walnut', 5), ('oak', 4), ('beech_field', 2)], [('apple', 1), ('linden', 1)], ['river'], 'walnut',
    'wide walnuts in the openings (geographer); field beech before apple; field oak signs the forest steppe it borders', []),
 'evergreen_taiga': ([('spruce', 6), ('mega_spruce', 3), ('fir', 3)], [('tall_birch', 1)], ['river'], 'mega_spruce',
    'wet coastal taiga (rain 0.9): the one home of the giant spruce, about a quarter of the stand; today 0.01 trees and 2.7 bare roots per chunk', []),
 'mediterranean_forest': ([('black_pine', 4), ('oak_forest', 4), ('cypress', 3)], [('olive', 1)], ['river'], 'black_pine',
    'pine skyline over evergreen oak with cypress columns between: stone pine stands in as black pine, holm oak as oak_forest', ['stone_pine', 'holm_oak']),
 'wooded_mediterranean_steppe': ([('oak', 6), ('olive', 3), ('cypress', 2)], [('black_pine', 1)], ['river'], 'oak',
    'open dehesa: wide field oaks over grass with olive, a cypress column here and there', ['holm_oak']),
 'humid_savanna': ([('marula', 5), ('acacia', 4), ('baobab', 2)], [('palm', 1)], ['palm'], 'marula',
    'the wet western parkland: round marula crowns with tall acacia and baobab emergents over them; acacia signs the dry eastern savannas', []),
}
# how much of the bare-root half grows back: open country none, light woods and closed broadleaf forest a quarter
# (owner, 2026-10-07: prod's thinner stand is the feel), taiga half (prod has almost nothing standing there)
OPEN = ('clearings', 'steppe', 'savanna', 'tundra', 'beach', 'shrubland', 'desert', 'grassland', 'heath', 'plains', 'marsh', 'wetlands')
LIGHT = ('wooded_', 'pine_woods', 'mixed_forest', 'birch_forest', 'larch_woodlands', 'dry_forest', 'monsoon', 'mire', 'bog', 'fen')
def regrow(biome):
    b = biome.split(':')[-1]
    if b == 'mangrove_marsh': return 0.5
    if any(w in b for w in OPEN): return 0.0
    if any(w in b for w in LIGHT): return 0.25
    if 'taiga' in b: return 0.5
    return 0.25
for b, (canopy, edge, water, sig, why, wish) in D.items():
    key = 'still_life:' + b
    e = m.setdefault(key, dict(arborist=None, geographer=None, decision={}, contested=True, why=''))
    d = e['decision']
    d.update(canopy=canopy, edge=edge, water_edge=water, signature=sig, wishlist=[dict(name=w, why=WHY_WISH[w], stand_in=WISH[w]) for w in wish])
    e['why'] = why; e['contested'] = False
# the rest of the arborist-only rows (biomes not in the live census) stand as proposed
for b, e in m.items():
    if e['contested'] and e['geographer'] is None: e['contested'] = False; e['why'] = 'arborist row for a biome the live world does not have; kept so it is not empty'
    d = e['decision']; d['wishlist'] = [w for w in d.get('wishlist', []) if w['name'] in WISH and (not d.get('wishlist') or True)]
    d['wishlist'] = [dict(name=w['name'], why=WHY_WISH[w['name']], stand_in=WISH[w['name']]) for w in d['wishlist'] if w['name'] in WISH]
    d['regrow'] = regrow(b)
# wishlist trees that ship (owner, 2026-10-08: holm oak only): each takes its stand-in's weight in the rows marked for it.
# The Mediterranean rows hold the field oak where the wishlist names oak_forest, so either oak is the stand-in.
LAUNCH = {'holm_oak': ('oak_forest', 'oak')}
for b, e in m.items():
    d = e['decision']
    for w in sorted({w['name'] for w in d.get('wishlist', []) if w['name'] in LAUNCH}):     # shrubland lists one twice
        stand = [k for part in ('canopy', 'edge') for k, _ in d.get(part, []) if k in LAUNCH[w]]
        if len(stand) != 1: sys.exit('%s: expected one stand-in for %s, found %s' % (b, w, stand))
        for part in ('canopy', 'edge'):
            d[part] = [[w if k == stand[0] else k, n] for k, n in d.get(part, [])]
        if d.get('signature') == stand[0]: d['signature'] = w
        d['wishlist'] = [x for x in d['wishlist'] if x['name'] != w]
# kapok (owner, 2026-10-08): the mega jungle stood in for the kapok emergent in the two rainforest rows; the kapok
# recipe takes its place there, weight and signature alike. Mega jungle stays a planner key for claims that hold one.
for b in ('still_life:old_growth_tropical_rainforest', 'still_life:tropical_rainforest'):
    d = m[b]['decision']
    for part in ('canopy', 'edge'):
        d[part] = [['kapok' if k == 'mega_jungle' else k, n] for k, n in d.get(part, [])]
    if d.get('signature') == 'mega_jungle': d['signature'] = 'kapok'
json.dump(m, open(M, 'w'), indent=1)
print('contested left', [b for b, e in m.items() if e['contested']])
sig = {}
for b, e in m.items(): sig.setdefault(e['decision']['signature'], []).append(b[11:])
for s, bs in sorted(sig.items(), key=lambda kv: -len(kv[1])): print('%-16s %s' % (s, ', '.join(bs)))
