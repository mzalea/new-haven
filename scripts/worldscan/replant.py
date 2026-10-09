"""Strip the trees from an area of a SCRATCH world and plant the real-size roster in their place, over RCON.

usage: replant.py <area.json> <static.json> <stages.json> --region DIR [--built built.json] [--seed 7] [--dry]

area.json   chunks to replant (`area`) and the Dynamic Trees roots standing there (`roots`: x y z biome).
static.json fixed-shape trees standing there (statictrees.extract output): removed when they have 4+ logs,
            left alone when they are bushes, jungle trees or palms (those stay as prod has them).
stages.json species key -> {id, stages: [JoCode by share of full height: 0.6, 0.7, 0.8, 0.9, 1.0, full]}; `trial`, when
            given, is the trial species id the garden histories were grown under (the shipped id differs after the rename).
--region    region dir of the same world as it was before the run (terrain and water are read from it).
--built     per-chunk built-block counts ("x,z" -> n): chunks over 20 get no new sites, and their
            neighbours get middle-aged trees only.

The stand it plants (#351, arborist notes of 2026-10-03; owner: nothing too young, at least 1:1):
- three ages, a third each: middle-aged (60 to 70% of full height), mature (80 to 90%), full grown;
  full-grown trees are placed first with full room, then mature, then middle-aged in the gaps
- room between trees by species and age; big broadleaves 12, field oak 16
- glades: about 12% of the ground, in blobs, left open
- water: nothing within 2 blocks; only the river tree from 2 to 4 blocks
- slopes and crests: at most mature, and no further growth (fertility 0)
- never fewer trees than stood before in any 4 x 4 chunk block: short blocks get middle-aged trees back at
  their old tree spots, glade or not

It works a block of 8 x 8 chunks at a time (force-load, work, release), in two passes: clear everything, then
plant. Memory stays flat however large the area. Never point it at beta or prod.
"""
import argparse
import json
import math
import os
import random
import time
from collections import Counter, defaultdict

import numpy as np

from garden import Rcon
from replace_trees import ground

MIX = {
    'woodlands': [('oak_forest', 5), ('beech', 6), ('dark_oak_forest', 1), ('linden_forest', 1), ('tall_birch', 2), ('birch', 1),
                  ('black_pine', 3), ('dark_cherry', 1), ('walnut', 1), ('apple', 1), ('oak', 1)],
    'forest': [('oak_forest', 5), ('beech', 6), ('dark_oak_forest', 1), ('linden_forest', 1), ('tall_birch', 2), ('black_pine', 2)],
    'clearings': [('oak', 3), ('beech_field', 1), ('linden', 1), ('birch', 2), ('apple', 1), ('dark_cherry', 1), ('walnut', 1)],
    'beach': [('palm', 2), ('coconut', 2), ('olive', 1)],
    'taiga': [('spruce', 4), ('fir', 2), ('pine', 2), ('larch', 1), ('mega_spruce', 1)],
    'savanna': [('acacia', 3), ('marula', 2), ('baobab', 1)],
}
DEFAULT_MIX = MIX['woodlands']
# room a full-grown tree needs, in blocks (Chebyshev distance to the next trunk)
SPACING = {'oak': 16, 'beech_field': 14, 'walnut': 12, 'dark_oak': 12, 'linden': 12, 'oak_forest': 12, 'beech': 12, 'dark_oak_forest': 12,
           'linden_forest': 12, 'black_pine': 8, 'pine': 8, 'mega_spruce': 10, 'cedar': 11, 'spruce': 7, 'fir': 7, 'larch': 6,
           'tall_birch': 7, 'birch': 7, 'dark_cherry': 8, 'apple': 8, 'cypress': 4, 'olive': 6, 'palm': 6, 'coconut': 6,
           'acacia': 9, 'marula': 8, 'baobab': 10, 'river': 7, 'jungle': 7, 'mega_jungle': 14, 'azalea': 4, 'mangrove': 6, 'white_mangrove': 5,
           'holm_oak': 15, 'pale_oak': 12, 'kapok': 14}
BANDS = ('middle', 'mature', 'full')
BAND_PICK = {'middle': (0, 1), 'mature': (2, 3), 'full': (4, 5)}      # indexes into the six height stages
AGE_ROOM = {'middle': 0.6, 'mature': 0.8, 'full': 1.0}
# drawn more mature than full, because full-grown trees are placed first and take the room; the 1:1 top-up adds middle-aged
BAND_WEIGHT = (0.3, 0.55, 0.15)    # middle, mature, full
FERTILITY = {'middle': 10, 'mature': 4, 'full': 2}
LEAVES = ('dynamictrees:oak_leaves', 'dynamictrees:dark_oak_leaves', 'dynamictrees:spruce_leaves', 'dynamictrees:birch_leaves')
GROUND = ('minecraft:grass_block', 'minecraft:dirt', 'minecraft:podzol', 'minecraft:coarse_dirt', 'minecraft:rooted_dirt', 'minecraft:mud',
          'minecraft:sand', 'dynamictrees:rooty_grass_block', 'dynamictrees:rooty_dirt', 'dynamictrees:rooty_coarse_dirt', 'dynamictrees:rooty_rooted_dirt')
BLOCK = 8          # chunks per side of a work block
GLADE_SHARE = 0.12


def mix_for(biome):
    for frag, mix in MIX.items():
        if frag in biome: return mix
    return DEFAULT_MIX


def room(s):
    return max(3, round(SPACING.get(s['key'], 8) * AGE_ROOM[s['band']]))


