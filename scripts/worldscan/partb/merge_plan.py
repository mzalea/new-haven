"""Which replanted chunks go into prod, from which scratch world (Part B merge).

usage: merge_plan.py <work dir> <prod-now region dir> <out dir> --plan <purge plan dir> [--skipped r.X.Z,...]

<work dir>  the replant's work dir: world/region (the copy the replant started from) and one batch-<lane>/progress.json
            per replant_batch.py lane. A lane is named for its server (b, w, x1, ...); r<server> (redo) and f<server>
            (final) lanes count after the main ones, and a trailing p (second half) belongs to the same server.
--plan      the purge_plan.py output dir (keep.json, purge.csv).
--skipped   regions the purge left behind (MCA Selector skipped r.-26.18 and r.-26.19 on 2026-10-10): their purge.csv
            rows go to <out>/purge-skipped.csv for a second delete.

A chunk is imported when it is a kept chunk in a region a scratch server replanted (not skipped), and its
InhabitedTime in prod now equals the copy's: only players raise InhabitedTime, so a chunk a player came near since
the copy keeps prod's own version. Writes <out>/import-<server>.csv (MCA Selector rx;rz;cx;cz) and
<out>/merge-summary.json.
"""
import argparse
import json
import os
import sys
from collections import defaultdict
from concurrent.futures import ProcessPoolExecutor

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from region import iter_chunks


def lanes(P):
    """Every batch dir as (lane, server); redo lanes (r<server>) last, so their record of a region wins."""
    out = []
    for d in sorted(os.listdir(P)):
        if not d.startswith('batch-') or not os.path.exists(os.path.join(P, d, 'progress.json')): continue
        lane = d[6:]; server = lane[1:] if lane[0] in 'rf' else lane
        server = server[:-1] if server.endswith('p') else server
        out.append((lane, server))
    return sorted(out, key=lambda ls: {'r': 1, 'f': 2}.get(ls[0][0], 0))     # main lanes, then redo, then final: the last word wins



def inhabited(path):
    if not os.path.exists(path): return {}
    return {(int(n['xPos']), int(n['zPos'])): int(n.get('InhabitedTime', 0)) for n, e in iter_chunks(path) if n is not None}


def compare(name, then_dir, now_dir, keep):
    then = inhabited(os.path.join(then_dir, name + '.mca')); now = inhabited(os.path.join(now_dir, name + '.mca'))
    ok, moved = [], []
    for c in keep:
        (ok if c in then and now.get(c) == then[c] else moved).append(c)
    return name, ok, moved


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('work'); ap.add_argument('now'); ap.add_argument('out')
    ap.add_argument('--plan', required=True); ap.add_argument('--skipped', default='')
    a = ap.parse_args()
    P, now_dir, out = a.work, a.now, a.out; os.makedirs(out, exist_ok=True)
    keep = defaultdict(list)
    for cx, cz in json.load(open(os.path.join(a.plan, 'keep.json'))):
        keep['r.%d.%d' % (cx >> 5, cz >> 5)].append((cx, cz))
    owner = {}
    all_lanes = lanes(P)
    if not all_lanes: raise SystemExit('no batch-*/progress.json under %s' % P)
    for lane, s in all_lanes:
        for name, v in json.load(open(os.path.join(P, 'batch-%s' % lane, 'progress.json'))).items():
            if v.get('ok') and not v.get('skipped') and v.get('chunks'): owner[name] = s
    summary = dict(regions=len(owner), imported={}, kept_back=[], kept_back_count=0)
    with ProcessPoolExecutor(8) as ex:
        res = list(ex.map(compare, list(owner), [os.path.join(P, 'world', 'region')] * len(owner), [now_dir] * len(owner),
                          [keep[n] for n in owner]))
    rows = defaultdict(list)
    for name, ok, moved in res:
        rows[owner[name]] += ok
        if moved: summary['kept_back'].append((name, len(moved))); summary['kept_back_count'] += len(moved)
    for s in sorted({s for _, s in all_lanes}):
        with open(os.path.join(out, 'import-%s.csv' % s), 'w') as f:
            for cx, cz in rows[s]: f.write('%d;%d;%d;%d\n' % (cx >> 5, cz >> 5, cx, cz))
        summary['imported'][s] = len(rows[s])
    skipped = tuple('%s;%s;' % tuple(r.split('.')[1:]) for r in a.skipped.split(',') if r)
    with open(os.path.join(a.plan, 'purge.csv')) as f, open(os.path.join(out, 'purge-skipped.csv'), 'w') as g:
        n = 0
        for line in f:
            if skipped and line.startswith(skipped): g.write(line); n += 1
    summary['purge_skipped_rows'] = n
    json.dump(summary, open(os.path.join(out, 'merge-summary.json'), 'w'), indent=1)
    print(json.dumps({k: v for k, v in summary.items() if k != 'kept_back'}, indent=1))


if __name__ == '__main__':
    main()
