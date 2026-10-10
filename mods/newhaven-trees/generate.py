#!/usr/bin/env python3
"""Generate the newhaven-trees DT layer + the SL-tree-strip override datapack.

Goal (maintainer 2026-08-07): EVERY Still Life tree becomes a Dynamic Tree so it
fells as one unit and drops the right log. Shrubs/bushes stay vanilla. The one
exotic DT genuinely can't reproduce (coast_redwood) is unreferenced by any biome
in this SL version, so it never generates anyway — no special-casing needed.

Two outputs, both deterministic from the vendored SL zip + the DT jar:

  1. mods/newhaven-trees/src/trees/newhaven/{families,species,jo_codes,world_gen}
     - custom families for SL's stripped/plain logs DT core doesn't ship
     - one DT species per SL tree that needs a custom family; the rest map
       straight to existing dynamictrees:* species (right wood, real jocodes)
     - world_gen/default.json: per-biome DT species distribution mirroring SL's
       actual per-group tree composition
     - jo_codes copied from DT core (wood-agnostic shape strings)

  2. pack/datapacks/zz_newhaven_dt_trees/  (loads after still_life)
     - strips SL's own tree features so DT owns them. Mixed groups (trees+bushes)
       are rewritten to keep only the bush/ground features; pure-tree groups get
       count:0. Shrub-only groups are left untouched so shrubs stay vanilla.

NOTE: custom family/species names live in the newhaven namespace and DT registers
a "<family>_branch" block per family — names must not collide with other mods'
families (hence the nh_ prefix). preferred_climate is a DT enum: only arid, cold,
temperate, tropical are valid. If you RENAME a family/species, delete the old
files by hand (this script is additive over the committed 5-species base).

Run:  python3 generate.py           (from mods/newhaven-trees/)
"""
import zipfile, json, os, re, sys, glob

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", ".."))
SL_ZIP = os.path.join(REPO, "pack/worldgen/still_life 0.1.1 25.07.2025.zip")
# DT jar is gitignored runtime; look in this checkout then the main working tree.
_dt = (glob.glob(os.path.join(REPO, "server/data/mods/dynamictrees-neoforge-*.jar"))
       or glob.glob(os.path.expanduser("~/projects/new-haven/server/data/mods/dynamictrees-neoforge-*.jar")))
if not _dt:
    sys.exit("DT jar not found (server/data/mods/dynamictrees-neoforge-*.jar)")
DT_JAR = _dt[0]
OUT = os.path.join(HERE, "src/trees/newhaven")
DP = os.path.join(REPO, "pack/datapacks/zz_newhaven_dt_trees")

sl = zipfile.ZipFile(SL_ZIP)
dt = zipfile.ZipFile(DT_JAR)

def sl_json(p):
    try: return json.loads(sl.read(p))
    except KeyError: return None

