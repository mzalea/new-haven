"""Which overworld chunks to delete so they generate again with the new trees, and which to keep and replant.

usage: purge_plan.py <world dir> <out dir> [--minutes 5] [--buffer 2] [--claims DIR] [--workers 6]

A chunk is KEPT when any of these holds; the first two also keep every chunk within --buffer chunks:
- players spent --minutes or more near it (its own InhabitedTime)
- it is claimed (Open Parties and Claims; default <world>/data/openpartiesandclaims/player-claims)
- it was visited at all and holds a block players make (PLAYER_BLOCKS, any create: block): a rail line or a
  shelter put up in passing; or, above y=48, slabs, stairs, walls, cobblestone or bricks (a road, a lined canal).
  Village and mineshaft pieces match too; that only keeps more.
- it was visited at all and holds an entity players leave behind: anything with an owner, a vehicle, a frame,
  a stand, a painting or a leash knot
Everything else is deleted (region, entities and poi alike, by MCA Selector) and generates again from the seed.

Writes <out>/purge.csv (MCA Selector selection: rx;rz;cx;cz), <out>/keep.json ([[cx, cz], ...]) and
<out>/summary.json (counts by reason). Reads the world only; run it on a stopped copy.
"""
import argparse
import glob
import json
import os
import sys
from collections import Counter
from multiprocessing import Pool

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region import iter_chunks
from zones import claimed_chunks

PLAYER_BLOCKS = {
    'crafting_table', 'furnace', 'blast_furnace', 'smoker', 'chest', 'trapped_chest', 'barrel', 'ender_chest', 'shulker_box',
    'torch', 'wall_torch', 'soul_torch', 'soul_wall_torch', 'lantern', 'soul_lantern', 'glass', 'glass_pane',
    'rail', 'powered_rail', 'detector_rail', 'activator_rail', 'ladder', 'scaffolding', 'bookshelf', 'lectern',
    'anvil', 'chipped_anvil', 'damaged_anvil', 'brewing_stand', 'enchanting_table', 'jukebox', 'note_block', 'hopper',
    'dispenser', 'dropper', 'observer', 'piston', 'sticky_piston', 'redstone_wire', 'repeater', 'comparator', 'lever',
    'composter', 'campfire', 'soul_campfire', 'smithing_table', 'fletching_table', 'cartography_table', 'loom',
    'stonecutter', 'grindstone', 'cauldron', 'water_cauldron', 'flower_pot', 'farmland', 'dirt_path', 'hay_block',
}
PLAYER_SUFFIX = ('_bed', '_sign', '_hanging_sign', '_wall_sign', '_door', '_trapdoor', '_fence_gate', '_planks', '_wool',
                 '_glazed_terracotta', '_stained_glass', '_stained_glass_pane', '_candle', '_banner', '_wall_banner')
NATURAL = {'moss_carpet', 'pink_petals'}   # these carpets, plain terracotta and concrete generate (lush caves, badlands, Still Life strata), so none count
WOOL_CARPETS = tuple('%s_carpet' % c for c in ('white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'light_gray',
                                                 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'black'))
# Create generates these itself (ore and the stone layers), so they say nothing about players
CREATE_NATURAL = {'zinc_ore', 'deepslate_zinc_ore', 'asurine', 'crimsite', 'limestone', 'ochrum', 'scoria', 'scorchia', 'veridium'}
PLAYER_NAMESPACES = ('create:', 'createdeco:', 'create_connected:', 'railways:', 'storagedrawers:', 'sophisticatedstorage:')
LEFT_ENTITIES = ('boat', 'chest_boat', 'raft', 'minecart', 'armor_stand', 'item_frame', 'glow_item_frame', 'painting', 'leash_knot')


# Above ground (y >= 48) these mean someone built: a slab road, stairs, a wall, a lined canal (#369: a 1 km cobbled deepslate slab
# road with 4 minutes of play per chunk was purged on 2026-10-10 and restored). Villages and ruins match too; that only keeps more.
BUILT_SUFFIX = ('_slab', '_stairs', '_wall')
BUILT = {'cobblestone', 'cobbled_deepslate', 'stone_bricks', 'bricks', 'smooth_stone', 'iron_bars', 'chain'}


def built_above_ground(name, section_y):
    ns, _, path = name.partition(':')
    return section_y * 16 >= 48 and ns == 'minecraft' and (path.endswith(BUILT_SUFFIX) or path in BUILT)


def player_block(name):
    ns, _, path = name.partition(':')
    if name.startswith(PLAYER_NAMESPACES): return not (ns == 'create' and path in CREATE_NATURAL)
    return ns == 'minecraft' and path not in NATURAL and (path in PLAYER_BLOCKS or path in WOOL_CARPETS or path.endswith(PLAYER_SUFFIX))


