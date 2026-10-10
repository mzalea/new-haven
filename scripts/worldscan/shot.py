"""Take screenshots through the resident headless client (ingame-shot.py --serve), starting it when none is up.

usage: shot.py <out dir> --spots spots.json [--settle S] [--against DIR]
       shot.py <out dir> --at NAME X Y Z [YAW PITCH] [--air]
       shot.py --stop
       shot.py ... --trees-jar J --dt-jar J       (the jars of a client this call starts, e.g. prod's stock pair)

The first call boots the client (about 20 s; GPU, headless, nothing on the desktop) with NH_SHOT_HEAP=2g and
NH_SHOT_RENDER=6 unless set; later calls reuse it, and it leaves by itself after 10 minutes without a request (or at
--stop). A server restart drops it; the next call boots a fresh one with the server's current treepack. Every batch
also writes sheet.png (all its frames in one image), or sheet-vs.png beside --against's same-named frames.
--at shoots one camera spot; with --air X Y Z is the target and the camera sits 40 blocks back along YAW, 45 up.
"""
import argparse
import fcntl
import re
import json
import math
import os
import subprocess
import sys
import time
from pathlib import Path

QUEUE = os.path.expanduser('~/.cache/nh-tree-shapes/shot-queue')
LOGS = os.path.expanduser('~/.cache/nh-tree-shapes/shot-client')
HERE = Path(__file__).resolve().parent


def running(pidfile):
    """The pid in the file, if that process is still an ingame-shot.py."""
    try:
        pid = int(pidfile.read_text())
        return pid if 'ingame-shot.py' in Path('/proc/%d/cmdline' % pid).read_bytes().decode(errors='replace') else None
    except (FileNotFoundError, ValueError, ProcessLookupError):
        return None