# ---------------------------------------------------------------- manifest ----
# SL tree basename  ->  DT species that replaces it.
# "dynamictrees:X" = reuse DT core (no new files). "newhaven:X" = custom below.
TREE_MAP = {
    # broadleaf on vanilla oak log -> DT oak
    "oak":"dynamictrees:oak", "oak_large":"dynamictrees:oak",
    "oak_ancient":"dynamictrees:oak", "oak_old":"dynamictrees:oak",
    "oak_old_large":"dynamictrees:oak", "mopane":"dynamictrees:oak",
    "teak":"dynamictrees:oak",
    # birch log -> DT birch
    "birch":"dynamictrees:birch", "birch_large":"dynamictrees:birch",
    "birch_dead":"dynamictrees:birch",
    # spruce log conifers -> DT spruce
    "spruce":"dynamictrees:spruce", "spruce_large":"dynamictrees:spruce",
    "spruce_small":"dynamictrees:spruce",
    "douglas_fir":"dynamictrees:spruce", "douglas_fir_large":"dynamictrees:spruce",
    # dark_oak log -> DT dark_oak
    "willow":"dynamictrees:dark_oak", "willow_dead":"dynamictrees:dark_oak",
    # acacia / jungle logs -> DT acacia / jungle
    "acacia":"dynamictrees:acacia", "acacia_large":"dynamictrees:acacia",
    "mahogany":"dynamictrees:jungle", "mahogany_large":"dynamictrees:jungle",
    "kapok":"dynamictrees:jungle", "kapok_small":"dynamictrees:jungle",
    "red_mangrove":"dynamictrees:mangrove",
    # existing newhaven species (kept)
    "cypress":"newhaven:cypress",
    "pine":"newhaven:pine",
    "larch":"newhaven:larch",
    "cedar":"newhaven:cedar",
    "olive":"newhaven:olive", "olive_large":"newhaven:olive",
    # new custom-family newhaven species (stripped / plain-bark logs)
    "beech":"newhaven:beech", "beech_large":"newhaven:beech", "dead_tree":"newhaven:beech",
    "fir":"newhaven:fir",
    "linden":"newhaven:linden",
    "white_mangrove":"newhaven:white_mangrove",
    "black_pine":"newhaven:black_pine",
    "marula":"newhaven:marula", "marula_old":"newhaven:marula",
    "baobab":"newhaven:baobab", "baobab_large":"newhaven:baobab",
    "palm":"newhaven:palm",
}
# palm is split into palm_trunk/palm_crown in SL; both fold to newhaven:palm.
TREE_MAP["palm_trunk"]="newhaven:palm"; TREE_MAP["palm_crown"]=None  # crown handled by trunk

def map_tree(base):
    """Resolve an SL tree/placed-feature basename to a DT species, tolerating
    placement-variant suffixes (_sparse/_noise) and size suffixes."""
    if base in TREE_MAP:
        return TREE_MAP[base]
    for suf in ("_sparse", "_noise", "_common", "_additional"):
        if base.endswith(suf):
            return map_tree(base[:-len(suf)])
    for suf in ("_large", "_small", "_old", "_dead", "_ancient"):
        if base.endswith(suf) and base[:-len(suf)] in TREE_MAP:
            return TREE_MAP[base[:-len(suf)]]
    return None

# NEW families: name -> (primitive_log, stripped_log, common_leaves, common_species)
# common_species MUST be a real species that uses this family (DT errors otherwise).
NEW_FAMILIES = {
    "nh_beech": ("minecraft:stripped_dark_oak_log","minecraft:stripped_dark_oak_log","dynamictrees:dark_oak","newhaven:beech"),
    "nh_linden":     ("minecraft:stripped_oak_log","minecraft:stripped_oak_log","dynamictrees:oak","newhaven:linden"),
    "nh_baobab":     ("minecraft:stripped_jungle_log","minecraft:stripped_jungle_log","dynamictrees:jungle","newhaven:baobab"),
    "nh_blackpine":  ("minecraft:spruce_log","minecraft:stripped_spruce_log","dynamictrees:spruce","newhaven:black_pine"),
}
# Existing families already present (do not regenerate): cypress, pine, olive (stripped_spruce/acacia_wood).

# Broadleaf / fruiting newhaven species that carry a DT bee_nest genFeature, so bees
# generate on the REAL Dynamic Trees (not a bolted-on vanilla oak). Chosen to be
# thematically right (broadleaf/flowering, not conifers) and to cover the warm-
# temperate + tropical SL forest biomes in zz_newhaven_mob_biomes' has_bee_nests set.
# olive is a hand-authored base species (edited directly, not regenerated here).
# DT core oak/birch/mangrove already ship bee_nest, so temperate forests get bees
# from those too. The genFeature only fires where a #dynamictrees:is_bee_nest_* biome
# tag matches — zz_newhaven_mob_biomes adds the SL target biomes to those tags.
BEE_NEST_SPECIES = {"beech", "linden", "marula", "baobab"}

