"""Screenshots of real in-game trees, headless: a throwaway copy of a Prism instance joins the scratch server inside a
private headless weston that renders on the GPU (no window on the desktop), is moved to each spot by RCON, and the
game window is grabbed once it has moved and then held still. With --serve it stays joined and shoots batches that
shot.py drops into a queue dir (shot.py starts it when needed), so the join is paid once per working session.

usage: ingame-shot.py <out dir> --spots spots.json [--dt-jar PATH] [--set section.key=value ...]
                      [--instance New-Haven-Trees] [--port 25596] [--rcon-port 25696] [--password treestest]

spots.json: [{"name": "oak", "x": .., "y": .., "z": .., "yaw": 180, "pitch": 10, "before": ["season set mid_autumn"]}, ...]
(camera position, Minecraft yaw: 0 south, 180 north; "before" holds server commands run before the move). --dt-jar swaps the Dynamic Trees jar in the copy (stock or fork); --set writes the fork's
dynamictrees-nh-client.toml so one feature can be switched off for an A/B frame. Shaders and Distant Horizons are
turned off in the copy. Scratch servers only; the client is a spectator named SmokeBot. --software uses Xvfb with
llvmpipe instead of the GPU. Frame rates here mean nothing (one small window, no shaders), so this takes pictures only.
"""
import argparse
import ctypes
import importlib.util
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path

from garden import Rcon

PRISM = Path.home() / '.local/share/PrismLauncher'
HERE = Path(__file__).resolve().parent
CLJOIN = Path.home() / 'projects/new-haven/scripts/ci/cljoin-launch.py'
PLAYER = 'SmokeBot'
W, H = 1280, 720


def die_with_parent():
    """preexec_fn: the child gets SIGTERM when this script dies, however it dies, so no display or client outlives it."""
    ctypes.CDLL('libc.so.6', use_errno=True).prctl(1, signal.SIGTERM)          # PR_SET_PDEATHSIG


def start_weston(logdir):
    """A private headless weston with the GL renderer and Xwayland; returns (process, X display). --idle-time=0 keeps
    the output from blanking, which would stop the game's frames."""
    log = Path(logdir) / 'weston.log'
    if log.exists(): log.unlink()
    env = dict(os.environ); env.pop('DISPLAY', None); env.pop('WAYLAND_DISPLAY', None)
    if os.environ.get('NH_SHOT_GPU') == 'amd':             # the integrated Radeon: a stand-in for a player's weak laptop GPU
        env['__EGL_VENDOR_LIBRARY_FILENAMES'] = '/usr/share/glvnd/egl_vendor.d/50_mesa.json'
    proc = subprocess.Popen(['weston', '--backend=headless', '--renderer=gl', '--xwayland', '--idle-time=0',
                             '--socket=nh-shot-%d' % os.getpid(), '--width=%d' % W, '--height=%d' % H, '--log=%s' % log],
                            env=env, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, preexec_fn=die_with_parent)
    t0 = time.time()
    while time.time() - t0 < 20:
        text = log.read_text(errors='replace') if log.exists() else ''
        m = re.search(r'xserver listening on display (:\d+)', text)
        if m:
            gl = re.search(r'GL renderer: (.*)', text)
            print('weston on %s, GL renderer %s' % (m.group(1), gl.group(1).strip() if gl else 'unknown'), flush=True)
            return proc, m.group(1)
        if proc.poll() is not None: break
        time.sleep(0.1)
    proc.terminate()
    raise SystemExit('headless weston did not start; see %s (--software runs on Xvfb instead)' % log)


class Screen:
    """The game window, read straight from the X server into numpy (a few ms a grab, nothing written to disk)."""

    def __init__(self):
        from Xlib import display
        self.d = display.Display(); self.win = None

    def window(self):
        if self.win is None:
            def walk(w):
                for c in w.query_tree().children:
                    yield c; yield from walk(c)
            best = None
            for w in walk(self.d.screen().root):
                try:
                    g = w.get_geometry(); name = w.get_wm_name() or ''
                    if w.get_attributes().map_state != 2: continue          # IsViewable
                except Exception:                       # windows come and go while walking
                    continue
                if isinstance(name, bytes): name = name.decode(errors='replace')
                score = (name.startswith('Minecraft'), g.width * g.height)
                if g.width >= 640 and (best is None or score > best[0]): best = (score, w)
            if best is None: raise RuntimeError('no game window on %s' % os.environ.get('DISPLAY'))
            self.win = best[1]
        return self.win

    def grab(self):
        import numpy as np
        from Xlib import X
        w = self.window(); g = w.get_geometry()
        raw = w.get_image(0, 0, g.width, g.height, X.ZPixmap, 0xffffffff)
        return np.frombuffer(raw.data, dtype=np.uint8).reshape(g.height, -1, 4)[:, :g.width, 2::-1]   # BGRX to RGB


