"""Build tree-viewer.html: 3D view of real trees pulled from the world (shapes.json), per species,
smallest to largest, drawn with the pack's bark and leaf textures, alone or in their real terrain.

usage: treeviewer.py <shapes.json> <out.html> [--title TEXT]
The page loads three.js from a CDN, so it needs a network connection when opened.

URL parameters (used by treebook.py to take pictures):
  species=<name>  mode=row|lineup|terrain|eye  tree=<sample index>  bare=1  snap=1
  sheet=<mode:WxH:tree:bare,...>  all the pictures of one species stacked in one page
"""
import argparse
import base64
import hashlib
import io
import json

import numpy as np
from PIL import Image

import textures
from textures import block_textures, leaf_texture_ref, model_textures, texture

GRASS = (104, 160, 80)
SPECIAL = {'minecraft:water': (52, 92, 170), 'minecraft:grass_block': GRASS, 'dynamictrees:rooty_grass_block': GRASS,
           'minecraft:lava': (220, 110, 30)}


def bark_ref(name):
    return model_textures('dynamictrees', name.split(':')[1]).get('bark')


def decode(data_uri):
    return Image.open(io.BytesIO(base64.b64decode(data_uri.split(',', 1)[1]))).convert('RGBA')


def raw_rgba(data_uri):
    """PNG data URI -> [width, height, base64 RGBA rows bottom-up] so the page needs no async image decode."""
    if not data_uri: return None
    im = decode(data_uri).transpose(Image.FLIP_TOP_BOTTOM)
    return [im.width, im.height, base64.b64encode(im.tobytes()).decode()]


def mean_colour(name):
    """Average colour of a block's top texture, for drawing terrain as plain cubes."""
    if name in SPECIAL: return SPECIAL[name]
    if name.startswith('dynamictrees:rooty_'): name = 'minecraft:' + name.split('rooty_', 1)[1]
    side, top = block_textures(name)
    for ref in (top, side):
        uri = texture(ref)
        if uri:
            a = np.asarray(decode(uri)).reshape(-1, 4).astype(float)
            a = a[a[:, 3] > 32]
            if len(a): return [int(v) for v in a[:, :3].mean(0)]
    return None


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('shapes'); ap.add_argument('out')
    ap.add_argument('--title', default='New Haven tree viewer')
    a = ap.parse_args()
    doc = json.load(open(a.shapes))
    shapes, tnames = doc['species'], doc['terrain_names']
    textures.add_pack(doc.get('source', {}).get('pack'))      # the pack the world was made with: its models and leaf types
    names, tex, missing = [], {}, []
    def nid(n):
        if n not in names:
            names.append(n)
            ref = bark_ref(n) if n.endswith('_branch') else leaf_texture_ref(n)
            tex[n] = texture(ref) if ref else None
            if not tex[n]: missing.append(n)
        return names.index(n)
    species = []
    for sid, d in shapes.items():
        trees = []
        for t in d['trees']:
            row = dict(x=t['x'], y=t['y'], z=t['z'], height=t['height'], width=t['width'], logs=t['logs'], base=t['base'],
                       b=[[bx, by, bz, r, nid(n)] for bx, by, bz, r, n in t['branches']],
                       l=[[lx, ly, lz, nid(n)] for lx, ly, lz, n in t['leaves']])
            if 'terrain' in t: row['terrain'] = t['terrain']
            trees.append(row)
        species.append(dict(id=sid, sampled=d['sampled'], world=d.get('world', 0), biomes=d.get('biomes', []), trees=trees))
    species.sort(key=lambda s: s['id'].split(':')[1])
    # how each terrain block is drawn: ['b', type, radius] branch, ['l', type] leaf, ['c', r, g, b] plain cube
    kinds, grey = [], []
    for key in tnames:
        n = key.split('|')[0]
        if n.endswith('_branch') and n.startswith('dynamictrees:'): kinds.append(['b', nid(n), int(key.split('|')[1])])
        elif n.endswith('_leaves'): kinds.append(['l', nid(n)])
        else:
            c = mean_colour(n)
            if c is None: grey.append(n); c = (120, 120, 120)
            kinds.append(['c'] + list(c))
    data = dict(title=a.title, names=names, tex=[raw_rgba(tex[n]) for n in names], kinds=kinds, species=species)
    open(a.out, 'w').write(PAGE.replace('__DATA__', json.dumps(data, separators=(',', ':'))).replace('__TITLE__', a.title))
    # everything outside the per-species data that changes how a picture looks; treebook.py uses it to skip unchanged pages
    look = hashlib.sha1(json.dumps([PAGE, names, data['tex'], kinds]).encode()).hexdigest()
    open(a.out + '.key', 'w').write(look)
    print('wrote %s; %d species; missing textures: %s; terrain blocks drawn grey: %d' % (a.out, len(species), missing or 'none', len(grey)))


