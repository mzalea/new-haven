"""Compare fresh generation against prod, root by root, in the test blocks."""
import json, os, sys
from collections import Counter
import numpy as np
B = os.path.expanduser('~/backups/new-haven-prod/full-region-2026-09-29')
H = os.path.expanduser('~/.cache/nh-trees-check')
blocks = json.load(open(H + '/gen_blocks.json'))

def load(p):
    t = np.load(p)
    return dict(x=t['x'], y=t['y'], z=t['z'], sp=t['species_names'][t['species']], tr=t['trunk_names'][t['trunk']],
                bio=t['biome_names'][t['biome']])

def label(sp, tr):
    if tr.endswith('_branch'):
        return (sp or 'common') + ' on ' + tr.replace('dynamictrees:', '')
    return 'BARE' + (' (' + sp + ')' if sp else '')

prod, fresh = load(B + '/trees.npz'), load(sys.argv[1])
for b in blocks:
    x0, z0 = b['x0'], b['z0']
    def inb(d): return (d['x'] >= x0) & (d['x'] < x0 + 256) & (d['z'] >= z0) & (d['z'] < z0 + 256)
    mp, mf = inb(prod), inb(fresh)
    P = {(int(x), int(z)): label(str(s), str(t)) for x, z, s, t in zip(prod['x'][mp], prod['z'][mp], prod['sp'][mp], prod['tr'][mp])}
    F = {(int(x), int(z)): label(str(s), str(t)) for x, z, s, t in zip(fresh['x'][mf], fresh['z'][mf], fresh['sp'][mf], fresh['tr'][mf])}
    both = set(P) & set(F)
    print('\n== %s  block %d,%d' % (b['biome'], x0, z0))
    print('   roots: prod %d, fresh %d, same position %d' % (len(P), len(F), len(both)))
    bare = lambda d: sum(1 for v in d.values() if v.startswith('BARE'))
    print('   bare:  prod %d (%.0f%%), fresh %d (%.0f%%)' % (bare(P), 100 * bare(P) / max(1, len(P)), bare(F), 100 * bare(F) / max(1, len(F))))
    print('   fresh by kind:', Counter(F.values()).most_common(8))
    print('   prod  by kind:', Counter(P.values()).most_common(8))
    trans = Counter((P[k].split(' on ')[0] if P[k].startswith('BARE') else 'tree', F[k].split(' on ')[0] if F[k].startswith('BARE') else 'tree') for k in both)
    print('   same-position prod -> fresh:', dict(trans))
