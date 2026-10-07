"""Take screenshots through a resident headless client (ingame-shot.py --serve QUEUE_DIR), without booting one.

usage: shot.py <out dir> --spots spots.json [--settle 25] [--queue ~/.cache/nh-tree-shapes/shot-queue] [--timeout 1800]

Drops a request into the queue and waits for the frames. The resident client must be up: start it once with
  NH_SHOT_HEAP=2g NH_SHOT_RENDER=6 python3 ingame-shot.py <log dir> --serve ~/.cache/nh-tree-shapes/shot-queue --prewarm 8
and it leaves by itself after 15 min without a request (or when `stop` is touched in the queue dir).
"""
import argparse
import json
import os
import sys
import time
from pathlib import Path

QUEUE = os.path.expanduser('~/.cache/nh-tree-shapes/shot-queue')


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out'); ap.add_argument('--spots', required=True); ap.add_argument('--settle', type=float)
    ap.add_argument('--queue', default=QUEUE); ap.add_argument('--timeout', type=int, default=1800)
    ap.add_argument('--stale', type=int, default=60, help='seconds without a heartbeat before the resident client counts as gone')
    a = ap.parse_args()
    q = Path(a.queue); q.mkdir(parents=True, exist_ok=True)
    alive = q / 'alive'
    if not alive.exists() or time.time() - alive.stat().st_mtime > a.stale:
        raise SystemExit('no resident client is serving %s (alive file missing or stale); start ingame-shot.py --serve first' % q)
    spots = json.load(open(a.spots))
    name = '%d-%s' % (int(time.time() * 1000), Path(a.out).name)
    req = dict(out=str(Path(a.out).resolve()), spots=spots)
    if a.settle is not None: req['settle'] = a.settle
    tmp = q / (name + '.part'); tmp.write_text(json.dumps(req)); tmp.rename(q / (name + '.json'))   # whole file or nothing
    t0 = time.time()
    while time.time() - t0 < a.timeout:
        done = q / 'done' / (name + '.json'); failed = q / 'failed' / (name + '.json')
        if done.exists():
            res = json.loads(done.read_text())
            print('%d frames in %.0f s (%.1f s each) -> %s' % (len(res['times']), res['total'], res['total'] / max(1, len(res['times'])), a.out))
            return
        if failed.exists(): raise SystemExit('shot request failed: ' + json.loads(failed.read_text())['error'])
        if time.time() - alive.stat().st_mtime > a.stale: raise SystemExit('the resident client stopped answering; see its log dir')
        time.sleep(2)
    raise SystemExit('timed out after %d s waiting for %s' % (a.timeout, name))


if __name__ == '__main__':
    main()
