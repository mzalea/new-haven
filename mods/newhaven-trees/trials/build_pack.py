"""Scratch treepack for shape trials: the current repo treepack plus the trial families and species in trials.json.

usage: build_pack.py   (writes ./src next to this file)
Everything a family needs is generated: branch models, leaf block states, loot tables (with the stripped
table), seed item models, English names and placeholder shapes so verify.py and worldgen have something to load.

NH_PACK_BASE picks the treepack src to start from, NH_PACK_OUT where to write, NH_PACK_LANG=0 leaves the
English names out (the state before names were added, for a before/after test).
"""
import json
import os
import shutil
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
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

def main():
    trials = json.load(open(os.path.join(HERE, 'trials.json')))
    shutil.rmtree(SRC, ignore_errors=True)
    shutil.copytree(BASE, SRC)
    stock = zipfile.ZipFile(DT_JAR)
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
        grown = os.path.join(HERE, 'jo_codes', name + '.txt')                        # shapes captured by garden.py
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
        json.dump(lang, open(path, 'w'), indent=2)
    print('wrote', SRC, '(%d families, %d leaf types, %d species)' % (len(trials['families']), len(trials['leaves']), len(trials['species'])))


if __name__ == '__main__':
    main()
