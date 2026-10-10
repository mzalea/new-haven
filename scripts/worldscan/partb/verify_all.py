"""Deferred verify for a replant run with --no-verify: verify_zones.py over every replanted region of every scratch
server, in parallel, against each server's saved world. Run after all batches finished and saved.

usage: verify_all.py <work dir> --server NAME=RUN_DIR [--server NAME=RUN_DIR ...]

<work dir>  the replant's work dir: settings.json (zones) and batch-<lane>/ dirs (see merge_plan.py for lane names).
--server    each scratch server's run dir (its world is <run dir>/data/world/region), e.g. b=~/.cache/nh-tree-shapes/run.
Writes <work dir>/verify-summary.json. NH_WORKERS caps the pool (default 8).
"""
import argparse
import json
import os
import subprocess
import sys
from concurrent.futures import ProcessPoolExecutor

W = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))     # scripts/worldscan, where verify_zones.py is


def lanes(P):
    """Every batch dir as (lane, server); redo lanes (r<server>) last, so their record of a region wins."""
    out = []
    for d in sorted(os.listdir(P)):
        if not d.startswith('batch-') or not os.path.exists(os.path.join(P, d, 'progress.json')): continue
        lane = d[6:]; server = lane[1:] if lane[0] in 'rf' else lane
        server = server[:-1] if server.endswith('p') else server
        out.append((lane, server))
    return sorted(out, key=lambda ls: {'r': 1, 'f': 2}.get(ls[0][0], 0))     # main lanes, then redo, then final: the last word wins



def one(job):
    P, S, LIVE, lane, s, name = job
    d = os.path.join(P, 'batch-' + lane, name); pre = os.path.join(d, 'area'); out = os.path.join(d, 'verify.json')
    if not os.path.exists(out):
        r = subprocess.run([sys.executable, 'verify_zones.py', pre + '.json', pre + '-old-heights.json', pre + '-static.json',
                            pre + '-planted.json', S['zones'], '--region', os.path.expanduser(LIVE[s]) + '/data/world/region',
                            '--out', out], cwd=W, capture_output=True, text=True)
        if r.returncode: return s, name, None, r.stdout[-400:] + r.stderr[-400:]
    v = json.load(open(out))
    return s, name, v, None


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('work'); ap.add_argument('--server', action='append', required=True)
    a = ap.parse_args()
    P = a.work
    S = json.load(open(os.path.join(P, 'settings.json')))
    LIVE = dict(x.split('=', 1) for x in a.server)
    last = {}
    for lane, s in lanes(P):
        if s not in LIVE: raise SystemExit('lane batch-%s is server %s; no --server %s=RUN_DIR given' % (lane, s, s))
        for n, v in json.load(open(os.path.join(P, 'batch-%s' % lane, 'progress.json'))).items():
            if v.get('ok') and not v.get('skipped') and os.path.exists(os.path.join(P, 'batch-' + lane, n, 'area-planted.json')):
                last[n] = (P, S, LIVE, lane, s, n)
    jobs = list(last.values())
    print('regions to verify', len(jobs), flush=True)
    zones, problems, errors, planted, standing = {}, [], [], 0, 0
    with ProcessPoolExecutor(int(os.environ.get('NH_WORKERS', '8'))) as ex:
        for s, name, v, err in ex.map(one, jobs):
            if err: errors.append((s, name, err)); continue
            for z, c in v['zones'].items():
                acc = zones.setdefault(z, {})
                for k, n in c.items():
                    if isinstance(n, (int, float)): acc[k] = acc.get(k, 0) + n
            if v['problem_count']: problems.append((s, name, v['problem_count'], v.get('problems', [])[:3]))
    summary = dict(regions=len(jobs), zones=zones, regions_with_problems=len(problems), problems=problems[:40], errors=errors)
    json.dump(summary, open(os.path.join(P, 'verify-summary.json'), 'w'), indent=1)
    print(json.dumps(dict(regions=len(jobs), zones=zones, regions_with_problems=len(problems), errors=len(errors)), indent=1))


if __name__ == '__main__':
    main()