def terrain(chunks, cache):
    """Per chunk: the top ground height (16 x 16, world y; trees, plants and air skipped), whether that top is water,
    whether it is natural ground, and the floor: the top solid block that is neither water nor tree roots, which is
    where a shore tree's root block goes (a mangrove planted on its old prop roots or on the water collapses at once).
    Read once from the region files and cached; a cache without the floor is read again."""
    if os.path.isfile(cache):
        d = np.load(cache)
        if 'f' in d.files:
            c, h, w, g, f = d['c'], d['h'], d['w'], d['g'], d['f']        # each array once: d['h'] reads the whole file again
            return {(int(c[i][0]), int(c[i][1])): (h[i], w[i], g[i], f[i]) for i in range(len(c))}
    import treeshapes
    from treeshapes import box_ids
    from treeshapes import AIR, THIN, TREE
    out = {}
    for cx, cz in sorted(chunks, key=lambda c: (c[0] >> 5, c[1] >> 5, c)):
        ids = box_ids(cx * 16, cx * 16 + 15, 40, 200, cz * 16, cz * 16 + 15)
        names = treeshapes._names
        skip = np.zeros(len(names) + 1, bool); water = np.zeros(len(names) + 1, bool); good = np.zeros(len(names) + 1, bool)
        roots = np.zeros(len(names) + 1, bool)
        for i, n in enumerate(names):
            b = n.split('|')[0]
            skip[i] = b in AIR or b == 'minecraft:light' or any(p in b for p in TREE + THIN) or b == 'dynamictrees:trunk_shell'
            water[i] = b == 'minecraft:water'; good[i] = b in GROUND
            roots[i] = b.startswith('dynamictrees:') and ('roots' in b or 'rooty' in b) or b == 'minecraft:mangrove_roots'
        skip[-1] = True
        solid = ~skip[ids]
        top = solid.shape[0] - 1 - np.argmax(solid[::-1], 0)
        top_id = np.take_along_axis(ids, top[None], 0)[0]
        firm = solid & ~water[ids] & ~roots[ids]
        floor = firm.shape[0] - 1 - np.argmax(firm[::-1], 0)
        out[(cx, cz)] = ((top + 40).astype(np.int16), water[top_id], good[top_id], (floor + 40).astype(np.int16))
    keys = sorted(out)
    np.savez_compressed(cache, c=np.array(keys), h=np.array([out[k][0] for k in keys]), w=np.array([out[k][1] for k in keys]),
                        g=np.array([out[k][2] for k in keys]), f=np.array([out[k][3] for k in keys]))
    return out


class Ground:
    def __init__(self, tiles): self.t = tiles

    def at(self, x, z):
        tile = self.t.get((x >> 4, z >> 4))
        return None if tile is None else (int(tile[0][z & 15, x & 15]), bool(tile[1][z & 15, x & 15]), bool(tile[2][z & 15, x & 15]))

    def floor(self, x, z):
        tile = self.t.get((x >> 4, z >> 4))
        return None if tile is None else int(tile[3][z & 15, x & 15])

    def water_within(self, x, z, r):
        best = None                                  # the nearest water, not the first one found
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                g = self.at(x + dx, z + dz)
                if g and g[1]:
                    d = max(abs(dx), abs(dz))
                    best = d if best is None else min(best, d)
        return best

    def relief(self, x, z, y):
        hs = [g[0] for dx in range(-4, 5) for dz in range(-4, 5) for g in [self.at(x + dx, z + dz)] if g and not g[1]]
        if not hs: return 0, 0
        return max(hs) - min(hs), y - sum(hs) / len(hs)


def glades(chunks, rng):
    """About GLADE_SHARE of the chunks, in round blobs 2 to 4 chunks across."""
    cs = sorted(chunks); out = set()
    while len(out) < GLADE_SHARE * len(cs):
        cx, cz = rng.choice(cs); r = rng.uniform(1.0, 2.0)
        out |= {(cx + dx, cz + dz) for dx in range(-2, 3) for dz in range(-2, 3) if dx * dx + dz * dz <= r * r and (cx + dx, cz + dz) in chunks}
    return out


