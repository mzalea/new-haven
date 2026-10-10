"""Targets and real-tree reference figures shared by the tree book and the version history."""
import json
import os
import re

TARGETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'tree-targets.json')

# Approximate real-world figures, for comparison only: ours, with the model species the arborist picked
# (review of 2 October 2026). One block is one metre.
REAL = {
    'oak': ('English oak, Quercus robur', '20 to 40 m', 'short stout trunk, very broad rounded crown about as wide as the tree is tall, heavy crooked limbs'),
    'beech': ('European beech, Fagus sylvatica', '25 to 40 m', 'tall smooth grey trunk, dense domed crown, branches start high in forest stands'),
    'acacia': ('umbrella thorn, Vachellia tortilis', '5 to 20 m', 'flat-topped umbrella crown much wider than tall, bare trunk below'),
    'marula': ('marula, Sclerocarya birrea', '9 to 18 m', 'single straight trunk, wide rounded open crown'),
    'baobab': ('African baobab, Adansonia digitata', '12 to 20 m tall, trunk 7 to 11 m across', 'enormously thick bottle trunk, short stubby branches, sparse crown'),
    'black_pine': ('black pine, Pinus nigra', '20 to 40 m', 'straight trunk, conical when young, flat-topped with age, lower trunk bare'),
    'cedar': ('cedar of Lebanon, Cedrus libani', '20 to 40 m', 'massive trunk, wide horizontal tiers of branches, broad flat top'),
    'larch': ('European larch, Larix decidua', '25 to 45 m', 'narrow cone, light open crown, drooping branchlets, sheds needles in winter'),
    'fir': ('silver fir, Abies alba', '40 to 50 m', 'tall narrow spire, regular whorls of branches'),
    'spruce': ('Norway spruce, Picea abies', '35 to 55 m', 'narrow cone, drooping branches reaching near the ground'),
    'mega_spruce': ('old-growth Sitka spruce, Picea sitchensis', '50 to 70 m', 'very tall thick trunk, crown only on the upper third'),
    'pine': ('Scots pine, Pinus sylvestris', '25 to 35 m', 'long bare orange trunk, irregular flat crown'),
    'mangrove': ('red mangrove, Rhizophora mangle', '5 to 20 m', 'arching stilt roots above the water, dense low rounded crown'),
    'white_mangrove': ('grey mangrove, Avicennia', '3 to 10 m', 'small, multi-stemmed, bushy, pencil roots'),
    'azalea': ('Pontic rhododendron, Rhododendron ponticum', '2 to 5 m', 'multi-stemmed shrub, dense foliage to the ground, wider than tall'),
    'birch': ('silver birch, Betula pendula', '15 to 25 m', 'slender white trunk, light airy crown, drooping twigs'),
    'dark_oak': ('sessile oak, Quercus petraea', '20 to 40 m', 'tall clean trunk and a dense dome in a stand; broad when grown in the open'),
    'linden': ('small-leaved lime, Tilia cordata', '20 to 35 m', 'tall trunk, dense oval to rounded crown, lower branches arching down'),
    'tall_birch': ('silver birch grown tall in a forest stand, Betula pendula', '20 to 30 m', 'long slender white trunk, small light crown near the top'),
    'olive': ('olive, Olea europaea', '5 to 12 m', 'short gnarled twisted trunk, broad rounded crown'),
    'cypress': ('Mediterranean cypress, Cupressus sempervirens', '20 to 35 m', 'tight narrow column, foliage from near the ground'),
    'jungle': ('rainforest canopy tree: a dipterocarp, Shorea, or Brazil nut, Bertholletia excelsa', '30 to 50 m', 'tall straight unbranched trunk, crown only at the top'),
    'mega_jungle': ('kapok, Ceiba pentandra', '50 to 70 m', 'massive buttressed trunk, wide flat crown above the canopy'),
    'jungle_undergrowth': ('rainforest understorey shrub; no single species', '1 to 4 m', 'low dense bush'),
    'oak_undergrowth': ('woodland understorey shrub; no single species', '1 to 4 m', 'low dense bush'),
    'apple': ('domestic apple on its own roots, Malus domestica', '4 to 10 m', 'short trunk, low wide rounded crown'),
    'dark_cherry': ('wild cherry, Prunus avium', '15 to 25 m', 'straight trunk, conical crown that rounds with age'),
    'walnut': ('common walnut, Juglans regia', '20 to 30 m', 'short stout trunk, broad open rounded crown'),
    'river': ('crack willow, Salix fragilis', '10 to 20 m', 'low, wide, rounded, by water, often leaning out over it'),
    'palm': ('Canary Island date palm, Phoenix canariensis', '10 to 20 m', 'thick straight trunk, dense heavy crown of fronds, no lean'),
    'coconut': ('coconut palm, Cocos nucifera', '15 to 30 m', 'slender, often leaning unbranched trunk, crown of long feather fronds, nuts clustered under the crown'),
    'oak_forest': ('English oak in a closed stand, Quercus robur', '25 to 40 m', 'trunk clear for a third to half its height, narrow crown that stops where the neighbour starts'),
    'dark_oak_forest': ('sessile oak in a closed stand, Quercus petraea', '20 to 40 m', 'tall clean trunk, dense dome'),
    'beech_field': ('European beech grown in the open, Fagus sylvatica', '25 to 40 m', 'low branching, crown nearly as wide as tall'),
}


