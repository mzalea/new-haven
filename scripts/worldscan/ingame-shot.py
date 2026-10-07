"""Screenshots of real in-game trees, headless: a throwaway copy of a Prism instance joins the scratch server under
Xvfb with software GL, is moved to each spot by RCON, and the screen is grabbed.

usage: ingame-shot.py <out dir> --spots spots.json [--dt-jar PATH] [--set section.key=value ...]
                      [--instance New-Haven-Trees] [--port 25596] [--rcon-port 25696] [--password treestest]

spots.json: [{"name": "oak", "x": .., "y": .., "z": .., "yaw": 180, "pitch": 10, "before": ["season set mid_autumn"]}, ...]
(camera position, Minecraft yaw: 0 south, 180 north; "before" holds server commands run before the move). --dt-jar swaps the Dynamic Trees jar in the copy (stock or fork); --set writes the fork's
dynamictrees-nh-client.toml so one feature can be switched off for an A/B frame. Shaders and Distant Horizons are
turned off in the copy (software GL). Scratch servers only; the client is a spectator named SmokeBot.
llvmpipe frame rates mean nothing, so this takes pictures only.
"""
import argparse
import importlib.util
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import tempfile
import time
from pathlib import Path

from garden import Rcon

PRISM = Path.home() / '.local/share/PrismLauncher'
HERE = Path(__file__).resolve().parent
CLJOIN = Path.home() / 'projects/new-haven/scripts/ci/cljoin-launch.py'
PLAYER = 'SmokeBot'


def clone(instance, dt_jar, settings, drop=()):
    """Reflinked copy of the Prism runtime and instance, with the requested changes; returns (root, game dir)."""
    parent = Path(tempfile.mkdtemp(prefix='.nh-shot-prism.', dir=PRISM))
    root = parent / 'prism'
    root.mkdir()
    for name in ('libraries', 'assets', 'meta', 'java'):
        subprocess.run(['cp', '-a', '--reflink=always', str(PRISM / name), str(root / name)], check=True)
    src = PRISM / 'instances' / instance
    inst = root / 'instances' / instance
    game = inst / '.minecraft'
    game.mkdir(parents=True)
    shutil.copy2(src / 'mmc-pack.json', inst / 'mmc-pack.json')
    for name in ('mods', 'config', 'defaultconfigs', 'resourcepacks', 'options.txt', 'servers.dat'):
        if (src / '.minecraft' / name).exists():
            subprocess.run(['cp', '-a', '--reflink=always', str(src / '.minecraft' / name), str(game / name)], check=True)
    mods = game / 'mods'
    for j in list(mods.iterdir()):
        if j.name.startswith('DistantHorizons') or '.bak' in j.name or (dt_jar and j.name.startswith('dynamictrees-neoforge')) or any(j.name.startswith(d) for d in drop):
            j.unlink()
    if dt_jar:
        shutil.copy2(dt_jar, mods / Path(dt_jar).name)
    iris = game / 'config' / 'iris.properties'
    if iris.exists():
        iris.write_text(re.sub(r'(?m)^enableShaders=.*$', 'enableShaders=false', iris.read_text()))
    opts = game / 'options.txt'
    text = opts.read_text() if opts.exists() else ''
    for k, v in {'renderDistance': os.environ.get('NH_SHOT_RENDER', '10'), 'simulationDistance': '6', 'fov': '0.0', 'graphicsMode': '1', 'guiScale': '2',
                 'pauseOnLostFocus': 'false', 'onboardAccessibility': 'false', 'skipMultiplayerWarning': 'true',
                 'joinedFirstServer': 'true', 'tutorialStep': 'none', 'maxFps': '30', 'enableVsync': 'false',
                 'soundCategory_master': '0.0'}.items():       # a headless client must not play through the owner's headphones
        text, n = re.subn(r'(?m)^%s:.*$' % k, '%s:%s' % (k, v), text)
        if not n: text += '%s:%s\n' % (k, v)
    opts.write_text(text)
    if settings:
        write_nh_config(game / 'config' / 'dynamictrees-nh-client.toml', settings)
    (root / '.newhaven-smoke-clone').touch()
    return parent, root, game


def write_nh_config(path, settings):
    """Sections and keys as in NhRenderConfig; values are written as given."""
    by = {}
    for s in settings:
        k, v = s.split('=', 1)
        sec, key = k.split('.', 1)
        by.setdefault(sec, []).append((key, v))
    path.write_text(''.join('[%s]\n%s\n' % (sec, ''.join('%s = %s\n' % kv for kv in kvs)) for sec, kvs in by.items()))


def launch(root, instance, port, log):
    spec = importlib.util.spec_from_file_location('cljoin_launch', CLJOIN)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    pack = json.loads((root / 'instances' / instance / 'mmc-pack.json').read_text())
    sel = {c['uid']: c['version'] for c in pack['components']}
    cmd = mod.launch_command(root, instance, port, {'minecraft': sel['net.minecraft'], 'neoforge': sel['net.neoforged']})
    i = cmd.index('--width')
    cmd[i + 1:i + 4] = ['1280', '--height', '720']
    heap = os.environ.get('NH_SHOT_HEAP', '3g')                        # software GL needs little; leave room for the server
    cmd = [c if c != '-Xmx4g' else '-Xmx' + heap for c in cmd]
    env = dict(os.environ, __GLX_VENDOR_LIBRARY_NAME='mesa', LIBGL_ALWAYS_SOFTWARE='1', GALLIUM_DRIVER='llvmpipe')
    env.pop('WAYLAND_DISPLAY', None)
    return subprocess.Popen(cmd, cwd=root / 'instances' / instance / '.minecraft', env=env, stdout=log, stderr=subprocess.STDOUT,
                            start_new_session=True)


