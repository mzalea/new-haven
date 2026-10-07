"""Write the versioned tree viewer page. It loads tree-versions/*.js next to it (see tree_versions.py):
every species with all its versions (v1, v2, ...) as rows one behind the other, on one ground and one scale.

usage: versionviewer.py <out.html> [--title TEXT]
The page loads three.js from a CDN, so it needs a network connection when opened.

URL parameters (used by tree_versions.py to take pictures):
  species=<key>  v=<n>  cmp=<n>  mode=row|lineup|history|terrain|eye  tree=<sample index>  bare=1  snap=1
  sheet=<mode:WxH:tree:bare,...>  every picture of one version stacked in one page
"""
import argparse


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out')
    ap.add_argument('--title', default='New Haven tree viewer')
    a = ap.parse_args()
    open(a.out, 'w').write(PAGE.replace('__TITLE__', a.title))
    print('wrote', a.out)


PAGE = r'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>__TITLE__</title>
<style>
:root{--bg:#0e0f11;--panel:#17191d;--line:#2a2d33;--text:#d8dbe0;--muted:#8b919b;--accent:#e6c35c;--good:#5fbf85;--bad:#e0766a}
*{box-sizing:border-box}html,body{margin:0;height:100%;background:var(--bg);color:var(--text);font:13px/1.4 ui-sans-serif,system-ui,sans-serif}
#app{display:flex;height:100%}
#side{width:190px;flex:none;background:var(--panel);border-right:1px solid var(--line);overflow:auto;padding:12px}
#view{flex:1;position:relative;overflow:hidden}
canvas{display:block}
h1{font-size:14px;margin:0 0 2px}h2{font-size:11px;text-transform:uppercase;letter-spacing:.06em;color:var(--muted);margin:14px 0 6px}
.sub{color:var(--muted);font-size:12px}
.sp{display:block;width:100%;text-align:left;background:none;border:0;border-radius:4px;color:var(--text);padding:4px 7px;font:inherit;cursor:pointer}
.sp:hover{background:#20232a}.sp.on{background:#2a2e36;color:var(--accent)}
.sp small{color:var(--muted);float:right}
label{display:flex;align-items:center;gap:6px;padding:2px 0;cursor:pointer}input,select{accent-color:var(--accent)}
select{background:#22252b;color:var(--text);border:1px solid var(--line);border-radius:4px;padding:2px 6px;font:inherit}
.chips{display:flex;flex-wrap:wrap;gap:4px}
.chips button{background:#22252b;color:var(--text);border:1px solid var(--line);border-radius:4px;padding:3px 8px;font:inherit;cursor:pointer}
.chips button.on{border-color:var(--accent);color:var(--accent)}
.chips button.rejected{text-decoration:line-through;color:var(--muted)}
.chips button.current::after{content:' \2713';color:var(--good)}
table{border-collapse:collapse;width:100%;font-size:12px;font-variant-numeric:tabular-nums}
td,th{padding:2px 4px;text-align:left;vertical-align:top}th{color:var(--muted);font-weight:600}
td.n{text-align:right}.ok{color:var(--good)}.off{color:var(--bad)}
#notes p{margin:0 0 6px;font-size:12.5px}#notes b{color:var(--muted);font-weight:600;display:block;font-size:11px;text-transform:uppercase;letter-spacing:.05em}
.tag{position:absolute;transform:translate(-50%,0);background:rgba(23,25,29,.9);border:1px solid var(--line);border-radius:4px;
padding:3px 7px;font-size:11.5px;white-space:nowrap;cursor:pointer;font-variant-numeric:tabular-nums;color:var(--text)}
.tag:hover{border-color:var(--accent)}.tag b{color:var(--accent);font-weight:600}
.sp.dis{color:var(--muted)}.sp:disabled{cursor:default;text-decoration:line-through}.sp:disabled:hover{background:none}
.tabs{display:flex;gap:4px}.tabs button{flex:1;background:#22252b;color:var(--muted);border:1px solid var(--line);border-radius:4px;padding:5px 0;font:inherit;font-weight:600;cursor:pointer}
.tabs button.on{border-color:var(--accent);color:var(--accent)}
.what{margin-top:8px;font-size:12px;line-height:1.45}.what b{color:var(--accent);font-weight:600}.what div{color:var(--muted)}
#what{position:absolute;left:12px;bottom:12px;max-width:min(760px,80%);background:rgba(23,25,29,.92);border:1px solid var(--line);border-radius:6px;padding:8px 12px}
#what:empty{display:none}#what .title{font-size:14px;font-weight:600}#what>.sub{margin:1px 0 2px}
#what .what{margin-top:5px}#what .what div{display:inline;margin-left:10px}
body.snap #what{display:none}
#msg{left:auto;right:12px}
.tag.head{font-size:13px;font-weight:600;border-color:var(--accent)}
.tag.row{font-size:14px;font-weight:700;color:var(--accent);border-color:var(--accent);padding:2px 8px}
.tick{position:absolute;transform:translate(0,-50%);font-size:11px;color:#3c4350;font-variant-numeric:tabular-nums;pointer-events:none}
#cap{position:absolute;left:12px;top:10px;background:rgba(23,25,29,.9);border:1px solid var(--line);border-radius:4px;padding:4px 9px;font-size:12px;display:none}
#msg{position:absolute;left:12px;bottom:10px;font-size:12px;color:var(--muted)}
body.snap #side{display:none}
@media(max-width:760px){#app{flex-direction:column}#side{width:auto;max-height:45%;border-right:0;border-bottom:1px solid var(--line)}}
</style></head><body>
<div id="app">
<div id="side">
  <div class="tabs" id="tabs"><button data-tab="now">Prod now</button><button data-tab="after">After</button></div>
  <h2>Versions shown</h2><div class="chips" id="vers"></div>
  <label style="margin-top:8px"><input type="checkbox" id="leaves" checked> Leaves</label>
  <div id="list" style="margin-top:14px"></div>
</div>
<div id="view"><div id="cap"></div><div id="what"></div><div id="msg">loading...</div></div>
</div>
<script>
// data arrives through plain script files so the page works from file://
const TREEVER = { idx: {}, tex: {}, ver: {}, waiting: {},
  index(i) { this.idx = i; }, textures(t) { Object.assign(this.tex, t); },
  add(sp, v, data) { const k = sp + '/' + v; this.ver[k] = data; (this.waiting[k] || []).forEach(f => f(data)); delete this.waiting[k]; } };
</script>
<script src="tree-versions/index.js"></script>
<script src="tree-versions/textures.js"></script>
<script>
// Load what the URL asks for while the page is still parsing, so a headless picture needs no waiting.
const Q = new URLSearchParams(location.search);
const FIRST = (() => { const keys = Object.keys(TREEVER.idx).sort(); const sp = keys.includes(Q.get('species')) ? Q.get('species') : keys[0];
  const all = sp ? TREEVER.idx[sp].versions.map(x => x.v) : [];
  const live = sp ? TREEVER.idx[sp].versions.filter(x => x.status !== 'rejected').map(x => x.v) : [];
  const v = all.includes(+Q.get('v')) ? +Q.get('v') : (live.length ? live[live.length - 1] : all[all.length - 1]);
  const cmp = all.includes(+Q.get('cmp')) ? +Q.get('cmp') : null;
  const one = /lineup|terrain|eye/.test((Q.get('mode') || '') + (Q.get('sheet') || ''));
  const want = one ? [v, cmp].filter(x => x != null) : all;
  want.forEach(n => document.write('<script src="tree-versions/' + sp + '/v' + n + '.js"><\/script>'));
  return {sp, v, cmp}; })();
</script>
<script src="https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js"></script>
<script src="https://cdn.jsdelivr.net/npm/three@0.128.0/examples/js/controls/OrbitControls.js"></script>
<script>
const SNAP = Q.has('snap') || Q.has('sheet');
if (SNAP) document.body.classList.add('snap');
const $ = id => document.getElementById(id);
const view = $('view'), msg = $('msg'), cap = $('cap');
window.addEventListener('error', e => { msg.textContent = 'error: ' + e.message + ' (line ' + e.lineno + ')'; });
if (!window.THREE || !THREE.OrbitControls) { msg.textContent = 'Could not load three.js from the CDN. This page needs a network connection.'; throw new Error('three.js missing'); }
if (!FIRST.sp) { msg.textContent = 'No versions found in tree-versions/ next to this page.'; throw new Error('no data'); }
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
const matCache = {};
function matFor(name) { if (matCache[name]) return matCache[name];
  const leaf = name.endsWith('_leaves'), src = TREEVER.tex[name]; let m;
  if (!src) m = new THREE.MeshLambertMaterial({color: leaf ? 0x4f8a3a : 0x6b4a2a});
  else { const bin = atob(src[2]), px = new Uint8Array(bin.length); for (let k = 0; k < bin.length; k++) px[k] = bin.charCodeAt(k);
    const t = new THREE.DataTexture(px, src[0], src[1], THREE.RGBAFormat); t.magFilter = THREE.NearestFilter; t.minFilter = THREE.NearestFilter; t.needsUpdate = true;
    m = new THREE.MeshLambertMaterial(leaf ? {map: t, alphaTest: 0.4, side: THREE.DoubleSide} : {map: t}); }
  return matCache[name] = m; }
const cubeMat = new THREE.MeshLambertMaterial({color: 0xffffff});
const box = new THREE.BoxGeometry(1, 1, 1);
const DIRS = [[1,0,0],[-1,0,0],[0,1,0],[0,-1,0],[0,0,1],[0,0,-1]];
let group = null, tags = [], sp = FIRST.sp, ver = FIRST.v, cmp = FIRST.cmp, mode = Q.get('mode') || 'row', hidden = new Set(), treeIx = Q.has('tree') ? +Q.get('tree') : -1;
if (Q.has('bare')) $('leaves').checked = false;
let tab = Q.get('tab') === 'now' ? 'now' : 'after';
// the version a tab stands for: v1 as it is in prod, or the version that ships
const tabVer = k => tab === 'now' ? TREEVER.idx[k].now_v : TREEVER.idx[k].after_v;
const others = k => new Set(TREEVER.idx[k].versions.map(x => x.v).filter(v => v !== tabVer(k)));
if (!Q.has('snap') && !Q.has('sheet') && !Q.has('v')) hidden = others(sp);
const info = v => TREEVER.idx[sp].versions.find(x => x.v === v);
const data = v => TREEVER.ver[sp + '/' + v];
function need(v, then) { const k = sp + '/' + v; if (TREEVER.ver[k]) return then(TREEVER.ver[k]);
  (TREEVER.waiting[k] = TREEVER.waiting[k] || []).push(then);
  if (TREEVER.waiting[k].length === 1) { const s = document.createElement('script'); s.src = 'tree-versions/' + k.replace('/', '/v') + '.js';
    s.onerror = () => { msg.textContent = 'could not load ' + s.src; }; document.head.append(s); } }

// collects blocks by block name, then turns them into a few instanced meshes
function Collector() { this.branches = []; this.leaves = []; this.cubes = []; }
Collector.prototype.finish = function (g) {
  const parts = new Map(), at = new Map(), put = (n, p) => { if (!parts.has(n)) parts.set(n, []); parts.get(n).push(p); };
  this.branches.forEach(b => at.set(b[0] + ',' + b[1] + ',' + b[2], b[3]));
  this.branches.forEach(b => { const w = b[3] / 8, c = [b[0] + 0.5, b[1] + 0.5, b[2] + 0.5];
    put(b[4], [c[0], c[1], c[2], w, w, w]);
    if (w < 1) DIRS.forEach(d => { let rn = at.get((b[0] + d[0]) + ',' + (b[1] + d[1]) + ',' + (b[2] + d[2]));
      if (rn === undefined && d[1] === -1 && b[5]) rn = b[3];          // trunk base runs into the soil
      if (rn === undefined) return;
      const cw = Math.min(w, rn / 8), L = 0.5 - w / 2, off = w / 2 + L / 2;
      put(b[4], [c[0] + d[0] * off, c[1] + d[1] * off, c[2] + d[2] * off, d[0] ? L : cw, d[1] ? L : cw, d[2] ? L : cw]); }); });
  this.leaves.forEach(l => put(l[3], [l[0] + 0.5, l[1] + 0.5, l[2] + 0.5, 1, 1, 1]));
  const m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), col = new THREE.Color();
  parts.forEach((list, name) => { const leaf = name.endsWith('_leaves'), mesh = new THREE.InstancedMesh(box, matFor(name), list.length);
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

// rows: [{v, trees:[[tree, sample number]]}] drawn left to right on one ground line, one scale
function buildRows(rows, flat) {
  clear(); const c = new Collector(); let ox = 0, maxH = 0; const heads = [];
  rows.forEach((row, ri) => { if (ri) ox += 5; const start = ox; const d = data(row.v);
    row.trees.forEach(([t, n]) => { const half = Math.max(4, Math.ceil(t.width / 2) + 2); ox += half;
      t.b.forEach(b => c.branches.push([ox + b[0], b[1], b[2], b[3], d.names[b[4]], b[0] === 0 && b[2] === 0 && b[1] === 1]));
      t.l.forEach(l => c.leaves.push([ox + l[0], l[1], l[2], d.names[l[3]]]));
      c.cubes.push([ox, 0, 0, 106, 75, 51]);
      group.add(player(ox - Math.min(half - 1, 3) + 0.5, 1, flat ? 40 : 2.5));
      const centre = new THREE.Vector3(ox + 0.5, 1 + t.height / 2, 0.5);
      const text = flat ? [bold(rows.length > 1 && row.trees.length === 1 ? 'v' + row.v : '#' + n), ' ' + t.height + ' tall, ' + t.width + ' wide']
                        : [bold('#' + n), ' ' + t.height + ' tall, ' + t.width + ' wide, about ' + t.logs + ' logs, ' + t.l.length + ' leaves'];
      const el = tag(text, new THREE.Vector3(ox + 0.5, flat ? 0.6 : 0.2, 0.5));
      el.title = 'grown at ' + t.x + ', ' + t.y + ', ' + t.z; el.onclick = () => focus(centre, Math.max(t.height, t.width));
      maxH = Math.max(maxH, t.height); ox += half + 1; });
    if (rows.length > 1 && row.trees.length > 1) heads.push([row.v, (start + ox) / 2]); });
  heads.forEach(([v, x]) => tag(['v' + v + ' ' + info(v).summary], new THREE.Vector3(x, maxH + 4.5, 0.5), null, 'tag head'));
  c.finish(group);
  if (flat) {                               // true side elevation with a height scale every 5 blocks
    renderer.setClearColor(0xe4e9ef);
    for (let h = 0; h <= maxH + 4; h += 5) { const line = new THREE.Mesh(box, new THREE.MeshBasicMaterial({color: h ? 0xc3cad3 : 0x8a929c}));
      line.scale.set(ox + 6, h ? 0.05 : 0.09, 0.05); line.position.set(ox / 2, 1 + h, -60); group.add(line);
      tag([h + ' m'], new THREE.Vector3(-2.6, 1 + h, 0.5), null, 'tick'); }
    const w = view.clientWidth, hpx = view.clientHeight, aspect = w / hpx;
    const needW = ox + 8, needH = maxH + 11, halfH = Math.max(needH / 2, needW / 2 / aspect), halfW = halfH * aspect;
    ortho.left = -halfW; ortho.right = halfW; ortho.top = halfH; ortho.bottom = -halfH; ortho.updateProjectionMatrix();
    const cy = 1 + (maxH + 5) / 2 - 2; ortho.position.set(ox / 2, cy, 300); ortho.lookAt(ox / 2, cy, 0); camera = ortho; controls.enabled = false;
  } else {
    renderer.setClearColor(0x12151a); camera = persp; controls.enabled = true; persp.fov = 40; persp.updateProjectionMatrix();
    const grid = new THREE.GridHelper(Math.ceil(ox / 2) * 2 + 8, Math.ceil(ox / 2) * 2 + 8, 0x3a3f48, 0x23272e);
    grid.position.set(ox / 2, 1, 0.5); group.add(grid);
    focus(new THREE.Vector3(ox / 2, 1 + maxH / 2, 0.5), Math.max(ox * 0.62, maxH * 1.3));
  }
}
// every version as its own row, v1 in front, each later version behind it, all on one ground and one scale
function buildStack(vs) {
  clear(); renderer.setClearColor(0x12151a); camera = persp; controls.enabled = true; persp.fov = 40; persp.updateProjectionMatrix();
  const c = new Collector(); let z = 0, maxH = 0, maxW = 0, prev = 0;
  vs.forEach((v, ri) => { const d = data(v), depth = Math.max(4, ...d.trees.map(t => t.width));
    if (ri) z -= Math.ceil((prev + depth) / 2) + 4; prev = depth;
    let w = 0; const xs = d.trees.map(t => { const half = Math.max(4, Math.ceil(t.width / 2) + 2), x = w + half; w += 2 * half + 1; return x; });
    const off = -Math.round(w / 2);
    d.trees.forEach((t, i) => { const ox = off + xs[i];
      t.b.forEach(b => c.branches.push([ox + b[0], b[1], z + b[2], b[3], d.names[b[4]], b[0] === 0 && b[2] === 0 && b[1] === 1]));
      t.l.forEach(l => c.leaves.push([ox + l[0], l[1], z + l[2], d.names[l[3]]]));
      c.cubes.push([ox, 0, z, 106, 75, 51]); maxH = Math.max(maxH, t.height); });
    group.add(player(off - 1.5, 1, z + 0.5));
    tag(['v' + v], new THREE.Vector3(off - 5, 1.2, z + 0.5), null, 'tag row').title = info(v).summary;
    maxW = Math.max(maxW, w); });
  c.finish(group);
  const deep = -z, span = Math.max(maxW, deep) + 12, grid = new THREE.GridHelper(Math.ceil(span / 2) * 2, Math.ceil(span / 2) * 2, 0x3a3f48, 0x23272e);
  grid.position.set(0, 1, -deep / 2 + 0.5); group.add(grid);
  const target = new THREE.Vector3(0, 1 + maxH * 0.3, -deep * 0.42), size = Math.max(maxW * 0.62, maxH * 1.3, (deep + maxH) * 0.85);
  const dist = size / (2 * Math.tan(20 * Math.PI / 180)) * 1.2;
  controls.target.copy(target); persp.position.set(target.x + dist * 0.1, target.y + dist * 0.4, target.z + dist * 0.92); controls.update();
}
const shown = () => TREEVER.idx[sp].versions.map(x => x.v).filter(v => !hidden.has(v));
const allTrees = v => data(v).trees.map((t, i) => [t, i + 1]);
const middle = v => { const t = data(v).trees; const i = Math.floor(t.length / 2); return [[t[i], i + 1]]; };
function buildTerrain(v, eye) {
  clear(); renderer.setClearColor(0xa9c8ea);
  const d = data(v), have = d.trees.map((t, i) => [t, i]).filter(p => p[0].terrain);
  if (!have.length) { cap.style.display = 'block'; cap.textContent = 'v' + v + ' has no terrain sample'; return; }
  const [t, ti] = have.find(p => p[1] === treeIx) || have[have.length - 1], T = t.terrain, c = new Collector();
  // the tree itself comes from its own list: a thick trunk is hidden inside its shell blocks and would be missing otherwise
  const own = new Set(t.b.map(b => b[0] + ',' + b[1] + ',' + b[2])); let ground = 0;
  t.b.forEach(b => c.branches.push([b[0], b[1], b[2], b[3], d.names[b[4]], b[0] === 0 && b[2] === 0 && b[1] === 1]));
  T.blocks.forEach(b => { const k = d.kinds[b[3]];
    if (k[0] === 'b') { if (!own.has(b[0] + ',' + b[1] + ',' + b[2])) c.branches.push([b[0], b[1], b[2], k[2], d.names[k[1]], false]); }
    else if (k[0] === 'l') c.leaves.push([b[0], b[1], b[2], d.names[k[1]]]);
    else if (!(k[1] === 120 && k[2] === 120 && k[3] === 120)) { c.cubes.push([b[0], b[1], b[2], k[1], k[2], k[3]]); ground++; } });   // 120 grey = a block with no texture (trunk shell, fruit): leave it out
  let stand = T.stand, eyeAt = T.eye;
  if (ground < 50) {                          // a test tree planted on a lone soil block: give it the same flat ground as the others
    for (let x = -T.R; x <= T.R; x++) for (let z = -T.R; z <= T.R; z++) if (x || z) c.cubes.push([x, 0, z, 134, 96, 67]);
    stand = [2, 1, 0]; eyeAt = [T.eye[0], 2.62, T.eye[2]]; }
  c.finish(group);
  group.add(player(stand[0] + 0.5, stand[1], stand[2] + 0.5));
  const aim = new THREE.Vector3(0.5, 1 + t.height * 0.5, 0.5);
  camera = persp; controls.enabled = true;
  if (eye) { persp.fov = 70; persp.updateProjectionMatrix(); controls.target.copy(aim); persp.position.set(eyeAt[0], eyeAt[1], eyeAt[2]); controls.update(); }
  else { persp.fov = 40; persp.updateProjectionMatrix(); const size = Math.max(2 * T.R + 1, 0.9 * t.height + 0.55 * (2 * T.R + 1)) * 1.02, dist = size / (2 * Math.tan(20 * Math.PI / 180));
    controls.target.copy(aim); persp.position.set(aim.x + dist * 0.52, aim.y + dist * 0.5, aim.z + dist * 0.69); controls.update(); }
  cap.style.display = 'block'; cap.textContent = TREEVER.idx[sp].label + ' v' + v + ' #' + (ti + 1) + ': ' + t.height + ' tall, ' + t.width + ' wide' +
    (eye ? ', seen from a player standing ' + Math.round(Math.hypot(T.eye[0], T.eye[2])) + ' blocks away' : ', with the ' + (2 * T.R + 1) + ' x ' + (2 * T.R + 1) + ' blocks around it');
}
function build() {
  if (mode === 'terrain' || mode === 'eye') buildTerrain(ver, mode === 'eye');
  else if (mode === 'history') buildRows(TREEVER.idx[sp].versions.map(x => ({v: x.v, trees: middle(x.v)})), true);
  else if (mode === 'lineup') buildRows((cmp != null && cmp !== ver ? [cmp, ver] : [ver]).map(v => ({v, trees: allTrees(v)})), true);
  else buildStack(shown());
}
function show() {            // load whatever the current choice needs, then draw
  const want = (mode === 'row' || mode === 'history') ? TREEVER.idx[sp].versions.map(x => x.v) : [ver, cmp].filter(x => x != null);
  let left = want.length; want.forEach(v => need(v, () => { if (--left === 0) { build(); side(); } }));
}
function focus(target, size) { controls.target.copy(target);
  const dist = size / (2 * Math.tan(persp.fov * Math.PI / 360)) * 1.25;
  persp.position.set(target.x + dist * 0.35, target.y + dist * 0.28, target.z + dist * 0.9); controls.update(); }
function resize() { const w = view.clientWidth, h = view.clientHeight; renderer.setSize(w, h); persp.aspect = w / h; persp.updateProjectionMatrix(); }
function place() { const w = view.clientWidth, h = view.clientHeight, v = new THREE.Vector3();
  tags.forEach(t => { v.copy(t.pos).project(camera);
    const on = v.z < 1 && Math.abs(v.x) < 1.1 && Math.abs(v.y) < 1.1; t.el.style.display = on ? '' : 'none';
    if (on) { t.el.style.left = ((v.x + 1) / 2 * w) + 'px'; t.el.style.top = ((1 - v.y) / 2 * h + (t.el.className === 'tick' ? 0 : 6)) + 'px'; } }); }
function frame() { requestAnimationFrame(frame);
  if (controls.enabled) controls.update();
  renderer.render(scene, camera); place(); }

// side panel
function el(tagName, cls, text) { const e = document.createElement(tagName); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; }
function side() {
  document.querySelectorAll('.sp').forEach(b => b.classList.toggle('on', b.dataset.sp === sp));
  const vers = $('vers'); vers.textContent = '';
  TREEVER.idx[sp].versions.forEach(x => { const b = el('button', (hidden.has(x.v) ? '' : 'on ') + (x.status === 'rejected' ? 'rejected' : ''), 'v' + x.v); b.title = x.summary;
    b.onclick = () => { hidden.has(x.v) ? hidden.delete(x.v) : hidden.add(x.v); build(); side(); }; vers.append(b); });
  // what a player meets: the name Jade shows on the trunk, and what the tree drops
  const what = $('what'); what.textContent = '';
  what.append(el('div', 'title', TREEVER.idx[sp].label));
  what.append(el('div', 'sub', (tab === 'now' ? 'Now: ' : 'After: ') + TREEVER.idx[sp][tab + '_why']));
  TREEVER.idx[sp].versions.forEach(x => { if (!x.jade_block || hidden.has(x.v)) return; const row = el('div', 'what');
    row.append(el('b', null, 'v' + x.v), document.createTextNode(' ' + x.summary));
    row.append(el('div', null, 'Jade: ' + x.jade_block + (x.jade_species ? ' (' + x.jade_species + ')' : '')));
    row.append(el('div', null, 'Drops: ' + (x.drops || []).join(', '))); what.append(row); });
}
// two tabs: what stands in prod today, and what the server holds once the overhaul is merged
const GROUPS = {now: [['Dynamic trees', 'dt'], ['Dynamic trees, broken', 'broken', 'missing'], ['Static trees', 'static']],
                after: [['Dynamic trees', 'dt'], ['Static trees, kept', 'static'], ['Gone', 'gone']]};
function pick(k) { sp = k; hidden = others(k); ver = tabVer(k); cmp = null; mode = 'row'; show(); }
function list() {
  document.querySelectorAll('#tabs button').forEach(b => b.classList.toggle('on', b.dataset.tab === tab));
  const box = $('list'); box.textContent = ''; let first = null, has = false;
  GROUPS[tab].forEach(([title, ...states]) => {
    const keys = Object.keys(TREEVER.idx).filter(k => states.includes(TREEVER.idx[k][tab])).sort((a, b) => TREEVER.idx[a].label.localeCompare(TREEVER.idx[b].label));
    if (!keys.length) return;
    box.append(el('h2', null, title + ' \u00b7 ' + keys.length));
    keys.forEach(k => { const e = TREEVER.idx[k], state = e[tab], grey = state === 'broken' || state === 'missing' || state === 'gone';
      const b = el('button', 'sp' + (grey ? ' dis' : ''), e.label.replace(/^static /, '')); b.dataset.sp = k; b.title = e[tab + '_why'];
      if (state === 'missing') b.disabled = true; else { first = first || k; has = has || k === sp; }
      if (tab === 'after' && e.change) b.append(el('small', null, e.change));
      b.onclick = () => pick(k); box.append(b); }); });
  return has ? null : first; }
document.querySelectorAll('#tabs button').forEach(b => b.onclick = () => { tab = b.dataset.tab; const go = list(); pick(go || sp); });
{ const go = list(); if (go && !Q.has('species')) { sp = go; hidden = others(sp); ver = tabVer(sp); } }
$('leaves').onchange = () => group && group.children.forEach(o => { if (o.userData.leaf) o.visible = $('leaves').checked; });
window.addEventListener('resize', () => { resize(); if (mode === 'lineup' || mode === 'history') build(); });

function drawOverlay(ctx, w, h) {        // labels painted into the picture itself
  const v = new THREE.Vector3(); ctx.textBaseline = 'middle';
  tags.forEach(t => { v.copy(t.pos).project(camera); if (!(v.z < 1 && Math.abs(v.x) < 1.1 && Math.abs(v.y) < 1.1)) return;
    const x = (v.x + 1) / 2 * w, y = (1 - v.y) / 2 * h, text = t.el.textContent;
    if (t.el.className === 'tick') { ctx.font = '14px sans-serif'; ctx.fillStyle = '#3c4350'; ctx.textAlign = 'left'; ctx.fillText(text, x, y); return; }
    ctx.font = (t.el.className.includes('head') ? 'bold 16px' : '15px') + ' sans-serif'; const tw = ctx.measureText(text).width + 16;
    ctx.fillStyle = 'rgba(23,25,29,.92)'; ctx.fillRect(x - tw / 2, y + 6, tw, 26);
    ctx.fillStyle = '#e8eaee'; ctx.textAlign = 'center'; ctx.fillText(text, x, y + 19); });
  if (cap.style.display !== 'none') { ctx.font = '17px sans-serif'; const tw = ctx.measureText(cap.textContent).width + 20;
    ctx.fillStyle = 'rgba(23,25,29,.92)'; ctx.fillRect(12, 10, tw, 32); ctx.fillStyle = '#e8eaee'; ctx.textAlign = 'left'; ctx.fillText(cap.textContent, 22, 27); } }
function sheet(spec) {                    // ?sheet=mode:WxH:tree:bare,...  every picture stacked in one page
  const out = document.createElement('div');
  spec.split(',').forEach(item => { const [m, size, ti, bare] = item.split(':'), [w, h] = size.split('x').map(Number);
    view.style.cssText = 'flex:none;width:' + w + 'px;height:' + h + 'px'; resize();
    mode = m; treeIx = +ti; $('leaves').checked = bare !== '1'; build();
    camera.updateMatrixWorld(); renderer.render(scene, camera);
    const c = document.createElement('canvas'); c.width = w; c.height = h; const ctx = c.getContext('2d');
    ctx.drawImage(renderer.domElement, 0, 0, w, h); drawOverlay(ctx, w, h);
    const img = new Image(); img.src = c.toDataURL('image/png'); img.style.cssText = 'display:block;width:' + w + 'px;height:' + h + 'px'; out.append(img); });
  $('app').style.display = 'none'; document.documentElement.style.height = 'auto'; document.body.style.height = 'auto'; document.body.append(out); }
function snapshot() { camera.updateMatrixWorld(); renderer.render(scene, camera); place();
  const img = new Image(); img.src = renderer.domElement.toDataURL('image/png');
  img.style.cssText = 'position:absolute;left:0;top:0;width:100%;height:100%'; view.insertBefore(img, renderer.domElement.nextSibling); }
resize();
if (Q.has('sheet')) sheet(Q.get('sheet'));          // everything it needs was loaded while parsing
else { show(); frame(); if (Q.has('snap')) snapshot(); }
</script></body></html>
'''

if __name__ == '__main__':
    main()
