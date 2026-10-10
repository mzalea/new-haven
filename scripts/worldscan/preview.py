"""Build one self-contained HTML map of the world: visits, trees, drops before/after, bare roots.

usage: preview.py <trees.npz> <resolved.npz> <hubs.json> <out.html> [--played-ticks 1200] [--title TEXT]

One pixel per chunk. Layers are embedded PNGs; the page pans, zooms, toggles
layers, flips before/after, and reads back what is under the cursor.
"""
import argparse
import base64
import io
import json

import numpy as np
from PIL import Image

NO_TRUNK = '(no trunk)'
# categorical colours, assigned to names by tree count (most common first)
PALETTE = [(86, 180, 233), (230, 159, 0), (0, 158, 115), (240, 228, 66), (213, 94, 0), (204, 121, 167),
           (0, 114, 178), (153, 221, 255), (255, 170, 120), (120, 220, 160), (190, 140, 255), (255, 105, 135),
           (160, 160, 60), (90, 200, 200), (255, 210, 150), (140, 110, 220), (200, 80, 60), (110, 150, 90),
           (230, 230, 230), (170, 90, 130)]
FIXED = {'(drops nothing)': (255, 40, 40)}
VISIT_BUCKETS = [(0, 'never'), (1, 'under 1 min'), (1200, '1 to 10 min'), (12000, '10 to 60 min'),
                 (72000, '1 to 10 h'), (720000, '10 to 100 h'), (7200000, 'over 100 h')]
VISIT_COLOURS = [(34, 36, 40), (40, 52, 74), (44, 82, 120), (52, 128, 150), (120, 180, 110), (235, 200, 70), (255, 110, 60)]


def png(arr):
    buf = io.BytesIO()
    Image.fromarray(arr, 'RGBA').save(buf, 'PNG', optimize=True)
    return 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()


def names_by_count(labels):
    names, counts = np.unique(labels, return_counts=True)
    order = np.argsort(-counts)
    return [(str(names[i]), int(counts[i])) for i in order if names[i] != NO_TRUNK]