def plan(a, area, static, stages, built, ground, rng):
    chunks = {tuple(c) for c in area['area']}
    old = [dict(x=q['x'], y=q['y'], z=q['z'], biome=q.get('biome', '')) for q in area['roots'] if (q['x'] >> 4, q['z'] >> 4) in chunks]
    old += [dict(x=t['x'], y=t['y'], z=t['z'], biome='woodlands') for t in static if cut(t) and (t['x'] >> 4, t['z'] >> 4) in chunks]
    for s in old: s['old'] = True
    biome_of = {}
    for q in old: biome_of.setdefault((q['x'] >> 4, q['z'] >> 4), q['biome'])
    built_chunks = {tuple(map(int, k.split(','))) for k, n in built.items() if n > 20}
    built_near = {(cx + dx, cz + dz) for cx, cz in built_chunks for dx in (-1, 0, 1) for dz in (-1, 0, 1)}
    glade = glades(chunks, rng)
    grid = []
    for cx, cz in sorted(chunks):
        if (cx, cz) in built_chunks or (cx, cz) in glade: continue
        for gx in range(cx * 16 + 2, cx * 16 + 16, 5):
            for gz in range(cz * 16 + 2, cz * 16 + 16, 5):
                x, z = gx + rng.randint(-2, 2), gz + rng.randint(-2, 2)
                g = ground.at(x, z)
                if not g or g[1] or not g[2]: continue
                grid.append(dict(x=x, y=g[0], z=z, biome=biome_of.get((cx, cz), 'woodlands')))
    drop = Counter()

    def dress(s, band=None, relaxed=False):
        """Give a site its species, age and shape, or None when the spot must stay open."""
        w = None if key in SHORE else ground.water_within(s['x'], s['z'], 4)
        if w is not None and w <= 2: drop['water'] += 1; return None
        if w is not None:
            key = 'river' if 'river' in stages else None
            if key is None: drop['water'] += 1; return None
        else:
            mix = mix_for(s['biome']); key = rng.choices([k for k, _ in mix], [x for _, x in mix])[0]
        if key not in stages: return None
        band = band or rng.choices(BANDS, BAND_WEIGHT)[0]
        if (s['x'] >> 4, s['z'] >> 4) in built_near: band = 'middle'
        relief, crest = ground.relief(s['x'], s['z'], s['y'])
        capped = relief > 6 or crest > 3
        if capped and band == 'full': band = 'mature'; drop['slope_capped'] += 1
        codes = stages[key]['stages']
        pick = BAND_PICK[band]
        i = min(len(codes) - 1, rng.choice(pick) if len(codes) >= 6 else round(pick[0] * (len(codes) - 1) / 5))
        if capped: i = min(i, min(len(codes) - 1, pick[0]))
        return dict(s, key=key, band=band, code=codes[i], turns=rng.randrange(4), fertility=0 if capped else FERTILITY[band], relaxed=relaxed)

    cand = [d for d in (dress(s) for s in old + grid) if d]
    rng.shuffle(cand)
    cand.sort(key=lambda s: (-BANDS.index(s['band']), 0 if s.get('old') else 1))
    kept = []; cells = defaultdict(list)

    def fits(s, factor=1.0):
        cx, cz = s['x'] >> 4, s['z'] >> 4
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for k in cells[(cx + dx, cz + dz)]:
                    if max(abs(s['x'] - k['x']), abs(s['z'] - k['z'])) < factor * max(room(s), room(k)): return False
        return True

    for s in cand:
        if fits(s): kept.append(s); cells[(s['x'] >> 4, s['z'] >> 4)].append(s)
    # 1:1 floor per 4 x 4 chunk block: put middle-aged trees back at the old spots, with tighter room, glade or not
    blk = lambda s: ((s['x'] >> 4) // 4, (s['z'] >> 4) // 4)
    need = Counter(blk(s) for s in old); have = Counter(blk(s) for s in kept)
    by_block = defaultdict(list)
    for s in old: by_block[blk(s)].append(s)
    topped = 0
    for b, n in need.items():
        spots = by_block[b][:]; rng.shuffle(spots)
        for factor in (0.6, 0.45, 0.3):
            for s in spots:
                if have[b] >= n: break
                d = dress(s, 'middle', relaxed=True)
                if d and fits(d, factor): kept.append(d); cells[(d['x'] >> 4, d['z'] >> 4)].append(d); have[b] += 1; topped += 1
    short = {b: need[b] - have[b] for b in need if have[b] < need[b]}
    return kept, old, dict(drop=drop, glade_chunks=len(glade), grid=len(grid), topped_up=topped, short_blocks=short)


# the forest players know, re-made: what each old trunk becomes, and the cousins that take about one spot in ten
KIND = {'dynamictrees:oak_branch': 'oak_forest', 'dynamictrees:nh_beech_branch': 'beech', 'dynamictrees:nh_blackpine_branch': 'black_pine',
        'static:oak': 'oak_forest', 'static:oak_with_birch_leaves': 'birch', 'static:oak_with_azalea_leaves': 'oak_forest',
        'static:dark_cherry': 'dark_cherry', 'static:apple': 'apple', 'static:river': 'river',
        # the other hubs: coast, savanna-edge woodland and rainforest
        'dynamictrees:acacia_branch': 'acacia', 'dynamictrees:mangrove_branch': 'mangrove', 'dynamictrees:nh_baobab_branch': 'baobab',
        'static:palm': 'palm', 'static:acacia': 'acacia', 'static:jungle': 'jungle', 'static:spruce': 'spruce', 'static:birch': 'birch',
        'static:walnut': 'walnut', 'static:mangrove': 'mangrove', 'static:dark_oak': 'dark_oak_forest'}
# kinds that belong at the water's edge: they keep their spot instead of stepping back or turning into river trees
SHORE = {'mangrove', 'white_mangrove', 'palm', 'coconut', 'river'}
COUSINS = {'oak_forest': [('walnut', 2), ('linden_forest', 2), ('dark_oak_forest', 2), ('apple', 1), ('dark_cherry', 1), ('oak', 1)],
           'beech': [('linden_forest', 2), ('dark_oak_forest', 1), ('tall_birch', 2)],
           'black_pine': [('tall_birch', 1)]}
COUSIN_SHARE = 0.1
VETERAN_SHARE = 0.05
# fixed-shape trees that stay as prod has them (owner, 2026-10-06): the jungle giants and the beach palms
KEEP_STATIC = ('static:jungle', 'static:palm')
# on claimed land, fruit, cherry blossom, azalea and pale oak stay exactly as they are (owner, 2026-10-08), and so do
# mangroves: players plant them in tight groves, and a new mangrove dropped into one stands in its neighbours' fresh
# shade, which Dynamic Trees does not let a tree survive (a quarter of a 84-tree grove did not stand). Matched by word
# in a fixed-shape kind (static:dark_cherry, static:oak_with_azalea_leaves) or a Dynamic Trees species or trunk id
CLAIM_KEEP_WORDS = ('apple', 'cherry', 'walnut', 'azalea', 'pale_oak', 'mangrove')


def kept_as_is(x, z, kind):
    """A tree the replant leaves exactly as prod has it: every mangrove, anywhere (owner, 2026-10-09: replanted marsh
    mangroves stood 140 of 183 and read as plain leaf blocks; prod's own look right), and on claimed land the kinds above."""
    k = kind or ''
    return 'mangrove' in k or ZONES.get((x >> 4, z >> 4)) == 'claim' and any(w in k for w in CLAIM_KEEP_WORDS)

KEEP_GAP = 3
# species whose fork recipe does not stand yet (the mangroves collapse to one branch block seconds after placement,
# 2026-10-07): the old Dynamic Trees tree of that kind is spared instead of replaced, and no young tree goes on a bare root
UNPLANTABLE = {'mangrove', 'white_mangrove'}   # never planted new: prod's mangroves stay (kept_as_is), a draw of one is drawn again
ZONES = {}               # (cx, cz) -> 'claim' | 'ring' | 'played' (zones.py); a chunk not listed is wild
SPARE = set()            # (x, y, z) of old roots the clearing pass must leave alone
SPARE_NAMES = set()      # block names those spared trees are made of; the by-name wipe skips them
SPARE_NAMES_AT = defaultdict(set)   # chunk -> names the by-name wipe skips there (a kept claim tree and its neighbours)
KEPT_BLOCKS = defaultdict(list)   # chunk -> blocks of kept fixed-shape trees there; a cut whose box reaches one goes block by block
KEPT_OWN = {}            # (x, y, z) -> block name, for the kept claim trees' own logs and leaves; restored after planting


def own_blocks(t):
    """A fixed-shape tree's own blocks: its logs and leaves, not leaves of a Dynamic Trees neighbour its scan took in."""
    return [((t['x'] + v[0], t['y'] + v[1], t['z'] + v[2]), name) for v, name in
            [(v, v[4]) for v in t['branches']] + [(v, v[3]) for v in t['leaves']] if not name.startswith('dynamictrees:')]


def cut(t):
    """A fixed-shape tree the replant removes: 4+ logs (fewer is a bush), not a kept kind, not a kept claim tree."""
    return len(t['branches']) >= 4 and t['species'].split('_with_')[0] not in KEEP_STATIC and not kept_as_is(t['x'], t['z'], t['species'])
# --wild: species from the treepack's worldgen table instead of the old tree's kind
FOREST_WORDS = ('forest', 'woodlands', 'taiga', 'swamp', 'rainforest', 'marsh', 'woods', 'mire', 'bog', 'fen', 'tundra')
FIELD = {'oak_forest': 'oak', 'beech': 'beech_field', 'linden_forest': 'linden', 'dark_oak_forest': 'dark_oak'}
FRUIT = [('apple', 1), ('dark_cherry', 1), ('walnut', 1)]


# the 34 planner keys; a worldgen entry that names newhaven:<key> is read as is (the biome matrix writes those)
KEYS = {'oak', 'oak_forest', 'beech', 'beech_field', 'dark_oak', 'dark_oak_forest', 'linden', 'linden_forest', 'walnut', 'birch',
        'tall_birch', 'dark_cherry', 'apple', 'acacia', 'marula', 'baobab', 'olive', 'cypress', 'cedar', 'spruce', 'fir', 'larch',
        'mega_spruce', 'pine', 'black_pine', 'mangrove', 'white_mangrove', 'azalea', 'palm', 'coconut', 'river', 'jungle',
        'mega_jungle', 'pale_oak', 'holm_oak', 'kapok'}
WATER_EDGE = {}          # biome -> the species that keeps a spot by the water there (default: the river tree)
REGROW = {}              # biome -> share of its bare roots that get a young tree under --bare half (default 0.5)


def wild_table(path):
    """biome -> [(key, weight)] from the treepack's worldgen table (world_gen/default.json).
    New-format entries (newhaven:<key> ids from the biome matrix) are taken as written, with `_water_edge`.
    Old-format entries get forest or field variants by biome name, the planner's fruit trees in temperate
    biomes and a field dark oak in swamps."""
    out = {}
    for e in json.load(open(path)):
        biome = e['select']
        if not isinstance(biome, str): continue           # the pattern entries are the treeless ones
        sp = e['apply'].get('species'); weights = {sp: 1} if isinstance(sp, str) else (sp or {}).get('random', {})
        unknown = sorted(sid for sid in weights if sid.startswith('newhaven:') and sid[9:] not in KEYS and sid != 'newhaven:nh_pale_oak')
        if unknown: raise SystemExit('%s: %s in %s is not a planner key; add it to replant.KEYS' % (path, ', '.join(unknown), biome))
        if weights and all(sid.startswith('newhaven:') and sid[9:] in KEYS for sid in weights):
            out[biome] = [(sid[9:], w) for sid, w in weights.items()]
            if e.get('_water_edge'): WATER_EDGE[biome] = e['_water_edge']
            if e.get('_regrow') is not None: REGROW[biome] = float(e['_regrow'])
            continue
        forest = any(w in biome for w in FOREST_WORDS)
        mix = []
        for sid, w in weights.items():
            if sid == 'null': continue
            k = sid.split(':')[1]
            k = {'oak': 'oak_forest', 'linden': 'linden_forest', 'dark_oak': 'dark_oak_forest', 'nh_pale_oak': 'pale_oak'}.get(k, k)
            if not forest: k = FIELD.get(k, k)
            mix.append((k, w))
        if 'temperate' in biome or 'birch' in biome or 'mixed_forest' in biome: mix += FRUIT
        if 'swamp' in biome: mix.append(('dark_oak', 3))
        out[biome] = mix
    return out


def wild_key(table, s, rng):
    """The species a wild stand of this root's biome would hold; None when the table has nothing for it."""
    if s.get('species') == 'dynamictrees:azalea' and 'beach' not in s.get('biome', ''): return 'azalea'   # understory stays; not on sand
    # a beach with no row of its own, or a fixed-shape palm (carries no biome), takes the planner's beach mix
    mix = table.get(s.get('biome', '')) or (MIX['beach'] if 'beach' in s.get('biome', '') or s.get('kind') == 'static:palm' else None)
    mix = [(k, w) for k, w in mix if k not in UNPLANTABLE] if mix else mix
    if not mix: return None
    return rng.choices([k for k, _ in mix], [w for _, w in mix])[0]


chunk_biome = {}         # (cx, cz) -> biome, from biomemap.py's biomes.npz when --biomes is given


def load_chunk_biomes(path):
    b = np.load(path); names = [str(s) for s in b['biome_names']]
    chunk_biome.update({(int(x), int(z)): names[i] for x, z, i in zip(b['cx'], b['cz'], b['biome'])})


def plan_keep(area, static, heights, histories, ground, rng, wild=None, bare='half'):
    """One new tree per old tree, at its spot, of its kind (or a cousin), at about its old height.
    With a wild table, of the species the treepack's worldgen would put in that biome instead."""
    import sys
    sys.path.insert(0, os.path.expanduser('~/worktrees/new-haven/trees-realsize/mods/newhaven-trees'))
    import jocode
    tall = {k: [[(jocode.measure(c)['height'], c) for c in h] for h in hs] for k, hs in histories.items()}
    chunks = {tuple(c) for c in area['area']}
    kept_dt = [q for q in heights if q['height'] > 0 and (q['x'] >> 4, q['z'] >> 4) in chunks
               and kept_as_is(q['x'], q['z'], '%s %s' % (q.get('species') or '', q['trunk']))]
    for q in kept_dt:                                    # a kept claim tree: the clearing pass leaves it and its blocks
        SPARE.add((q['x'], q['y'], q['z']))
        names = {q['trunk'], q['trunk'][:-len('_branch')] + '_leaves'} if q['trunk'].endswith('_branch') else {q['trunk']}
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1): SPARE_NAMES_AT[((q['x'] >> 4) + dx, (q['z'] >> 4) + dz)] |= names
    old = [dict(x=q['x'], y=q['y'], z=q['z'], kind=q['trunk'], h=q['height'], biome=q.get('biome', ''), species=q.get('species', ''))
           for q in heights if q['height'] > 0 and (q['x'] >> 4, q['z'] >> 4) in chunks and (q['x'], q['y'], q['z']) not in SPARE]
    # a fixed-shape tree carries no biome of its own; in the wild it takes its chunk's (biomes.npz), so it is replaced
    # by what the biome table says and not by its old kind
    old += [dict(x=t['x'], y=t['y'], z=t['z'], kind=t['species'], h=t['height'], biome=t.get('biome') or chunk_biome.get((t['x'] >> 4, t['z'] >> 4), ''), species='')
            for t in static if cut(t) and (t['x'] >> 4, t['z'] >> 4) in chunks]
    if wild is not None and bare in ('all', 'half'):
        # a bare root (the tree rotted at generation, #336) still marks where worldgen wanted a tree; how many of them
        # get a young tree is the biome's call (REGROW from the table: none in open country, half in forest)
        old += [dict(x=q['x'], y=q['y'], z=q['z'], kind='bare', h=12, biome=q.get('biome', ''), species='') for q in heights
                if q['height'] == 0 and (q['x'] >> 4, q['z'] >> 4) in chunks and (bare == 'all' or rng.random() < REGROW.get(q.get('biome', ''), 0.5))]
    kept, drop = [], Counter()
    for s in old:
        # Stage 0 rules (owner, 2026-10-08): in a claim every tree comes back as the same kind on the same spot (fruit,
        # cherry blossom, azalea and pale oak are not touched at all); outside claims the biome table decides, and where
        # someone has played an hour or more the spots they cleared (bare roots) stay clear
        zone = ZONES.get((s['x'] >> 4, s['z'] >> 4), 'wild')
        protected = zone == 'claim'
        if s['kind'] == 'bare' and zone != 'wild': drop['bare root left bare (%s)' % zone] += 1; continue
        key = KIND.get(s['kind']) or KIND.get(s['kind'].split('_with_')[0])   # an oak under jungle leaves is still an oak
        if wild is not None and not protected: key = wild_key(wild, s, rng) or key
        if not key: drop['unknown kind'] += 1; continue
        if key in UNPLANTABLE: drop['no viable recipe'] += 1; continue
        if wild is None and not protected and key in COUSINS and rng.random() < COUSIN_SHARE:
            c = COUSINS[key]; key = rng.choices([k for k, _ in c], [w for _, w in c])[0]
        w = None if key in SHORE or protected else ground.water_within(s['x'], s['z'], 4)   # a player's tree keeps its spot
        if w is not None and w <= 2 and zone != 'played':     # a played chunk's tree keeps its spot; it takes the water-edge kind
            # step back from the water: the nearest dry natural spot 3 to 5 blocks inland in this chunk
            spot = None
            for r in (3, 4, 5):
                for dx in range(-r, r + 1):
                    for dz in (-r, r):
                        for x, z in ((s['x'] + dx, s['z'] + dz), (s['x'] + dz, s['z'] + dx)):
                            g = ground.at(x, z)
                            if g and not g[1] and g[2] and (ground.water_within(x, z, 2) is None) and spot is None: spot = (x, g[0], z)
            if not spot: drop['water'] += 1; continue
            s = dict(s, x=spot[0], y=spot[1], z=spot[2]); drop['moved from water'] += 1
        elif w is not None:
            edge = WATER_EDGE.get(s.get('biome', ''))
            edge = [k for k in edge or () if k not in UNPLANTABLE]
            key = rng.choice(edge) if edge else 'river'
        if key not in tall: drop['no shape'] += 1; continue
        shapes = rng.choice(tall[key]); full = shapes[-1][0]       # one garden copy's growth, drawn per tree
        if s['kind'] == 'bare' and bare == 'half':
            target = rng.uniform(0.45, 0.65) * full; band = 'middle'          # regrowth: young trees fill the gaps
        elif protected:                                   # a player's tree comes back about the size it was, never a giant
            target = min(full, max(6, s['h'] * rng.uniform(1.0, 1.15))); band = 'mature' if target >= 0.6 * full else 'middle'
        elif rng.random() < VETERAN_SHARE: target = full; band = 'full'
        else:
            same = (KIND.get(s['kind']) or KIND.get(s['kind'].split('_with_')[0])) == key
            target = min(full, max(6, s['h'] * rng.uniform(1.0, 1.35))) if same else rng.uniform(0.6, 0.9) * full
            band = 'mature' if target >= 0.6 * full else 'middle'
        code = next(c for hh, c in shapes if hh >= target - 0.5)
        relief, crest = ground.relief(s['x'], s['z'], s['y'])
        capped = relief > 6 or crest > 3
        y = s['y']
        if key in SHORE:
            # a shore tree's root block goes on the floor: the soil under the water, below the prop roots it replaces.
            # Planted at the old root height (up on the prop roots, or on the water) a mangrove drops to one block
            # within two seconds; on the floor it stands (tested 2026-10-07, 3 of 3 each way)
            f = ground.floor(s['x'], s['z'])
            if f is not None: y = f
        kept.append(dict(x=s['x'], y=y, z=s['z'], key=key, band=band, code=code, turns=rng.randrange(4), fertility=0 if capped else 4,
                         target=round(target), zone=zone))
    # trees moved off a bank must not land on each other, nor on a kept giant or palm
    out, cells, giants = [], defaultdict(list), defaultdict(list)
    for t in static:
        if len(t['branches']) >= 4 and not cut(t):
            giants[(t['x'] >> 4, t['z'] >> 4)].append(t)
            if kept_as_is(t['x'], t['z'], t['species']): KEPT_OWN.update(own_blocks(t))
            for v in t['branches'] + t['leaves']:
                p = (t['x'] + v[0], t['y'] + v[1], t['z'] + v[2]); KEPT_BLOCKS[(p[0] >> 4, p[2] >> 4)].append(p)
    for q in kept_dt: giants[(q['x'] >> 4, q['z'] >> 4)].append(q)
    near = lambda s, grid, c: any(max(abs(s['x'] - k['x']), abs(s['z'] - k['z'])) < KEEP_GAP
                                  for dx in (-1, 0, 1) for dz in (-1, 0, 1) for k in grid[(c[0] + dx, c[1] + dz)])
    for s in kept:
        c = (s['x'] >> 4, s['z'] >> 4)
        if s['zone'] == 'claim': out.append(s); cells[c].append(s); continue   # same spot: it stood there before
        if near(s, giants, c): drop['next to a kept tree'] += 1; continue
        if near(s, cells, c): drop['too close'] += 1; continue
        out.append(s); cells[c].append(s)
    return out, old, dict(drop=drop)


