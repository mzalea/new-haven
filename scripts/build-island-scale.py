#!/usr/bin/env python3
"""Build a local 'scale of options' page for the island-amplitude tradeoff:
leave-as-is -> medium -> strong, each with its atlas + island/coverage/mainland
metrics. Re-runnable: includes whichever scan files exist (medium fills in when
its scan lands). Writes finalists/island-scale.html (local, not published)."""
import base64, glob, gzip, json, os
from collections import Counter, deque

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FIN = os.path.join(REPO, "archive/preview-shots/worldgen-phase-1/finalists")
CAND = os.path.join(FIN, "climate-424/cand")
SHORT = os.path.join(FIN, "shortlist")


def fam(nm):
    x = nm.split(":")[-1]
    if "ocean" in x: return None
    if "beach" in x: return "beach"
    if "river" in x: return "river"
    if any(w in x for w in ("snowy","frozen","glacier","ice_","arctic","tundra")): return "arctic"
    if any(w in x for w in ("taiga","boreal","larch","evergreen")): return "boreal"
    if "mediterranean" in x: return "medit"
    if any(w in x for w in ("desert","arid","xeric","savanna","steppe","shrubland","dune","badlands","semiarid")): return "dry"
    if any(w in x for w in ("jungle","tropical","rainforest","monsoon","humid")): return "jungle"
    return "temperate"


def metrics(scan, base_rows=None, base_leg=None):
    d = json.load(gzip.open(scan, "rt")); bg = d["biome_grid"]
    rows, leg, n = bg["rows"], bg["legend"], bg["side"]
    land = [[fam(leg.get(rows[j][i], "")) is not None for i in range(n)] for j in range(n)]
    seen = [[False]*n for _ in range(n)]; comps = []
    for j in range(n):
        for i in range(n):
            if land[j][i] and not seen[j][i]:
                q = deque([(j,i)]); seen[j][i]=True; c=[(j,i)]
                while q:
                    cj,ci=q.popleft()
                    for dj,di in ((-1,0),(1,0),(0,-1),(0,1)):
                        nj,ni=cj+dj,ci+di
                        if 0<=nj<n and 0<=ni<n and land[nj][ni] and not seen[nj][ni]:
                            seen[nj][ni]=True; c.append((nj,ni)); q.append((nj,ni))
                comps.append(c)
    isl = [c for c in comps if len(c) < 150]
    def dom(c):
        cc = Counter(fam(leg.get(rows[j][i],"")) for j,i in c)
        core = {k:v for k,v in cc.items() if k not in ("beach","river")}
        return max(core,key=core.get) if core else "beach-only"
    biomed = [c for c in isl if dom(c) != "beach-only"]
    poss = set(d.get("possible_biomes") or [])
    cov = len((set(leg.values())|set(d.get("underground_biomes",[]))|set(d.get("fine_biomes",[])))&poss)
    m = dict(islands=len(isl), biomed=len(biomed),
             fams=dict(Counter(dom(c) for c in biomed)), cov=cov, rows=rows, leg=leg, n=n)
    if base_rows is not None:
        l2l=o2l=l2o=0
        for j in range(n):
            for i in range(n):
                b=base_leg.get(base_rows[j][i],""); a=leg.get(rows[j][i],"")
                bo,ao="ocean" in b,"ocean" in a
                if bo and ao: continue
                if b==a: continue
                if bo and not ao: o2l+=1
                elif ao and not bo: l2o+=1
                else: l2l+=1
        m.update(new_land=o2l, coast_lost=l2o, interior_changed=l2l)
    return m


def b64(p):
    return base64.b64encode(open(p, "rb").read()).decode() if os.path.exists(p) else ""


import subprocess, sys
base = metrics(f"{CAND}/iter-1707.json.gz")
cols = [dict(name="Leave as-is", sub="1707 unchanged", amp="1.0×",
             png=f"{SHORT}/island-scale-base-1707.png", m=base, rec=False)]
# data-driven over the amplitude ladder; each fills in when its scan lands
LADDER = [("Gentle", "1.8×", "medium"), ("More", "2.2×", "a22"),
          ("Richer", "2.4×", "a24"), ("Strong", "2.6×", "strong")]