def scan_region(args):
    """Per chunk of one region: (cx, cz, inhabited ticks, first player block or '', first left entity or '')."""
    path, entities_dir, ticks = args
    out, bad = {}, 0
    for nbt, err in iter_chunks(path):
        if nbt is None: bad += 1; continue
        cx, cz, inh = int(nbt['xPos']), int(nbt['zPos']), int(nbt.get('InhabitedTime', 0))
        hit = ''
        if 0 < inh < ticks:                                     # only a chunk someone came near can hold their work
            for sec in nbt.get('sections', []):
                y = int(sec.get('Y', 0)); y = y - 256 if y > 127 else y          # section Y is a signed byte
                for e in (sec.get('block_states') or {}).get('palette', []):
                    if player_block(e['Name']) or built_above_ground(e['Name'], y): hit = e['Name']; break
                if hit: break
        out[(cx, cz)] = [inh, hit, '']
    ent = os.path.join(entities_dir, os.path.basename(path))
    if os.path.exists(ent):
        for nbt, err in iter_chunks(ent):
            if nbt is None: bad += 1; continue
            pos = nbt.get('Position')
            if pos is None: continue
            c = (int(pos[0]), int(pos[1]))
            if c not in out or not (0 < out[c][0] < ticks): continue
            for e in nbt.get('Entities', []):
                eid = str(e.get('id', ''))
                if any(k in e for k in ('Owner', 'owner', 'OwnerUUID')) or eid.split(':')[-1] in LEFT_ENTITIES or eid.startswith('smallships:') \
                        or e.get('Tame') == 1 or 'Passengers' in e:
                    out[c][2] = eid; break
    return [(cx, cz, *v) for (cx, cz), v in out.items()], bad


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('world'); ap.add_argument('out')
    ap.add_argument('--minutes', type=float, default=5); ap.add_argument('--buffer', type=int, default=2)
    ap.add_argument('--claims'); ap.add_argument('--workers', type=int, default=6)
    ap.add_argument('--regions', help='only these region files (r.x.z,...), for a test area')
    a = ap.parse_args()
    ticks = int(a.minutes * 60 * 20)
    files = sorted(glob.glob(os.path.join(a.world, 'region', 'r.*.mca')))
    if a.regions: files = [f for f in files if os.path.basename(f)[:-4] in set(a.regions.split(','))]
    if not files: raise SystemExit('no region files under %s/region' % a.world)
    claims_dir = a.claims or os.path.join(a.world, 'data', 'openpartiesandclaims', 'player-claims')
    if not os.path.isdir(claims_dir): raise SystemExit('no claims folder at %s (pass --claims)' % claims_dir)
    claims = claimed_chunks(claims_dir)
    with Pool(a.workers) as p:
        res = p.map(scan_region, [(f, os.path.join(a.world, 'entities'), ticks) for f in files], chunksize=4)
    rows = [r for rs, _ in res for r in rs]; unreadable = sum(b for _, b in res)
    why = Counter(); core = set()
    for cx, cz, inh, block, ent in rows:
        c = (cx, cz)
        if inh >= ticks: core.add(c); why['played %g+ min' % a.minutes] += 1
        elif c in claims: core.add(c); why['claimed (no other reason)'] += 1
        elif block: core.add(c); why['player block'] += 1
        elif ent: core.add(c); why['left entity'] += 1
    present = {(r[0], r[1]) for r in rows}
    b = a.buffer
    # the buffer goes around where people spent time (played, claimed); a chunk kept only for a block or an entity
    # is kept as it is, with no ring: most of those are village and outpost pieces
    lived = {c for c, r in zip(((r[0], r[1]) for r in rows), rows) if r[2] >= ticks or c in claims}
    keep = ({(x + dx, z + dz) for x, z in lived for dx in range(-b, b + 1) for dz in range(-b, b + 1)} | core) & present
    purge = sorted(present - keep)
    os.makedirs(a.out, exist_ok=True)
    with open(os.path.join(a.out, 'purge.csv'), 'w') as f:
        for cx, cz in purge: f.write('%d;%d;%d;%d\n' % (cx >> 5, cz >> 5, cx, cz))
    json.dump(sorted(map(list, keep)), open(os.path.join(a.out, 'keep.json'), 'w'))
    blocks = Counter(r[3] for r in rows if r[3]); ents = Counter(r[4] for r in rows if r[4])
    summary = dict(chunks=len(present), claimed=len(claims & present), keep=len(keep), purge=len(purge), core=len(core), reasons=dict(why), unreadable=unreadable,
                   regions=len(files), keep_regions=len({(x >> 5, z >> 5) for x, z in keep}), minutes=a.minutes, buffer=b,
                   top_player_blocks=blocks.most_common(15), top_left_entities=ents.most_common(10))
    json.dump(summary, open(os.path.join(a.out, 'summary.json'), 'w'), indent=1)
    print(json.dumps({k: v for k, v in summary.items() if not k.startswith('top_')}))
    print('player blocks:', blocks.most_common(8)); print('left entities:', ents.most_common(6))


if __name__ == '__main__':
    main()