# NEW species: name -> dict(family, leaves, jocode_src, climate, tolerance, tapering,
#              signal, up_prob, low_branch, growth, conifer(bool), note)
NEW_SPECIES = {
 "beech": dict(family="newhaven:nh_beech", leaves="dynamictrees:dark_oak", jocode="oak",
    climate="temperate", tol=0.6, taper=0.3, sig=13.0, up=1, low=3, growth=0.8, conifer=False,
    note="SL beech — big broadleaf on stripped_dark_oak_log"),
 "fir": dict(family="dynamictrees:spruce", leaves="dynamictrees:spruce", jocode="mega_spruce",
    climate="cold", tol=0.6, taper=0.25, sig=20.0, up=5, low=2, growth=0.85, conifer=True,
    note="SL fir — 2x2 conifer; DT spruce family (was nh_beech/stripped_dark_oak)"),
 "linden": dict(family="newhaven:nh_linden", leaves="dynamictrees:birch", jocode="oak",
    climate="temperate", tol=0.6, taper=0.3, sig=12.0, up=1, low=3, growth=0.8, conifer=False,
    note="SL linden — broadleaf on stripped_oak_log"),
 "white_mangrove": dict(family="dynamictrees:mangrove", leaves="dynamictrees:mangrove", jocode="oak",
    climate="tropical", tol=0.6, taper=0.3, sig=10.0, up=2, low=1, growth=0.8, conifer=False,
    note="SL white_mangrove — coastal; DT mangrove family (was cypress/stripped_spruce)"),
 "black_pine": dict(family="newhaven:nh_blackpine", leaves="dynamictrees:spruce", jocode="mega_spruce",
    climate="temperate", tol=0.7, taper=0.25, sig=20.0, up=5, low=6, growth=0.85, conifer=True,
    note="SL black_pine — 2x2 conifer; nh_blackpine now spruce_log (was mangrove_log)"),
 "marula": dict(family="dynamictrees:acacia", leaves="dynamictrees:acacia", jocode="acacia",
    climate="arid", tol=0.6, taper=0.35, sig=10.0, up=1, low=3, growth=0.7, conifer=False,
    soils=["dirt_like","sand_like"],
    note="SL marula — savanna spreading crown; DT acacia family (was nh_blackpine/mangrove_log)"),
 "baobab": dict(family="newhaven:nh_baobab", leaves="dynamictrees:jungle", jocode="mega_jungle",
    climate="arid", tol=0.5, taper=0.5, sig=16.0, up=2, low=4, growth=0.7, conifer=False,
    soils=["dirt_like","sand_like"],
    note="SL baobab — huge on stripped_jungle_log (approximation)"),
 "palm": dict(family="dynamictrees:jungle", leaves="dynamictrees:jungle", jocode="jungle",
    climate="tropical", tol=0.5, taper=0.2, sig=14.0, up=6, low=5, growth=0.8, conifer=False,
    soils=["dirt_like","sand_like"],
    note="SL palm — tall tropical; DT jungle family (was cypress/stripped_spruce)"),
}

# ------------------------------------------------- group tree extraction ----
GROUP_DIR = "data/still_life/worldgen/configured_feature/cf_foliage/groups/"

def group_trees(group_name):
    """Return list of (sl_tree_basename, chance) for a group's tree entries."""
    d = sl_json(GROUP_DIR + group_name + ".json")
    if d is None: return []
    out = []
    cfg = d.get("config", {})
    feats = list(cfg.get("features", []))
    default = cfg.get("default")
    entries = [(f.get("chance", 1.0), f.get("feature")) if isinstance(f, dict) else (1.0, f) for f in feats]
    if default is not None:
        # In an SL random_selector the `default` is the low-frequency filler that
        # only places when no weighted entry rolls — weight it as a minor residual,
        # not 1.0 (which would make e.g. spruce_sparse dominate every biome).
        entries.append((0.2, default))
    for chance, ref in entries:
        if not isinstance(ref, str):
            continue
        m = re.search(r"/trees/(?:multi_part/)?([a-z_0-9/]+)$", ref)
        if not m:
            continue
        base = m.group(1).split("/")[-1]      # 'old/beech' -> 'beech'
        if "coast_redwood" in base:
            continue                            # unused orphan; skip
        out.append((base, chance))
    return out

# all groups, split into tree-bearing vs shrub-only
all_groups = sorted(n[len(GROUP_DIR):-5] for n in sl.namelist()
                    if n.startswith(GROUP_DIR) and n.endswith(".json"))
tree_groups = {g for g in all_groups if group_trees(g)}