for name, amp, tag in LADDER:
    scan = f"{CAND}/island-test-1707-{tag}.json.gz"
    png = f"{SHORT}/island-test-1707-{tag}.png"
    if os.path.exists(scan):
        if not os.path.exists(png):
            subprocess.run([sys.executable, "scripts/curator-atlas.py", scan, png, "--scale", "2"],
                           cwd=REPO, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        m = metrics(scan, base["rows"], base["leg"])
        # recommend the highest amplitude that still holds 109 AND adds islands
        cols.append(dict(name=name, sub=f"amp {amp}", amp=amp, png=png, m=m,
                         rec=(m["cov"] == 109 and m["islands"] > base["islands"] + 2)))
    else:
        cols.append(dict(name=name, sub=f"amp {amp} — scanning…", amp=amp, png="", m=None, rec=False))
# if more than one qualifies as rec, keep only the highest-amplitude 109-holder
recs = [c for c in cols if c["rec"]]
for c in recs[:-1]:
    c["rec"] = False


def card(c):
    m = c["m"]
    if m is None:
        body = '<div class="pending">scan in progress…<br>refresh shortly</div>'
        stats = ""
    else:
        cov_cls = "g" if m["cov"] == 109 else "a"
        cov = f'<span class="pill {cov_cls}">{m["cov"]}/109 biomes</span>'
        fams = ", ".join(f"{v} {k}" for k, v in m["fams"].items()) or "—"
        safety = ""
        if "new_land" in m:
            safety = (f'<tr><td>new island land</td><td class="pos">+{m["new_land"]} cells</td></tr>'
                      f'<tr><td>coastline lost</td><td>{m["coast_lost"]} cells</td></tr>'
                      f'<tr><td>mainland biome drift</td><td>{m["interior_changed"]} cells '
                      f'({100*m["interior_changed"]/158000:.3f}%)</td></tr>')
        else:
            safety = '<tr><td>mainland</td><td>baseline</td></tr>'
        stats = f'{cov}<table class="st">' \
                f'<tr><td>islands</td><td>{m["islands"]}</td></tr>' \
                f'<tr><td>biome-carrying</td><td class="pos">{m["biomed"]} <span class="fam">({fams})</span></td></tr>' \
                f'{safety}</table>'
        img = f'data:image/png;base64,{b64(c["png"])}' if c["png"] and os.path.exists(c["png"]) else ""
        body = f'<img src="{img}">' if img else '<div class="pending">rendering…</div>'
    rec = '<span class="recbadge">recommended</span>' if c["rec"] else ""
    return f'''<div class="col{' recommended' if c["rec"] else ''}">
  <div class="hd"><b>{c["name"]}</b> {rec}<span class="amp">{c["amp"]}</span><div class="sub">{c["sub"]}</div></div>
  <div class="iw">{body}</div>
  <div class="mt">{stats}</div></div>'''


html = f'''<!doctype html><meta charset=utf-8><title>Island options — a scale</title>
<style>
body{{background:#191b1d;color:#e2e6ec;font-family:system-ui,sans-serif;margin:0;padding:24px}}
h1{{font-size:1.2rem;margin:0 0 3px}}.s{{color:#7f8895;font-size:.83rem;margin-bottom:6px}}
.axis{{display:flex;align-items:center;gap:10px;margin:14px 0 18px;font-size:.72rem;color:#8b93a0}}
.axis .bar{{flex:1;height:6px;border-radius:3px;background:linear-gradient(90deg,#4f9f4a,#cdd47e,#d4a84b)}}
.row{{display:grid;grid-template-columns:repeat(5,1fr);gap:12px}}
@media(max-width:1100px){{.row{{grid-template-columns:repeat(auto-fill,minmax(240px,1fr))}}}}
.col{{background:#23262a;border:1px solid #363b43;border-radius:10px;overflow:hidden}}
.col.recommended{{border-color:#4f9f4a;box-shadow:0 0 0 1px #4f9f4a}}
.hd{{padding:10px 13px 8px}}.hd b{{font-size:1rem}}.amp{{float:right;font-family:monospace;color:#8b93a0;font-size:.8rem}}
.sub{{color:#7f8895;font-size:.72rem;margin-top:2px}}
.iw img{{width:100%;display:block}}.iw{{background:#12303f;min-height:120px}}
.pending{{color:#8b93a0;text-align:center;padding:80px 10px;font-size:.85rem}}
.mt{{padding:11px 13px 14px}}
.pill{{display:inline-block;font-size:.7rem;font-weight:700;padding:3px 9px;border-radius:12px;margin-bottom:8px}}
.pill.g{{background:rgba(79,159,74,.9);color:#fff}}.pill.a{{background:rgba(212,168,75,.9);color:#191b1d}}
table.st{{width:100%;border-collapse:collapse;font-size:.76rem}}
table.st td{{padding:3px 0;color:#aeb6c0;border-bottom:1px solid #2c3036}}
table.st td:last-child{{text-align:right;color:#e2e6ec}}
.pos{{color:#7dc46a!important}}.fam{{color:#8b93a0;font-size:.68rem}}
.recbadge{{background:#4f9f4a;color:#fff;font-size:.62rem;font-weight:700;padding:2px 7px;border-radius:10px;margin-left:4px;vertical-align:middle}}
.note{{margin-top:18px;padding:12px 14px;background:#23262a;border:1px solid #363b43;border-left:3px solid #a9b25a;border-radius:6px;font-size:.8rem;color:#c3cad3;max-width:940px}}
</style>
<h1>Islands — a scale of options (all on top of 1707)</h1>
<div class="s">Same locked climate + mainlands in every column; only the deep-ocean island amplitude changes. Left = safest/fewest, right = most islands.</div>
<div class="axis"><span>fewer islands · zero cost</span><div class="bar"></div><span>more islands · costs a biome</span></div>
<div class="row">{''.join(card(c) for c in cols)}</div>
<div class="note"><b>Reading it:</b> "biome-carrying" = islands with a real interior biome vs. bare sand. "mainland biome drift" is how many of ~158k mainland cells changed — coastlines never move (they're gated off). The only real cost as you push right is a squeezed-out thin biome (<code>tundra_river</code> at 2.6×). A middle setting is the sweet spot if it holds 109.</div>'''

out = os.path.join(FIN, "island-scale.html")
open(out, "w").write(html)
print("wrote", out)
for c in cols:
    m = c["m"]
    if m: print(f"  {c['name']:12} islands={m['islands']} biome={m['biomed']} cov={m['cov']} "
                f"{'newland='+str(m.get('new_land','-')) if 'new_land' in m else ''}")
    else: print(f"  {c['name']:12} (pending)")