def forceload(r, verb, box):
    """forceload add/remove over a chunk box, in strips of at most 256 chunks (the command's limit)."""
    cx0, cz0, cx1, cz1 = box
    rows = max(1, 256 // (cx1 - cx0 + 1))
    for z in range(cz0, cz1 + 1, rows):
        r.cmd('forceload %s %d %d %d %d' % (verb, cx0 * 16, z * 16, cx1 * 16 + 15, min(z + rows - 1, cz1) * 16 + 15))


def online(r):
    reply = r.cmd('list')
    return PLAYER in re.split(r'[\s,:]+', reply)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out'); ap.add_argument('--spots', required=True); ap.add_argument('--dt-jar')
    ap.add_argument('--set', action='append', default=[]); ap.add_argument('--instance', default='New-Haven-Trees')
    ap.add_argument('--drop', action='append', default=[], metavar='PREFIX', help='leave mod jars starting with PREFIX out of the copy (e.g. the trial treepack, to match a stock server)')
    ap.add_argument('--port', type=int, default=25596); ap.add_argument('--rcon-port', type=int, default=25696)
    ap.add_argument('--password', default='treestest'); ap.add_argument('--join-timeout', type=int, default=900)
    ap.add_argument('--settle', type=int, default=25, help='seconds to let chunks mesh after each move')
    ap.add_argument('--keep', action='store_true', help='keep the instance copy (for reading its log)')
    ap.add_argument('--allow-players', action='store_true', help='run even with players online (memory risk on this host)')
    ap.add_argument('--prewarm', type=int, default=0, metavar='CHUNKS',
                    help='force-load this many chunks around each spot before the move; a cold region stalls the server long enough to time the client out')
    ap.add_argument('--prewarm-wait', type=int, default=20, help='seconds to let a pre-loaded area settle')
    a = ap.parse_args()
    if not os.environ.get('DISPLAY') or not os.environ.get('NH_SHOT_XVFB'):
        # run ourselves again inside a private Xvfb so the client never touches the real screen
        env = dict(os.environ, NH_SHOT_XVFB='1')
        env.pop('WAYLAND_DISPLAY', None); env.pop('DISPLAY', None)
        sys.exit(subprocess.call(['xvfb-run', '-a', '-s', '-screen 0 1280x720x24', sys.executable] + sys.argv, env=env))
    out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
    spots = json.load(open(a.spots))
    r = Rcon(a.rcon_port, a.password)
    if online(r): raise SystemExit('%s is already online; another shot run?' % PLAYER)
    # a second client next to a player's client and the server has run the host out of memory (earlyoom kill)
    count = re.search(r'There are (\d+)', r.cmd('list'))
    if count and int(count.group(1)) > 0 and not a.allow_players:
        raise SystemExit('someone is online (%s); not starting a headless client (--allow-players to override)' % r.cmd('list'))
    parent, root, game = clone(a.instance, a.dt_jar, a.set, a.drop)
    log = open(out / 'client.log', 'w')
    proc = launch(root, a.instance, a.port, log)
    t0 = time.time()
    warm = None                                            # (cx0, cz0, cx1, cz1) of the force-loaded box, chunk coords
    try:
        while not online(r):
            if proc.poll() is not None: raise SystemExit('client exited (%s) before joining; see %s' % (proc.returncode, out / 'client.log'))
            if time.time() - t0 > a.join_timeout: raise SystemExit('client did not join in %d s' % a.join_timeout)
            time.sleep(5)
        print('joined after %.0f s' % (time.time() - t0), flush=True)
        r.cmd('gamemode spectator %s' % PLAYER)
        r.cmd('time set 6000'); r.cmd('weather clear')
        for i, s in enumerate(spots):
            for c in s.get('before', []):                 # e.g. "season set mid_autumn"; settle covers the re-render
                r.cmd(c)
            if a.prewarm:
                cx, cz = s['x'] >> 4, s['z'] >> 4
                if not warm or not (warm[0] <= cx - a.prewarm // 2 and cx + a.prewarm // 2 <= warm[2] and warm[1] <= cz - a.prewarm // 2 and cz + a.prewarm // 2 <= warm[3]):
                    if warm: forceload(r, 'remove', warm)
                    warm = (cx - a.prewarm, cz - a.prewarm, cx + a.prewarm, cz + a.prewarm)
                    forceload(r, 'add', warm)
                    time.sleep(a.prewarm_wait)
            r.cmd('execute in minecraft:overworld run tp %s %s %s %s %s %s' % (PLAYER, s['x'], s['y'], s['z'], s.get('yaw', 180), s.get('pitch', 10)))
            time.sleep(a.settle * (3 if i == 0 else 1))
            if proc.poll() is not None or not online(r):
                raise SystemExit('client died before shot %s; see %s' % (s['name'], out / 'client-latest.log'))
            subprocess.run(['import', '-window', 'root', str(out / ('%s.png' % s['name']))], check=True)
            print('shot', s['name'], flush=True)
    finally:
        if a.prewarm and warm: forceload(r, 'remove', warm)
        try:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(timeout=60)
        except (ProcessLookupError, subprocess.TimeoutExpired):
            try: os.killpg(proc.pid, signal.SIGKILL)
            except ProcessLookupError: pass
        log.close()
        latest = game / 'logs' / 'latest.log'
        if latest.exists(): shutil.copy2(latest, out / 'client-latest.log')
        if not a.keep and parent.name.startswith('.nh-shot-prism.'):
            shutil.rmtree(parent)
    print('done in %.0f s: %s' % (time.time() - t0, out))


if __name__ == '__main__':
    main()