# biome -> its tree-bearing groups (from biome feature refs)
BIOME_DIR = "data/still_life/worldgen/biome/"
biome_groups = {}
for n in sl.namelist():
    if not (n.startswith(BIOME_DIR) and n.endswith(".json")):
        continue
    name = n[len(BIOME_DIR):-5]
    blob = sl.read(n).decode()
    refs = sorted(set(re.findall(r"pf_foliage/groups/([a-z_0-9]+)", blob)))
    tgs = [g for g in refs if g in tree_groups]
    if tgs:
        biome_groups["still_life:" + name] = tgs

# ------------------------------------------------------------- emit files ----
def w(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")

def emit_families():
    for name, (log, stripped, leaves, common_species) in NEW_FAMILIES.items():
        w(os.path.join(OUT, "families", name + ".json"), {
            "_comment": f"Custom family so trunk/branch block is {log} (Still Life's wood).",
            "common_leaves": leaves,
            "common_species": common_species,
            "primitive_log": log,
            "primitive_stripped_log": stripped,
            "max_branch_radius": 8,
        })

def emit_species():
    for name, s in NEW_SPECIES.items():
        obj = {
            "_target": s["note"],
            "family": s["family"],
            "leaves_properties": s["leaves"],
            "tapering": s["taper"],
            "signal_energy": s["sig"],
            "up_probability": s["up"],
            "lowest_branch_height": s["low"],
            "growth_rate": s["growth"],
            "preferred_climate": s["climate"],
            "climate_tolerance": s["tol"],
            "acceptable_soils": s.get("soils", ["dirt_like"]),
            "world_gen_acceptable_soils": s.get("soils", ["dirt_like"]),
            "generate_seed": True,
        }
        feats = []
        if s["conifer"]:
            obj["growth_logic_kit"] = "dynamictrees:conifer"
            feats.append("dynamictrees:conifer_topper")
        if name in BEE_NEST_SPECIES:
            feats.append("bee_nest")
        if feats:
            obj["features"] = feats
        # order family/leaves first like existing files
        ordered = {"_target": obj.pop("_target"), "family": obj.pop("family"),
                   "leaves_properties": obj.pop("leaves_properties")}
        if "growth_logic_kit" in obj: ordered["growth_logic_kit"] = obj.pop("growth_logic_kit")
        ordered.update(obj)
        w(os.path.join(OUT, "species", name + ".json"), ordered)

def emit_jocodes():
    for name, s in NEW_SPECIES.items():
        src = dt.read(f"trees/dynamictrees/jo_codes/{s['jocode']}.txt").decode()
        with open(os.path.join(OUT, "jo_codes", name + ".txt"), "w") as f:
            f.write(src if src.endswith("\n") else src + "\n")

def emit_world_gen():
    """Per-biome DT species distribution from SL's own group composition."""
    # DT applies the FIRST matching entry, so specific biomes must precede the
    # tag catch-alls — otherwise tree-bearing beaches (tropical/savanna) would be
    # caught by is_beach->null AND have their SL palms stripped, leaving them bare.
    entries = []
    for biome in sorted(biome_groups):
        weights = {}
        sparse = True
        for g in biome_groups[biome]:
            # forests/woods = dense canopy; steppe/sparse/shrub/highlands = sparse
            if re.search(r"(woods|forest|rainforest|taiga|acacia_forest)", g) and "sparse" not in g:
                sparse = False
            for base, chance in group_trees(g):
                sp = map_tree(base)
                if not sp:
                    continue
                weights[sp] = weights.get(sp, 0.0) + chance
        if not weights:
            continue
        # scale to small ints for the random selector
        mx = max(weights.values())
        rand = {sp: max(1, round(w_ / mx * 6)) for sp, w_ in sorted(weights.items())}
        if len(rand) == 1:
            species = next(iter(rand))
        else:
            species = {"random": rand}
        apply = {"species": species,
                 "density": "noise()" if not sparse else "noise() * 0.5",
                 "chance": 1.0 if not sparse else 0.6}
        if not sparse:
            apply["forestness"] = 1.0
        entries.append({"_comment": f"{biome} from groups {biome_groups[biome]}",
                        "select": biome, "apply": apply})
    # oceans/rivers/beaches with no mapped trees: no DT trees (after specific biomes)
    entries.append({
        "_comment": "SL rivers/oceans/treeless beaches — no DT trees.",
        "select": {"name": "still_life:.*", "tags_or":
                   ["#minecraft:is_river", "#minecraft:is_ocean", "#minecraft:is_beach"]},
        "apply": {"species": "null", "density": "noise()", "chance": 1.0},
    })
    # everything else SL overworld: no DT trees
    entries.append({
        "_comment": "All remaining SL overworld biomes — no DT trees (deserts, tundra, wetlands, pure shrub).",
        "select": {"name": "still_life:.*", "tag": "#minecraft:is_overworld"},
        "apply": {"species": "null", "density": "noise()", "chance": 1.0},
    })
    w(os.path.join(OUT, "world_gen", "default.json"), entries)

def emit_override_datapack():
    # fully regenerate (the whole datapack is generated — wipe stale files first)
    import shutil
    if os.path.isdir(DP):
        shutil.rmtree(DP)
    # pack.mcmeta
    os.makedirs(DP, exist_ok=True)
    with open(os.path.join(DP, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"pack_format": 48,
            "description": "New Haven — strip Still Life trees so Dynamic Trees owns them (shrubs stay)."}},
            f, indent=2); f.write("\n")
    # For each tree-bearing group, remove ONLY the tree entries and keep bushes/
    # ground foliage. Two cases:
    #   - mixed group (has non-tree entries): override the CONFIGURED random_selector
    #     to keep only the bush/ground features (trees dropped); placement untouched
    #     so shrubs still generate at their original density.
    #   - pure-tree group (no bushes): override the PLACED feature to count:0.
    def is_tree_ref(ref):
        if not isinstance(ref, str): return False
        m = re.search(r"/trees/(?:multi_part/)?([a-z_0-9/]+)$", ref)
        if not m: return False
        return "coast_redwood" not in m.group(1)   # redwood orphan: leave as-is
    # In an SL random_selector the `default` is placed whenever no weighted feature
    # rolls, so it dominates the group's output. Split on it:
    #   - default is a TREE  -> tree-dominated group: setting it bush-only would turn
    #     EVERY tree spot into a bush (massive shrub inflation), so count:0 the whole
    #     placed feature. DT fills the trees; bushes come from the biome's shrub group.
    #   - default is a BUSH  -> shrub-dominated group: keep the bush entries + the bush
    #     default at their original chances and strip only the (rare) tree entries.
    n_cfg = n_pure = 0
    for g in sorted(tree_groups):
        cf = sl_json(f"data/still_life/worldgen/configured_feature/cf_foliage/groups/{g}.json")
        if cf is None:
            continue
        cfg = cf.get("config", {})
        default = cfg.get("default")
        if is_tree_ref(default) or default is None:
            # tree-dominated / pure-tree -> never place (DT owns the trees here)
            pf = sl_json(f"data/still_life/worldgen/placed_feature/pf_foliage/groups/{g}.json")
            feat = pf.get("feature") if pf else f"still_life:cf_foliage/groups/{g}"
            w(os.path.join(DP, f"data/still_life/worldgen/placed_feature/pf_foliage/groups/{g}.json"),
              {"feature": feat, "placement": [{"type": "minecraft:count", "count": 0}]})
            n_pure += 1
        else:
            # shrub-dominated -> keep bushes (original chances + bush default), drop trees
            kept = [f for f in cfg.get("features", [])
                    if not is_tree_ref(f.get("feature") if isinstance(f, dict) else f)]
            new_cf = {"type": "minecraft:random_selector",
                      "config": {"features": kept, "default": default}}
            w(os.path.join(DP, f"data/still_life/worldgen/configured_feature/cf_foliage/groups/{g}.json"), new_cf)
            n_cfg += 1
    return n_cfg, n_pure

