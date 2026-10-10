"""Replant a SCRATCH copy of the world region by region, resumable: the prod replant method (#351; see docs/operations/tree-overhaul-runbook.md).

usage: replant_batch.py <work dir> [--regions r.X.Z,... | --regions-file FILE] [--settings settings.json]
                        [--live-region DIR] [--container nh-dev-trees-b]

The first call needs --settings (the planner's fixed inputs); it is copied into the work dir and every later call
reuses that copy, so a resumed run plans exactly as the first one did:
  {"pristine": region dir of the untouched copy, "trees": trees.npz of that copy, "stages": ..., "histories": ...,
   "wild": world_gen default.json, "biomes": biomes.npz, "zones": zones.json, "bare": "half", "seed": 7}

Per region, in the order given: area_inputs.py over the region's full chunks, replant.py over them (clear, then
plant, 8 x 8 chunks at a time, over RCON), save-all flush, verify_zones.py against the live world, then one line in
<work dir>/progress.json with the counts, each phase's seconds and the server's memory. area_inputs.py reads only
the pristine copy and costs about 90 s for a dense region, so --ahead regions (default 2) are prepared while the
server works on the current one. Regions already in
progress.json are skipped. Create <work dir>/STOP to end after the region in hand. A region whose replant fails
is recorded with its error and the run stops: nothing is retried blindly.

Seams are safe: every new tree wears its own `nh_` leaves, which no old tree wears, so clearing a region never
strips the new trees of the region next to it. Never point it at beta or prod.
"""
import argparse
import concurrent.futures
import json
import os
import shutil
import subprocess
import sys
import time
import zlib

import numpy as np

import replant
from garden import Rcon

HERE = os.path.dirname(os.path.abspath(__file__))


def memory(container):
    out = subprocess.run(['docker', 'stats', '--no-stream', '--format', '{{.MemUsage}}', container], capture_output=True, text=True)
    return out.stdout.strip().split(' / ')[0]


def run(args, log):
    with open(log, 'a') as f:
        f.write('$ %s\n' % ' '.join(args)); f.flush()
        p = subprocess.run([sys.executable] + args, cwd=HERE, stdout=f, stderr=subprocess.STDOUT)
    if p.returncode: raise RuntimeError('%s exited %d, see %s' % (os.path.basename(args[0]), p.returncode, log))