def dominant_layer(w, h, cx, cz, labels, colours):
    """RGBA image: each chunk takes the colour of its most common label."""
    img = np.zeros((h, w, 4), np.uint8)
    keep = labels != NO_TRUNK
    cx, cz, labels = cx[keep], cz[keep], labels[keep]
    names, idx = np.unique(labels, return_inverse=True)
    key = (cz.astype(np.int64) * w + cx) * len(names) + idx
    uk, n = np.unique(key, return_counts=True)
    cell = uk // len(names)
    order = np.lexsort((n, cell))
    uk, cell = uk[order], cell[order]
    last = np.r_[np.flatnonzero(np.diff(cell)), len(uk) - 1] if len(uk) else np.array([], int)
    win_cell, win_name = cell[last], (uk[last] % len(names))
    rgb = np.array([colours[str(nm)] for nm in names], np.uint8)
    img[win_cell // w, win_cell % w, :3] = rgb[win_name]
    img[win_cell // w, win_cell % w, 3] = 255
    return img


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for a in ('trees', 'resolved', 'hubs', 'out'): ap.add_argument(a)
    ap.add_argument('--played-ticks', type=int, default=1200)
    ap.add_argument('--title', default='New Haven tree map')
    a = ap.parse_args()
    t, r, hubs = np.load(a.trees), np.load(a.resolved), json.load(open(a.hubs))

    ch = t['chunks'][t['chunks'][:, 3] == 1]
    x0, z0 = int(ch[:, 0].min()), int(ch[:, 1].min())
    w, h = int(ch[:, 0].max()) - x0 + 1, int(ch[:, 1].max()) - z0 + 1
    px, pz = ch[:, 0] - x0, ch[:, 1] - z0

    # visits: colour + a bucket index image the page reads back on hover
    bucket = np.searchsorted([b[0] for b in VISIT_BUCKETS], ch[:, 2], side='right') - 1
    visits = np.zeros((h, w, 4), np.uint8)
    visits[pz, px, :3] = np.array(VISIT_COLOURS, np.uint8)[bucket]
    visits[pz, px, 3] = 255
    dim = np.zeros((h, w, 4), np.uint8)
    unplayed = ch[:, 2] < a.played_ticks
    dim[pz[unplayed], px[unplayed]] = (12, 13, 15, 200)

    cx, cz = (r['x'] >> 4) - x0, (r['z'] >> 4) - z0
    inside = (cx >= 0) & (cx < w) & (cz >= 0) & (cz < h)
    played = r['inhabited'] >= a.played_ticks

    layers, legends = {}, {}
    for key, col, label in (('species', 'before_species', 'Species now'),
                            ('before', 'before_log', 'Drops now'),
                            ('after', 'after_log', 'Drops with candidate')):
        labels = r[col]
        ranked = names_by_count(np.concatenate([r['before_' + ('species' if key == 'species' else 'log')],
                                                r['after_' + ('species' if key == 'species' else 'log')]]))
        colours = {n: FIXED.get(n, PALETTE[i % len(PALETTE)]) for i, (n, _) in enumerate(ranked)}
        layers[key] = png(dominant_layer(w, h, cx[inside], cz[inside], labels[inside], colours))
        world = dict(names_by_count(labels))
        pl = dict(names_by_count(labels[played]))
        legends[key] = dict(label=label, items=[dict(name=n, rgb=colours[n], world=world[n], played=pl.get(n, 0))
                                                for n, _ in ranked if n in world])

    # bare roots: sites with a root block and no trunk on it
    bare = (r['before_log'] == NO_TRUNK) & inside
    cnt = np.zeros((h, w), np.int32)
    np.add.at(cnt, (cz[bare], cx[bare]), 1)
    roots = np.zeros((h, w, 4), np.uint8)
    m = cnt > 0
    roots[m, :3] = (255, 60, 200)
    roots[m, 3] = np.clip(90 + 55 * cnt[m], 0, 255).astype(np.uint8)

    data = dict(title=a.title, x0=x0, z0=z0, w=w, h=h, hubs=hubs, playedTicks=a.played_ticks,
                visitLabels=[b[1] for b in VISIT_BUCKETS], visitColours=VISIT_COLOURS, legends=legends,
                totals=dict(trees=int((r['before_log'] != NO_TRUNK).sum()), bare=int(bare.sum()),
                            chunks=int(len(ch)), played=int((~unplayed).sum())),
                img=dict(visits=png(visits), dim=png(dim), roots=png(roots), **layers))
    html = PAGE.replace('__DATA__', json.dumps(data)).replace('__TITLE__', a.title)
    open(a.out, 'w').write(html)
    print('wrote %s (%.1f MB)' % (a.out, len(html) / 1e6))


PAGE = r'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>__TITLE__</title>
<style>
:root{--bg:#0e0f11;--panel:#17191d;--line:#2a2d33;--text:#d8dbe0;--muted:#8b919b;--accent:#e6c35c}
*{box-sizing:border-box}html,body{margin:0;height:100%;background:var(--bg);color:var(--text);
font:13px/1.4 ui-sans-serif,system-ui,sans-serif}
#app{display:flex;height:100%}
#side{width:300px;flex:none;background:var(--panel);border-right:1px solid var(--line);overflow:auto;padding:12px}
#map{flex:1;position:relative;overflow:hidden;cursor:grab;touch-action:none}
#map.drag{cursor:grabbing}canvas{position:absolute;inset:0;width:100%;height:100%}
h1{font-size:14px;margin:0 0 2px}h2{font-size:11px;text-transform:uppercase;letter-spacing:.06em;color:var(--muted);margin:14px 0 6px}
.sub{color:var(--muted);font-size:12px}
label{display:flex;align-items:center;gap:6px;padding:2px 0;cursor:pointer}
input{accent-color:var(--accent)}
.row{display:flex;align-items:center;gap:6px;padding:1px 0;font-size:12px}
.sw{width:10px;height:10px;border-radius:2px;flex:none}
.row .n{flex:1;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.row .c{color:var(--muted);font-variant-numeric:tabular-nums}
.row.off{opacity:.35}
button{background:#22252b;color:var(--text);border:1px solid var(--line);border-radius:4px;padding:3px 8px;font:inherit;cursor:pointer}
button:hover{border-color:var(--accent)}
#flip{width:100%;margin-top:6px}
#read{position:absolute;left:10px;bottom:10px;background:rgba(23,25,29,.92);border:1px solid var(--line);border-radius:4px;
padding:6px 9px;font-size:12px;font-variant-numeric:tabular-nums;pointer-events:none;max-width:70%}
#read b{color:var(--accent);font-weight:600}
#tag{position:absolute;left:10px;top:10px;background:rgba(23,25,29,.92);border:1px solid var(--line);border-radius:4px;padding:4px 9px;font-size:12px}
.hub{display:flex;gap:6px;align-items:center;padding:1px 0}.hub button{padding:1px 6px}
@media(max-width:760px){#app{flex-direction:column}#side{width:auto;max-height:42%;border-right:0;border-bottom:1px solid var(--line)}}
</style></head><body>
<div id="app">
<div id="side">
  <h1 id="title"></h1><div class="sub" id="totals"></div>
  <h2>Trees</h2>
  <label><input type="radio" name="tree" value="species"> Species now</label>
  <label><input type="radio" name="tree" value="before"> Drops now</label>
  <label><input type="radio" name="tree" value="after" checked> Drops with candidate</label>
  <label><input type="radio" name="tree" value=""> Off</label>
  <button id="flip">Flip now / candidate (B)</button>
  <h2>Overlays</h2>
  <label><input type="checkbox" id="visits" checked> Player visit time</label>
  <label><input type="checkbox" id="dim"> Dim chunks nobody has played in</label>
  <label><input type="checkbox" id="roots"> Bare roots (tree site, no tree)</label>
  <label><input type="checkbox" id="hubs" checked> Hubs</label>
  <h2 id="lgtitle">Legend</h2><div class="sub">trees: played world / whole world. Click a row to isolate.</div><div id="legend"></div>
  <h2>Visit time</h2><div id="vlegend"></div>
  <h2>Hubs</h2><div id="hublist"></div>
  <h2>Keys</h2><div class="sub">drag to pan, wheel to zoom, B flips now/candidate, click the map to copy a /tp</div>
</div>
<div id="map"><canvas id="cv"></canvas><div id="tag"></div><div id="read">move over the map</div></div>
</div>
<script>
const D = __DATA__;
const cv = document.getElementById('cv'), ctx = cv.getContext('2d'), mapEl = document.getElementById('map');
const imgs = {}, pix = {};
let scale = 1, ox = 0, oy = 0, isolate = null, ready = false;
const $ = id => document.getElementById(id);
const fmt = n => n.toLocaleString('en-US');
$('title').textContent = D.title;
$('totals').textContent = fmt(D.totals.trees) + ' trees, ' + fmt(D.totals.bare) + ' bare roots, ' +
  fmt(D.totals.played) + ' of ' + fmt(D.totals.chunks) + ' chunks played';

function load(name) { return new Promise(res => { const im = new Image(); im.onload = () => {
  const c = document.createElement('canvas'); c.width = D.w; c.height = D.h;
  const g = c.getContext('2d', {willReadFrequently: true}); g.drawImage(im, 0, 0);
  imgs[name] = c; pix[name] = g.getImageData(0, 0, D.w, D.h).data; res(); }; im.src = D.img[name]; }); }

function treeLayer() { const r = document.querySelector('input[name=tree]:checked'); return r ? r.value : ''; }

function isolated(name) {            // layer canvas showing only the isolated legend entry
  if (!isolate) return imgs[name];
  const it = D.legends[name].items.find(i => i.name === isolate); if (!it) return imgs[name];
  const c = document.createElement('canvas'); c.width = D.w; c.height = D.h; const g = c.getContext('2d');
  const src = pix[name], out = g.createImageData(D.w, D.h), o = out.data, [r, gg, b] = it.rgb;
  for (let i = 0; i < src.length; i += 4) if (src[i] === r && src[i+1] === gg && src[i+2] === b && src[i+3]) {
    o[i] = r; o[i+1] = gg; o[i+2] = b; o[i+3] = 255; }
  g.putImageData(out, 0, 0); return c;
}
let isoCache = {key: null, canvas: null};

function draw() {
  if (!ready) return;
  const dpr = window.devicePixelRatio || 1, W = mapEl.clientWidth, H = mapEl.clientHeight;
  if (cv.width !== W * dpr || cv.height !== H * dpr) { cv.width = W * dpr; cv.height = H * dpr; }
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0); ctx.clearRect(0, 0, W, H); ctx.imageSmoothingEnabled = false;
  const put = (c, alpha) => { ctx.globalAlpha = alpha; ctx.drawImage(c, ox, oy, D.w * scale, D.h * scale); };
  const tl = treeLayer();
  if ($('visits').checked) put(imgs.visits, 1);
  if (tl) { const key = tl + '|' + isolate;
    if (isoCache.key !== key) isoCache = {key, canvas: isolated(tl)};
    put(isoCache.canvas, 1); }
  if ($('dim').checked) put(imgs.dim, 1);
  if ($('roots').checked) put(imgs.roots, 1);
  ctx.globalAlpha = 1;
  if ($('hubs').checked) D.hubs.forEach((h, i) => {
    const sx = ox + ((h.x >> 4) - D.x0) * scale, sy = oy + ((h.z >> 4) - D.z0) * scale;
    ctx.strokeStyle = '#fff'; ctx.lineWidth = 1.5; ctx.beginPath(); ctx.arc(sx, sy, 9, 0, 7); ctx.stroke();
    ctx.font = '12px ui-sans-serif,system-ui,sans-serif'; ctx.lineWidth = 3; ctx.strokeStyle = 'rgba(0,0,0,.8)';
    const s = 'hub ' + (i + 1); ctx.strokeText(s, sx + 13, sy + 4); ctx.fillStyle = '#fff'; ctx.fillText(s, sx + 13, sy + 4); });
  $('tag').textContent = tl ? D.legends[tl].label + (isolate ? ': ' + isolate : '') : 'trees off';
}

function legend() {
  const tl = treeLayer(), box = $('legend'); box.textContent = '';
  $('lgtitle').textContent = tl ? D.legends[tl].label : 'Legend';
  if (!tl) return;
  D.legends[tl].items.forEach(it => { const row = document.createElement('div');
    row.className = 'row' + (isolate && isolate !== it.name ? ' off' : ''); row.style.cursor = 'pointer';
    const sw = document.createElement('span'); sw.className = 'sw'; sw.style.background = 'rgb(' + it.rgb + ')';
    const n = document.createElement('span'); n.className = 'n'; n.textContent = it.name.replace(/^minecraft:/, ''); n.title = it.name;
    const c = document.createElement('span'); c.className = 'c'; c.textContent = fmt(it.played) + ' / ' + fmt(it.world);
    row.append(sw, n, c); row.onclick = () => { isolate = isolate === it.name ? null : it.name; legend(); draw(); };
    box.append(row); });
}

function nameAt(layer, px, pz) {
  const d = pix[layer], i = (pz * D.w + px) * 4; if (!d[i + 3]) return null;
  const it = D.legends[layer].items.find(t => t.rgb[0] === d[i] && t.rgb[1] === d[i+1] && t.rgb[2] === d[i+2]);
  return it ? it.name : null;
}
function visitAt(px, pz) {
  const d = pix.visits, i = (pz * D.w + px) * 4; if (!d[i + 3]) return 'not generated';
  const k = D.visitColours.findIndex(c => c[0] === d[i] && c[1] === d[i+1] && c[2] === d[i+2]);
  return k < 0 ? '?' : D.visitLabels[k];
}
function chunkAt(e) { const r = mapEl.getBoundingClientRect();
  return [Math.floor((e.clientX - r.left - ox) / scale), Math.floor((e.clientY - r.top - oy) / scale)]; }

function readout(e) {
  const [px, pz] = chunkAt(e), box = $('read'); box.textContent = '';
  if (px < 0 || pz < 0 || px >= D.w || pz >= D.h) { box.textContent = 'outside the generated world'; return; }
  const bx = (px + D.x0) * 16 + 8, bz = (pz + D.z0) * 16 + 8;
  const add = (k, v, strong) => { const s = document.createElement('span'); s.textContent = k + ' ';
    const b = document.createElement(strong ? 'b' : 'span'); b.textContent = v; box.append(s, b, document.createElement('br')); };
  add('block', bx + ', ' + bz, true); add('played', visitAt(px, pz));
  const sp = nameAt('species', px, pz), b = nameAt('before', px, pz), a = nameAt('after', px, pz);
  if (sp) { add('most common tree', sp); add('drops now', b || '-'); add('with candidate', a || '-', a !== b); }
  else add('trees', 'none in this chunk');
  if (pix.roots[(pz * D.w + px) * 4 + 3]) add('bare roots', 'yes');
}

function fit() { const W = mapEl.clientWidth, H = mapEl.clientHeight;
  scale = Math.min(W / D.w, H / D.h) * 0.96; ox = (W - D.w * scale) / 2; oy = (H - D.h * scale) / 2; }
function goto(bx, bz, s) { const W = mapEl.clientWidth, H = mapEl.clientHeight; scale = s;
  ox = W / 2 - ((bx >> 4) - D.x0) * scale; oy = H / 2 - ((bz >> 4) - D.z0) * scale; draw(); }

let drag = null, moved = false;
mapEl.addEventListener('pointerdown', e => { drag = [e.clientX - ox, e.clientY - oy]; moved = false; mapEl.classList.add('drag'); mapEl.setPointerCapture(e.pointerId); });
mapEl.addEventListener('pointermove', e => { if (drag) { ox = e.clientX - drag[0]; oy = e.clientY - drag[1]; moved = true; draw(); } readout(e); });
mapEl.addEventListener('pointerup', e => { mapEl.classList.remove('drag'); drag = null;
  if (!moved) { const [px, pz] = chunkAt(e); if (px >= 0 && pz >= 0 && px < D.w && pz < D.h) {
    const cmd = '/tp ' + ((px + D.x0) * 16 + 8) + ' ~ ' + ((pz + D.z0) * 16 + 8);
    if (navigator.clipboard) navigator.clipboard.writeText(cmd).then(() => { $('read').append('copied ' + cmd); }, () => {}); } } });
mapEl.addEventListener('wheel', e => { e.preventDefault(); const r = mapEl.getBoundingClientRect(), mx = e.clientX - r.left, my = e.clientY - r.top;
  const k = Math.exp(-e.deltaY * 0.0015), ns = Math.min(40, Math.max(0.2, scale * k));
  ox = mx - (mx - ox) * ns / scale; oy = my - (my - oy) * ns / scale; scale = ns; draw(); }, {passive: false});
window.addEventListener('resize', draw);
document.querySelectorAll('input').forEach(i => i.addEventListener('change', () => { if (i.name === 'tree') isolate = null; legend(); draw(); }));
function flip() { const cur = treeLayer(), next = cur === 'after' ? 'before' : 'after';
  document.querySelector('input[name=tree][value=' + next + ']').checked = true; legend(); draw(); }
$('flip').onclick = flip;
window.addEventListener('keydown', e => { if (e.key === 'b' || e.key === 'B') flip(); });

D.visitLabels.forEach((l, i) => { const row = document.createElement('div'); row.className = 'row';
  const sw = document.createElement('span'); sw.className = 'sw'; sw.style.background = 'rgb(' + D.visitColours[i] + ')';
  const n = document.createElement('span'); n.className = 'n'; n.textContent = l; row.append(sw, n); $('vlegend').append(row); });
D.hubs.forEach((h, i) => { const row = document.createElement('div'); row.className = 'hub';
  const b = document.createElement('button'); b.textContent = 'hub ' + (i + 1); b.onclick = () => goto(h.x, h.z, 3);
  const s = document.createElement('span'); s.className = 'sub'; s.textContent = h.x + ', ' + h.z + '  ' + fmt(Math.round(h.hours)) + ' chunk-hours';
  row.append(b, s); $('hublist').append(row); });
const all = document.createElement('button'); all.textContent = 'whole world'; all.onclick = () => { fit(); draw(); }; $('hublist').append(all);

Promise.all(Object.keys(D.img).map(load)).then(() => { ready = true; fit(); legend(); draw(); });
</script></body></html>
'''

if __name__ == '__main__':
    main()