def load_targets():
    if not os.path.isfile(TARGETS): return {}
    return {k: v for k, v in json.load(open(TARGETS)).items() if not k.startswith('_')}


def plain(name, table):
    """Trial variants like nh_oak_b use the plain species' entry (oak)."""
    return name if name in table else re.sub(r'_[a-z]$', '', re.sub(r'^nh_', '', name))


def target_for(name, targets):
    return targets.get(plain(name, targets))


def verdicts(name, stats, targets, which=2):
    """One figure against the target range: {stat key: {want, verdict, ok}}. which picks it from the five
    stats (2 = the median, right for trees sampled from a world; 4 = the largest, right for a grown tree
    shown with its younger stages)."""
    t, out = target_for(name, targets), {}
    if not t: return out
    for key, field, small, big in (('height', 'tall', 'too short', 'too tall'), ('width', 'canopy', 'too narrow', 'too wide')):
        lo, hi = t[field]; med = stats[key][which]
        out[key] = dict(want='%g to %g' % (lo, hi), ok=lo <= med <= hi, verdict='on target' if lo <= med <= hi else small if med < lo else big)
    wide = stats['base'][which] / 8.0
    ok = abs(wide - t['trunk']) <= 0.25
    out['base'] = dict(want='%g wide' % t['trunk'], ok=ok, verdict='on target' if ok else 'too thin' if wide < t['trunk'] else 'too thick')
    return out


def met(v):
    return '%d of %d' % (sum(x['ok'] for x in v.values()), len(v)) if v else ''


def real_for(name):
    return dict(zip(('species', 'mature_height', 'form'), REAL.get(plain(name, REAL), ('', '', ''))))


def size_ratio(name, median_height):
    """'half of real size (0.47)' from the median height and the real tree's mature height range."""
    key = plain(name, REAL)
    if key not in REAL: return ''
    nums = [float(x) for x in REAL[key][1].replace(',', ' ').split() if x.replace('.', '').isdigit()][:2]
    if not nums: return ''
    r = median_height / (sum(nums) / len(nums))
    words = ('%.1f times' % r if r >= 1.25 else 'the same as' if r >= 0.85 else 'three quarters of' if r >= 0.68 else
             'two thirds of' if r >= 0.58 else 'half of' if r >= 0.42 else 'a third of' if r >= 0.29 else
             'a quarter of' if r >= 0.22 else 'a fifth of' if r >= 0.17 else 'under a fifth of')
    return '%s real size (%.2f)' % (words, r)
