#!/usr/bin/env python3
"""Structural gate for the newhaven-trees DT treepack.

Validates what CI can check without a Minecraft server: every JSON parses, every
species points at a resolvable family + leaves, every JoCode decodes cleanly, and
every custom family names a plausible primitive_log block. It also measures each
JoCode shape (jocode.py) against the limits Dynamic Trees enforces silently: a size
worldgen can ask for but the species has no code for, a branch path longer than the
family's signal depth, a tree taller than its leaf map, a branch tip outside the leaf
map. Each of those leaves a gap, a bare root, or a tree that destroys itself. In-game
canopy/density is a separate maintainer feel-pass and is out of scope here.

Run from the treepack root:  python3 verify.py [--shapes]
Exit 0 = all checks pass; non-zero when any check fails. --shapes prints the
measured size of every species.
"""
import json, sys, os
from statistics import median

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import jocode

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "src", "trees", "newhaven")
BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

# Dynamic Trees 1.7.2 defaults and the stock values a treepack can inherit
RADII = range(2, 9)                    # disc sizes worldgen rolls; a code is picked by exact match
DEFAULT_SIGNAL_DEPTH = 32              # family max_signal_depth
STOCK_SIGNAL_DEPTH = {"dynamictrees:jungle": 64}
STOCK_MAX_RADIUS = {"dynamictrees:spruce": 24, "dynamictrees:jungle": 24, "dynamictrees:dark_oak": 24}
DEFAULT_LEAF_MAP_HEIGHT = 32           # species world_gen_leaf_map_height
LEAF_ABOVE_TIP = 2                     # how far a leaf cluster rises above the branch end
LEAF_SIDE = 2                          # and how far it spreads sideways

errors, warnings = [], []
def fail(msg): errors.append(msg)
def warn(msg): warnings.append(msg)
species_data, family_data = {}, {}

def load_json(path):
    try:
        with open(path) as f: return json.load(f)
    except Exception as e:
        fail(f"{path}: invalid JSON — {e}"); return None

def ids(kind):
    d = os.path.join(ROOT, kind)
    return {f[:-5] for f in os.listdir(d)} if os.path.isdir(d) else set()

species_ids = ids("species")
family_ids  = ids("families")

# 1. species: valid JSON, family resolves, leaves + jocode file present
for sp in sorted(species_ids):
    d = load_json(os.path.join(ROOT, "species", f"{sp}.json"))
    if d is None: continue
    species_data[sp] = d
    fam = d.get("family", "")
    if fam.startswith("newhaven:"):
        if fam.split(":", 1)[1] not in family_ids:
            fail(f"species/{sp}: family {fam} has no families/*.json")
    elif not fam.startswith("dynamictrees:"):
        fail(f"species/{sp}: family '{fam}' is neither newhaven: nor dynamictrees:")
    if not d.get("leaves_properties"):
        fail(f"species/{sp}: missing leaves_properties")
    if not os.path.isfile(os.path.join(ROOT, "jo_codes", f"{sp}.txt")):
        fail(f"species/{sp}: no jo_codes/{sp}.txt (would generate nothing in worldgen)")

# 2. families: valid JSON, primitive_log looks like a block id
for fam in sorted(family_ids):
    d = load_json(os.path.join(ROOT, "families", f"{fam}.json"))
    if d is None: continue
    family_data[fam] = d
    log = d.get("primitive_log", "")
    if ":" not in log:
        fail(f"families/{fam}: primitive_log '{log}' is not a namespaced block id")

# 3. jo_codes: every line is radius:code and decodes without error
def decode_ok(code):
    instr = []
    for ch in code:
        if ch not in BASE64: return False
        i = BASE64.index(ch); instr += [i >> 3, i & 7]
    # walk it: forks must balance, no crash
    def fork(cp, depth):
        while cp < len(instr):
            c = instr[cp]
            if c == 6: cp = fork(cp + 1, depth + 1)
            elif c == 7: return cp + 1
            else: cp += 1
        return cp
    fork(0, 0)
    return True

jodir = os.path.join(ROOT, "jo_codes")
codes = {}                              # species -> [(radius, code)]
for fn in sorted(os.listdir(jodir)) if os.path.isdir(jodir) else []:
    if not fn.endswith(".txt"): continue
    n = 0
    for i, line in enumerate(open(os.path.join(jodir, fn)), 1):
        line = line.strip()
        if not line: continue
        if ":" not in line:
            fail(f"jo_codes/{fn}:{i}: no radius: prefix"); continue
        r, code = line.split(":", 1)
        if r.startswith("*") and r[1:].isdigit():      # a roots code (mangrove prop roots); Dynamic Trees reads it apart
            n += 1; continue
        if not r.isdigit():
            fail(f"jo_codes/{fn}:{i}: radius '{r}' not an int")
        if not decode_ok(code):
            fail(f"jo_codes/{fn}:{i}: code does not decode")
        elif r.isdigit():
            codes.setdefault(fn[:-4], []).append((int(r), code))
        n += 1
    if n == 0:
        fail(f"jo_codes/{fn}: no codes (species would generate nothing)")

