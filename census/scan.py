#!/usr/bin/env python3
"""
Static item/block/entity census scanner for New Haven mod jars.

Reads 109 jars from server/data/mods/, extracts lang-file signals, and
emits census/pack-registry.json + census/PACK-ITEM-CENSUS.md.

Static signals used:
  - META-INF/neoforge.mods.toml (or mods.toml): modId, displayName, version
    (only from [[mods]] sections — [[dependencies.*]] sections are skipped)
  - assets/<modid>/lang/en_us.json: discovered by scanning all asset dirs,
    not by constructing a path from the toml modId

Runtime registrations, datagen ids, and tag-driven content are NOT visible here.
"""

import json
import re
import sys
import zipfile
from pathlib import Path
from collections import defaultdict

REPO_ROOT = Path(__file__).parent.parent
MODS_DIR = Path("/home/michael/projects/new-haven/server/data/mods")
CENSUS_DIR = REPO_ROOT / "census"
SEA_CATALOG = REPO_ROOT / "sea" / "catalog" / "items.csv"
TABLE_CATALOG = REPO_ROOT / "table" / "catalog" / "items.csv"
DATAPACKS_DIR = REPO_ROOT / "datapacks"
SERVER_DATAPACKS_DIR = REPO_ROOT / "server" / "datapacks"

# Lang key prefixes → registry type (standard Minecraft format: type.modid.name)
# Note: entity keys use "entity.modid.name" (no ".type." segment)
PREFIX_MAP = {
    "item.": "item",
    "block.": "block",
    "entity.": "entity",
    "biome.": "biome",
    "enchantment.": "enchantment",
    "potion.": "potion",
    "mob_effect.": "effect",
    "painting.": "painting",
    "trim_material.": "trim_material",
    "trim_pattern.": "trim_pattern",
}

# Non-standard reverse format used by some mods: modid.type.name
REVERSE_SUFFIX_MAP = {
    ".block.": "block",
    ".item.": "item",
    ".entity.": "entity",
}

# Asset directory names to skip (vanilla/forge/api namespaces, not content mods)
SKIP_ASSET_DIRS = {
    "minecraft", "neoforge", "c", "forge",
    "emi", "jei", "rei",  # recipe viewers
}


def parse_mods_toml(content: str) -> list[dict]:
    """Extract list of {modId, displayName, version} from mods.toml content.

    Only reads modId/displayName/version from within [[mods]] sections.
    [[dependencies.*]] and other sections are skipped so dependency modIds
    do not overwrite the primary mod's modId.
    """
    mods = []
    current = {}
    in_mods_section = False

    for line in content.splitlines():
        stripped = line.strip()

        if stripped.startswith("[[mods]]"):
            if current.get("modId"):
                mods.append(current)
            current = {}
            in_mods_section = True
            continue

        # Any other [[...]] section exits the [[mods]] block
        if stripped.startswith("[["):
            if in_mods_section and current.get("modId"):
                mods.append(current)
                current = {}
            in_mods_section = False
            continue

        if not in_mods_section:
            continue

        m = re.match(r'modId\s*=\s*"([^"]+)"', stripped)
        if m:
            current["modId"] = m.group(1)
        m = re.match(r'displayName\s*=\s*"([^"]+)"', stripped)
        if m:
            current["displayName"] = m.group(1)
        m = re.match(r'version\s*=\s*"([^"]+)"', stripped)
        if m and "version" not in current:
            current["version"] = m.group(1)

    if current.get("modId"):
        mods.append(current)
    return mods