SOIL_TAGS = ('#minecraft:dirt', '#minecraft:sand', 'minecraft:clay', 'minecraft:gravel')
LEAF_TAGS = ('#minecraft:leaves', '#dynamictrees:leaves')    # the treepack tags its own leaf blocks into the second
ROOTY = ('grass_block', 'podzol', 'moss_block', 'mud', 'dirt', 'coarse_dirt', 'sand', 'red_sand')


def surface(r, x, z, guess, up=8, down=8):
    """The top soil block of a column in the live world, after the clearing pass: scanning down from above the planned
    height, the first block that is not replaceable (air, water and plants are), if it is soil; None otherwise. The
    region files cannot tell a mangrove's buried roots from its prop roots (block names carry no state), so a shore
    tree's height comes from here; planted a block too deep, inside the mud, it does not stand."""
    for y in range(guess + up, guess - down, -1):
        if 'passed' in r.cmd('execute unless block %d %d %d #minecraft:replaceable' % (x, y, z)).lower():
            if any('passed' in r.cmd('execute if block %d %d %d %s' % (x, y, z, t)).lower() for t in LEAF_TAGS): continue   # a neighbour's crown
            if any('passed' in r.cmd('execute if block %d %d %d %s' % (x, y, z, t)).lower() for t in SOIL_TAGS): return y
            for soil in ROOTY:                           # a bare root left on the surface is ground: back to its soil
                if 'passed' in r.cmd('execute if block %d %d %d dynamictrees:rooty_%s' % (x, y, z, soil)).lower():
                    r.cmd('setblock %d %d %d minecraft:%s' % (x, y, z, soil)); return y
            return None
    return None


