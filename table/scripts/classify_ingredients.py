#!/usr/bin/env python3
"""Turn the raw item catalog into a grouped *ingredient* view.

Reads the item tags shipped inside the lane's jars (data/<ns>/tags/item[s]/*.json),
resolves them, and combines tag membership with name heuristics to sort every
catalog entry into ingredient categories (crops, seafood, prepared dishes, drinks,
animal products, other food, non-food).

This is a heuristic, not gospel: Minecraft food-ness lives in item components (Java
code), which aren't in the jar as data — so we lean on the mods' own tags where they
exist and fall back to name patterns for the composed dishes tags usually miss. Good
enough to design and prototype dishes against; not a substitute for in-game truth.

Outputs (into table/catalog/):
  ingredients.csv    modid, id, name, category, food_tags
  INGREDIENTS.md     grouped, readable view for design sessions

Run after scrape_items.py (needs items.csv):
    python3 table/scripts/classify_ingredients.py

Stdlib only.
"""

from __future__ import annotations

import csv
import json
import re
import sys
import zipfile
from collections import defaultdict
from pathlib import Path

TABLE_DIR = Path(__file__).resolve().parent.parent
MODS_DIR = TABLE_DIR / "mods"
CATALOG_DIR = TABLE_DIR / "catalog"
ITEMS_CSV = CATALOG_DIR / "items.csv"

TAG_RE = re.compile(r"^data/([^/]+)/tags/items?/(.+)\.json$")

# A tag counts as a "food signal" if its path mentions any of these.
FOOD_TAG_WORDS = re.compile(
    r"food|crop|seed|fruit|vegetable|berry|berries|grain|fish|meat|salad|soup|stew|"
    r"dough|cheese|wine|drink|juice|milk|egg|seasoning|herb|spice|ingredient|edible|"
    r"cooked|raw_|produce|nut|mushroom|honey|sugar|flour|bread|dessert|sweet",
    re.I,
)

# Hard non-food: gear, tools, decor, spawn eggs, metals. Checked first — forces
# nonfood regardless of tags/name, killing the obvious false positives (fishing rods
# matching "fish", spawn eggs matching "egg", neptunium nugget matching "nugget").
NONFOOD_RE = re.compile(
    r"spawn egg|fishing rod|\brod\b|\bknife\b|knives|fishing line|\bmount\b|\brack\b|"
    r"\bpress\b|cheese form|\bingot\b|\bnugget\b|\bhook\b|tackle|bobber|lockbox|"
    r"\bnet\b|fillet knife|\bstorage\b|pool noodle|bucket of (atlantic cod|minnow|pink salmon|.*fish)", re.I)

# Name-based category cues (checked in this order).
DRINK_RE = re.compile(
    r"\b(juice|cider|wine|tea|coffee|smoothie|shake|ale|beer|lager|liquor|cocktail|"
    r"lemonade|mead|sake|rum|grog|latte|espresso|soda|drink|beverage|brew)\b", re.I)
DISH_RE = re.compile(
    r"\b(stew|soup|pie|sandwich|roll|salad|cooked|roasted|baked|grilled|fried|glazed|"
    r"stir.?fry|dumpling|pasta|noodle|sushi|jam|marmalade|cake|cookie|bread|toast|"
    r"skewer|kebab|shawarma|congee|curry|hotpot|feast|platter|mochi|onigiri|burrito|"
    r"taco|pizza|pancake|omelette|omelet|paella|risotto|dango|pudding|custard|tart|"
    r"slice|cuts|patty|meatball|pastry|muffin|donut|braised|stuffed|wrapped|rings|"
    r"chowder|gumbo|calamari|sashimi|sundae|parfait|jelly|pickled)\b", re.I)
SEED_RE = re.compile(r"seeds?$|sapling$|\bspores?\b", re.I)
ANIMAL_RE = re.compile(
    r"\b(bacon|beef|pork|chicken|mutton|ham|steak|ribs|egg|milk|cheese|butter|"
    r"sausage|jerky|meat|veal|lamb)\b", re.I)
SEAFOOD_RE = re.compile(
    r"fish fillet|\bminnow\b|\bmussel\b|\bcod\b|\bsalmon\b|\bsquid\b|guardian", re.I)


def load_tags() -> dict[str, list]:
    """Merge tag definitions across all jars -> {tag_id: [entries...]} (unresolved)."""
    raw: dict[str, list] = defaultdict(list)
    for jar in sorted(MODS_DIR.glob("*.jar")):
        with zipfile.ZipFile(jar) as zf:
            for name in zf.namelist():
                m = TAG_RE.match(name)
                if not m:
                    continue
                tag_id = f"{m.group(1)}:{m.group(2)}"
                try:
                    data = json.loads(zf.read(name).decode("utf-8"))
                except (json.JSONDecodeError, UnicodeDecodeError):
                    continue
                for v in data.get("values", []):
                    entry = v.get("id") if isinstance(v, dict) else v
                    if isinstance(entry, str):
                        raw[tag_id].append(entry)
    return raw


