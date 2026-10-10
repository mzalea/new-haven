"""File a garden-grown species' shapes under the worldgen sizes they fit: size s (the disc radius worldgen rolls, 2 to 8)
takes the biggest shapes whose branches reach no further than s + 2 (verify.py's leaf-map rule) and whose top fits
the leaf map. usage: file_codes.py <garden.json> <species id> <out.txt> [--leaf-map 30] [--per 3]"""
import argparse
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import jocode

ap = argparse.ArgumentParser()
ap.add_argument('garden'); ap.add_argument('sid'); ap.add_argument('out')
ap.add_argument('--leaf-map', type=int, default=30); ap.add_argument('--per', type=int, default=3)
ap.add_argument('--tapering', type=float, default=0.6); ap.add_argument('--max-radius', type=int, default=16)
a = ap.parse_args()
g = json.load(open(a.garden))
codes = set(g['histories'].get(a.sid, [])) | set(g['stages'].get(a.sid, []))
codes |= {line.split(':', 1)[1] for line in g['jo_lines'].get(a.sid, [])}
shapes = []
for c in codes:
    m = jocode.measure(c, a.tapering, a.max_radius)
    if m['blocks'] and m['height'] + 2 <= a.leaf_map: shapes.append((m['height'], m['blocks'], m['reach'], c))
lines = []
for s in range(2, 9):
    fit = sorted((x for x in shapes if x[2] <= s + 2), reverse=True)[:a.per]
    if not fit: sys.exit('no shape fits size %d' % s)
    lines += ['%d:%s' % (s, c) for _, _, _, c in fit]
    print('size %d: %s' % (s, ', '.join('h%d r%d' % (h, r) for h, _, r, _ in fit)))
open(a.out, 'w').write('\n'.join(lines) + '\n')
print('%d shapes measured, wrote %d codes to %s' % (len(shapes), len(lines), a.out))