def ensure_client(q, stale, jars, boot_timeout=600):
    """Start the resident client unless one is serving or booting. The lock makes two callers share one client; a
    running client set up differently (other jars, shaders, a frame-rate run) is refused rather than reused."""
    alive, pidfile, jarfile = q / 'alive', q / 'client.pid', q / 'client.jars'
    with open(q / '.lock', 'w') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        fresh = lambda: alive.exists() and time.time() - alive.stat().st_mtime <= stale
        pid = running(pidfile)
        if pid and jarfile.exists() and {k: v for k, v in json.loads(jarfile.read_text()).items() if k != 'mangohud'} != jars:
            raise SystemExit('the running shot client has other jars (%s); shot.py --stop first' % jarfile.read_text())
        if fresh() and pid:
            jars.update(json.loads(jarfile.read_text())); return False
        if not pid:
            if alive.exists(): alive.unlink()
            Path(LOGS).mkdir(parents=True, exist_ok=True)
            env = dict(os.environ)
            if jars.get('fps'):                            # what a player sees: render distance 12, no frame cap, every frame logged
                mango = str(Path(LOGS) / ('mangohud-%d' % time.time())); jars['mangohud'] = mango
                env.update(NH_SHOT_MANGOHUD=mango, NH_SHOT_MAXFPS='260'); env.setdefault('NH_SHOT_RENDER', '12'); env.setdefault('NH_SHOT_HEAP', '3g')
            if jars.get('shaders'): env['NH_SHOT_SHADERPACK'] = jars['shaders']
            if jars.get('gpu'): env['NH_SHOT_GPU'] = jars['gpu']
            env.setdefault('NH_SHOT_HEAP', '2g'); env.setdefault('NH_SHOT_RENDER', '6')
            with open(Path(LOGS) / 'serve.log', 'w') as log:
                extra = (['--trees-jar', jars['trees']] if jars['trees'] else []) + (['--dt-jar', jars['dt']] if jars['dt'] else [])
                extra += [x for kv in jars.get('set') or [] for x in ('--set', kv)]
                extra += [x for j in jars.get('mods') or [] for x in ('--mod', j)]
                extra += [x for c in jars.get('configs') or [] for x in ('--config', c)]
                extra += [x for p in jars.get('packs') or [] for x in ('--resourcepack', p)]
                if jars.get('server'): extra += ['--port', str(jars['server'][0]), '--rcon-port', str(jars['server'][1])]
                proc = subprocess.Popen([sys.executable, str(HERE / 'ingame-shot.py'), LOGS, '--serve', str(q), '--prewarm', '6'] + extra,
                                        env=env, stdin=subprocess.DEVNULL, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
            pidfile.write_text(str(proc.pid)); jarfile.write_text(json.dumps(jars)); pid = proc.pid
            print('starting the shot client (log %s/serve.log)' % LOGS, flush=True)
        t0 = time.time()
        while not fresh():
            if not running(pidfile):
                tail = (Path(LOGS) / 'serve.log').read_text(errors='replace').strip().splitlines()[-3:]
                raise SystemExit('the shot client exited while starting:\n  ' + '\n  '.join(tail))
            if time.time() - t0 > boot_timeout: raise SystemExit('the shot client did not start in %d s; see %s' % (boot_timeout, LOGS))
            time.sleep(0.5)
        print('client up after %.0f s' % (time.time() - t0), flush=True)
        jars.update(json.loads(jarfile.read_text()))
        return True


def at_spot(args, air):
    name, x, y, z = args[0], *map(float, args[1:4])
    yaw = float(args[4]) if len(args) > 4 else 180.0
    pitch = float(args[5]) if len(args) > 5 else (45.0 if air else 10.0)
    if air:                                                # Minecraft yaw: the view direction is (-sin, cos) on x, z
        x, z, y = x + 40 * math.sin(math.radians(yaw)), z - 40 * math.cos(math.radians(yaw)), y + 45
    return [dict(name=name, x=round(x, 1), y=round(y, 1), z=round(z, 1), yaw=yaw, pitch=pitch)]


def frame_rates(mango, frames):
    """Average and 1%-low frame rate in each frame's hold window, from the client's MangoHud log. The log's file name
    gives its start to the second and each row its offset, so a second is trimmed from both ends of every window."""
    import csv, datetime, glob
    logs = [f for f in glob.glob(os.path.join(mango, '*.csv')) if not f.endswith('_summary.csv')]
    if not logs: return {}
    f = max(logs, key=os.path.getmtime)
    stamp = re.search(r'(\d{4}-\d\d-\d\d_\d\d-\d\d-\d\d)', os.path.basename(f)).group(1)
    t0 = datetime.datetime.strptime(stamp, '%Y-%m-%d_%H-%M-%S').timestamp()
    rows = list(csv.reader(open(f)))
    head = next(i for i, r in enumerate(rows) if r and r[0] == 'fps')
    col = {k: i for i, k in enumerate(rows[head])}
    data = [(t0 + int(r[col['elapsed']]) / 1e9, float(r[col['frametime']])) for r in rows[head + 1:] if len(r) == len(rows[head])]
    out = {}
    for fr in frames:
        if 'hold' not in fr: continue
        a, b = fr['hold'][0] + 1.0, fr['hold'][1] - 1.0
        ft = sorted(x for t, x in data if a <= t <= b)
        if len(ft) < 10: out[fr['name']] = None; continue
        out[fr['name']] = dict(avg=round(1000 * len(ft) / sum(ft), 1), low1=round(1000 / ft[int(0.99 * (len(ft) - 1))], 1),
                               frames=len(ft), window=round(b - a, 1))
    return out


def sheet(out, names, against=None, w=320):
    """All frames of the batch in one image, named; with `against`, the earlier frame of the same name on the left."""
    from PIL import Image, ImageDraw
    cells = []
    for n in names:
        new = Image.open(out / (n + '.png')).convert('RGB')
        h = round(new.height * w / new.width)
        if against:
            cell = Image.new('RGB', (2 * w + 4, h + 16), (24, 24, 24))
            old = against / (n + '.png')
            if old.exists(): cell.paste(Image.open(old).convert('RGB').resize((w, h)), (0, 16))
            cell.paste(new.resize((w, h)), (w + 4, 16))
            ImageDraw.Draw(cell).text((4, 2), '%s   (left: %s)' % (n, against.name), fill=(230, 230, 230))
        else:
            cell = Image.new('RGB', (w, h + 16), (24, 24, 24))
            cell.paste(new.resize((w, h)), (0, 16)); ImageDraw.Draw(cell).text((4, 2), n, fill=(230, 230, 230))
        cells.append(cell)
    cols = min(len(cells), 2 if against else 4)
    cw, ch = cells[0].size
    img = Image.new('RGB', (cols * cw + (cols - 1) * 4, -(-len(cells) // cols) * (ch + 4)), (0, 0, 0))
    for i, c in enumerate(cells): img.paste(c, ((i % cols) * (cw + 4), (i // cols) * (ch + 4)))
    dest = out / ('sheet-vs.png' if against else 'sheet.png'); img.save(dest)
    return dest


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out', nargs='?'); ap.add_argument('--spots'); ap.add_argument('--settle', type=float)
    ap.add_argument('--at', nargs='+', metavar='NAME X Y Z [YAW PITCH]'); ap.add_argument('--air', action='store_true')
    ap.add_argument('--against', help='an earlier shot dir: write sheet-vs.png with its same-named frames beside the new ones')
    ap.add_argument('--stop', action='store_true', help='ask the resident client to leave now')
    ap.add_argument('--trees-jar', help="treepack for a client this call starts (default: ingame-shot.py's, the scratch candidate)")
    ap.add_argument('--dt-jar', help='Dynamic Trees jar for a client this call starts (default: the instance\'s, the fork)')
    ap.add_argument('--fps-hold', type=float, help='frame-rate run: hold each view this many seconds and report its frame rate '
                    '(the client runs uncapped under MangoHud at render distance 12)')
    ap.add_argument('--gpu', choices=('nvidia', 'amd'), help='GPU for a client this call starts: the RTX 3060 (default) or the integrated Radeon')
    ap.add_argument('--shaders', metavar='PACK', help="shader pack file name for a client this call starts (frame-rate runs)")
    ap.add_argument('--set', action='append', default=[], metavar='SECTION.KEY=VALUE', help="fork client setting for a client this call starts, e.g. leaves.fringe=false")
    ap.add_argument('--mod', action='append', default=[], metavar='JAR', help='extra client mod for a client this call starts (e.g. a culling mod)')
    ap.add_argument('--config', action='append', default=[], metavar='FILE', help="client config file for a client this call starts (lands in its config/)")
    ap.add_argument('--resourcepack', action='append', default=[], metavar='ZIP', help='resource pack enabled on top for a client this call starts (in order, last highest)')
    ap.add_argument('--port', type=int, default=25596, help='game port of the server a client this call starts joins')
    ap.add_argument('--rcon-port', type=int, default=25696, help="that server's RCON port")
    ap.add_argument('--queue', default=QUEUE); ap.add_argument('--timeout', type=int, default=1800)
    ap.add_argument('--stale', type=int, default=60, help='seconds without a heartbeat before the resident client counts as gone')
    a = ap.parse_args()
    q = Path(a.queue); q.mkdir(parents=True, exist_ok=True)
    if a.stop:
        if running(q / 'client.pid'): (q / 'stop').touch(); print('asked the shot client to leave')
        else: print('no shot client is running')
        return
    if not a.out or bool(a.spots) == bool(a.at): ap.error('<out> and one of --spots or --at are needed')
    if a.at and len(a.at) not in (4, 5, 6): ap.error('--at takes NAME X Y Z [YAW [PITCH]]')
    spots = at_spot(a.at, a.air) if a.at else json.load(open(a.spots))
    called = time.time()
    jars = dict(trees=str(Path(a.trees_jar).resolve()) if a.trees_jar else None, dt=str(Path(a.dt_jar).resolve()) if a.dt_jar else None,
                fps=bool(a.fps_hold), shaders=a.shaders, set=sorted(a.set), gpu=a.gpu if a.gpu != 'nvidia' else None)
    if a.mod: jars['mods'] = sorted(str(Path(j).resolve()) for j in a.mod)
    if a.config: jars['configs'] = sorted((c.rpartition('=')[0] + '=' if '=' in c else '') + str(Path(c.rpartition('=')[2]).resolve()) for c in a.config)
    if a.resourcepack: jars['packs'] = [str(Path(p).resolve()) for p in a.resourcepack]      # order matters
    if (a.port, a.rcon_port) != (25596, 25696): jars['server'] = [a.port, a.rcon_port]   # another scratch server (side server)
    if a.fps_hold: spots = [dict(sp, hold=a.fps_hold) for sp in spots]
    booted = ensure_client(q, a.stale, jars)
    up = time.time()
    out = Path(a.out).resolve()
    name = '%d-%s' % (int(time.time() * 1000), out.name)
    req = dict(out=str(out), spots=spots)
    if a.settle is not None: req['settle'] = a.settle
    tmp = q / (name + '.part'); tmp.write_text(json.dumps(req)); tmp.rename(q / (name + '.json'))   # whole file or nothing
    t0 = time.time(); alive = q / 'alive'
    while time.time() - t0 < a.timeout:
        done = q / 'done' / (name + '.json'); failed = q / 'failed' / (name + '.json')
        if done.exists():
            res = json.loads(done.read_text())
            n = len(res['frames'])
            t = time.time()
            if a.at:
                print('%s (%.1f s)' % (out / (spots[0]['name'] + '.png'), res['total']))
            else:
                dest = sheet(out, [s['name'] for s in spots], Path(a.against).resolve() if a.against else None)
                print('%d frames in %.0f s (%.1f s each) -> %s' % (n, res['total'], res['total'] / max(1, n), dest))
            if a.fps_hold:
                rates = frame_rates(jars['mangohud'], res['frames'])
                (out / 'fps.json').write_text(json.dumps(dict(client=jars, rates=rates), indent=1))
                for k, v in rates.items(): print('  %-46s %s' % (k, 'avg %(avg)6.1f  1%% low %(low1)6.1f  (%(frames)d frames)' % v if v else 'no frames logged'))
            boot = Path(LOGS) / 'boot.json'
            # where the wall time went, for improving this later: waiting on a client, its boot, the queue, each frame
            (out / 'timing.json').write_text(json.dumps(dict(
                called=called, client_wait=round(up - called, 2), booted=booted,
                boot=json.loads(boot.read_text()) if booted and boot.exists() else None,
                queue_wait=round(res['started'] - up, 2), shooting=res['total'], sheet=round(time.time() - t, 2),
                wall=round(time.time() - called, 2), frames=res['frames']), indent=1))
            return
        if failed.exists(): raise SystemExit('shot request failed: ' + json.loads(failed.read_text())['error'])
        if not alive.exists() or time.time() - alive.stat().st_mtime > a.stale or not running(q / 'client.pid'):
            (q / (name + '.json')).unlink(missing_ok=True)      # never leave a request for the next client to pick up
            raise SystemExit('the resident client stopped answering; see %s/serve.log' % LOGS)
        time.sleep(0.1)
    (q / (name + '.json')).unlink(missing_ok=True)
    raise SystemExit('timed out after %d s waiting for %s' % (a.timeout, name))


if __name__ == '__main__':
    main()