def resolve(tag_id: str, raw: dict[str, list], cache: dict[str, set], stack: set) -> set:
    if tag_id in cache:
        return cache[tag_id]
    if tag_id in stack:  # cycle guard
        return set()
    stack.add(tag_id)
    items: set[str] = set()
    for entry in raw.get(tag_id, []):
        if entry.startswith("#"):
            items |= resolve(entry[1:], raw, cache, stack)
        else:
            items.add(entry.lstrip("#"))
    stack.discard(tag_id)
    cache[tag_id] = items
    return items


def build_item_tags(raw: dict[str, list]) -> dict[str, set]:
    """item_id -> {tag_ids that (transitively) contain it}."""
    cache: dict[str, set] = {}
    item_tags: dict[str, set] = defaultdict(set)
    for tag_id in raw:
        for item_id in resolve(tag_id, raw, cache, set()):
            item_tags[item_id].add(tag_id)
    return item_tags


def categorize(name: str, food_tags: set[str]) -> str:
    if NONFOOD_RE.search(name):
        return "nonfood"
    tag_blob = " ".join(food_tags)
    n = name.lower()
    has_food_tag = bool(food_tags)

    if DRINK_RE.search(n) or re.search(r"drink|juice|wine|milk", tag_blob):
        if DRINK_RE.search(n):
            return "drink"
    if re.search(r"seed", tag_blob) or SEED_RE.search(n):
        return "seed"
    if DISH_RE.search(n) or re.search(r"\b(soup|stew|salad|dish|meal)\b", tag_blob):
        return "prepared_dish"
    if SEAFOOD_RE.search(n):
        return "seafood"
    if re.search(r"crop|fruit|vegetable|berry|berries|grain|produce|mushroom|nut", tag_blob):
        return "crop_produce"
    if re.search(r"fish|seafood", tag_blob):
        return "seafood"
    if re.search(r"meat|egg|milk|cheese", tag_blob) or ANIMAL_RE.search(n):
        return "animal_product"
    if has_food_tag:
        return "other_food"
    return "nonfood"


CATEGORY_ORDER = [
    ("crop_produce", "Crops & produce"),
    ("seed", "Seeds & saplings"),
    ("seafood", "Seafood"),
    ("animal_product", "Animal products"),
    ("prepared_dish", "Prepared dishes"),
    ("drink", "Drinks"),
    ("other_food", "Other food-tagged"),
]


def main() -> int:
    if not ITEMS_CSV.exists():
        print(f"missing {ITEMS_CSV} — run scrape_items.py first.", file=sys.stderr)
        return 1

    item_tags = build_item_tags(load_tags())

    rows = []
    with ITEMS_CSV.open(encoding="utf-8") as fh:
        for r in csv.DictReader(fh):
            all_tags = item_tags.get(r["id"], set())
            food_tags = sorted(t for t in all_tags if FOOD_TAG_WORDS.search(t))
            category = categorize(r["name"], set(food_tags))
            rows.append({**r, "category": category, "food_tags": ";".join(food_tags)})

    # ingredients.csv (everything, with category)
    out_csv = CATALOG_DIR / "ingredients.csv"
    with out_csv.open("w", newline="", encoding="utf-8") as fh:
        w = csv.DictWriter(fh, fieldnames=["modid", "kind", "id", "name", "category", "food_tags"])
        w.writeheader()
        for r in sorted(rows, key=lambda r: (r["category"], r["modid"], r["id"])):
            w.writerow({k: r[k] for k in w.fieldnames})

    # INGREDIENTS.md (grouped, food categories only)
    by_cat: dict[str, list] = defaultdict(list)
    for r in rows:
        by_cat[r["category"]].append(r)

    counts = {cat: len(items) for cat, items in by_cat.items()}
    md = ["# Ingredient view — Lane 03 cooking & seasons", "",
          "Generated by `table/scripts/classify_ingredients.py`. **Heuristic** "
          "(mod item-tags + name patterns) — a design aid, not in-game truth. "
          "Re-run after the mod set changes.", "",
          "| category | count |", "|----------|------:|"]
    for cat, label in CATEGORY_ORDER:
        md.append(f"| {label} | {counts.get(cat, 0)} |")
    md.append(f"| _non-food (blocks/tools/decor)_ | {counts.get('nonfood', 0)} |")
    md.append("")

    for cat, label in CATEGORY_ORDER:
        items = sorted(by_cat.get(cat, []), key=lambda r: (r["modid"], r["name"].lower()))
        if not items:
            continue
        md += [f"## {label} ({len(items)})", "", "| mod | id | name |", "|-----|----|------|"]
        for r in items:
            nm = r["name"].replace("|", "\\|")
            md.append(f"| {r['modid']} | `{r['id']}` | {nm} |")
        md.append("")

    (CATALOG_DIR / "INGREDIENTS.md").write_text("\n".join(md) + "\n", encoding="utf-8")

    total_food = sum(counts.get(c, 0) for c, _ in CATEGORY_ORDER)
    print(f"classified {len(rows)} entries: {total_food} food-ish, "
          f"{counts.get('nonfood', 0)} non-food → {CATALOG_DIR}")
    for cat, label in CATEGORY_ORDER:
        print(f"  {label:22} {counts.get(cat, 0)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
