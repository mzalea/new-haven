"""Read block models and textures straight out of the mod jars (and a treepack folder)."""
import base64
import io
import json
import os
import zipfile

import numpy as np
from PIL import Image

import paths

# vanilla leaves are greyscale and tinted by biome in game; these are the plain default tints
TINT = {'minecraft:block/birch_leaves': (128, 167, 85), 'minecraft:block/spruce_leaves': (97, 153, 97),
        'minecraft:block/mangrove_leaves': (146, 190, 25)}
DEFAULT_TINT = (89, 174, 48)
TINTED = {'minecraft:block/%s_leaves' % n for n in ('oak', 'birch', 'spruce', 'jungle', 'acacia', 'dark_oak', 'mangrove')}

_zips, _dirs = None, [paths.PACK_SRC]


def add_pack(src):
    """Also look in this treepack folder (its own models and leaf definitions), ahead of the repo's."""
    if src and src not in _dirs: _dirs.insert(0, src)


def read(path):
    global _zips
    if _zips is None:
        _zips = []
        for j in paths.asset_jars():
            try: _zips.append(zipfile.ZipFile(j))
            except zipfile.BadZipFile: pass
    for d in _dirs:
        p = os.path.join(d, path)
        if os.path.isfile(p): return open(p, 'rb').read()
    for z in _zips:
        try: return z.read(path)
        except KeyError: continue
    return None


def texture(ref):
    """'ns:block/name' -> data URI of the first square frame, or None."""
    ns, path = ref.split(':')
    raw = read('assets/%s/textures/%s.png' % (ns, path))
    if raw is None: return None
    im = Image.open(io.BytesIO(raw)).convert('RGBA')
    im = im.crop((0, 0, im.width, im.width))
    grey = False
    if ref not in TINTED and ref.endswith('_leaves'):          # a grey leaf texture is tinted in game, like the vanilla ones
        px = np.asarray(im).astype(np.int16).reshape(-1, 4); px = px[px[:, 3] > 32]
        grey = len(px) > 0 and float((px[:, :3].max(1) - px[:, :3].min(1)).mean()) < 10
    if ref in TINTED or grey:
        t = TINT.get(ref, DEFAULT_TINT)
        a = np.asarray(im).astype(np.float32)
        a[..., :3] = a[..., :3] * (np.array(t, np.float32) / 255.0)
        im = Image.fromarray(a.astype(np.uint8), 'RGBA')
    buf = io.BytesIO(); im.save(buf, 'PNG')
    return 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()


def model_textures(ns, name, depth=0):
    raw = read('assets/%s/models/block/%s.json' % (ns, name))
    if raw is None or depth > 3: return {}
    doc = json.loads(raw)
    tex = {}
    parent = doc.get('parent')
    if parent and not parent.startswith('minecraft:block/cube') and not parent.startswith('block/cube'):
        pns, ppath = parent.split(':') if ':' in parent else ('minecraft', parent)
        tex.update(model_textures(pns, ppath.replace('block/', ''), depth + 1))
    tex.update(doc.get('textures', {}))
    return tex


def block_textures(block):
    """(side ref, top ref) for a block id, via its model, falling back to the usual names."""
    ns, name = block.split(':')
    tex = model_textures(ns, name)
    if not tex:                                   # no model of that name: take the first one its blockstate uses
        raw = read('assets/%s/blockstates/%s.json' % (ns, name))
        doc = json.loads(raw) if raw else {}
        for v in list(doc.get('variants', {}).values()) + [p.get('apply') for p in doc.get('multipart', [])]:
            v = v[0] if isinstance(v, list) else v
            if v and v.get('model'):
                mns, mpath = v['model'].split(':') if ':' in v['model'] else ('minecraft', v['model'])
                tex = model_textures(mns, mpath.replace('block/', '')); break
    def norm(r): return r if ':' in r else 'minecraft:' + r
    side = tex.get('side') or tex.get('all') or tex.get('bark') or (name.endswith('_leaves') and next(iter(tex.values()), None))
    top = tex.get('end') or tex.get('top') or tex.get('rings')
    side = norm(side) if side and not side.startswith('#') else '%s:block/%s' % (ns, name)
    top = norm(top) if top and not top.startswith('#') else '%s:block/%s_top' % (ns, name)
    return side, top


def leaf_texture_ref(block):
    """Texture for a leaf block. Dynamic Trees leaves copy the look of the block named in their leaves_properties."""
    ns, path = block.split(':')
    if ns != 'dynamictrees': return block_textures(block)[0]
    kind = path[:-len('_leaves')]
    raw = None
    for pack_ns in ('newhaven', 'dynamictrees'):
        raw = raw or read('trees/%s/leaves_properties/%s.json' % (pack_ns, kind))
    prim = json.loads(raw).get('primitive_leaves') if raw else None
    if prim: return block_textures(prim if ':' in prim else 'minecraft:' + prim)[0]
    return 'minecraft:block/' + path


_lang = {}


def lang(ns):
    """Every English name a namespace defines, merged across the mod jars and the treepack folders."""
    if ns not in _lang:
        read('pack.mcmeta')                      # makes sure the jars are open
        merged, path = {}, 'assets/%s/lang/en_us.json' % ns
        for z in _zips:
            try: merged.update(json.loads(z.read(path)))
            except (KeyError, ValueError): pass
        for d in reversed(_dirs):
            p = os.path.join(d, path)
            if os.path.isfile(p):
                try: merged.update(json.load(open(p)))
                except ValueError: pass
        _lang[ns] = merged
    return _lang[ns]


def display_name(kind, rid):
    """The name the game shows for 'block'/'item'/'species' ns:path, or None when no mod names it."""
    ns, path = rid.split(':')
    key = '%s.%s.%s' % (kind, ns, path)
    return lang(ns).get(key) or lang('dynamictrees').get(key)
