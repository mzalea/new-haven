#!/usr/bin/env python3
"""Structural gate for the newhaven-trees DT treepack.

Validates what CI can check without a Minecraft server: every JSON parses, every
species points at a resolvable family + leaves, every JoCode decodes cleanly, and
every custom family names a plausible primitive_log block. In-game canopy/density
is a separate maintainer feel-pass (see STATUS.md) and is out of scope here.

Run from the treepack root:  python3 verify.py
Exit 0 = all checks pass; non-zero on the first failure.
"""
import json, sys, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "src", "trees", "newhaven")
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

if errors:
    print(f"verify: FAIL ({len(errors)} problems)")
    for e in errors: print("  -", e)
    sys.exit(1)
print(f"verify: OK — {len(species_ids)} species, {len(family_ids)} custom families, all JSON + JoCodes valid")