def _branch_textures(logid):
    """(bark, rings) texture ids for a primitive log/wood block, matching how
    DT's built-in branch models reference block/<log> + block/<log>_top."""
    name = logid.split(":", 1)[1]
    if name.endswith("_wood"):
        # a 'wood' block is all-bark: use the matching log's side texture on both
        logtex = "minecraft:block/" + name[:-len("_wood")] + "_log"
        return logtex, logtex
    if name.endswith("_log"):
        return "minecraft:block/" + name, "minecraft:block/" + name + "_top"
    return "minecraft:block/" + name, "minecraft:block/" + name

# Each newhaven species/family borrows a built-in DT species' sapling model + seed
# texture (DT ships no texture for ours) so nothing renders as missing-texture.
ANALOG = {
    "cypress": "spruce", "pine": "spruce", "larch": "spruce", "cedar": "oak", "olive": "oak",
    "beech": "oak", "fir": "spruce", "linden": "oak", "white_mangrove": "mangrove",
    "black_pine": "spruce", "marula": "acacia", "baobab": "jungle", "palm": "jungle",
}

def emit_branch_loot():
    """Emit the branch fell/break loot tables, keyed by SPECIES.

    Root cause of the "branch drops as a raw item" bug: a felled/broken DT branch's
    drops come ONLY from a loot table whose id DT builds as
    `LootTableSupplier.getName(species)` = `<species.namespace>:trees/branches/<species.path>`
    (verified by decompiling com.dtteam.dynamictrees BranchBlock + LootTableSupplier:
    Species.getRegistryName() -> ResourceLocationUtils.surround with "trees/branches/";
    if the table is absent it resolves to LootTable.EMPTY, so felling drops nothing and a
    manual break yields the branch BlockItem). DT core ships one table per built-in SPECIES
    (data/dynamictrees/loot_table/trees/branches/oak.json, mangrove.json, ...); our newhaven
    species shipped none.

    Fix: one table per newhaven species under OUR species namespace —
    data/newhaven/loot_table/trees/branches/<species>.json — dropping that species' family
    primitive_log. (An earlier attempt keyed these by branch-BLOCK name under data/dynamictrees/
    with a `_branch` suffix; that id never matches the species-based lookup, so it silently
    did nothing — hence the rename here.) Format mirrors DT core exactly: a logs pool
    (primitive_log × dynamictrees:multiply_logs_count) + a sticks pool
    (minecraft:stick × dynamictrees:multiply_sticks_count), both with explosion_decay.
    """
    import shutil
    # wipe any prior-attempt tables (wrong _branch suffix / wrong keying)
    for ns in ("dynamictrees", "newhaven"):
        shutil.rmtree(os.path.join(HERE, "src", "data", ns), ignore_errors=True)

    def table(logid, ns, fam):
        return {
            "type": "minecraft:block",
            "pools": [
                {"bonus_rolls": 0.0, "rolls": 1.0, "entries": [{
                    "type": "minecraft:item", "name": logid,
                    "functions": [
                        {"function": "dynamictrees:multiply_logs_count"},
                        {"function": "minecraft:explosion_decay"},
                    ]}]},
                {"bonus_rolls": 0.0, "rolls": 1.0, "entries": [{
                    "type": "minecraft:item", "name": "minecraft:stick",
                    "functions": [
                        {"function": "dynamictrees:multiply_sticks_count"},
                        {"function": "minecraft:explosion_decay"},
                    ]}]},
            ],
            "random_sequence": f"{ns}:trees/branches/{fam}",
        }

    # DT resolves a branch's drops to LootTableSupplier.baseName =
    # <name.namespace>:trees/branches/<name.path>, where `name` is the FAMILY RL passed
    # to createBranchBlock (DT core's oak.json = family "oak", NO _branch — decompiled).
    # Our custom families live in the `newhaven` treepack but DT registers the branch
    # BLOCK under `dynamictrees:<fam>_branch`, so the family-RL namespace is ambiguous
    # between the two — emit the table in BOTH namespaces (the unused one is inert).
    n = 0
    fam_dir = os.path.join(OUT, "families")
    for fn in sorted(os.listdir(fam_dir)):
        if not fn.endswith(".json"):
            continue
        fam = fn[:-5]
        family = json.load(open(os.path.join(fam_dir, fn)))
        # a trunk section stripped with an axe is a second block, stripped_<fam>_branch, with its own table
        for name, log in ((fam, family["primitive_log"]), (f"stripped_{fam}", family["primitive_stripped_log"])):
            for ns in ("newhaven", "dynamictrees"):
                LOOT = os.path.join(HERE, "src", "data", ns, "loot_table", "trees", "branches")
                w(os.path.join(LOOT, f"{name}.json"), table(log, ns, name))
                n += 1
    return n