def changed(a, b):
    """Share of pixels, in percent, that differ by more than 24 in any channel (water and leaves shimmer a little)."""
    import numpy as np
    if a.shape != b.shape: return 100.0
    return float((np.abs(a.astype(np.int16) - b).max(axis=2) > 24).mean() * 100)


def textured(img):
    """Percent of pixels below the minimap that differ from their right neighbour by more than 8: an empty world (chunks
    not sent yet) is a smooth sky at 0.1%, the least textured real frame (open savanna) 4.3%."""
    import numpy as np
    return float((np.abs(np.diff(img[200:].astype(np.int16), axis=1)).max(axis=2) > 8).mean() * 100)


def toast(img):
    """The join toast ("Chat messages can't be verified") is up: its navy fill covers the top-right corner."""
    import numpy as np
    return float((img[0:112, -460:] == (8, 44, 76)).all(axis=2).mean()) > 0.2


def client_phases(text):
    """Seconds from the client's first log line to its loading milestones (mods constructed, resources reloaded,
    connecting, world joined), read from latest.log time stamps; missing milestones are left out."""
    import datetime
    stamps = [(datetime.datetime.strptime(m.group(1), '%d%b%Y %H:%M:%S.%f'), m.group(2))
              for m in re.finditer(r'^\[(\d\d\w{3}\d{4} [\d:.]+)\] (.*)$', text, re.M)]
    if not stamps: return {}
    t0 = stamps[0][0]; out = {}
    marks = {'vanilla_bootstrap': 'Vanilla bootstrap took', 'connecting': 'ConnectScreen.*Connecting to', 'joined_world': r'Loaded \d+ advancements'}
    for k, pat in marks.items():
        for t, line in stamps:
            if re.search(pat, line): out[k] = round((t - t0).total_seconds(), 2); break
    # every resource reload and the block atlas that ends it: the client reloads once at boot and once more after
    # joining, when the newhaven-client-fixes pack is switched on
    out['reloads'] = [round((t - t0).total_seconds(), 2) for t, line in stamps if 'Reloading ResourceManager' in line]
    out['block_atlas'] = [round((t - t0).total_seconds(), 2) for t, line in stamps if 'blocks.png-atlas' in line]
    out['last_line'] = round((stamps[-1][0] - t0).total_seconds(), 2)
    return out


def save(img, dest):
    from PIL import Image
    Image.fromarray(img).save(dest)


