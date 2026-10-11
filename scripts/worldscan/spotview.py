"""Picture one spot of a world from above and from a person's eye, through the tree viewer.

usage: spotview.py <region dir> <x> <z> <out png> [--title TEXT] [--size 26]
Read-only on the world. Used for before/after pictures of a replant on a scratch world.
"""
import argparse
import json
import os
import subprocess
import sys

from PIL import Image, ImageDraw

import scalescenes
import treebook
import treeshapes
from scalescenes import ground_at, scene_box, viewpoint
from treebook import BG, INK, PAD, W, font
from treeshapes import diorama, use_region

HERE = os.path.dirname(os.path.abspath(__file__))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('region'); ap.add_argument('x', type=int); ap.add_argument('z', type=int); ap.add_argument('out')
    ap.add_argument('--title', default=''); ap.add_argument('--size', type=int, default=26)
    ap.add_argument('--pack', default=os.path.expanduser('~/.cache/nh-tree-shapes/src'), help='treepack src whose bark and leaf textures the world uses')
    a = ap.parse_args()
    use_region(a.region)
    s = dict(id='spot', kind='terrain', x=a.x, z=a.z, y=ground_at(a.x, a.z))
    ids = scene_box(s, R=min(20, a.size))
    ty = min(s['y'], s['low'] + 4)
    up = int(min(36, max(8, 0.5 * (s['y0'] + ids.shape[0] - ty))))
    t = dict(x=s['x'], y=ty, z=s['z'], height=up, width=2 * a.size - 22, logs=0, base=8, branches=[], leaves=[])
    t['terrain'] = diorama(t)
    unseen = {i for i, n in enumerate(treeshapes._names) if n in ('minecraft:light', 'dynamictrees:trunk_shell')}
    t['terrain']['blocks'] = [b for b in t['terrain']['blocks'] if b[3] not in unseen]
    t['terrain']['eye'], t['terrain']['stand'] = viewpoint(ids, s['y0'], ty, up * 0.5)
    work = os.path.dirname(os.path.abspath(a.out))
    shapes = os.path.join(work, 'spot-shapes.json'); html = os.path.join(work, 'spot-viewer.html')
    json.dump(dict(species={'scene:spot': dict(sampled=1, world=0, biomes=[], trees=[t])}, terrain_names=treeshapes._names, source=dict(pack=a.pack)), open(shapes, 'w'), separators=(',', ':'))
    subprocess.run([sys.executable, os.path.join(HERE, 'treeviewer.py'), shapes, html, '--title', 'spot'], check=True, stdout=subprocess.DEVNULL)
    shots = treebook.shoot_sheet(html, 'spot', [('above', 'terrain', (1280, 906), 0, 0), ('eye', 'eye', (1280, 906), 0, 0)], work, prefix='spot_')
    half = (W - 2 * PAD - 20) // 2
    pics = [treebook.fit(shots[k].crop((0, 46, 1280, 906)), half) for k in ('above', 'eye')]
    page = Image.new('RGB', (W, pics[0].height + 110 + PAD), BG); dr = ImageDraw.Draw(page)
    dr.text((PAD, PAD), a.title, font=font(30, 'Bold'), fill=INK)
    page.paste(pics[0], (PAD, 90)); page.paste(pics[1], (PAD + half + 20, 90))
    page.save(a.out)
    for f in (shapes, html, html + '.key', os.path.join(work, 'spot_above.png'), os.path.join(work, 'spot_eye.png')):
        if os.path.isfile(f): os.remove(f)
    print('wrote', a.out)


if __name__ == '__main__':
    main()