def categorize_lang_entry(key: str, modid: str) -> tuple[str, str] | None:
    """Return (registry_type, item_id) if the key is a registry entry, else None."""
    # Standard format: item.modid.name, block.modid.name, entity.modid.name
    # Skip tooltip/sub-key entries where the name part itself contains '.'
    # (e.g. "item.aquaculture.cod.tooltip" → item_name="cod.tooltip" → skip)
    # Exception: painting keys use "painting.modid.name.title" — strip ".title"
    for prefix, kind in PREFIX_MAP.items():
        if key.startswith(prefix):
            rest = key[len(prefix):]
            parts = rest.split(".", 1)
            if len(parts) == 2 and parts[0] == modid:
                item_name = parts[1]
                if "." not in item_name:
                    return kind, f"{modid}:{item_name}"
                # Painting special case: "painting.modid.name.title" → "modid:name"
                if kind == "painting" and item_name.endswith(".title"):
                    painting_name = item_name[: -len(".title")]
                    if "." not in painting_name:
                        return kind, f"{modid}:{painting_name}"

    # Non-standard reverse format: modid.block.name, modid.item.name
    # Only capture if the trailing name has no dots (to exclude tooltip/GUI strings)
    for suffix, kind in REVERSE_SUFFIX_MAP.items():
        pfx = modid + suffix
        if key.startswith(pfx):
            name = key[len(pfx):]
            if name and "." not in name:
                return kind, f"{modid}:{name}"

    return None


def scan_jar(jar_path: Path) -> dict:
    """Scan one jar. Returns mod metadata + discovered registry entries."""
    result = {
        "jar": jar_path.name,
        "mods": [],
        "entries": [],
        "lang_found": False,
        "toml_found": False,
        "lang_dirs": [],
        "notes": [],
    }

    try:
        with zipfile.ZipFile(jar_path, "r") as zf:
            names = set(zf.namelist())

            # 1. Parse mods.toml for displayName/version metadata
            toml_path = None
            for candidate in ["META-INF/neoforge.mods.toml", "META-INF/mods.toml"]:
                if candidate in names:
                    toml_path = candidate
                    break
            if toml_path:
                result["toml_found"] = True
                with zf.open(toml_path) as f:
                    toml_content = f.read().decode("utf-8", errors="replace")
                result["mods"] = parse_mods_toml(toml_content)

            # 2. Discover lang files by scanning all assets/*/lang/en_us.json paths.
            #    This is authoritative — mods.toml may have wrong modId due to deps.
            lang_paths = []
            for name in names:
                parts = name.split("/")
                # assets/<modid>/lang/en_us.json  (4 parts, exact depth)
                if (
                    len(parts) == 4
                    and parts[0] == "assets"
                    and parts[2] == "lang"
                    and parts[3].lower() == "en_us.json"
                ):
                    modid = parts[1]
                    if modid not in SKIP_ASSET_DIRS:
                        lang_paths.append((name, modid))

            result["lang_dirs"] = [m for _, m in lang_paths]

            for lang_path, modid in lang_paths:
                with zf.open(lang_path) as f:
                    try:
                        lang = json.load(f)
                    except json.JSONDecodeError as e:
                        result["notes"].append(f"{modid}: lang JSON parse error: {e}")
                        continue

                found_entries = 0
                for key, display_name in lang.items():
                    entry = categorize_lang_entry(key, modid)
                    if entry:
                        kind, item_id = entry
                        result["entries"].append(
                            {
                                "modid": modid,
                                "kind": kind,
                                "id": item_id,
                                "name": display_name,
                                "jar": jar_path.name,
                            }
                        )
                        found_entries += 1

                if found_entries > 0:
                    result["lang_found"] = True

            if not lang_paths:
                # No assets dirs at all — pure library jar
                if not result["mods"]:
                    result["notes"].append("no assets/ dirs and no mods.toml — likely a library jar")

    except zipfile.BadZipFile:
        result["notes"].append("BAD ZIP — could not open jar")
    except Exception as e:
        result["notes"].append(f"scan error: {e}")

    return result


def load_existing_catalog(csv_path: Path) -> dict:
    """Load an existing items.csv catalog. Returns {id: entry}."""
    catalog = {}
    if not csv_path.exists():
        return catalog
    with open(csv_path) as f:
        lines = f.readlines()
    if not lines:
        return catalog
    header = [h.strip() for h in lines[0].split(",")]
    for line in lines[1:]:
        parts = [p.strip() for p in line.split(",", len(header) - 1)]
        if len(parts) < len(header):
            continue
        row = dict(zip(header, parts))
        if "id" in row:
            catalog[row["id"]] = row
    return catalog