PAGE = r'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>__TITLE__</title>
<style>
:root{--bg:#0e0f11;--panel:#17191d;--line:#2a2d33;--text:#d8dbe0;--muted:#8b919b;--accent:#e6c35c}
*{box-sizing:border-box}html,body{margin:0;height:100%;background:var(--bg);color:var(--text);font:13px/1.4 ui-sans-serif,system-ui,sans-serif}
#app{display:flex;height:100%}
#side{width:250px;flex:none;background:var(--panel);border-right:1px solid var(--line);overflow:auto;padding:12px}
#view{flex:1;position:relative;overflow:hidden}
canvas{display:block}
h1{font-size:14px;margin:0 0 2px}h2{font-size:11px;text-transform:uppercase;letter-spacing:.06em;color:var(--muted);margin:14px 0 6px}
.sub{color:var(--muted);font-size:12px}
.sp{display:block;width:100%;text-align:left;background:none;border:0;border-radius:4px;color:var(--text);padding:4px 7px;font:inherit;cursor:pointer}
.sp:hover{background:#20232a}.sp.on{background:#2a2e36;color:var(--accent)}
.sp small{color:var(--muted);float:right}
label{display:flex;align-items:center;gap:6px;padding:2px 0;cursor:pointer}input{accent-color:var(--accent)}
.modes{display:flex;flex-wrap:wrap;gap:4px}
.modes button{background:#22252b;color:var(--text);border:1px solid var(--line);border-radius:4px;padding:3px 8px;font:inherit;cursor:pointer}
.modes button.on{border-color:var(--accent);color:var(--accent)}
.tag{position:absolute;transform:translate(-50%,0);background:rgba(23,25,29,.9);border:1px solid var(--line);border-radius:4px;
padding:3px 7px;font-size:11.5px;white-space:nowrap;cursor:pointer;font-variant-numeric:tabular-nums;color:var(--text)}
.tag:hover{border-color:var(--accent)}.tag b{color:var(--accent);font-weight:600}
.tick{position:absolute;transform:translate(0,-50%);font-size:11px;color:#3c4350;font-variant-numeric:tabular-nums;pointer-events:none}
#cap{position:absolute;left:12px;top:10px;background:rgba(23,25,29,.9);border:1px solid var(--line);border-radius:4px;padding:4px 9px;font-size:12px;display:none}
#msg{position:absolute;left:12px;bottom:10px;font-size:12px;color:var(--muted)}
body.snap #side{display:none}body.snap .tag{font-size:13px}body.snap .tick{font-size:13px}body.snap #cap{font-size:14px}
@media(max-width:760px){#app{flex-direction:column}#side{width:auto;max-height:38%;border-right:0;border-bottom:1px solid var(--line)}}
</style></head><body>
<div id="app">
<div id="side">
  <h1 id="title"></h1><div class="sub">Real trees read out of the prod world copy, smallest to largest.</div>
  <h2>View</h2>
  <div class="modes" id="modes"></div>
  <label style="margin-top:6px"><input type="checkbox" id="leaves" checked> Leaves</label>
  <label><input type="checkbox" id="spin"> Slow spin</label>
  <h2>Species</h2><div id="list"></div>
  <h2>Keys</h2><div class="sub">drag to orbit, wheel to zoom, right-drag to pan. Click a label to centre on that tree. The small figure is a player, 1.8 blocks tall.</div>
</div>
<div id="view"><div id="cap"></div><div id="msg">loading 3D library...</div></div>
</div>
<script src="https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js"></script>
<script src="https://cdn.jsdelivr.net/npm/three@0.128.0/examples/js/controls/OrbitControls.js"></script>
<script>
const D = __DATA__;
const Q = new URLSearchParams(location.search), SNAP = Q.has('snap');
if (SNAP) document.body.classList.add('snap');
const $ = id => document.getElementById(id);
$('title').textContent = D.title;
const view = $('view'), msg = $('msg'), cap = $('cap');
window.addEventListener('error', e => { msg.textContent = 'error: ' + e.message + ' (line ' + e.lineno + ')'; });
if (!window.THREE || !THREE.OrbitControls) { msg.textContent = 'Could not load three.js from the CDN. This page needs a network connection.'; throw new Error('three.js missing'); }
msg.textContent = '';
const renderer = new THREE.WebGLRenderer({antialias: true, preserveDrawingBuffer: true});
renderer.setPixelRatio(window.devicePixelRatio || 1);
view.insertBefore(renderer.domElement, view.firstChild);
const scene = new THREE.Scene();
const persp = new THREE.PerspectiveCamera(40, 1, 0.1, 2000), ortho = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.1, 2000);
let camera = persp;
const controls = new THREE.OrbitControls(persp, renderer.domElement); controls.enableDamping = true;
scene.add(new THREE.AmbientLight(0xffffff, 0.72));
const sun = new THREE.DirectionalLight(0xffffff, 0.65); sun.position.set(0.6, 1, 0.4); scene.add(sun);
const mats = D.tex.map((src, i) => { const leaf = D.names[i].endsWith('_leaves');
  if (!src) return new THREE.MeshLambertMaterial({color: leaf ? 0x4f8a3a : 0x6b4a2a});
  const bin = atob(src[2]), px = new Uint8Array(bin.length); for (let k = 0; k < bin.length; k++) px[k] = bin.charCodeAt(k);
  const t = new THREE.DataTexture(px, src[0], src[1], THREE.RGBAFormat); t.magFilter = THREE.NearestFilter; t.minFilter = THREE.NearestFilter; t.needsUpdate = true;
  return new THREE.MeshLambertMaterial(leaf ? {map: t, alphaTest: 0.4, side: THREE.DoubleSide} : {map: t}); });
const cubeMat = new THREE.MeshLambertMaterial({color: 0xffffff});
const box = new THREE.BoxGeometry(1, 1, 1);
const DIRS = [[1,0,0],[-1,0,0],[0,1,0],[0,-1,0],[0,0,1],[0,0,-1]];
const MODES = [['row', 'Row'], ['lineup', 'Side view'], ['terrain', 'In terrain'], ['eye', 'Eye level']];
let group = null, tags = [], current = null, mode = Q.get('mode') || 'row', treeIx = Q.has('tree') ? +Q.get('tree') : -1;
if (Q.has('bare')) $('leaves').checked = false;

// collects blocks, then turns them into a few instanced meshes
function Collector() { this.branches = []; this.leaves = []; this.cubes = []; }
Collector.prototype.finish = function (g) {
  const parts = D.names.map(() => []), at = new Map();
  this.branches.forEach(b => at.set(b[0] + ',' + b[1] + ',' + b[2], b[3]));
  this.branches.forEach(b => { const w = b[3] / 8, c = [b[0] + 0.5, b[1] + 0.5, b[2] + 0.5];
    parts[b[4]].push([c[0], c[1], c[2], w, w, w]);
    if (w < 1) DIRS.forEach(d => { let rn = at.get((b[0] + d[0]) + ',' + (b[1] + d[1]) + ',' + (b[2] + d[2]));
      if (rn === undefined && d[1] === -1 && b[5]) rn = b[3];          // trunk base runs into the soil
      if (rn === undefined) return;
      const cw = Math.min(w, rn / 8), L = 0.5 - w / 2, off = w / 2 + L / 2;
      parts[b[4]].push([c[0] + d[0] * off, c[1] + d[1] * off, c[2] + d[2] * off, d[0] ? L : cw, d[1] ? L : cw, d[2] ? L : cw]); }); });
  this.leaves.forEach(l => parts[l[3]].push([l[0] + 0.5, l[1] + 0.5, l[2] + 0.5, 1, 1, 1]));
  const m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), col = new THREE.Color();
  parts.forEach((list, i) => { if (!list.length) return; const leaf = D.names[i].endsWith('_leaves');
    const mesh = new THREE.InstancedMesh(box, mats[i], list.length);
    list.forEach((p, k) => { m4.compose(new THREE.Vector3(p[0], p[1], p[2]), q, new THREE.Vector3(p[3], p[4], p[5])); mesh.setMatrixAt(k, m4); });
    mesh.userData.leaf = leaf; mesh.visible = !leaf || $('leaves').checked; g.add(mesh); });
  if (this.cubes.length) { const mesh = new THREE.InstancedMesh(box, cubeMat, this.cubes.length);
    this.cubes.forEach((p, k) => { m4.compose(new THREE.Vector3(p[0] + 0.5, p[1] + 0.5, p[2] + 0.5), q, new THREE.Vector3(1, 1, 1)); mesh.setMatrixAt(k, m4);
      mesh.setColorAt(k, col.setRGB(p[3] / 255, p[4] / 255, p[5] / 255)); });
    mesh.instanceColor.needsUpdate = true; g.add(mesh); }
};
function player(x, y, z) {                    // 1.8 blocks tall, same proportions as the game model
  const g = new THREE.Group(), part = (w, h, d, yy, c) => { const m = new THREE.Mesh(box, new THREE.MeshBasicMaterial({color: c}));
    m.scale.set(w, h, d); m.position.set(0, yy + h / 2, 0); g.add(m); };
  part(0.5, 0.75, 0.25, 0, 0x3d4fc4); part(0.5, 0.75, 0.25, 0.75, 0x1fb5b5); part(0.5, 0.5, 0.5, 1.5, 0xd29a72);
  g.scale.setScalar(0.9); g.position.set(x, y, z); return g; }
function tag(html, pos, onclick, cls) { const el = document.createElement('div'); el.className = cls || 'tag'; el.append(...html);
  if (onclick) el.onclick = onclick; view.appendChild(el); tags.push({el, pos}); return el; }
function bold(s) { const b = document.createElement('b'); b.textContent = s; return b; }
function clear() { if (group) { scene.remove(group); group.traverse(o => { if (o.isInstancedMesh) o.dispose(); }); }
  tags.forEach(t => t.el.remove()); tags = []; group = new THREE.Group(); scene.add(group); cap.style.display = 'none'; }
function label(t, i) { return [bold('#' + (i + 1)), ' ' + t.height + ' tall, ' + t.width + ' wide, about ' + t.logs + ' logs, ' + t.l.length + ' leaves']; }

function buildRow(sp, flat) {
  clear(); const c = new Collector(); let ox = 0, maxH = 0;
  sp.trees.forEach((t, ti) => { const half = Math.max(4, Math.ceil(t.width / 2) + 2); ox += half;
    t.b.forEach(b => c.branches.push([ox + b[0], b[1], b[2], b[3], b[4], b[0] === 0 && b[2] === 0 && b[1] === 1]));
    t.l.forEach(l => c.leaves.push([ox + l[0], l[1], l[2], l[3]]));
    c.cubes.push([ox, 0, 0, 106, 75, 51]);
    group.add(player(ox - Math.min(half - 1, 3) + 0.5, 1, flat ? 40 : 2.5));
    const centre = new THREE.Vector3(ox + 0.5, 1 + t.height / 2, 0.5), el = tag(flat ? [bold('#' + (ti + 1)), ' ' + t.height + ' tall, ' + t.width + ' wide'] : label(t, ti), new THREE.Vector3(ox + 0.5, flat ? 0.6 : 0.2, 0.5));
    el.title = 'in the world at ' + t.x + ', ' + t.y + ', ' + t.z; el.onclick = () => focus(centre, Math.max(t.height, t.width));
    maxH = Math.max(maxH, t.height); ox += half + 1; });
  c.finish(group);
  if (flat) {                               // true side elevation with a height scale every 5 blocks
    renderer.setClearColor(0xe4e9ef);
    for (let h = 0; h <= maxH + 4; h += 5) { const line = new THREE.Mesh(box, new THREE.MeshBasicMaterial({color: h ? 0xc3cad3 : 0x8a929c}));
      line.scale.set(ox + 6, h ? 0.05 : 0.09, 0.05); line.position.set(ox / 2, 1 + h, -60); group.add(line);
      tag([h + ' m'], new THREE.Vector3(-2.6, 1 + h, 0.5), null, 'tick'); }
    const w = view.clientWidth, hpx = view.clientHeight, aspect = w / hpx;
    const needW = ox + 8, needH = maxH + 9, halfH = Math.max(needH / 2, needW / 2 / aspect), halfW = halfH * aspect;
    ortho.left = -halfW; ortho.right = halfW; ortho.top = halfH; ortho.bottom = -halfH; ortho.updateProjectionMatrix();
    const cy = 1 + (maxH + 3) / 2 - 2; ortho.position.set(ox / 2, cy, 300); ortho.lookAt(ox / 2, cy, 0); camera = ortho; controls.enabled = false;
  } else {
    renderer.setClearColor(0x12151a); camera = persp; controls.enabled = true; persp.fov = 40; persp.updateProjectionMatrix();
    const grid = new THREE.GridHelper(Math.ceil(ox / 2) * 2 + 8, Math.ceil(ox / 2) * 2 + 8, 0x3a3f48, 0x23272e);
    grid.position.set(ox / 2, 1, 0.5); group.add(grid);
    focus(new THREE.Vector3(ox / 2, 1 + maxH / 2, 0.5), Math.max(ox * 0.62, maxH * 1.3));
  }
}
function terrainTrees(sp) { return sp.trees.map((t, i) => [t, i]).filter(p => p[0].terrain); }
function buildTerrain(sp, eye) {
  clear(); renderer.setClearColor(0xa9c8ea);
  const have = terrainTrees(sp); if (!have.length) return;
  const [t, ti] = have.find(p => p[1] === treeIx) || have[have.length - 1], T = t.terrain, c = new Collector();
  T.blocks.forEach(b => { const k = D.kinds[b[3]];
    if (k[0] === 'b') c.branches.push([b[0], b[1], b[2], k[2], k[1], false]);
    else if (k[0] === 'l') c.leaves.push([b[0], b[1], b[2], k[1]]);
    else c.cubes.push([b[0], b[1], b[2], k[1], k[2], k[3]]); });
  c.finish(group);
  group.add(player(T.stand[0] + 0.5, T.stand[1], T.stand[2] + 0.5));
  const aim = new THREE.Vector3(0.5, 1 + t.height * 0.5, 0.5);
  camera = persp; controls.enabled = true;
  if (eye) { persp.fov = 70; persp.updateProjectionMatrix(); controls.target.copy(aim); persp.position.set(T.eye[0], T.eye[1], T.eye[2]); controls.update(); }
  else { persp.fov = 40; persp.updateProjectionMatrix(); const size = Math.max(2 * T.R + 1, t.height) * 1.02, dist = size / (2 * Math.tan(20 * Math.PI / 180));
    controls.target.copy(aim); persp.position.set(aim.x + dist * 0.52, aim.y + dist * 0.5, aim.z + dist * 0.69); controls.update(); }
  cap.style.display = 'block'; cap.textContent = sp.id.split(':')[1].replace(/_/g, ' ') + ' #' + (ti + 1) + ': ' + t.height + ' tall, ' + t.width + ' wide, at ' +
    t.x + ', ' + t.y + ', ' + t.z + (eye ? ', seen from a player standing ' + Math.round(Math.hypot(T.eye[0], T.eye[2])) + ' blocks away' : ', with the ' + (2 * T.R + 1) + ' x ' + (2 * T.R + 1) + ' blocks of real terrain around it');
}
function build(sp) { current = sp;
  if (mode === 'terrain' || mode === 'eye') buildTerrain(sp, mode === 'eye'); else buildRow(sp, mode === 'lineup');
  document.querySelectorAll('#modes button').forEach(b => b.classList.toggle('on', b.dataset.m === mode)); }
function focus(target, size) { controls.target.copy(target);
  const dist = size / (2 * Math.tan(persp.fov * Math.PI / 360)) * 1.25;
  persp.position.set(target.x + dist * 0.35, target.y + dist * 0.28, target.z + dist * 0.9); controls.update(); }
function resize() { const w = view.clientWidth, h = view.clientHeight; renderer.setSize(w, h); persp.aspect = w / h; persp.updateProjectionMatrix(); }
function place() { const w = view.clientWidth, h = view.clientHeight, v = new THREE.Vector3();
  tags.forEach(t => { v.copy(t.pos).project(camera);
    const on = v.z < 1 && Math.abs(v.x) < 1.1 && Math.abs(v.y) < 1.1; t.el.style.display = on ? '' : 'none';
    if (on) { t.el.style.left = ((v.x + 1) / 2 * w) + 'px'; t.el.style.top = ((1 - v.y) / 2 * h + (t.el.className === 'tag' ? 6 : 0)) + 'px'; } }); }
function snapshot() {            // ?snap: show the render as a plain image (headless screenshots cannot see WebGL)
  camera.updateMatrixWorld(); renderer.render(scene, camera); place();
  const img = new Image(); img.src = renderer.domElement.toDataURL('image/png');
  img.style.cssText = 'position:absolute;left:0;top:0;width:100%;height:100%'; view.insertBefore(img, renderer.domElement.nextSibling); }
function frame() { requestAnimationFrame(frame);
  if (controls.enabled) { controls.autoRotate = $('spin').checked; controls.autoRotateSpeed = 0.8; controls.update(); }
  renderer.render(scene, camera); place(); }
function pick(sp, btn) { document.querySelectorAll('.sp').forEach(b => b.classList.remove('on')); btn.classList.add('on'); build(sp); }
MODES.forEach(m => { const b = document.createElement('button'); b.textContent = m[1]; b.dataset.m = m[0];
  b.onclick = () => { mode = m[0]; if (current) build(current); }; $('modes').append(b); });
D.species.forEach(sp => { const b = document.createElement('button'); b.className = 'sp';
  b.textContent = sp.id.split(':')[1].replace(/_/g, ' '); const s = document.createElement('small'); s.textContent = sp.world.toLocaleString('en-US'); b.append(s);
  b.onclick = () => pick(sp, b); $('list').append(b); });
$('leaves').onchange = () => group && group.children.forEach(o => { if (o.userData.leaf) o.visible = $('leaves').checked; });
window.addEventListener('resize', () => { resize(); if (current && mode === 'lineup') build(current); });
function drawOverlay(ctx, w, h) {        // labels painted into the picture itself
  const v = new THREE.Vector3(); ctx.textBaseline = 'middle';
  tags.forEach(t => { v.copy(t.pos).project(camera); if (!(v.z < 1 && Math.abs(v.x) < 1.1 && Math.abs(v.y) < 1.1)) return;
    const x = (v.x + 1) / 2 * w, y = (1 - v.y) / 2 * h, text = t.el.textContent;
    if (t.el.className === 'tick') { ctx.font = '14px sans-serif'; ctx.fillStyle = '#3c4350'; ctx.textAlign = 'left'; ctx.fillText(text, x, y); return; }
    ctx.font = '15px sans-serif'; const tw = ctx.measureText(text).width + 16;
    ctx.fillStyle = 'rgba(23,25,29,.92)'; ctx.fillRect(x - tw / 2, y + 6, tw, 26);
    ctx.fillStyle = '#e8eaee'; ctx.textAlign = 'center'; ctx.fillText(text, x, y + 19); });
  if (cap.style.display !== 'none') { ctx.font = '17px sans-serif'; const tw = ctx.measureText(cap.textContent).width + 20;
    ctx.fillStyle = 'rgba(23,25,29,.92)'; ctx.fillRect(12, 10, tw, 32); ctx.fillStyle = '#e8eaee'; ctx.textAlign = 'left'; ctx.fillText(cap.textContent, 22, 27); } }
function sheet(sp, spec) {                // ?sheet=mode:WxH:tree:bare,...  every picture of one species stacked in one page
  const out = document.createElement('div');
  spec.split(',').forEach(item => { const [m, size, ti, bare] = item.split(':'), [w, h] = size.split('x').map(Number);
    view.style.cssText = 'flex:none;width:' + w + 'px;height:' + h + 'px'; resize();
    mode = m; treeIx = +ti; $('leaves').checked = bare !== '1'; build(sp);
    camera.updateMatrixWorld(); renderer.render(scene, camera);
    const c = document.createElement('canvas'); c.width = w; c.height = h; const ctx = c.getContext('2d');
    ctx.drawImage(renderer.domElement, 0, 0, w, h); drawOverlay(ctx, w, h);
    const img = new Image(); img.src = c.toDataURL('image/png'); img.style.cssText = 'display:block;width:' + w + 'px;height:' + h + 'px'; out.append(img); });
  $('app').style.display = 'none'; document.documentElement.style.height = 'auto'; document.body.style.height = 'auto'; document.body.append(out); }
resize();
{ const want = Q.get('species'), btns = [...document.querySelectorAll('.sp')];
  let i = D.species.findIndex(s => s.id.split(':')[1] === want); if (i < 0) i = 0;
  if (Q.has('sheet')) sheet(D.species[i], Q.get('sheet'));
  else { pick(D.species[i], btns[i]); frame(); if (SNAP) snapshot(); } }
</script></body></html>
'''

if __name__ == '__main__':
    main()
