#!/usr/bin/env python3
"""Structural gate for the newhaven-trees DT treepack.

Validates what CI can check without a Minecraft server: every JSON parses, every
species points at a resolvable family + leaves, every JoCode decodes cleanly, and
every custom family names a plausible primitive_log block. It also measures each
JoCode shape (jocode.py) against the limits Dynamic Trees enforces silently: a size
worldgen can ask for but the species has no code for, a branch path longer than the
family's signal depth, a tree taller than its leaf map, a branch tip outside the leaf
map. Each of those leaves a gap, a bare root, or a tree that destroys itself. Every
block a player can look at with Jade has a plain English name (trunks, stripped trunks,
leaves, saplings, seeds, species, and stock Dynamic Trees' leaves and rooty soil), and
every custom family has the loot tables its trunks drop from. In-game canopy/density
is a separate maintainer feel-pass and is out of scope here.

Run from the treepack root:  python3 verify.py [treepack src dir] [--shapes]
Exit 0 = all checks pass; non-zero when any check fails. --shapes prints the
measured size of every species. With no src dir the committed jar must hold exactly src/.
"""
import json, sys, os
from statistics import median

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import jocode
from stock_dt import names as stock_names
STOCK_NAMED = sorted(stock_names())

ARGS = [a for a in sys.argv[1:] if not a.startswith("--")]
SRC = os.path.abspath(ARGS[0]) if ARGS else os.path.join(os.path.dirname(os.path.abspath(__file__)), "src")
ROOT = os.path.join(SRC, "trees", "newhaven")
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

# 5. names: Jade titles a trunk with the family's branch block and adds a "Species:" line
#    (key species.<namespace>.<id>); without an entry the player sees the raw key.
lang = {}
assets = os.path.join(SRC, "assets")
for ns in sorted(os.listdir(assets)) if os.path.isdir(assets) else []:
    path = os.path.join(assets, ns, "lang", "en_us.json")
    if os.path.isfile(path): lang.update(load_json(path) or {})
for sp in sorted(species_ids):
    d = load_json(os.path.join(ROOT, "species", f"{sp}.json")) or {}
    wanted = [f"species.newhaven.{sp}"]
    if d.get("generate_seed"): wanted.append(f"item.dynamictrees.{sp}_seed")
    if d.get("generate_sapling", True): wanted.append(f"block.dynamictrees.{sp}_sapling")
    for key in wanted:
        if not lang.get(key): fail(f"species/{sp}: no English name for {key}")
    if d.get("generate_sapling", True) and not os.path.isfile(os.path.join(SRC, "assets", "dynamictrees", "blockstates", f"{sp}_sapling.json")):
        fail(f"species/{sp}: no blockstates/{sp}_sapling.json (its sapling would render as the missing-texture cube)")
for fam in sorted(family_ids):
    for key in (f"block.dynamictrees.{fam}_branch", f"block.dynamictrees.stripped_{fam}_branch"):
        if not lang.get(key): fail(f"families/{fam}: no English name for {key}")
for lp in sorted(ids("leaves_properties")):
    if not lang.get(f"block.dynamictrees.{lp}_leaves"):
        fail(f"leaves_properties/{lp}: no English name for block.dynamictrees.{lp}_leaves")
# every leaf type is tagged #dynamictrees:leaves (stock tags only its own), so commands can tell leaves from ground
tag = load_json(os.path.join(SRC, "data", "dynamictrees", "tags", "block", "leaves.json")) or {}
for lp in sorted(ids("leaves_properties")):
    if f"dynamictrees:{lp}_leaves" not in tag.get("values", []):
        fail(f"leaves_properties/{lp}: dynamictrees:{lp}_leaves is not in data/dynamictrees/tags/block/leaves.json")
# stock Dynamic Trees ships no names for its leaves, stripped trunks or rooty soil; this pack supplies them
for key in STOCK_NAMED:
    if not lang.get(key): fail(f"stock: no English name for {key}")
# a name is what a player reads: no internal key, underscore or version digit in it
for key, value in sorted(lang.items()):
    if key.startswith(("block.dynamictrees.", "item.dynamictrees.", "species.newhaven.")) and (
            "nh_" in value or "_" in value or any(ch.isdigit() for ch in value)):
        fail(f"lang: {key} reads {value!r}, not a plain name")

# 6. drops: a felled trunk drops what its family's loot table says and nothing else, so a
#    family without one drops no logs. Dynamic Trees looks the table up in the family's own
#    namespace; the stripped trunk block has its own. Each must drop the log the family is
#    built from, which is also the log Jade shows as the drop.
def loot_items(table):
    return [e.get("name") for pool in table.get("pools", []) for e in pool.get("entries", [])]

for fam in sorted(family_ids):
    d = load_json(os.path.join(ROOT, "families", f"{fam}.json")) or {}
    for name, field in ((fam, "primitive_log"), (f"stripped_{fam}", "primitive_stripped_log")):
        path = os.path.join(SRC, "data", "newhaven", "loot_table", "trees", "branches", f"{name}.json")
        if not os.path.isfile(path):
            fail(f"families/{fam}: no loot table {os.path.relpath(path, SRC)} (trunk would drop nothing)"); continue
        if d.get(field) not in loot_items(load_json(path) or {}):
            fail(f"families/{fam}: {os.path.relpath(path, SRC)} does not drop the family's {field} {d.get(field)}")

# 7. the committed jar is what ships to the server and to clients; it must hold exactly src/.
#    A stale jar is how names and drops end up different from what the source says.
JAR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "build", "libs", "newhaven-trees-1.0.0.jar")
if not ARGS:
    import zipfile
    if not os.path.isfile(JAR):
        fail(f"{JAR}: missing (rebuild it from src/, see README)")
    else:
        with zipfile.ZipFile(JAR) as z:
            packed = {n: z.read(n) for n in z.namelist() if not n.endswith("/") and n != "META-INF/MANIFEST.MF"}
        on_disk = {}
        for folder, _, names in os.walk(SRC):
            for name in names:
                path = os.path.join(folder, name)
                with open(path, "rb") as f: on_disk[os.path.relpath(path, SRC).replace(os.sep, "/")] = f.read()
        for name in sorted(set(packed) | set(on_disk)):
            if packed.get(name) != on_disk.get(name):
                fail(f"jar is stale: {name} " + ("differs from src" if name in packed and name in on_disk else
                                               "is only in src" if name in on_disk else "is only in the jar"))

for w in warnings: print("  note:", w)
if errors:
    print(f"verify: FAIL ({len(errors)} problems)")
    for e in errors: print("  -", e)
    sys.exit(1)
print(f"verify: OK — {len(species_ids)} species, {len(family_ids)} custom families, all JSON, JoCodes and shapes valid")