def last_lines(path, n=12):
    return open(path).read().splitlines()[-n:]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('work'); ap.add_argument('--regions'); ap.add_argument('--regions-file'); ap.add_argument('--settings')
    ap.add_argument('--live-region', default=os.path.expanduser('~/.cache/nh-tree-shapes/run/data/world/region'))
    ap.add_argument('--container', default='nh-dev-trees-b')
    ap.add_argument('--port', type=int, default=25696); ap.add_argument('--password', default='treestest')
    ap.add_argument('--ahead', type=int, default=2, help='regions whose inputs are built ahead, three workers each')
    ap.add_argument('--no-verify', action='store_true', help='skip verify_zones.py here (run it afterwards, in parallel, '
                    'over the saved world); the region counts as done once planted and saved')
    a = ap.parse_args()
    os.makedirs(a.work, exist_ok=True)
    saved = os.path.join(a.work, 'settings.json')
    if a.settings:
        if os.path.exists(saved) and json.load(open(saved)) != json.load(open(a.settings)):
            raise SystemExit('%s already holds different settings; use a new work dir' % saved)
        shutil.copy(a.settings, saved)
    if not os.path.exists(saved): raise SystemExit('first run needs --settings')
    s = json.load(open(saved))
    regions = (a.regions.split(',') if a.regions else open(a.regions_file).read().split()) if (a.regions or a.regions_file) else []
    if not regions: raise SystemExit('no regions given')
    prog_path = os.path.join(a.work, 'progress.json')
    progress = json.load(open(prog_path)) if os.path.exists(prog_path) else {}
    chunks = np.load(s['trees'])['chunks']
    full = chunks[chunks[:, 3] == 1]
    r = Rcon(a.port, a.password)
    todo = [n for n in regions if not progress.get(n, {}).get('ok')]

    def prepare(name):
        """The region's chunks and planner inputs, from the pristine copy only; returns (chunks, seconds)."""
        _, rx, rz = name.split('.')[:3]; rx, rz = int(rx), int(rz)
        mine = full[(full[:, 0] >> 5 == rx) & (full[:, 1] >> 5 == rz)]
        d = os.path.join(a.work, name); os.makedirs(d, exist_ok=True)
        prefix = os.path.join(d, 'area'); t = time.time()
        if len(mine) and not os.path.exists(prefix + '-static.json'):
            json.dump(mine[:, :2].tolist(), open(prefix + '-chunks.json', 'w'))
            run(['area_inputs.py', prefix + '-chunks.json', prefix, '--region', s['pristine'], '--trees', s['trees']], os.path.join(d, 'inputs.log'))
        return len(mine), round(time.time() - t, 1)

    pool = concurrent.futures.ThreadPoolExecutor(max(1, a.ahead))
    ready = {}
    for i, name in enumerate(todo):
        for n in todo[i:i + a.ahead + 1]:
            if n not in ready: ready[n] = pool.submit(prepare, n)
        if os.path.exists(os.path.join(a.work, 'STOP')): print('STOP file: ending before', name); break
        d = os.path.join(a.work, name)
        prefix, log = os.path.join(d, 'area'), os.path.join(d, 'run.log')
        t = time.time(); rec = dict(seconds={})
        try:
            n_chunks, prep_s = ready.pop(name).result()
            rec.update(chunks=n_chunks, seconds=dict(inputs=prep_s, waited=round(time.time() - t, 1))); t = time.time()
            if not n_chunks:
                rec.update(ok=True, roots=0, planted=0); progress[name] = rec; continue
            inputs = json.load(open(prefix + '.json'))
            rec['roots'] = len(inputs['roots'])
            if not inputs['roots'] and not inputs.get('tree_chunks') and not json.load(open(prefix + '-static.json')):
                rec.update(ok=True, planted=0, standing=0, problems=0, skipped='no tree block in the region')
                progress[name] = rec; json.dump(progress, open(prog_path, 'w'), indent=1); continue
            # no Dynamic Trees root and no fixed-shape tree the replant would cut (4+ logs, not a kept kind): nothing to do
            if not inputs['roots'] and not any(len(t['branches']) >= 4 and t['species'].split('_with_')[0] not in replant.KEEP_STATIC
                                               and 'mangrove' not in t['species'] for t in json.load(open(prefix + '-static.json'))):
                rec.update(ok=True, planted=0, standing=0, problems=0, skipped='nothing the replant changes')
                progress[name] = rec; json.dump(progress, open(prog_path, 'w'), indent=1); continue
            seed = s['seed'] + zlib.crc32(name.encode()) % 100000      # its own seed, the same on every resume
            run(['replant.py', prefix + '.json', prefix + '-static.json', s['stages'], '--region', s['pristine'],
                 '--keep-layout', prefix + '-old-heights.json', '--histories', s['histories'], '--seed', str(seed),
                 '--wild', s['wild'], '--biomes', s['biomes'], '--bare', s['bare'], '--zones', s['zones'],
                 '--port', str(a.port), '--password', a.password], log)
            rec['seconds']['replant'] = round(time.time() - t, 1); t = time.time()
            if a.no_verify:
                # no flush per region: a forced flush writes every chunk generated around the region at once and stalls
                # the server for seconds; autosave keeps going, and one save-all flush before the merge covers the rest
                rec.update(memory=memory(a.container), ok=True, verify='deferred')
                progress[name] = rec; json.dump(progress, open(prog_path, 'w'), indent=1)
                print('%-14s chunks %4d roots %5d planted (verify deferred)  %s  mem %s' % (name, rec['chunks'], rec['roots'],
                      ' '.join('%s %.0fs' % kv for kv in rec['seconds'].items()), rec['memory']), flush=True)
                continue
            if 'Saved the game' not in r.cmd('save-all flush'): raise RuntimeError('save-all flush did not answer')
            time.sleep(1)
            run(['verify_zones.py', prefix + '.json', prefix + '-old-heights.json', prefix + '-static.json', prefix + '-planted.json',
                 s['zones'], '--region', a.live_region, '--out', os.path.join(d, 'verify.json')], log)
            rec['seconds']['verify'] = round(time.time() - t, 1)
            v = json.load(open(os.path.join(d, 'verify.json')))
            rec['zones'] = v['zones']; rec['problems'] = v['problem_count']
            rec['planted'] = sum(z.get('new', 0) for z in v['zones'].values())
            rec['standing'] = sum(z.get('standing', 0) for z in v['zones'].values())
            rec['memory'] = memory(a.container); rec['ok'] = True
        except Exception as e:                             # recorded, then the run stops: a human looks first
            rec.update(ok=False, error=str(e), tail=last_lines(log) if os.path.exists(log) else [])
            progress[name] = rec; json.dump(progress, open(prog_path, 'w'), indent=1)
            pool.shutdown(wait=False, cancel_futures=True)
            raise SystemExit('%s failed: %s' % (name, e))
        progress[name] = rec; json.dump(progress, open(prog_path, 'w'), indent=1)
        print('%-14s chunks %4d roots %5d planted %5d standing %5d problems %3d  %s  mem %s' % (
              name, rec['chunks'], rec['roots'], rec['planted'], rec['standing'], rec['problems'],
              ' '.join('%s %.0fs' % kv for kv in rec['seconds'].items()), rec['memory']), flush=True)
    pool.shutdown(wait=False, cancel_futures=True)
    json.dump(progress, open(prog_path, 'w'), indent=1)
    done = [v for v in progress.values() if v.get('ok')]
    secs = sum(sum(x for k, x in v['seconds'].items() if k != 'inputs') for v in done)   # inputs overlap the server's work
    print('done %d regions, %d chunks, %d planted, %.0f s (%.1f chunks/s)' % (
          len(done), sum(v['chunks'] for v in done), sum(v.get('planted', 0) for v in done), secs, sum(v['chunks'] for v in done) / max(secs, 1)))


if __name__ == '__main__':
    main()