def blocks_of(chunks):
    out = defaultdict(list)
    for cx, cz in chunks: out[(cx // BLOCK, cz // BLOCK)].append((cx, cz))
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('area'); ap.add_argument('static'); ap.add_argument('stages')
    ap.add_argument('--region', required=True); ap.add_argument('--built')
    ap.add_argument('--port', type=int, default=25696); ap.add_argument('--password', default='treestest')
    ap.add_argument('--seed', type=int, default=7); ap.add_argument('--dry', action='store_true')
    ap.add_argument('--keep-layout', metavar='OLD_HEIGHTS', help='re-make the old forest tree for tree (old roots with measured heights); needs --histories')
    ap.add_argument('--histories', help='garden output files (comma-separated) whose growth histories give the shapes by height')
    ap.add_argument('--wild', metavar='WORLD_GEN_JSON', help="with --keep-layout: each new tree's species from the treepack worldgen table for its biome, not its old kind")
    ap.add_argument('--biomes', metavar='BIOMES_NPZ', help='biomemap.py scan of the same world: gives fixed-shape trees their chunk biome')
    ap.add_argument('--bare', choices=('keep', 'all', 'half', 'clear'), default='half',
                    help="with --wild: bare roots stay (keep), get a mature tree (all), half get a young tree (half, the chosen 'regen' "
                         "treatment, 2026-10-05), or become plain soil (clear)")
    ap.add_argument('--zones', metavar='ZONES_JSON', help="zones.py output: claim and ring chunks get the same kind on the same spot, "
                    "played chunks (an hour or more) keep their bare roots bare; with --keep-layout")
    a = ap.parse_args()
    if KEYS - set(SPACING): raise SystemExit('planner keys with no SPACING entry: %s' % sorted(KEYS - set(SPACING)))
    if a.zones:
        z = json.load(open(a.zones))
        ZONES.update({tuple(c): k for k in ('played', 'ring', 'claim') for c in z[k]})
    t0 = time.time(); lap = lambda what: print('%s: %.0f s' % (what, time.time() - t0), flush=True)
    from treeshapes import use_region; use_region(a.region)
    area = json.load(open(a.area)); static = json.load(open(a.static)); stages = json.load(open(a.stages))
    built = json.load(open(a.built)) if a.built else {}
    chunks = {tuple(c) for c in area['area']}
    rng = random.Random(a.seed)
    ground = Ground(terrain(chunks, a.area.replace('.json', '-terrain.npz'))); lap('terrain read')
    if a.biomes: load_chunk_biomes(a.biomes)
    if a.keep_layout:
        hist = {}                                       # trial id -> growth histories, one per garden copy
        for f in a.histories.split(','):
            g = json.load(open(f))
            hist.update({sid: [h] for sid, h in g.get('histories', {}).items()})
            hist.update(g.get('copy_histories', {}))
        by_key = {k: hist[v.get('trial', v['id'])] for k, v in stages.items() if v.get('trial', v['id']) in hist}   # shapes by the trial id they grew under
        kept, old, info = plan_keep(area, static, json.load(open(a.keep_layout)), by_key, ground, rng, wild_table(a.wild) if a.wild else None, a.bare)
        info.update(glade_chunks=0, grid=0, topped_up=0, short_blocks={})
    else:
        kept, old, info = plan(a, area, static, stages, built, ground, rng)
    lap('planned')
    bands = Counter(s['band'] for s in kept); species = Counter(s['key'] for s in kept)
    print('old trees %d, new %d (%.2f to 1); by age %s; capped on slopes %d' % (len(old), len(kept), len(kept) / max(1, len(old)),
          dict(bands), sum(1 for s in kept if s['fertility'] == 0)))
    print('by species:', ', '.join('%s %d' % kv for kv in species.most_common()))
    print('dropped: %s; glade chunks %d of %d; grid sites %d; topped up for 1:1: %d; blocks still short: %s' % (
          dict(info['drop']), info['glade_chunks'], len(chunks), info['grid'], info['topped_up'], info['short_blocks'] or 'none'))
    json.dump(dict(kept=kept), open(a.area.replace('.json', '-plan.json' if a.dry else '-planted.json'), 'w'))
    if a.dry: return

    r = Rcon(a.port, a.password); sent = Counter()
    blocks = blocks_of(chunks)
    roots = defaultdict(list); trees = defaultdict(list); cuts = defaultdict(list)
    for q in area['roots']:
        if (q['x'] >> 4, q['z'] >> 4) in chunks and (q['x'], q['y'], q['z']) not in SPARE: roots[((q['x'] >> 4) // BLOCK, (q['z'] >> 4) // BLOCK)].append(q)
    for s in kept: trees[((s['x'] >> 4) // BLOCK, (s['z'] >> 4) // BLOCK)].append(s)
    for t in static:
        if cut(t) and (t['x'] >> 4, t['z'] >> 4) in chunks: cuts[((t['x'] >> 4) // BLOCK, (t['z'] >> 4) // BLOCK)].append(t)
    # a block with no wood or leaf block at all (area_inputs' tree_chunks) has nothing to clear: it is never loaded for it
    woody = {((cx // BLOCK), (cz // BLOCK)) for cx, cz in area['tree_chunks']} if 'tree_chunks' in area else set(blocks)

    def loaded(b, work):
        x0, z0 = b[0] * BLOCK * 16, b[1] * BLOCK * 16
        r.cmd('forceload add %d %d %d %d' % (x0, z0, x0 + BLOCK * 16 - 1, z0 + BLOCK * 16 - 1)); time.sleep(1.5)
        work()
        # anything that still fell (decaying leaves outside the cut) goes before the block unloads and freezes it
        r.cmd('kill @e[type=minecraft:item,x=%d,y=-64,z=%d,dx=%d,dy=384,dz=%d]' % (x0, z0, BLOCK * 16 - 1, BLOCK * 16 - 1)); sent['sweep'] += 1
        r.cmd('forceload remove %d %d %d %d' % (x0, z0, x0 + BLOCK * 16 - 1, z0 + BLOCK * 16 - 1))

    # Killing trees and clearing leaves with drops on scatters seeds and sticks over the whole area, and they lie
    # frozen in every chunk that unloads; drops stay off for both passes.
    drops = 'true' in r.cmd('gamerule doTileDrops')
    r.cmd('gamerule doTileDrops false')
    try:
        bare_xyz = set()
        if a.keep_layout and a.bare == 'clear':
            bare_xyz = {(q['x'], q['y'], q['z']) for q in json.load(open(a.keep_layout)) if q['height'] == 0}
        work_passes(r, blocks, roots, trees, cuts, stages, sent, loaded, lap, bare_xyz, woody)
    finally:
        if drops: r.cmd('gamerule doTileDrops true')
    json.dump(dict(kept=kept), open(a.area.replace('.json', '-planted.json'), 'w'))   # again: shore trees took the live surface height


SOILS = ('grass_block', 'dirt', 'podzol', 'coarse_dirt', 'rooted_dirt', 'moss_block', 'mud', 'sand', 'mycelium', 'red_sand')


def work_passes(r, blocks, roots, trees, cuts, stages, sent, loaded, lap, bare_xyz=frozenset(), woody=None):

    # pass 1: everything that stands goes
    for b in sorted(blocks):
        if not (roots[b] or cuts[b] or b in (woody if woody is not None else blocks)):
            sent['skipped clear'] += 1; continue
        def clear():
            for q in roots[b]:
                r.cmd('dt killtree %d %d %d' % (q['x'], q['y'], q['z'])); sent['kill'] += 1
                if (q['x'], q['y'], q['z']) in bare_xyz:
                    # --bare clear: the rooty block goes back to the soil it mimics
                    for soil in SOILS:
                        r.cmd('execute if block %d %d %d dynamictrees:rooty_%s run setblock %d %d %d minecraft:%s' % (q['x'], q['y'], q['z'], soil, q['x'], q['y'], q['z'], soil))
                    sent['soil'] += 1
            # killtree only reaches what still connects to a root; prod also holds leafless branch skeletons whose roots
            # rotted at generation (#336), so every old family's branch and leaf block in the block is wiped by name
            old = {q['trunk'] for q in roots[b] if str(q.get('trunk', '')).endswith('_branch')}   # a bush over a bare root reports its leaves; leave those
            names = (set(LEAVES) | old | {n[:-len('_branch')] + '_leaves' for n in old}) - SPARE_NAMES
            for cx, cz in blocks[b]:
                for name in sorted(names - SPARE_NAMES_AT.get((cx, cz), set())):
                    r.cmd('fill %d 40 %d %d 167 %d air replace %s' % (cx * 16, cz * 16, cx * 16 + 15, cz * 16 + 15, name)); sent['leaves'] += 1
            for t in cuts[b]:
                pts = [(t['x'] + v[0], t['y'] + v[1], t['z'] + v[2]) for v in t['branches'] + t['leaves']]
                box = [min(p[i] for p in pts) for i in range(3)] + [max(p[i] for p in pts) for i in range(3)]
                near = [p for cx in range(box[0] >> 4, (box[3] >> 4) + 1) for cz in range(box[2] >> 4, (box[5] >> 4) + 1) for p in KEPT_BLOCKS.get((cx, cz), ())]
                if any(box[0] <= x <= box[3] and box[1] <= y <= box[4] and box[2] <= z <= box[5] for x, y, z in near):
                    # a kept tree stands inside this one's box: clear only this tree's own blocks
                    for (x, y, z), name in zip(pts, [v[4] for v in t['branches']] + [v[3] for v in t['leaves']]):
                        if (x, y, z) in KEPT_OWN: continue      # two scans can share a log; the kept tree keeps it
                        r.cmd('execute if block %d %d %d %s run setblock %d %d %d air' % (x, y, z, name, x, y, z)); sent['cut by block'] += 1
                    continue
                for name in sorted({v[4] for v in t['branches']} | {v[3] for v in t['leaves']}):
                    r.cmd('fill %d %d %d %d %d %d air replace %s' % tuple(box + [name])); sent['cut'] += 1
        loaded(b, clear)
    lap('cleared')
    # pass 2: plant, set fertility, and fill any air under the trunk footprint
    failed = 0
    for b in sorted(blocks):
        if not trees[b]:
            sent['skipped plant'] += 1; continue
        def plant():
            nonlocal failed
            # shortest first: a tree planted under a neighbour's fresh crown gets too little light for its leaves and
            # Dynamic Trees takes it down on the spot (tested 2026-10-08, any species); short trees planted first stand
            # in the open, and the taller ones' crowns go over them
            for s in sorted(trees[b], key=lambda s: s['target']):
                if s['key'] in SHORE:
                    y = surface(r, s['x'], s['z'], s['y']); sent['surface'] += 1
                    if y is None: failed += 1; continue
                    s['y'] = y
                reply = r.cmd('dt settree %d %d %d %s %s %d' % (s['x'], s['y'], s['z'], stages[s['key']]['id'], s['code'], s.get('turns', 0))); sent['plant'] += 1   # turned like worldgen does
                if 'Successfully' not in reply: failed += 1; continue
                r.cmd('dt fertility %d %d %d %d' % (s['x'], s['y'], s['z'], s['fertility'])); sent['fertility'] += 1
                if s['key'] not in SHORE: ground(r, s); sent['ground'] += 1      # no dirt towers in the water under shore trees
        loaded(b, plant)
    # pass 3: a new crown planted beside a kept claim tree (fruit, cherry blossom, azalea, pale oak) overwrites its
    # leaves; put back every one of its own blocks that is now air or leaves, never a new tree's branch
    kept_at = defaultdict(list)
    for (x, y, z), name in KEPT_OWN.items(): kept_at[((x >> 4) // BLOCK, (z >> 4) // BLOCK)].append((x, y, z, name))
    for b in sorted(kept_at):
        def restore():
            for x, y, z, name in kept_at[b]:
                state = name + ('[persistent=true]' if name.endswith('_leaves') else '')
                for test in LEAF_TAGS + ('minecraft:air',):
                    r.cmd('execute if block %d %d %d %s unless block %d %d %d %s run setblock %d %d %d %s' % (x, y, z, test, x, y, z, name, x, y, z, state))
                sent['restore'] += 1
        loaded(b, restore)
    r.cmd('save-all')
    lap('planted')
    print('failed plantings %d; commands %s' % (failed, dict(sent)))


if __name__ == '__main__':
    main()
