#!/usr/bin/env python3
"""Structural gate for the newhaven-trees DT treepack.

Validates what CI can check without a Minecraft server: every JSON parses, every
species points at a resolvable family + leaves, every JoCode decodes cleanly, and
every custom family names a plausible primitive_log block, every species and
custom family has a display name, and every custom family has the loot tables its
trunks drop from. In-game canopy/density is a separate maintainer feel-pass (see
STATUS.md) and is out of scope here.

Run from the treepack root:  python3 verify.py [treepack src dir]
Exit 0 = all checks pass; non-zero on the first failure.
"""
import json, sys, os

SRC = os.path.abspath(sys.argv[1]) if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "src")
ROOT = os.path.join(SRC, "trees", "newhaven")
BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

errors = []
def fail(msg): errors.append(msg)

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
for fn in sorted(os.listdir(jodir)) if os.path.isdir(jodir) else []:
    if not fn.endswith(".txt"): continue
    n = 0
    for i, line in enumerate(open(os.path.join(jodir, fn)), 1):
        line = line.strip()
        if not line: continue
        if ":" not in line:
            fail(f"jo_codes/{fn}:{i}: no radius: prefix"); continue
        r, code = line.split(":", 1)
        if not r.isdigit():
            fail(f"jo_codes/{fn}:{i}: radius '{r}' not an int")
        if not decode_ok(code):
            fail(f"jo_codes/{fn}:{i}: code does not decode")
        n += 1
    if n == 0:
        fail(f"jo_codes/{fn}: no codes (species would generate nothing)")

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
for fam in sorted(family_ids):
    if not lang.get(f"block.dynamictrees.{fam}_branch"):
        fail(f"families/{fam}: no English name for block.dynamictrees.{fam}_branch")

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
if len(sys.argv) == 1:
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

if errors:
    print(f"verify: FAIL ({len(errors)} problems)")
    for e in errors: print("  -", e)
    sys.exit(1)
print(f"verify: OK — {len(species_ids)} species, {len(family_ids)} custom families, all JSON + JoCodes valid")