def scan_datapacks(dp_dir: Path) -> list[dict]:
    """List datapacks and describe their purpose from directory name."""
    packs = []
    if not dp_dir.exists():
        return packs
    for dp in sorted(dp_dir.iterdir()):
        if dp.is_dir():
            jsons = list(dp.rglob("*.json"))
            packs.append({
                "name": dp.name,
                "json_count": len(jsons),
                "path": str(dp.relative_to(REPO_ROOT)),
            })
    return packs


def main():
    print("Scanning mod jars...", flush=True)
    jar_files = sorted(MODS_DIR.glob("*.jar"))
    print(f"  Found {len(jar_files)} jars", flush=True)

    all_jar_results = []
    all_entries = []
    infra_mods = []

    for i, jar in enumerate(jar_files):
        if i % 20 == 0:
            print(f"  [{i}/{len(jar_files)}] {jar.name[:60]}", flush=True)
        result = scan_jar(jar)
        all_jar_results.append(result)

        if result["entries"]:
            all_entries.extend(result["entries"])
        else:
            # Infra = no content entries found (pure library, API, or perf mod)
            mod_info = result["mods"] or []
            modnames = [m.get("modId", "?") for m in mod_info]
            if not modnames and result["lang_dirs"]:
                modnames = result["lang_dirs"]
            infra_mods.append({
                "jar": jar.name,
                "modids": modnames,
                "lang_dirs": result.get("lang_dirs", []),
                "notes": result["notes"],
            })

    print(f"  Scan complete. {len(all_entries)} registry entries discovered.", flush=True)

    # Load existing catalogs
    print("Loading existing catalogs...", flush=True)
    sea_items = load_existing_catalog(SEA_CATALOG)
    table_items = load_existing_catalog(TABLE_CATALOG)

    # Index entries by modid
    by_modid: dict[str, dict] = defaultdict(lambda: {
        "items": [], "blocks": [], "entities": [],
        "biomes": [], "other": [], "jars": set()
    })
    for entry in all_entries:
        modid = entry["modid"]
        kind = entry["kind"]
        by_modid[modid]["jars"].add(entry["jar"])
        if kind == "item":
            by_modid[modid]["items"].append(entry)
        elif kind == "block":
            by_modid[modid]["blocks"].append(entry)
        elif kind == "entity":
            by_modid[modid]["entities"].append(entry)
        elif kind == "biome":
            by_modid[modid]["biomes"].append(entry)
        else:
            by_modid[modid]["other"].append(entry)

    # Annotate which entries already appear in existing catalogs
    sea_ids = set(sea_items.keys())
    table_ids = set(table_items.keys())
    for entry in all_entries:
        entry["in_sea_catalog"] = entry["id"] in sea_ids
        entry["in_table_catalog"] = entry["id"] in table_ids

    # Build mod metadata lookup (from toml parsing)
    mod_meta_by_id: dict[str, dict] = {}
    for r in all_jar_results:
        for mod in r["mods"]:
            mid = mod.get("modId", "")
            if mid and mid not in mod_meta_by_id:
                mod_meta_by_id[mid] = {**mod, "jar": r["jar"]}

    # Build full output structure
    output = {
        "meta": {
            "total_jars": len(jar_files),
            "jars_with_content": sum(1 for r in all_jar_results if r["entries"]),
            "infra_jars": len(infra_mods),
            "total_entries": len(all_entries),
            "sea_catalog_items": len(sea_items),
            "table_catalog_items": len(table_items),
        },
        "by_mod": {},
        "infrastructure_mods": infra_mods,
        "datapacks": {
            "shipped": scan_datapacks(DATAPACKS_DIR),
            "server": scan_datapacks(SERVER_DATAPACKS_DIR),
        },
        "existing_catalogs": {
            "sea": str(SEA_CATALOG.relative_to(REPO_ROOT)),
            "table": str(TABLE_CATALOG.relative_to(REPO_ROOT)),
        },
    }

    for modid in sorted(by_modid.keys()):
        grp = by_modid[modid]
        meta = mod_meta_by_id.get(modid, {})
        jars = sorted(grp["jars"])

        output["by_mod"][modid] = {
            "jar": jars[0] if len(jars) == 1 else jars,
            "displayName": meta.get("displayName", modid),
            "version": meta.get("version", ""),
            "counts": {
                "items": len(grp["items"]),
                "blocks": len(grp["blocks"]),
                "entities": len(grp["entities"]),
                "biomes": len(grp["biomes"]),
                "other": len(grp["other"]),
            },
            "items": grp["items"],
            "blocks": grp["blocks"],
            "entities": grp["entities"],
            "biomes": grp["biomes"],
            "other": grp["other"],
        }

    out_path = CENSUS_DIR / "pack-registry.json"
    with open(out_path, "w") as f:
        json.dump(output, f, indent=2)
    print(f"Wrote {out_path}", flush=True)

    generate_markdown(output, all_jar_results, infra_mods, sea_items, table_items)


