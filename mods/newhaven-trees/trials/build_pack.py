"""Scratch treepack for shape trials: the current repo treepack plus the trial families and species in trials.json.

usage: build_pack.py   (writes ./src next to this file)
Everything a family needs is generated: branch models, leaf block states, loot tables (with the stripped
table), seed item models, English names and placeholder shapes so verify.py and worldgen have something to load.

NH_PACK_BASE picks the treepack src to start from, NH_PACK_OUT where to write, NH_PACK_LANG=0 leaves the
English names out (the state before names were added, for a before/after test).

NH_PACK_SHIP=ship.json builds the pack that ships (#351 Stage 1) instead of the trial pack. ship.json maps each
planner key to the trial species that won; start from prod's treepack (NH_PACK_BASE) so its families stay
defined. Only the winners are written, each renamed to newhaven:<key>, or newhaven:nh_<key> where <key> is a stock
Dynamic Trees species (their seeds and saplings share the dynamictrees namespace, so oak_seed is taken). Families
keep their names: they are block ids, and prod's own families hold the plain ones. Families and leaves no winner
uses are left out. Where a winner takes a name prod already has (newhaven:beech), the new recipe takes it over:
seeds players hold grow the new tree, and TreeLogMigration moves any old tree that kept its stored species onto
the new wood. The old family's common species becomes <key>_legacy (the old recipe, no seed or sapling of its own,
dropping the new seed), so trees with no stored species still resolve. Writes ship-ids.json (key -> {id}) beside
ship.json for biomemix.py --ids and the planner.
"""
import json
import os
import shutil
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
import sys; sys.path.insert(0, os.path.dirname(HERE))
import stock_dt
BASE = os.path.expanduser(os.environ.get('NH_PACK_BASE', '~/worktrees/new-haven/trees-realsize/mods/newhaven-trees/src'))
DT_JAR = os.path.expanduser('~/projects/new-haven/server/data/mods/dynamictrees-neoforge-1.21.1-1.7.2.jar')
SRC = os.path.expanduser(os.environ.get('NH_PACK_OUT', os.path.join(HERE, 'src')))
# what the seed of a wood is called; anything else is "<Name> Seed"
SEEDS = {'nh_oak': 'Acorn', 'nh_dark_oak': 'Acorn', 'nh_spruce': 'Cone', 'nh_pine': 'Cone', 'nh_apple': 'Pip', 'nh_dark_cherry': 'Pit',
         'nh_holm_oak': 'Acorn', 'nh_stone_pine': 'Cone'}


def title(key):
    return key.replace('nh_', '', 1).replace('_', ' ').title()
T, A = 'trees/newhaven', 'assets/dynamictrees'


