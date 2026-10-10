"""Which purged chunks held player work the purge plan did not catch: rails and tracks anywhere, and building blocks
(bricks, cobble, slabs, stairs, walls, fences, lights) from y=48 up, in chunks a player had been near (InhabitedTime > 0).
Run it on the plan BEFORE the delete and keep (or restore) every chunk it lists: purge_plan.py does not count slabs,
stairs, walls or cobble, and a player road or path is mostly those.

usage: purge_audit.py <region dir> <purge.csv> <out dir>

<region dir> is the world as it was before the delete; reads it only. Writes <out>/restore.csv (MCA Selector rows)
and <out>/audit.json."""
import glob, json, os, sys
from collections import Counter, defaultdict
from multiprocessing import Pool
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from region import iter_chunks
RAIL = ('minecraft:rail', 'minecraft:powered_rail', 'minecraft:detector_rail', 'minecraft:activator_rail')
BUILD_SUFFIX = ('_slab', '_stairs', '_wall', '_fence', '_fence_gate', '_bricks', '_brick_slab', '_brick_stairs', '_brick_wall',
                '_door', '_trapdoor', '_lantern', '_torch', '_wall_torch', '_glass', '_glass_pane', '_planks', '_button', '_pressure_plate')
BUILD = {'minecraft:cobblestone', 'minecraft:mossy_cobblestone', 'minecraft:stone_bricks', 'minecraft:bricks', 'minecraft:smooth_stone',
         'minecraft:chain', 'minecraft:lantern', 'minecraft:torch', 'minecraft:wall_torch', 'minecraft:ladder', 'minecraft:glass',
         'minecraft:iron_bars', 'minecraft:scaffolding', 'minecraft:dirt_path', 'minecraft:farmland', 'minecraft:hay_block'}
purge = set()


def load_purge(path):
    for l in open(path):
        a, b, c, d = map(int, l.split(';')); purge.add((c, d))


def scan(path):
    found = []
    for n, e in iter_chunks(path):
        if n is None: continue
        c = (int(n['xPos']), int(n['zPos']))
        if c not in purge or int(n.get('InhabitedTime', 0)) <= 0: continue
        rail, build = set(), set()
        for s in n.get('sections', []):
            y = int(s['Y']); y = y - 256 if y > 127 else y
            for e2 in (s.get('block_states') or {}).get('palette', []):
                nm = e2['Name']
                if nm in RAIL or nm.startswith(('create:track', 'railways:', 'create:controls', 'create:station')): rail.add(nm)
                elif y * 16 >= 48 and (nm in BUILD or (nm.startswith('minecraft:') and nm.endswith(BUILD_SUFFIX))): build.add(nm)
        if rail or build: found.append((c, int(n.get('InhabitedTime', 0)), sorted(rail), sorted(build)))
    return found

if __name__ == '__main__':
    if len(sys.argv) != 4: raise SystemExit(__doc__)
    W, PURGE, OUT = sys.argv[1:]
    os.makedirs(OUT, exist_ok=True)
    files = sorted(glob.glob(W + '/r.*.mca'))
    if not files: raise SystemExit('no region files under %s' % W)
    with Pool(8, initializer=load_purge, initargs=(PURGE,)) as p: res = [x for r in p.map(scan, files, chunksize=8) for x in r]
    rails = [r for r in res if r[2]]; blocks = Counter(b for r in res for b in r[3]); railk = Counter(b for r in rails for b in r[2])
    with open(os.path.join(OUT, 'restore.csv'), 'w') as f:
        for (cx, cz), *_ in res: f.write('%d;%d;%d;%d\n' % (cx >> 5, cz >> 5, cx, cz))
    json.dump(dict(chunks=len(res), with_rails=len(rails), rail_kinds=railk.most_common(), top_blocks=blocks.most_common(25),
                   rail_chunks=[r[0] for r in rails][:200], all=[(r[0], r[1]) for r in res]), open(os.path.join(OUT, 'audit.json'), 'w'))
    print('visited purged chunks with player-like blocks:', len(res), '| with rails/tracks:', len(rails))
    print('rail kinds:', railk.most_common(6)); print('top blocks:', blocks.most_common(15))