def generate_markdown(output, all_jar_results, infra_mods, sea_items, table_items):
    by_mod = output["by_mod"]
    meta = output["meta"]

    # Detect which modids are covered by existing catalogs (by item id namespace)
    sea_mods = set()
    table_mods = set()
    for item_id in sea_items:
        if ":" in item_id:
            sea_mods.add(item_id.split(":")[0])
    for item_id in table_items:
        if ":" in item_id:
            table_mods.add(item_id.split(":")[0])

    lines = []
    lines.append("# Pack-Wide Item Census")
    lines.append("")
    lines.append(f"Generated from static scan of {meta['total_jars']} mod jars.")
    lines.append(f"Jars with player-visible content entries: **{meta['jars_with_content']} / {meta['total_jars']}**")
    lines.append(f"Infrastructure/library jars (no lang-derived registry entries): **{meta['infra_jars']}**")
    lines.append("")
    lines.append(f"Total lang-derived registry entries: **{meta['total_entries']}**")
    lines.append(f"  - Existing sea catalog covers {meta['sea_catalog_items']} items ({len(sea_mods)} mod namespaces)")
    lines.append(f"  - Existing table catalog covers {meta['table_catalog_items']} items ({len(table_mods)} mod namespaces)")
    lines.append("")

    # --- Per-mod counts table ---
    lines.append("## Registry Counts Per Mod")
    lines.append("")
    lines.append("| Mod | Items | Blocks | Entities | Biomes | Other | Sea Cat | Table Cat |")
    lines.append("|-----|------:|-------:|---------:|-------:|------:|:-------:|:---------:|")

    total_items = total_blocks = total_entities = total_other = 0
    for modid in sorted(by_mod.keys()):
        m = by_mod[modid]
        c = m["counts"]
        total_items += c["items"]
        total_blocks += c["blocks"]
        total_entities += c["entities"]
        total_other += c["other"]
        sea_mark = "✓" if modid in sea_mods else ""
        table_mark = "✓" if modid in table_mods else ""
        name = m.get("displayName") or modid
        lines.append(
            f"| {name} (`{modid}`) | {c['items']} | {c['blocks']} | {c['entities']} | {c['biomes']} | {c['other']} | {sea_mark} | {table_mark} |"
        )
    lines.append(f"| **TOTAL** | **{total_items}** | **{total_blocks}** | **{total_entities}** | | **{total_other}** | | |")
    lines.append("")

    # --- Infrastructure mods ---
    lines.append("## Infrastructure / Library Mods (no player-visible content)")
    lines.append("")
    lines.append("These jars contributed no lang-derived registry entries — they are APIs, libraries,")
    lines.append("performance mods, server utilities, or pure config-only mods:")
    lines.append("")
    for im in sorted(infra_mods, key=lambda x: x["jar"]):
        ids = ", ".join(im["modids"]) if im["modids"] else "unknown"
        note = "; ".join(im["notes"]) if im["notes"] else ""
        lines.append(f"- **{im['jar']}** (`{ids}`){': ' + note if note else ''}")
    lines.append("")

    # --- Per-mod item detail ---
    lines.append("## Per-Mod Item Detail")
    lines.append("")
    for modid in sorted(by_mod.keys()):
        m = by_mod[modid]
        c = m["counts"]
        name = m.get("displayName") or modid
        jar_info = m["jar"]
        jar_str = jar_info if isinstance(jar_info, str) else ", ".join(jar_info)
        lines.append(f"### {name} (`{modid}`)")
        lines.append("")
        lines.append(f"Jar: `{jar_str}`  ")
        lines.append(f"Counts: {c['items']} items, {c['blocks']} blocks, {c['entities']} entities, {c['biomes']} biomes, {c['other']} other")
        coverage = []
        if modid in sea_mods:
            coverage.append("`sea/catalog/`")
        if modid in table_mods:
            coverage.append("`table/catalog/`")
        if coverage:
            lines.append(f"Covered by existing catalog: {' + '.join(coverage)}")
        lines.append("")

        if m["items"]:
            lines.append("<details><summary>Items</summary>")
            lines.append("")
            for e in sorted(m["items"], key=lambda x: x["id"]):
                cat_flags = []
                if e.get("in_sea_catalog"):
                    cat_flags.append("sea")
                if e.get("in_table_catalog"):
                    cat_flags.append("table")
                flag_str = f" [{', '.join(cat_flags)}]" if cat_flags else ""
                lines.append(f"- `{e['id']}` — {e['name']}{flag_str}")
            lines.append("")
            lines.append("</details>")
            lines.append("")

        if m["blocks"]:
            lines.append("<details><summary>Blocks</summary>")
            lines.append("")
            for e in sorted(m["blocks"], key=lambda x: x["id"]):
                lines.append(f"- `{e['id']}` — {e['name']}")
            lines.append("")
            lines.append("</details>")
            lines.append("")

        if m["entities"]:
            lines.append("<details><summary>Entities</summary>")
            lines.append("")
            for e in sorted(m["entities"], key=lambda x: x["id"]):
                lines.append(f"- `{e['id']}` — {e['name']}")
            lines.append("")
            lines.append("</details>")
            lines.append("")

        if m["biomes"]:
            lines.append("<details><summary>Biomes</summary>")
            lines.append("")
            for e in sorted(m["biomes"], key=lambda x: x["id"]):
                lines.append(f"- `{e['id']}` — {e['name']}")
            lines.append("")
            lines.append("</details>")
            lines.append("")

        if m["other"]:
            lines.append("<details><summary>Other (enchantments, effects, paintings, etc.)</summary>")
            lines.append("")
            for e in sorted(m["other"], key=lambda x: (x["kind"], x["id"])):
                lines.append(f"- [{e['kind']}] `{e['id']}` — {e['name']}")
            lines.append("")
            lines.append("</details>")
            lines.append("")

    # --- Datapacks section ---
    lines.append("## Shipped Datapacks")
    lines.append("")
    lines.append("These datapacks modify recipes, loot, tags, and biome mappings — they do not register new item IDs.")
    lines.append("")
    for dp in output["datapacks"]["shipped"]:
        lines.append(f"- `{dp['path']}` ({dp['json_count']} JSON files)")
    lines.append("")
    lines.append("Server datapacks:")
    lines.append("")
    for dp in output["datapacks"]["server"]:
        lines.append(f"- `{dp['path']}` ({dp['json_count']} JSON files)")
    lines.append("")

    # --- Surface candidates for captain ---
    lines.append("## Prune / Feature Candidates (for captain review)")
    lines.append("")
    lines.append("Items for the captain's prune-or-emphasize pass. This lane catalogs only — no items have been cut.")
    lines.append("")

    # Find food-like items (naming heuristics)
    food_keywords = [
        "soup", "stew", "bread", "cake", "pie", "salad", "fish", "meat",
        "cooked", "raw", "roast", "jam", "wine", "juice", "drink", "beer",
        "tea", "milk", "cheese", "butter", "egg", "mushroom", "berry",
        "apple", "potato", "carrot", "tomato", "onion", "rice", "pasta",
        "sushi", "bowl", "plate", "meal", "food", "snack", "pudding",
        "biscuit", "cookie", "candy", "honey", "syrup", "vinegar",
        "sandwich", "wrap", "taco", "pizza", "burger", "broth", "sauce",
        "gravy", "fries", "chips", "dough", "batter", "tofu", "tempeh",
        "shrimp", "lobster", "crab", "squid", "clam", "mussel", "oyster",
        "salmon", "tuna", "cod", "herring", "anchovy", "swordfish",
        "feast", "platter", "dumpling", "noodle", "ramen", "curry",
        "peach", "mango", "lime", "lemon", "orange", "grape", "plum",
        "pear", "melon", "pumpkin", "corn", "wheat", "barley", "oat",
        "flour", "sugar", "salt", "pepper", "vinegar", "oil", "butter",
    ]

    food_items = []
    for modid, m in by_mod.items():
        for e in m["items"]:
            name_lower = e["name"].lower()
            if any(kw in name_lower for kw in food_keywords):
                food_items.append(e)

    lines.append(f"### Potential Food / Consumable Items ({len(food_items)} found by name heuristic)")
    lines.append("")
    lines.append("Items whose display names suggest food/drink — dense surface for a prune pass.")
    lines.append("")

    food_by_mod: dict[str, list] = defaultdict(list)
    for e in food_items:
        food_by_mod[e["modid"]].append(e)

    for modid in sorted(food_by_mod.keys()):
        name = by_mod[modid].get("displayName") or modid
        items = sorted(food_by_mod[modid], key=lambda x: x["name"])
        lines.append(f"**{name}** (`{modid}`) — {len(items)} potential food items:")
        for e in items:
            lines.append(f"  - `{e['id']}` — {e['name']}")
        lines.append("")

    # Decor/cosmetic heuristic
    decor_keywords = [
        "lantern", "candle", "lamp", "painting", "frame", "banner",
        "carpet", "rug", "curtain", "shelf", "cabinet", "drawer",
        "clock", "mirror", "fence", "gate", "door", "window",
        "pillar", "arch", "column", "post", "beam", "slab", "stair",
        "panel", "board", "tile", "brick", "cobble",
        "pot", "vase", "flower", "sign", "torch",
    ]
    decor_blocks = []
    for modid, m in by_mod.items():
        for e in m["blocks"]:
            name_lower = e["name"].lower()
            if any(kw in name_lower for kw in decor_keywords):
                decor_blocks.append(e)

    lines.append(f"### Potential Decor / Building Blocks ({len(decor_blocks)} by name heuristic)")
    lines.append("")
    lines.append("Blocks that may overlap between mods — worth a redundancy pass.")
    lines.append("")

    decor_by_mod: dict[str, list] = defaultdict(list)
    for e in decor_blocks:
        decor_by_mod[e["modid"]].append(e)

    for modid in sorted(decor_by_mod.keys()):
        name = by_mod[modid].get("displayName") or modid
        lines.append(f"**{name}** (`{modid}`): {len(decor_by_mod[modid])} potential decor blocks")
    lines.append("")

    # Launch / Nice-to-have / Post-launch surface — based on mod category inference
    lines.append("### Mod Content Categories (inferred from entry counts)")
    lines.append("")
    lines.append("| Category | Mods | Notes |")
    lines.append("|----------|------|-------|")

    food_heavy = [(mid, by_mod[mid]) for mid in by_mod if mid in food_by_mod and len(food_by_mod[mid]) > 5]
    decor_heavy = [(mid, by_mod[mid]) for mid in by_mod if mid in decor_by_mod and len(decor_by_mod[mid]) > 10]
    entity_heavy = [(mid, by_mod[mid]) for mid in by_mod if by_mod[mid]["counts"]["entities"] > 3]

    if food_heavy:
        names = ", ".join(f"`{mid}`" for mid, _ in sorted(food_heavy, key=lambda x: -len(food_by_mod[x[0]])))
        lines.append(f"| Food-heavy | {names} | Dense food items — prune surface |")
    if decor_heavy:
        names = ", ".join(f"`{mid}`" for mid, _ in sorted(decor_heavy, key=lambda x: -len(decor_by_mod[x[0]])))
        lines.append(f"| Decor-heavy | {names} | Many cosmetic blocks — overlap risk |")
    if entity_heavy:
        names = ", ".join(f"`{mid}`" for mid, _ in sorted(entity_heavy))
        lines.append(f"| Entity-heavy | {names} | Multiple entity types — perf + lore impact |")
    lines.append("")

    # --- Gaps section ---
    jars_with_lang_but_no_entries = [
        r for r in all_jar_results if r["lang_dirs"] and not r["entries"]
    ]

    lines.append("## Static Scan Gaps (what this census cannot see)")
    lines.append("")
    lines.append("### Staging set issues (captain action needed)")
    lines.append("")
    lines.append("- **Custom New Haven mods not in scan set:** `gooddog`, `hearthfolk`, `foodeffects`, `tempo`,")
    lines.append("  `sleepatdusk`, and `newhaven-trees` are built from source in this repo but are **not**")
    lines.append("  present in `server/data/mods/`. They contribute items, blocks, and entities that this")
    lines.append("  census cannot cover. A live-server dump or a separate custom-mod scan is needed for full coverage.")
    lines.append("- **`stardew_fishing-3.7-1.21.1.jar` is in `server/data/mods/` but was cut** from the pack")
    lines.append("  (see AGENTS.md 2026-07-16: removed from demo staging; modlist cut decision). Its 16 items")
    lines.append("  and 1 entity appear in this census because the jar is still present in the scan source.")
    lines.append("  Remove it from `server/data/mods/` to clean the staging set.")
    lines.append("")
    lines.append("### Content not visible from static scan")
    lines.append("")
    lines.append("The following content requires a live-server `/neoforge dump` or RCON registry dump to enumerate:")
    lines.append("")
    lines.append("- **Runtime-only registrations:** Items/blocks registered via `DeferredRegister` with ids")
    lines.append("  constructed at load time (dynamic, conditional, or datagen-only) have no lang-file signal.")
    lines.append("- **Tag-driven content:** NeoForge tags (`#c:foods`, `#newhaven:loot_firewall`, etc.)")
    lines.append("  reference items from any mod — tag membership is not captured here.")
    lines.append("- **JiJ (Jar-in-Jar) embedded libs:** Some jars embed sub-jars. Inner jars are not scanned.")
    lines.append("- **Datapack-added content:** Datapacks in `datapacks/` and `server/datapacks/` can gate or")
    lines.append("  modify items via loot/recipe overrides; they do not add new registry IDs.")
    lines.append("")

    if jars_with_lang_but_no_entries:
        lines.append("### Jars with lang files but no categorizable registry entries")
        lines.append("")
        lines.append("These jars have `en_us.json` files, but no keys matching the `item.*` / `block.*` /")
        lines.append("`entity.type.*` patterns — they may use non-standard key formats or only add GUI strings:")
        lines.append("")
        for r in sorted(jars_with_lang_but_no_entries, key=lambda x: x["jar"]):
            lines.append(f"- **{r['jar']}** (asset dirs: {', '.join(r['lang_dirs'])})")
        lines.append("")

    lines.append("**Confidence level:** Lang-file coverage captures ~80-90% of player-visible named items.")
    lines.append("Unnamed blocks generated programmatically (stairs/slabs/walls) and runtime entities may be undercounted.")
    lines.append("")
    lines.append("If a true complete registry is needed, run a booted server and extract via `/neoforge dump`")
    lines.append("or the NeoForge debug dump mechanism.")
    lines.append("")

    # --- Existing catalogs reference ---
    lines.append("## Existing Catalog Cross-Reference")
    lines.append("")
    lines.append("These catalogs were built by earlier lanes and are not re-derived here:")
    lines.append("")
    lines.append(f"- `sea/catalog/items.csv` — {meta['sea_catalog_items']} items (fishing: aquaculture, oceansdelight, smallships, upgrade_aquatic)")
    lines.append(f"- `table/catalog/items.csv` — {meta['table_catalog_items']} items (cooking: aquaculture, beachparty, cookingforblockheads, farmersdelight, hearth_and_timber, meadow, oceansdelight, sereneseasons, vinery)")
    lines.append("")
    lines.append("Items in this census that also appear in an existing catalog are flagged `[sea]` or `[table]`")
    lines.append("in the per-mod item detail above.")

    out_path = CENSUS_DIR / "PACK-ITEM-CENSUS.md"
    with open(out_path, "w") as f:
        f.write("\n".join(lines) + "\n")
    print(f"Wrote {out_path}", flush=True)
    print("Done.", flush=True)


if __name__ == "__main__":
    main()