def clone(instance, dt_jar, settings, drop=(), trees_jar=None, extra_mods=(), configs=(), packs=()):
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
    for name in ('mods', 'config', 'defaultconfigs', 'resourcepacks', 'shaderpacks', 'options.txt', 'servers.dat'):
        if (src / '.minecraft' / name).exists():
            subprocess.run(['cp', '-a', '--reflink=always', str(src / '.minecraft' / name), str(game / name)], check=True)
    mods = game / 'mods'
    for j in list(mods.iterdir()):
        if j.name.startswith('DistantHorizons') or '.bak' in j.name or (dt_jar and j.name.startswith('dynamictrees-neoforge')) or any(j.name.startswith(d) for d in drop) \
                or (trees_jar and j.name.startswith('newhaven-trees')):   # the committed and the trial jar both carry newhaven_trees; only the server's may stay
            j.unlink()
    if dt_jar:
        shutil.copy2(dt_jar, mods / Path(dt_jar).name)
    for j in extra_mods:                                   # client-only test mods (a culling mod for a frame-rate run)
        shutil.copy2(j, mods / Path(j).name)
    for c in configs:                                      # their settings: SRC lands in config/ by name, REL=SRC at config/REL
        rel, _, src = c.rpartition('=')
        dest = game / 'config' / (rel or Path(src).name); dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dest)
    if trees_jar:                                          # the server's scratch treepack: its species register items, so both sides must match
        shutil.copy2(trees_jar, mods / 'newhaven-trees-trial.jar')
    iris = game / 'config' / 'iris.properties'
    if iris.exists():
        pack = os.environ.get('NH_SHOT_SHADERPACK', '')       # a frame-rate run under shaders; pictures stay shader-free
        text = re.sub(r'(?m)^enableShaders=.*$', 'enableShaders=%s' % ('true' if pack else 'false'), iris.read_text())
        if pack:
            text = re.sub(r'(?m)^shaderPack=.*$', 'shaderPack=' + pack.replace('\\', '\\\\'), text) if re.search(r'(?m)^shaderPack=', text) else text + '\nshaderPack=%s\n' % pack
        iris.write_text(text)
    opts = game / 'options.txt'
    text = opts.read_text() if opts.exists() else ''
    if packs:                                              # resource packs on top of the instance's, last one highest
        (game / 'resourcepacks').mkdir(exist_ok=True)
        for p in packs: shutil.copy2(p, game / 'resourcepacks' / Path(p).name)
        m = re.search(r'(?m)^resourcePacks:(.*)$', text)
        have = json.loads(m.group(1)) if m else ['vanilla']
        line = 'resourcePacks:' + json.dumps(have + ['file/' + Path(p).name for p in packs])
        text = text.replace(m.group(0), line) if m else text + line + '\n'
        dflt = game / 'config' / 'defaultoptions-common.toml'   # Default Options sets the list on a copy's first run
        if dflt.exists():
            d = dflt.read_text(); m2 = re.search(r'(?m)^defaultResourcePacks\s*=\s*(\[.*\])\s*$', d)
            lst = (json.loads(m2.group(1)) if m2 else []) + ['file/' + Path(p).name for p in packs]
            new = 'defaultResourcePacks = ' + json.dumps(lst)
            dflt.write_text(d.replace(m2.group(0), new) if m2 else d + '\n' + new + '\n')
    for k, v in {'renderDistance': os.environ.get('NH_SHOT_RENDER', '10'), 'simulationDistance': '6', 'fov': '0.0', 'graphicsMode': '1', 'guiScale': '2',
                 'pauseOnLostFocus': 'false', 'onboardAccessibility': 'false', 'skipMultiplayerWarning': 'true',
                 'joinedFirstServer': 'true', 'tutorialStep': 'none', 'maxFps': os.environ.get('NH_SHOT_MAXFPS', '60'), 'enableVsync': 'false',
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


def launch(root, instance, port, log, software=False):
    spec = importlib.util.spec_from_file_location('cljoin_launch', CLJOIN)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    pack = json.loads((root / 'instances' / instance / 'mmc-pack.json').read_text())
    sel = {c['uid']: c['version'] for c in pack['components']}
    cmd = mod.launch_command(root, instance, port, {'minecraft': sel['net.minecraft'], 'neoforge': sel['net.neoforged']})
    i = cmd.index('--width')
    cmd[i + 1:i + 4] = [str(W), '--height', str(H)]
    heap = os.environ.get('NH_SHOT_HEAP', '3g')                        # one small window needs little; leave room for the server
    cmd = [c if c != '-Xmx4g' else '-Xmx' + heap for c in cmd]
    if software:
        env = dict(os.environ, __GLX_VENDOR_LIBRARY_NAME='mesa', LIBGL_ALWAYS_SOFTWARE='1', GALLIUM_DRIVER='llvmpipe')
    else:                                                              # Xwayland in the headless weston hands GLX to the GPU driver
        env = {k: v for k, v in os.environ.items() if k not in ('__GLX_VENDOR_LIBRARY_NAME', 'LIBGL_ALWAYS_SOFTWARE', 'GALLIUM_DRIVER')}
        if os.environ.get('NH_SHOT_GPU') == 'amd': env['__GLX_VENDOR_LIBRARY_NAME'] = 'mesa'
    env.pop('WAYLAND_DISPLAY', None)
    mango = os.environ.get('NH_SHOT_MANGOHUD')                         # frame-rate run: one MangoHud log of every frame
    if mango:
        Path(mango).mkdir(parents=True, exist_ok=True)
        env.update(MANGOHUD_CONFIG='autostart_log=1,log_duration=86400,output_folder=%s' % mango, __GL_SYNC_TO_VBLANK='0')
        cmd = ['mangohud', '--dlsym'] + cmd                            # the HUD stays on: with no_display MangoHud logs nothing
    return subprocess.Popen(cmd, cwd=root / 'instances' / instance / '.minecraft', env=env, stdout=log, stderr=subprocess.STDOUT,
                            start_new_session=True, preexec_fn=die_with_parent)


def forceload(r, verb, box):
    """forceload add/remove over a chunk box, in strips of at most 256 chunks (the command's limit)."""
    cx0, cz0, cx1, cz1 = box
    rows = max(1, 256 // (cx1 - cx0 + 1))
    for z in range(cz0, cz1 + 1, rows):
        r.cmd('forceload %s %d %d %d %d' % (verb, cx0 * 16, z * 16, cx1 * 16 + 15, min(z + rows - 1, cz1) * 16 + 15))


def online(r):
    reply = r.cmd('list')
    return PLAYER in re.split(r'[\s,:]+', reply)


class Shooter:
    """The joined client: moves SmokeBot to each spot and keeps the frame once the view has moved and then held still.
    The force-loaded box of the next spot is added while the current one is shot, so the server loads ahead."""

    def __init__(self, r, proc, out_log, prewarm, prewarm_wait, hold=1.0):
        self.r, self.proc, self.out_log, self.prewarm, self.prewarm_wait, self.hold = r, proc, out_log, prewarm, prewarm_wait, hold
        self.boxes = []                                    # force-loaded (cx0, cz0, cx1, cz1) boxes, chunk coords
        self.first = True                                  # the first move after joining may wait twice as long
        self.screen = None

    def box_for(self, s):
        cx, cz, p = int(s['x']) >> 4, int(s['z']) >> 4, self.prewarm
        for b in self.boxes:
            if b[0] <= cx - p // 2 and cx + p // 2 <= b[2] and b[1] <= cz - p // 2 and cz + p // 2 <= b[3]: return b, False
        b = (cx - p, cz - p, cx + p, cz + p); forceload(self.r, 'add', b); self.boxes.append(b)
        return b, True

    def load(self, s, nxt):
        """Keep exactly the boxes this spot and the next one need; remove the rest by their own coordinates. Returns
        how many boxes were newly force-loaded."""
        before = list(self.boxes)
        here, fresh = self.box_for(s)
        keep = [here] + ([self.box_for(nxt)[0]] if nxt else [])
        for b in [b for b in self.boxes if b not in keep]:
            forceload(self.r, 'remove', b); self.boxes.remove(b)
        if fresh and self.prewarm_wait: time.sleep(self.prewarm_wait)
        return len(keep) - len([b for b in keep if b in before])

    def pace(self, slow=0.5, cap=60):
        """Wait while the server is behind: RCON runs on the server thread, so a slow `list` means a busy tick. Moving on
        while it catches up piles on more chunk loads (a 4 GB scratch server fell 45 s behind and timed the client out)."""
        t0 = time.time()
        while time.time() - t0 < cap:
            t = time.time(); self.r.cmd('list')
            if time.time() - t < slow: return round(time.time() - t0, 2)
            time.sleep(1)
        print('  server still slow after %d s' % cap, flush=True)
        return round(time.time() - t0, 2)

    def shoot(self, spots, out, settle):
        """Shoot every spot; returns one timing record per frame (seconds, see until_still for the settle phases)."""
        out = Path(out); out.mkdir(parents=True, exist_ok=True); frames = []
        if self.screen is None: self.screen = Screen()
        if spots:                                          # the same noon light in every batch, so --against compares trees, not sky;
            now = int(re.search(r'\d+', self.r.cmd('time query daytime')).group())   # forward only: `time set` moves Serene Seasons back
            if (6000 - now) % 24000: self.r.cmd('time add %d' % ((6000 - now) % 24000))
        for i, s in enumerate(spots):
            t0 = time.time(); rec = dict(name=s['name'], first=self.first)
            for c in s.get('before', []):                 # e.g. "season set mid_autumn"; the settle covers the re-render
                self.r.cmd(c)
            rec['before'] = round(time.time() - t0, 2)
            if self.prewarm:
                t = time.time(); rec['boxes_added'] = self.load(s, spots[i + 1] if i + 1 < len(spots) else None); rec['load'] = round(time.time() - t, 2)
            rec['pace'] = self.pace()
            before = self.screen.grab()
            t = time.time()
            self.r.cmd('execute in minecraft:overworld run tp %s %s %s %s %s %s' % (PLAYER, s['x'], s['y'], s['z'], s.get('yaw', 180), s.get('pitch', 10)))
            rec['tp'] = round(time.time() - t, 2)
            if settle > 0:
                time.sleep(settle * (2 if self.first else 1))
                self.alive_or_die(s)
                img = self.screen.grab(); rec['settle'] = dict(fixed=settle)
            else:
                img, rec['settle'] = self.until_still(before, s, cap=60 if self.first else 30)
            t = time.time(); save(img, out / ('%s.png' % s['name'])); rec['save'] = round(time.time() - t, 2)
            if s.get('hold'):                              # frame-rate window: the view held still for this long
                rec['hold'] = [time.time()]; time.sleep(s['hold']); rec['hold'].append(time.time())
            self.first = False
            rec['total'] = round(time.time() - t0, 2); frames.append(rec)
            st = rec['settle']
            print('shot %s in %.1f s  (load %.1f, pace %.1f, tp %.2f, moved %s, terrain %s, last change %s, grabs %s%s)' % (
                s['name'], rec['total'], rec.get('load', 0), rec['pace'], rec['tp'], st.get('moved'), st.get('terrain'),
                st.get('last_change'), st.get('grabs'), ', CAPPED' if st.get('capped') else ''), flush=True)
        return frames

    def warm_up(self, cap=180):
        """The server sees the join before the client has finished loading its resources: wait until the red loading
        screen is gone, then for the join toast (unverified chat) to show; it shows once the world draws, and the first
        frame's settle waits for it to leave while that spot's chunks load."""
        import numpy as np
        self.screen = self.screen or Screen(); t0 = time.time(); drawn = None
        while time.time() - t0 < cap:
            img = self.screen.grab()
            if self.proc.poll() is not None: raise SystemExit('client died while loading; see %s' % self.out_log)
            if drawn is None:
                if float((np.abs(img.astype(np.int16) - (239, 50, 61)).max(axis=2) < 12).mean()) < 0.05: drawn = time.time()
            elif toast(img) or time.time() - drawn > 15: return      # up, or a server that never sends it
            time.sleep(0.25)

    def alive_or_die(self, s):
        if self.proc.poll() is not None or not online(self.r):
            raise SystemExit('client died before shot %s; see %s' % (s['name'], self.out_log))

    def until_still(self, before, s, cap, moved=2.0, every=0.2, still=0.4, empty=1.0):
        """Moved, then still: wait (up to 3 s) until the view differs from the one before the tp, then grab every 0.2 s
        and keep the frame once it has changed in under `still` percent of pixels for `hold` seconds, or at `cap`.
        A frame with under `empty` percent textured pixels is the world before its chunks arrived and never counts.
        Returns (frame, phases): seconds after the tp until the view moved, first showed terrain, last changed, and the
        time spent waiting on the join toast, with the grab count and whether the cap was hit."""
        t0 = time.time(); img = before; info = dict(moved=None, terrain=None, last_change=None, toast=0.0, grabs=0, capped=False)
        el = lambda: round(time.time() - t0, 2)
        while time.time() - t0 < 3:
            time.sleep(0.1); img = self.screen.grab(); info['grabs'] += 1
            if changed(img, before) > moved: info['moved'] = el(); break      # a move to the same view never differs; it just goes on after 3 s
        prev, calm_since = img, None
        while True:
            time.sleep(every); img = self.screen.grab(); info['grabs'] += 1
            if info['grabs'] % 10 == 0: self.alive_or_die(s)
            tex, up, ch = textured(img), toast(img), changed(img, prev)
            if info['terrain'] is None and tex >= empty: info['terrain'] = el()
            if up: info['toast'] = round(info['toast'] + every, 2)
            if ch >= still: info['last_change'] = el()
            if ch < still and tex >= empty and not up:
                calm_since = calm_since or time.time() - every
                if time.time() - calm_since >= self.hold: info['kept'] = el(); return img, info
            else:
                calm_since = None
            if time.time() - t0 > cap:
                print('  %s still changing at %d s, kept the last frame' % (s['name'], cap), flush=True)
                info['capped'] = True; info['kept'] = el(); return img, info
            prev = img

    def release(self):
        for b in self.boxes: forceload(self.r, 'remove', b)
        self.boxes = []


def serve(shooter, queue, idle, settle):
    """Shoot every request dropped into the queue dir until none has come for `idle` seconds or a `stop` file appears.
    A request is <name>.json: {"out": dir, "spots": [...] | "spots_file": path, "settle": s?}; its result goes to
    done/<name>.json with the time per frame, or failed/<name>.json with the error. `alive` is touched every 5 s."""
    queue = Path(queue); (queue / 'done').mkdir(parents=True, exist_ok=True); (queue / 'failed').mkdir(exist_ok=True)
    last = checked = time.time(); print('serving %s (idle exit after %d s)' % (queue, idle), flush=True)
    def beat():                                        # the heartbeat runs beside the shots, so a long request does not look like a dead client
        while True:
            (queue / 'alive').touch(); time.sleep(5)
    threading.Thread(target=beat, daemon=True).start()
    while True:
        if (queue / 'stop').exists(): (queue / 'stop').unlink(); print('stop file seen', flush=True); return
        if time.time() - checked > 2:                  # the queue is polled fast, the client and the server less often
            if shooter.proc.poll() is not None or not online(shooter.r): raise SystemExit('client died or was dropped while serving; see %s' % shooter.out_log)
            checked = time.time()
        reqs = sorted(queue.glob('*.json'), key=lambda p: p.stat().st_mtime)
        if not reqs:
            if time.time() - last > idle: print('idle for %d s, leaving' % idle, flush=True); return
            time.sleep(0.1); continue
        for p in reqs:
            try:
                req = json.loads(p.read_text())
                spots = req['spots'] if 'spots' in req else json.load(open(req['spots_file']))
                t = time.time(); frames = shooter.shoot(spots, req['out'], req.get('settle', settle))
                p.unlink(); (queue / 'done' / p.name).write_text(json.dumps(dict(req, frames=frames, started=t, total=round(time.time() - t, 1))))
            except SystemExit as e:                     # the client is gone: answer the waiting shot.py now, not after the cleanup
                p.unlink(); (queue / 'failed' / p.name).write_text(json.dumps(dict(error=str(e))))
                raise
            except Exception as e:                      # one bad request must not take the resident client down
                p.unlink(); (queue / 'failed' / p.name).write_text(json.dumps(dict(error='%s: %s' % (type(e).__name__, e))))
                print('request %s failed: %s' % (p.name, e), flush=True)
            last = time.time()
        shooter.release()


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out'); ap.add_argument('--spots'); ap.add_argument('--dt-jar')
    ap.add_argument('--serve', metavar='QUEUE_DIR', help='stay joined and shoot requests dropped into this dir (shot.py); <out> holds the client logs')
    ap.add_argument('--idle', type=int, default=600, help='--serve: leave after this many seconds without a request')
    ap.add_argument('--set', action='append', default=[]); ap.add_argument('--instance', default='New-Haven-Trees')
    ap.add_argument('--mod', action='append', default=[], help='an extra client mod jar for the copy (repeatable)')
    ap.add_argument('--config', action='append', default=[], help='a client config file put in the copy\'s config/ (repeatable)')
    ap.add_argument('--resourcepack', action='append', default=[], help='a resource pack zip enabled on top, in the order given (repeatable)')
    ap.add_argument('--trees-jar', default=os.path.expanduser('~/.cache/nh-tree-shapes/run/newhaven-trees-candidate.jar'),
                    help="the scratch server's treepack, put in the client copy in place of the instance's trial jar ('' keeps the instance's)")
    ap.add_argument('--drop', action='append', default=[], metavar='PREFIX', help='leave mod jars starting with PREFIX out of the copy (e.g. the trial treepack, to match a stock server)')
    ap.add_argument('--port', type=int, default=25596); ap.add_argument('--rcon-port', type=int, default=25696)
    ap.add_argument('--password', default='treestest'); ap.add_argument('--join-timeout', type=int, default=900)
    ap.add_argument('--settle', type=float, default=0, help='fixed seconds to wait after each move; 0 (default) keeps the frame once the view has moved and held still')
    ap.add_argument('--hold', type=float, default=1.0, help='seconds the view must hold still before the frame is kept')
    ap.add_argument('--software', action='store_true', help='Xvfb with llvmpipe instead of the GPU (slow; a fallback)')
    ap.add_argument('--keep', action='store_true', help='keep the instance copy (for reading its log)')
    ap.add_argument('--allow-players', action='store_true', help='run even with players online (memory risk on this host)')
    ap.add_argument('--prewarm', type=int, default=0, metavar='CHUNKS',
                    help='force-load this many chunks around each spot (and the next one) before the move; a cold region stalls the server long enough to time the client out')
    ap.add_argument('--prewarm-wait', type=int, default=0, help='seconds to wait after force-loading an area that was not loaded ahead')
    a = ap.parse_args()
    if not a.spots and not a.serve: ap.error('--spots or --serve is needed')
    if a.software and not os.environ.get('NH_SHOT_XVFB'):
        # run ourselves again inside a private Xvfb so the client never touches the real screen
        env = dict(os.environ, NH_SHOT_XVFB='1')
        env.pop('WAYLAND_DISPLAY', None); env.pop('DISPLAY', None)
        sys.exit(subprocess.call(['xvfb-run', '-a', '-s', '-screen 0 %dx%dx24' % (W, H), sys.executable] + sys.argv, env=env))
    out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
    spots = json.load(open(a.spots)) if a.spots else []
    r = Rcon(a.rcon_port, a.password)
    if online(r): raise SystemExit('%s is already online; another shot run?' % PLAYER)
    # a second client next to a player's client and the server has run the host out of memory (earlyoom kill)
    count = re.search(r'There are (\d+)', r.cmd('list'))
    if count and int(count.group(1)) > 0 and not a.allow_players:
        raise SystemExit('someone is online (%s); not starting a headless client (--allow-players to override)' % r.cmd('list'))
    t0 = time.time(); boot = dict(started=t0)
    lap = lambda k: boot.__setitem__(k, round(time.time() - t0, 2))       # seconds since start at the end of each step
    weston = None
    if not a.software:
        weston, os.environ['DISPLAY'] = start_weston(out)
    lap('display')
    parent, root, game = clone(a.instance, a.dt_jar, a.set, a.drop, a.trees_jar or None, a.mod, a.config, a.resourcepack)
    lap('clone')
    log = open(out / 'client.log', 'w')
    proc = launch(root, a.instance, a.port, log, a.software)
    shooter = Shooter(r, proc, out / 'client-latest.log', a.prewarm, a.prewarm_wait, a.hold)
    try:
        while not online(r):
            if proc.poll() is not None: raise SystemExit('client exited (%s) before joining; see %s' % (proc.returncode, out / 'client.log'))
            if time.time() - t0 > a.join_timeout: raise SystemExit('client did not join in %d s' % a.join_timeout)
            latest = game / 'logs' / 'latest.log'           # a refused join leaves the client on a menu; say why instead of waiting it out
            refused = re.search(r'Client disconnected with reason: (.{0,300})', latest.read_text(errors='replace')) if latest.exists() else None
            if refused: raise SystemExit('the server refused the client: %s' % refused.group(1))
            time.sleep(1)
        lap('joined'); print('joined after %.0f s' % (time.time() - t0), flush=True)
        r.cmd('gamemode spectator %s' % PLAYER)
        r.cmd('time set 6000'); r.cmd('weather clear')
        shooter.warm_up()
        lap('ready'); print('ready after %.0f s' % (time.time() - t0), flush=True)
        latest = game / 'logs' / 'latest.log'                  # where the client's own time went, from its log stamps
        if latest.exists(): boot['client_log'] = client_phases(latest.read_text(errors='replace'))
        (out / 'boot.json').write_text(json.dumps(boot, indent=1))
        if spots: shooter.shoot(spots, out, a.settle)
        if a.serve: serve(shooter, a.serve, a.idle, a.settle)
    finally:
        shooter.release()
        try:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(timeout=60)
        except (ProcessLookupError, subprocess.TimeoutExpired):
            try: os.killpg(proc.pid, signal.SIGKILL)
            except ProcessLookupError: pass
        if weston:
            weston.terminate()
            try: weston.wait(timeout=10)
            except subprocess.TimeoutExpired: weston.kill()
        log.close()
        latest = game / 'logs' / 'latest.log'
        if latest.exists(): shutil.copy2(latest, out / 'client-latest.log')
        if not a.keep and parent.name.startswith('.nh-shot-prism.'):
            shutil.rmtree(parent)
    print('done in %.0f s: %s' % (time.time() - t0, out))


if __name__ == '__main__':
    main()