def w(path, obj):
    path = os.path.join(SRC, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    json.dump(obj, open(path, 'w'), indent=2)



def mod_jars():
    """Readable mod jars: the scratch server's, then the trial client instance's (bind-mounted server jars, like the
    vendored Vinery, leave only placeholders in the server's mods folder)."""
    import glob
    for jar in sorted(glob.glob(os.path.join(HERE, 'run/data/mods/*.jar'))) + sorted(glob.glob(os.path.expanduser(
            '~/.local/share/PrismLauncher/instances/New-Haven-Trees/.minecraft/mods/*.jar'))):
        if zipfile.is_zipfile(jar):
            yield jar


def leaf_texture(texture):
    """The PNG of a texture id (ns:block/x) from the mod jars on the scratch server, as RGBA."""
    from PIL import Image
    import glob, io
    ns, path = texture.split(':')
    want = 'assets/%s/textures/%s.png' % (ns, path)
    for jar in mod_jars():
        with zipfile.ZipFile(jar) as z:
            if want in z.namelist():
                return Image.open(io.BytesIO(z.read(want))).convert('RGBA')
    raise RuntimeError('texture %s not found in the scratch mods' % texture)


def frond_texture(src):
    """A palm frond sprite from a leaf texture's own pixels, in grey so the biome tint (and seasons) colour it.
    Rows 0-3 are the frond seen side-on (DT's frond loader stretches them along the frond, base at u 0, tip at u 15):
    a rib with leaflets that shorten toward the tip. Rows 4-15 are the fan the core block shows."""
    from PIL import Image
    greys = sorted(int(0.3 * r + 0.59 * g + 0.11 * b) for r, g, b, a in src.getdata() if a)
    lo, hi = greys[len(greys) // 5], greys[-1]
    def px(i):                                  # light-to-dark leaf greys, stretched so the tint reads clean
        v = greys[(i * 7919) % len(greys)]
        v = int(150 + 90 * (v - lo) / max(1, hi - lo))
        v = max(140, min(245, v))
        return (v, v, v, 255)
    out = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for u in range(15):
        out.putpixel((u, 1), px(u))                                     # rib
        if u % 2 == 0: out.putpixel((u, 0), px(u + 31))                 # leaflets up
        if u < 13: out.putpixel((u, 2), px(u + 57))                     # leaflets hanging down
        if u < 9 and u % 2 == 1: out.putpixel((u, 3), px(u + 83))
    for r in range(4, 16):
        half = (r - 3) * 0.65
        for u in range(16):
            if abs(u - 7.5) <= half and (u + r) % 3 != 0:
                out.putpixel((u, r), px(u * 16 + r))
    return out


def palm_leaves(name, lp, bark):
    """Palm leaves need DT's frond models: a multipart state (fronds, core top, core bottom, plain leaves by
    distance and direction) like DT's own palm_fronds generator writes, plus a frond sprite."""
    frond = 'dynamictrees:block/%s_frond' % name
    path = os.path.join(SRC, 'assets/dynamictrees/textures/block/%s_frond.png' % name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    frond_texture(leaf_texture(lp['primitive_leaves'].replace(':', ':block/'))).save(path)
    base = 'dynamictrees:block/palm_leaves/%s' % name
    w('%s/models/block/palm_leaves/%s_frond.json' % (A, name), {'loader': lp.get('frond_model_loader', 'dynamictrees:large_palm_fronds'),
                                                               'textures': {'frond': frond}})
    w('%s/models/block/palm_leaves/%s_core_top.json' % (A, name), {'parent': 'dynamictrees:block/smartmodel/palm/core_top', 'textures': {'frond': frond}})
    w('%s/models/block/palm_leaves/%s_core_bottom.json' % (A, name), {'parent': 'dynamictrees:block/smartmodel/palm/core_bottom',
                                                                     'textures': {'core_bottom': bark or frond}})
    leaves = lp.get('model', lp['primitive_leaves'].replace(':', ':block/'))
    w('%s/blockstates/%s_leaves.json' % (A, name), {'multipart': [
        {'when': {'distance': '1|2'}, 'apply': {'model': base + '_frond'}},
        {'when': {'distance': '3'}, 'apply': {'model': base + '_core_top'}},
        {'when': {'distance': '4'}, 'apply': {'model': base + '_core_bottom'}},
        {'when': {'OR': [{'direction': '0', 'distance': '1|2'}, {'distance': '5|6|7'}]}, 'apply': {'model': leaves}},
    ]})


def model_texture(model):
    """The 'all' (or first) texture a cube model names, read from the scratch mod jars."""
    import glob
    ns, path = model.split(':')
    want = 'assets/%s/models/%s.json' % (ns, path)
    for jar in mod_jars():
        with zipfile.ZipFile(jar) as z:
            if want in z.namelist():
                tex = json.loads(z.read(want))['textures']
                return tex.get('all') or next(v for k, v in tex.items() if k != 'particle')
    raise RuntimeError('model %s not found in the scratch mods' % model)


def greyscale_leaves(name, lp):
    """Pre-coloured leaves (Vinery's fruit leaves) ignore biome and season tint. Keep their pattern, drop the colour:
    a grey copy of the texture on the tinted vanilla leaves model, so they colour like every other leaf."""
    src = leaf_texture(model_texture(lp.get('model', lp['primitive_leaves'].replace(':', ':block/'))))
    greys = [int(0.3 * r + 0.59 * g + 0.11 * b) for r, g, b, a in src.getdata() if a]
    lo, hi = min(greys), max(greys)
    out = src.copy()
    out.putdata([(v, v, v, a) if a else (0, 0, 0, 0) for v, a in
                 ((int(120 + 125 * (int(0.3 * r + 0.59 * g + 0.11 * b) - lo) / max(1, hi - lo)), a) for r, g, b, a in src.getdata())])
    path = os.path.join(SRC, 'assets/dynamictrees/textures/block/%s_leaves.png' % name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    out.save(path)
    w('%s/models/block/%s_leaves.json' % (A, name), {'parent': 'minecraft:block/leaves', 'textures': {'all': 'dynamictrees:block/%s_leaves' % name}})
    w('%s/blockstates/%s_leaves.json' % (A, name), {'variants': {'': {'model': 'dynamictrees:block/%s_leaves' % name}}})

def stock_species(stock):
    return {n.split('/')[-1][:-5] for n in stock.namelist() if n.startswith('trees/dynamictrees/species/') and n.endswith('.json')}


def ship_trials(trials, ship, stock):
    """The trials cut down to the winners in ship.json and renamed; returns (trials, final name -> trial name)."""
    taken = stock_species(stock)
    final = {trial: ('nh_' + key if key in taken else key) for key, trial in ship.items()}
    if len(set(final.values())) != len(final): raise SystemExit('two keys ship the same trial species: %s' % ship)
    missing = sorted(set(final) - set(trials['species']))
    if missing: raise SystemExit('ship.json names trial species that do not exist: %s' % missing)
    species = {final[n]: sp for n, sp in trials['species'].items() if n in final}
    families = {}
    for fam, f in trials['families'].items():
        mine = [final[n] for n in ship.values() if trials['species'][n]['family'] == fam]
        if not mine: continue
        families[fam] = dict(f, common=final.get(f['common']) or mine[0])
    used = {sp['leaves_properties'] for sp in species.values()} | {f['leaves'][0] for f in families.values()}
    for f in families.values(): f['leaves'] = [l for l in f['leaves'] if l in used]
    leaves = {n: lp for n, lp in trials['leaves'].items() if n in used}
    return dict(trials, species=species, families=families, leaves=leaves), {v: k for k, v in final.items()}


def take_over(names):
    """Old prod species the winners replace: a family whose common species is one of them gets <name>_legacy."""
    fams = os.path.join(SRC, T, 'families'); legacy = []
    for fn in sorted(os.listdir(fams)):
        f = json.load(open(os.path.join(fams, fn)))
        name = f.get('common_species', '').split(':')[-1]
        if name not in names: continue
        old = json.load(open(os.path.join(SRC, T, 'species', name + '.json')))
        w('%s/species/%s_legacy.json' % (T, name), dict(old, generate_seed=False, generate_sapling=False, seed='dynamictrees:%s_seed' % name,
          _comment='the old recipe, kept so old trees with no stored species resolve; drops the new %s seed' % name))
        shutil.copy(os.path.join(SRC, T, 'jo_codes', name + '.txt'), os.path.join(SRC, T, 'jo_codes', name + '_legacy.txt'))
        w('%s/families/%s' % (T, fn), dict(f, common_species='newhaven:%s_legacy' % name))
        print('took over newhaven:%s; family %s now resolves to newhaven:%s_legacy' % (name, fn[:-5], name))
        legacy.append(name)
    return legacy


def main():
    trials = json.load(open(os.path.join(HERE, 'trials.json')))
    shutil.rmtree(SRC, ignore_errors=True)
    shutil.copytree(BASE, SRC)
    stock = zipfile.ZipFile(DT_JAR)
    trial_of = {}; legacy = []
    if os.environ.get('NH_PACK_SHIP'):
        ship_path = os.environ['NH_PACK_SHIP']; ship = json.load(open(ship_path))
        trials, trial_of = ship_trials(trials, ship, stock)
        old = set(n[:-5] for n in os.listdir(os.path.join(SRC, T, 'species')))
        legacy = take_over(set(trials['species']) & old)
        ids = {key: {'id': 'newhaven:' + next(f for f, t in trial_of.items() if t == trial)} for key, trial in ship.items()}
        json.dump(ids, open(os.path.join(os.path.dirname(os.path.abspath(ship_path)), 'ship-ids.json'), 'w'), indent=1, sort_keys=True)
    seed_model = json.load(open(os.path.join(SRC, A, 'models/item/beech_seed.json')))
    loot = json.load(open(os.path.join(SRC, 'data/newhaven/loot_table/trees/branches/pine.json')))
    thick_rings = set()
    for fam, f in trials['families'].items():
        known = ('type', 'comment', 'name', 'leaves', 'common', 'log', 'stripped', 'bark', 'rings', 'bark_stripped', 'rings_stripped', 'max_branch_radius', 'max_signal_depth')
        w('%s/families/%s.json' % (T, fam), dict(({'type': f['type']} if 'type' in f else {}), _comment=f.get('comment', ''), common_leaves='newhaven:' + f['leaves'][0],
          common_species='newhaven:' + f['common'], primitive_log=f['log'], primitive_stripped_log=f['stripped'],
          max_branch_radius=f.get('max_branch_radius', 24), max_signal_depth=f.get('max_signal_depth', 96),
          **{k: v for k, v in f.items() if k not in known}))                     # root blocks and the like pass straight through
        for pre, block in (('', f['log']), ('stripped_', f['stripped'])):
            tex = f.get('bark_stripped' if pre else 'bark') or block.replace(':', ':block/')
            w('%s/blockstates/%s%s_branch.json' % (A, pre, fam), {'variants': {'': {'model': 'dynamictrees:block/%s%s_branch' % (pre, fam)}}})
            thick = f.get('max_branch_radius', 24) > 8                   # trunks over one block wide use the thick model and its ring sprites
            rings = f.get('rings_stripped' if pre else 'rings') or tex + '_top'
            w('%s/models/block/%s%s_branch.json' % (A, pre, fam), {'loader': 'dynamictrees:thick_branch' if thick else 'dynamictrees:branch',
              'family': 'newhaven:' + fam, 'textures': {'bark': tex, 'rings': rings}})
            if thick: thick_rings.add(rings)
            t = json.loads(json.dumps(loot)); t['pools'][0]['entries'][0]['name'] = block
            t['pools'][0]['entries'][0]['functions'].insert(1, {'function': 'minecraft:limit_count', 'limit': {'max': 64}})   # a tree gives at most a stack of logs
            t['random_sequence'] = 'newhaven:trees/branches/%s%s' % (pre, fam)
            w('data/newhaven/loot_table/trees/branches/%s%s.json' % (pre, fam), t)
        w('%s/models/item/%s_branch.json' % (A, fam), {'parent': 'dynamictrees:item/branch', 'textures': {
            'bark': f.get('bark') or f['log'].replace(':', ':block/'), 'rings': f.get('rings') or f['log'].replace(':', ':block/') + '_top'}})
    # the thick model needs a ring sprite made for every rings texture a thick family uses; stock only covers vanilla woods
    w('assets/minecraft/atlases/blocks.json', {'sources': [{'type': 'dynamictrees:thick_branch_rings', 'resource': r} for r in sorted(thick_rings)]})
    bark_of = {f['leaves'][0]: f.get('bark') or f['log'].replace(':', ':block/') for f in trials['families'].values()}
    for name, lp in trials['leaves'].items():
        w('%s/leaves_properties/%s.json' % (T, name), {k: v for k, v in lp.items() if k not in ('model', 'greyscale')})
        if lp.get('type') == 'palm':
            palm_leaves(name, lp, bark_of.get(name))
            continue
        if lp.get('greyscale'):
            greyscale_leaves(name, lp)
            continue
        w('%s/blockstates/%s_leaves.json' % (A, name), {'variants': {'': {'model': lp.get('model', lp['primitive_leaves'].replace(':', ':block/'))}}})
    for name, sp in trials['species'].items():
        d = dict(acceptable_soils=['dirt_like'], world_gen_acceptable_soils=['dirt_like'], generate_seed=True,
                 preferred_climate='temperate', climate_tolerance=0.7)
        d.update({k: v for k, v in sp.items() if k not in ('placeholder', 'name')})
        d['family'] = 'newhaven:' + sp['family']; d['leaves_properties'] = 'newhaven:' + sp['leaves_properties']
        w('%s/species/%s.json' % (T, name), d)
        w('%s/models/item/%s_seed.json' % (A, name), seed_model)
        # the sapling a planted seed shows: stock's sapling model for the wood this tree is built from (without a state
        # file the sapling renders as the missing-texture cube)
        w('%s/blockstates/%s_sapling.json' % (A, name), {'variants': {'': {'model': 'dynamictrees:block/saplings/%s' % sp.get('placeholder', 'oak')}}})
        grown = os.path.join(HERE, 'jo_codes', trial_of.get(name, name) + '.txt')    # shapes captured by garden.py
        codes = open(grown, 'rb').read() if os.path.isfile(grown) else stock.read('trees/dynamictrees/jo_codes/%s.txt' % sp.get('placeholder', 'oak'))
        open(os.path.join(SRC, T, 'jo_codes', name + '.txt'), 'wb').write(codes)      # placeholder until grown shapes are captured
    apple = json.loads(stock.read('trees/dynamictrees/fruits/apple.json'))
    for name, fr in trials.get('fruits', {}).items():
        w('%s/fruits/%s.json' % (T, name), dict(apple, item_stack=fr['item']))
        # the fruit block registers as dynamictrees:<name>, like branch blocks do
        w('assets/dynamictrees/blockstates/%s.json' % name, {'variants': {'age=%d' % i: {'model': 'dynamictrees:block/fruit/apple_age%d' % i} for i in range(4)}})
        drop = json.loads(stock.read('data/dynamictrees/loot_table/blocks/apple.json'))
        e = drop['pools'][0]['entries'][0]; e['name'] = fr['item']; e['conditions'][0]['block'] = 'dynamictrees:' + name
        drop['random_sequence'] = 'dynamictrees:blocks/' + name
        w('data/dynamictrees/loot_table/blocks/%s.json' % name, drop)
    cocoa = json.loads(stock.read('trees/dynamictrees/pods/cocoa.json'))
    for name, pd in trials.get('pods', {}).items():
        w('%s/pods/%s.json' % (T, name), dict(cocoa, item_stack=pd['item'], minimum_radius=pd.get('minimum_radius', 4)))
        w('assets/dynamictrees/blockstates/%s.json' % name, json.loads(stock.read('assets/dynamictrees/blockstates/cocoa.json')))
        drop = json.loads(stock.read('data/dynamictrees/loot_table/blocks/cocoa.json'))
        e = drop['pools'][0]['entries'][0]; e['name'] = pd['item']; e['conditions'][0]['block'] = 'dynamictrees:' + name
        drop['random_sequence'] = 'dynamictrees:blocks/' + name
        w('data/dynamictrees/loot_table/blocks/%s.json' % name, drop)
    # stock Dynamic Trees tags only its own leaves; a pack's leaf blocks join #dynamictrees:leaves the way an add-on's
    # datagen would put them, so commands and other mods can tell them from solid blocks
    leaves = sorted('dynamictrees:%s_leaves' % f[:-5] for f in os.listdir(os.path.join(SRC, T, 'leaves_properties')))
    w('data/dynamictrees/tags/block/leaves.json', {'replace': False, 'values': leaves})
    if os.environ.get('NH_PACK_LANG', '1') != '0':
        # Jade titles a trunk with the family's branch block and adds "Species: <name>"; without these the raw keys show
        path = os.path.join(SRC, A, 'lang/en_us.json')
        lang = json.load(open(path))
        for fam in trials['families']:
            lang['block.dynamictrees.%s_branch' % fam] = (trials['families'][fam].get('name') or title(fam)) + ' Tree'
        for name, sp in trials['species'].items():
            shown = sp.get('name') or title(name)
            lang['species.newhaven.' + name] = shown
            lang['block.dynamictrees.%s_sapling' % name] = shown + ' Sapling'
            lang['item.dynamictrees.%s_seed' % name] = '%s %s' % (shown, SEEDS.get(sp['family'], 'Seed'))
        for name in legacy:                                                            # an old tree reads as its kind
            lang['species.newhaven.%s_legacy' % name] = trials['species'][name].get('name') or title(name)
        # Jade on leaves and on a stripped trunk shows the block's own name; nothing names them otherwise
        for fam, f in trials['families'].items():
            for lp in f['leaves']: lang['block.dynamictrees.%s_leaves' % lp] = (f.get('name') or title(fam)) + ' Leaves'
        for fn in sorted(os.listdir(os.path.join(SRC, T, 'families'))):                 # prod's old families too
            fam = fn[:-5]
            branch = lang.setdefault('block.dynamictrees.%s_branch' % fam, title(fam) + ' Tree')
            lang['block.dynamictrees.stripped_%s_branch' % fam] = 'Stripped ' + branch
        for key, name in stock_dt.names().items(): lang.setdefault(key, name)         # stock ships none for these
        json.dump(lang, open(path, 'w'), indent=2)
    print('wrote', SRC, '(%d families, %d leaf types, %d species)' % (len(trials['families']), len(trials['leaves']), len(trials['species'])))


if __name__ == '__main__':
    main()