# 3b. shapes: the limits Dynamic Trees applies without saying so
def family_limits(fam):
    if fam.startswith("newhaven:"):
        f = family_data.get(fam.split(":", 1)[1], {})
        return f.get("max_signal_depth", DEFAULT_SIGNAL_DEPTH), f.get("max_branch_radius", 8)
    return STOCK_SIGNAL_DEPTH.get(fam, DEFAULT_SIGNAL_DEPTH), STOCK_MAX_RADIUS.get(fam, 8)

# the size checks matter for what worldgen plants: species the world_gen table names (a *_legacy species only
# resolves old trees and never generates)
planted = set()
for e in load_json(os.path.join(ROOT, "world_gen", "default.json")) or []:
    sp = (e.get("apply") or {}).get("species")
    for sid in ([sp] if isinstance(sp, str) else list(((sp or {}).get("random") or {}).keys())):
        if sid.startswith("newhaven:"): planted.add(sid.split(":", 1)[1])

shape_rows = []
for sp, d in sorted(species_data.items()):
    lines = codes.get(sp, [])
    if not lines or sp not in planted: continue
    depth, fam_radius = family_limits(d.get("family", ""))
    max_radius = min(d.get("max_branch_radius", 8), fam_radius)
    leaf_h = d.get("world_gen_leaf_map_height", DEFAULT_LEAF_MAP_HEIGHT)
    missing = [r for r in RADII if not any(lr == r for lr, _ in lines)]
    if missing:
        fail(f"jo_codes/{sp}.txt: no code for size {', '.join(map(str, missing))}; worldgen plants nothing wherever it asks for one of those")
    ms = [(r, jocode.measure(c, d.get("tapering", 0.3), max_radius)) for r, c in lines]
    too_long = [m["path"] for _, m in ms if m["path"] > depth]
    if too_long:
        fail(f"jo_codes/{sp}.txt: {len(too_long)} of {len(ms)} codes have a branch path over the family's signal depth of {depth} "
             f"(longest {max(too_long)}); Dynamic Trees destroys those trees as non-viable. Set max_signal_depth on the family.")
    too_tall = [m["height"] for _, m in ms if m["height"] + LEAF_ABOVE_TIP > leaf_h]
    if too_tall:
        fail(f"jo_codes/{sp}.txt: {len(too_tall)} of {len(ms)} codes are too tall for the leaf map of {leaf_h} (tallest {max(too_tall)}); "
             f"the top leaves are dropped and the top rots. Set world_gen_leaf_map_height on the species.")
    outside = [(r, m["reach"]) for r, m in ms if m["reach"] > r + LEAF_SIDE]
    if outside:
        fail(f"jo_codes/{sp}.txt: {len(outside)} of {len(ms)} codes have a branch end outside the leaf map "
             f"(for example size {outside[0][0]} reaching {outside[0][1]} blocks); that end gets no leaves and rots.")
    clipped = [1 for r, m in ms if r < m["reach"] <= r + LEAF_SIDE]
    if clipped:
        warn(f"jo_codes/{sp}.txt: {len(clipped)} of {len(ms)} codes reach past their size, so the outer leaves are clipped")
    big = [m for r, m in ms if r == max(lr for lr, _ in lines)]
    shape_rows.append((sp, len(ms), median(m["height"] for m in big), max(m["height"] for _, m in ms),
                       2 * median(m["reach"] for m in big) + 1 + 2 * LEAF_SIDE, median(m["base_radius"] for m in big) / 8,
                       median(m["tips"] for m in big)))

if "--shapes" in sys.argv:
    print("%-16s %5s %12s %8s %11s %12s %5s" % ("species", "codes", "height (big)", "tallest", "canopy wide", "trunk blocks", "tips"))
    for row in shape_rows:
        print("%-16s %5d %12g %8d %11g %12.3g %5g" % row)

# 4. world_gen files parse (feature_cancellers.json retired 2026-08-07 — the
#    zz_newhaven_dt_trees datapack now strips SL trees; DT cancellers didn't work
#    against SL's random_selector foliage groups).
load_json(os.path.join(ROOT, "world_gen", "default.json"))

for w in warnings: print("  note:", w)
if errors:
    print(f"verify: FAIL ({len(errors)} problems)")
    for e in errors: print("  -", e)
    sys.exit(1)
print(f"verify: OK — {len(species_ids)} species, {len(family_ids)} custom families, all JSON, JoCodes and shapes valid")
