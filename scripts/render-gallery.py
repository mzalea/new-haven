#!/usr/bin/env python3
"""Generate a self-contained index.html seed-review gallery for a folder of
Phase 1 preview PNGs.

Filenames may be score-prefixed (`s071_<seed>.png`, best-first) or plain
(`<seed>.png`). Open the resulting index.html in a browser: page through the
maps, tag each keep / maybe / pass, jot notes, and export the verdicts to JSON.
Feedback lives in the browser's localStorage (keyed by seed) so it survives
reloads and regenerations; Export writes it to a file you can drop in the repo.

Re-run this whenever the folder changes (the keeper watcher calls it per new
seed) — verdicts already entered are preserved because they key off the seed.
"""

import argparse
import json
import re
from pathlib import Path

SCORED = re.compile(r"^s(\d+)_(?:v(\d+)_)?(-?\d+)\.png$")
PLAIN = re.compile(r"^(-?\d+)\.png$")


def collect(folder: Path):
    items = []
    for p in sorted(folder.glob("*.png")):
        m = SCORED.match(p.name)
        if m:
            items.append({"file": p.name, "score": int(m.group(1)),
                          "ver": f"v{m.group(2)}" if m.group(2) else "v1",
                          "seed": m.group(3)})
            continue
        m = PLAIN.match(p.name)
        if m:
            items.append({"file": p.name, "score": None, "ver": "v1", "seed": m.group(1)})
    # best score first; unscored last; stable tiebreak on seed
    items.sort(key=lambda it: (it["score"] is None, -(it["score"] or 0), it["seed"]))
    return items