def emit_client_assets():
    """DT registers branch/sapling blocks + seed/branch items per custom family/species
    but ships NO client models for them (only its built-in families have assets) — so
    they render as the missing-texture checkerboard. Provide the missing assets, reusing
    the branch loader (textured from the family's logs) and borrowing an analogous
    built-in species' sapling model + seed texture. Covers every warning in the client log:
    <fam>_branch (block+item, +stripped), <species>_sapling (block), <species>_seed (item)."""
    ASSETS = os.path.join(HERE, "src", "assets", "dynamictrees")
    n = 0
    # --- per family: branch block model+blockstate (+stripped) and branch item model ---
    fam_dir = os.path.join(OUT, "families")
    for fn in sorted(os.listdir(fam_dir)):
        if not fn.endswith(".json"):
            continue
        fam = fn[:-5]
        fj = json.load(open(os.path.join(fam_dir, fn)))
        prim, strip = fj["primitive_log"], fj.get("primitive_stripped_log", fj["primitive_log"])
        for block, logid in [(f"{fam}_branch", prim), (f"stripped_{fam}_branch", strip)]:
            bark, rings = _branch_textures(logid)
            w(os.path.join(ASSETS, "blockstates", block + ".json"),
              {"variants": {"": {"model": f"dynamictrees:block/{block}"}}})
            w(os.path.join(ASSETS, "models", "block", block + ".json"),
              {"loader": "dynamictrees:branch", "textures": {"bark": bark, "rings": rings}})
            n += 1
        # branch item (shown in inventory) — non-stripped log
        bark, rings = _branch_textures(prim)
        w(os.path.join(ASSETS, "models", "item", f"{fam}_branch.json"),
          {"parent": "dynamictrees:item/branch", "textures": {"bark": bark, "rings": rings}})
        n += 1
    # --- per species: sapling block + seed item, borrowing an analogous built-in ---
    sp_dir = os.path.join(OUT, "species")
    for fn in sorted(os.listdir(sp_dir)):
        if not fn.endswith(".json"):
            continue
        sp = fn[:-5]
        analog = ANALOG.get(sp, "oak")
        w(os.path.join(ASSETS, "blockstates", f"{sp}_sapling.json"),
          {"variants": {"": {"model": f"dynamictrees:block/saplings/{analog}"}}})
        w(os.path.join(ASSETS, "models", "item", f"{sp}_seed.json"),
          {"parent": "dynamictrees:item/standard_seed",
           "textures": {"layer0": f"dynamictrees:item/{analog}_seed"}})
        n += 1
    return n

emit_families()
emit_species()
emit_jocodes()
emit_world_gen()
n_cfg, n_pure = emit_override_datapack()
n_assets = emit_client_assets()
n_loot = emit_branch_loot()
print(f"branch loot tables   : {n_loot} tables (fell/break drops primitive_log, not the branch item)")
print(f"client branch assets : {n_assets} blocks (fixes purple/black boxes on custom families)")

print(f"families : {len(NEW_FAMILIES)} new  ({', '.join(NEW_FAMILIES)})")
print(f"species  : {len(NEW_SPECIES)} new  ({', '.join(NEW_SPECIES)})")
print(f"override: {n_cfg} mixed-group configs (keep bushes) + {n_pure} pure-tree placements")
print(f"biomes mapped        : {len(biome_groups)}")
missing = sorted({b for b in TREE_MAP if TREE_MAP[b] is None})
# report SL trees seen in groups that have no mapping (should be none)
seen = set()
for g in tree_groups:
    for base, _ in group_trees(g):
        seen.add(base)
unmapped = sorted(b for b in seen if map_tree(b) is None)
print(f"unmapped SL trees in groups : {unmapped or 'none'}")