TEMPLATE = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>New Haven — Phase 1 seed review</title>
<style>
  :root { color-scheme: dark; }
  * { box-sizing: border-box; }
  body { margin: 0; font: 14px/1.4 system-ui, sans-serif; background: #14171c; color: #e6e6e6; }
  header { position: sticky; top: 0; z-index: 5; background: #1b1f26; border-bottom: 1px solid #2b313b;
           padding: 10px 16px; display: flex; gap: 14px; align-items: center; flex-wrap: wrap; }
  header h1 { font-size: 15px; margin: 0; font-weight: 600; }
  header .counts span { margin-right: 10px; opacity: .85; }
  header button, header select { background: #2b313b; color: #e6e6e6; border: 1px solid #3a4250;
           border-radius: 6px; padding: 5px 10px; cursor: pointer; font-size: 13px; }
  header button:hover { background: #3a4250; }
  .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 14px; padding: 16px; }
  .card { background: #1b1f26; border: 2px solid #2b313b; border-radius: 10px; overflow: hidden; scroll-margin-top: 70px; }
  .card.focus { outline: 2px solid #6ea8fe; }
  .card.keep { border-color: #3ecf6a; }
  .card.maybe { border-color: #e6c341; }
  .card.pass { border-color: #d0473c; opacity: .55; }
  .card img { width: 100%; display: block; background: #0d0f12; cursor: zoom-in; }
  .meta { padding: 8px 10px; display: flex; align-items: baseline; gap: 10px; }
  .meta .score { font-weight: 700; color: #6ea8fe; }
  .meta .seed { font-family: ui-monospace, monospace; opacity: .85; user-select: all; }
  .meta .ver { margin-left: auto; font-size: 11px; padding: 1px 7px; border-radius: 9px;
           background: #2b313b; border: 1px solid #3a4250; opacity: .8; }
  .meta .p2 { font-size: 11px; padding: 1px 7px; border-radius: 9px; border: 1px solid; white-space: nowrap; }
  .meta .p2-pass { color: #3ecf6a; border-color: #2a6e43; background: #17301f; }
  .meta .p2-fail { color: #d0736a; border-color: #6e332c; background: #2c1a17; }
  .ai { margin: 0 10px 8px; padding: 7px 9px; background: #0f1216; border: 1px solid #2b313b;
           border-radius: 6px; font-size: 12.5px; }
  .ai .rating { font-weight: 700; color: #6ea8fe; margin-right: 6px; }
  .ai .pros { color: #9fd8ae; margin-top: 3px; }
  .ai .cons { color: #d8a49f; margin-top: 2px; }
  .verdicts { display: flex; gap: 6px; padding: 0 10px 8px; }
  .verdicts button { flex: 1; border: 1px solid #3a4250; background: #232833; color: #e6e6e6;
           border-radius: 6px; padding: 6px 0; cursor: pointer; }
  .verdicts button.on-keep  { background: #1f7a3f; border-color: #3ecf6a; }
  .verdicts button.on-maybe { background: #7a6a1f; border-color: #e6c341; }
  .verdicts button.on-pass  { background: #7a2a24; border-color: #d0473c; }
  .verdicts button.bm { flex: 0 0 40px; }
  .verdicts button.bm.on-bm { background: #234a6e; border-color: #6ea8fe; }
  .card textarea { width: calc(100% - 20px); margin: 0 10px 10px; background: #0f1216; color: #e6e6e6;
           border: 1px solid #2b313b; border-radius: 6px; padding: 6px; resize: vertical; min-height: 34px; font: inherit; }
  #lightbox { position: fixed; inset: 0; background: rgba(0,0,0,.9); display: none; align-items: center;
           justify-content: center; z-index: 20; cursor: zoom-out; }
  #lightbox img { max-width: 96vw; max-height: 96vh; image-rendering: pixelated; }
  .hint { opacity: .6; font-size: 12px; }
</style>
</head>
<body>
<header>
  <h1>New Haven · Phase 1 seed review</h1>
  <div class="counts" id="counts"></div>
  <select id="filter">
    <option value="all">show: all</option>
    <option value="unrated">unrated</option>
    <option value="keep">keep</option>
    <option value="maybe">maybe</option>
    <option value="pass">pass</option>
    <option value="p2pass">phase2 pass</option>
    <option value="p2fail">phase2 fail</option>
    <option value="ai">AI reviewed</option>
    <option value="noai">p2 pass, no AI yet</option>
  </select>
  <button id="export">Export feedback ⬇</button>
  <button id="copy">Copy keeps</button>
  <span class="hint">keys: j/k move · 1 keep · 2 maybe · 3 pass · enter zoom</span>
</header>
<div class="grid" id="grid"></div>
<div id="lightbox"><img id="lightbox-img" alt=""></div>
<script>
const ITEMS = /*__ITEMS__*/[];
const REVIEWS = /*__REVIEWS__*/{};
const KEY = "newhaven-seed-feedback";
const fb = JSON.parse(localStorage.getItem(KEY) || "{}");
const save = () => localStorage.setItem(KEY, JSON.stringify(fb));
const grid = document.getElementById("grid");
let focus = 0;

function p2Chip(rv) {
  if (!rv || !rv.phase2) return "";
  return rv.phase2 === "pass"
    ? `<span class="p2 p2-pass">P2 ✓</span>`
    : `<span class="p2 p2-fail" title="failed gates">P2 ✗ ${(rv.failed_gates || []).join(",")}</span>`;
}

function aiBlock(rv) {
  if (!rv || rv.ai_rating == null) return "";
  const pros = (rv.pros || []).map(p => `+ ${p}`).join(" · ");
  const cons = (rv.cons || []).map(c => `− ${c}`).join(" · ");
  return `<div class="ai"><span class="rating">AI ${rv.ai_rating}</span>${rv.climate_star ? `<span title="climate ladder works as-generated — no temp retune needed">🌡⭐</span> ` : ""}${rv.bluemap ? "🔬 rec" : ""}
    ${pros ? `<div class="pros">${pros}</div>` : ""}${cons ? `<div class="cons">${cons}</div>` : ""}</div>`;
}

function cardEl(it) {
  const v = (fb[it.seed] || {}).verdict || "";
  const notes = (fb[it.seed] || {}).notes || "";
  const bm = (fb[it.seed] || {}).bluemap;
  const rv = REVIEWS[it.seed];
  const card = document.createElement("div");
  card.className = "card" + (v ? " " + v : "");
  card.dataset.seed = it.seed;
  card.innerHTML = `
    <img src="${it.file}" loading="lazy" alt="${it.seed}">
    <div class="meta">
      <span class="score">${it.score == null ? "—" : it.score}</span>
      <span class="seed">${it.seed}</span>
      ${p2Chip(rv)}
      <span class="ver">${it.ver || "v1"}</span>
    </div>
    ${aiBlock(rv)}
    <div class="verdicts">
      <button data-v="keep"  class="${v==='keep'?'on-keep':''}">keep</button>
      <button data-v="maybe" class="${v==='maybe'?'on-maybe':''}">maybe</button>
      <button data-v="pass"  class="${v==='pass'?'on-pass':''}">pass</button>
      <button data-bm="1" class="bm ${bm?'on-bm':''}" title="queue BlueMap render">🔬</button>
    </div>
    <textarea placeholder="notes…">${notes}</textarea>`;
  card.querySelector("img").onclick = () => zoom(it.file);
  card.querySelectorAll(".verdicts button[data-v]").forEach(b =>
    b.onclick = () => { setVerdict(it.seed, b.dataset.v); });
  card.querySelector("[data-bm]").onclick = () => toggleBluemap(it.seed);
  card.querySelector("textarea").oninput = e => {
    fb[it.seed] = Object.assign({}, fb[it.seed], { notes: e.target.value }); save(); postFeedback(it.seed); updateCounts();
  };
  return card;
}

function visible(it) {
  const filter = document.getElementById("filter").value;
  const v = (fb[it.seed] || {}).verdict || "";
  if (filter === "p2pass" || filter === "p2fail")
    return ((REVIEWS[it.seed] || {}).phase2 || "") === (filter === "p2pass" ? "pass" : "fail");
  if (filter === "ai") return (REVIEWS[it.seed] || {}).ai_rating != null;
  if (filter === "noai") {
    const rv = REVIEWS[it.seed] || {};
    return rv.phase2 === "pass" && rv.ai_rating == null;
  }
  return filter === "all" ? true : filter === "unrated" ? !v : v === filter;
}

function render() {
  grid.innerHTML = "";
  ITEMS.filter(visible).forEach((it, i) => {
    const card = cardEl(it);
    if (i === focus) card.classList.add("focus");
    grid.appendChild(card);
  });
  updateCounts();
}

// Auto-refresh: poll the server for new tiles and APPEND them, leaving existing
// cards, scroll position, and half-typed notes untouched. A manual reload (F5)
// re-sorts everything best-first. Interval matches the ~1-2 min/passer scan rate.
function pollTiles() {
  fetch("/api/tiles").then(r => r.ok ? r.json() : null).then(list => {
    if (!list) return;
    const have = new Set(ITEMS.map(it => String(it.seed)));
    const fresh = list.filter(it => !have.has(String(it.seed)));
    if (!fresh.length) return;
    fresh.forEach(it => ITEMS.push(it));
    ITEMS.sort((a, b) => (a.score == null) - (b.score == null) || (b.score || 0) - (a.score || 0) || (String(a.seed) < String(b.seed) ? -1 : 1));
    fresh.filter(visible).forEach(it => grid.appendChild(cardEl(it)));
    updateCounts();
  }).catch(() => {});
}

// Pick up phase-2 gate results / AI ratings written while the page is open.
// Only re-render when the reviews actually changed (notes live in fb, so a
// re-render never loses typed text).
function pollReviews() {
  fetch("/api/reviews").then(r => r.ok ? r.json() : null).then(rv => {
    if (!rv) return;
    const cur = JSON.stringify(REVIEWS), next = JSON.stringify(rv);
    if (cur === next) return;
    for (const k of Object.keys(REVIEWS)) delete REVIEWS[k];
    Object.assign(REVIEWS, rv);
    render();
  }).catch(() => {});
}

const SERVER = location.protocol.startsWith("http");

function postFeedback(seed) {
  if (!SERVER) return;
  const e = fb[seed] || {};
  fetch("/api/feedback", { method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ seed, verdict: e.verdict || "", notes: e.notes || "", ts: e.ts }) }).catch(() => {});
}

function setVerdict(seed, v) {
  const cur = (fb[seed] || {}).verdict;
  fb[seed] = Object.assign({}, fb[seed], { verdict: cur === v ? "" : v, ts: Date.now() });
  save(); postFeedback(seed); render();
}

function toggleBluemap(seed) {
  const e = Object.assign({}, fb[seed]); e.bluemap = !e.bluemap; fb[seed] = e; save();
  if (SERVER) fetch("/api/bluemap", { method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ seed, on: e.bluemap }) }).catch(() => {});
  render();
}

function updateCounts() {
  const c = { keep: 0, maybe: 0, pass: 0 };
  ITEMS.forEach(it => { const v = (fb[it.seed] || {}).verdict; if (c[v] != null) c[v]++; });
  document.getElementById("counts").innerHTML =
    `<span>${ITEMS.length} seeds</span><span style="color:#3ecf6a">keep ${c.keep}</span>` +
    `<span style="color:#e6c341">maybe ${c.maybe}</span><span style="color:#d0473c">pass ${c.pass}</span>` +
    `<span>unrated ${ITEMS.length - c.keep - c.maybe - c.pass}</span>`;
}

function zoom(file) {
  const lb = document.getElementById("lightbox");
  document.getElementById("lightbox-img").src = file;
  lb.style.display = "flex";
}
document.getElementById("lightbox").onclick = () => document.getElementById("lightbox").style.display = "none";

document.getElementById("filter").onchange = () => { focus = 0; render(); };
document.getElementById("export").onclick = () => {
  const blob = new Blob([JSON.stringify(fb, null, 2)], { type: "application/json" });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob); a.download = "seed-feedback.json"; a.click();
};
document.getElementById("copy").onclick = () => {
  const keeps = ITEMS.filter(it => (fb[it.seed] || {}).verdict === "keep").map(it => it.seed);
  navigator.clipboard.writeText(keeps.join("\\n"));
  document.getElementById("copy").textContent = `Copied ${keeps.length}`;
  setTimeout(() => document.getElementById("copy").textContent = "Copy keeps", 1200);
};

document.addEventListener("keydown", e => {
  if (e.target.tagName === "TEXTAREA") return;
  const cards = [...grid.children];
  if (!cards.length) return;
  if (e.key === "j") { focus = Math.min(focus + 1, cards.length - 1); }
  else if (e.key === "k") { focus = Math.max(focus - 1, 0); }
  else if (["1","2","3"].includes(e.key)) {
    const v = { "1": "keep", "2": "maybe", "3": "pass" }[e.key];
    setVerdict(cards[focus].dataset.seed, v); return;
  } else if (e.key === "Enter") {
    const img = cards[focus].querySelector("img"); if (img) zoom(img.getAttribute("src")); return;
  } else return;
  e.preventDefault();
  cards.forEach((c, i) => c.classList.toggle("focus", i === focus));
  cards[focus].scrollIntoView({ block: "nearest", behavior: "smooth" });
});

// When served by gallery-server.py, disk feedback is the source of truth — merge it in.
if (SERVER) {
  fetch("/api/feedback").then(r => r.ok ? r.json() : {}).then(srv => {
    Object.assign(fb, srv); save(); render();
  }).catch(() => render());
  setInterval(pollTiles, 20000);   // auto-refresh new tiles every 20s
  setInterval(pollReviews, 20000);
} else {
  render();
}
</script>
</body>
</html>
"""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("folder", type=Path, nargs="?",
                    default=Path(__file__).resolve().parent.parent / "preview-shots" / "worldgen-phase-1" / "live")
    args = ap.parse_args()
    folder = args.folder
    folder.mkdir(parents=True, exist_ok=True)
    items = collect(folder)
    reviews = {}
    rv_path = folder / "seed-reviews.json"
    if rv_path.exists():
        try:
            reviews = json.loads(rv_path.read_text())
        except ValueError:
            pass
    html = (TEMPLATE.replace("/*__ITEMS__*/[]", json.dumps(items))
                    .replace("/*__REVIEWS__*/{}", json.dumps(reviews)))
    (folder / "index.html").write_text(html)
    print(f"{folder / 'index.html'}  ({len(items)} seeds)")


if __name__ == "__main__":
    main()
