#!/usr/bin/env python3
"""Turn the raw item catalog into a grouped *catch* view for the fishing lane.

Reads the item tags shipped inside the lane's jars (data/<ns>/tags/item[s]/*.json),
resolves them, and combines tag membership with name heuristics to sort every catalog
entry into catch-relevant categories:

  fish        edible fish species — the catch roster + the catalog/dex (SEA_SPEC §5.4)
  bait_tackle hooks, bait, bobbers, lines, tackle boxes (the §5.3 loadout system)
  gear        rods + fillet knives (convenience tier, §5.3)
  loot        the non-food catch pools — junk / treasure / crate (SEA_SPEC §4.4)
  edible      cooked fish, fillets, prepared seafood dishes — overlaps lane 03 (§8)
  decor       fish mounts, corals, aquaria — the show-off / reef material
  nonitem     ships, blocks, spawn eggs, buckets, metals, combat gear — not a catch

This is a heuristic, not gospel — same honesty as the cooking lane's
classify_ingredients.py: real loot-table membership and rarity live in Java loot
tables, not in the jar as flat data, so we lean on the mods' item **tags** where they
exist and fall back to **name patterns** everywhere else. Good enough to author the §4
catch matrix and the §5 reward tiers against; the running prototype is the backstop.

Rarity is deliberately NOT inferred here: it's authored (SEA_SPEC §4 catch matrix), so
the fish list below is the data-first half of the shared rare-catch contract, and
RARE_INGREDIENTS.md is the hand-authored half on top.

Outputs (into sea/catalog/):
  catches.csv    modid, kind, id, name, category, loot_kind, catch_tags
  CATCHES.md     grouped, readable view for design sessions

Run after scrape_items.py (needs items.csv):
    python3 sea/scripts/classify_catch.py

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

SEA_DIR = Path(__file__).resolve().parent.parent
MODS_DIR = SEA_DIR / "mods"
CATALOG_DIR = SEA_DIR / "catalog"
ITEMS_CSV = CATALOG_DIR / "items.csv"

TAG_RE = re.compile(r"^data/([^/]+)/tags/items?/(.+)\.json$")

# A tag counts as a "catch signal" if its path mentions any of these — kept in the
# catch_tags column so a design session can see *why* something landed where it did.
CATCH_TAG_WORDS = re.compile(
    r"fish|hook|bait|bobber|tackle|fishing|rod|knife|mount|coral|food|turtle|"
    r"jolly|crate|pearl|meat|boat",
    re.I,
)

# --- tag-driven category signals (definitive; checked before name heuristics) ---
FISH_TAG_RE = re.compile(r"foods/raw_(fish|lionfish|perch|pike)|:fishes$|/fishes$", re.I)
EDIBLE_TAG_RE = re.compile(
    r"foods/cooked|foods/(pie|bread|berry)|origins:.*meat|:foods$|/foods$", re.I)
GEAR_TAG_RE = re.compile(r"tools/fishing_rod|:rods$|/rods$|rods/|tools/knife", re.I)
TACKLE_TAG_RE = re.compile(r":hook$|:bobber$|:fishing_line$|tackle_box", re.I)
DECOR_TAG_RE = re.compile(r"fish_mount|coral", re.I)

# --- name-driven fallbacks (mirror classify_ingredients: order matters) ---
# Hard non-item: ships, spawn eggs, buckets, metals, combat gear, structural blocks.
SHIP_RE = re.compile(
    r"\b(boat|ship|brigg|cog|dhow|drakkar|galley|rowboat|rowing|schooner|sail|"
    r"cannon|paddle|anchor|helm|wheel|mast|cog)\b", re.I)
NONITEM_NAME_RE = re.compile(
    r"spawn egg|bucket of|\bbucket\b|\bingot\b|\bnugget\b|\bsword\b|\baxe\b|"
    r"\bpickaxe\b|\bshovel\b|\bhoe\b|\bbow\b|helmet|chestplate|leggings|\bboots\b|"
    r"\bblock\b|farmland|worm farm", re.I)
GEAR_NAME_RE = re.compile(r"fishing rod|fillet knife|\bknife\b|prismarine rod", re.I)
TACKLE_NAME_RE = re.compile(
    r"\bhook\b|\bbobber\b|fishing line|tackle box|\bworm\b|\bbait\b|\blure\b", re.I)
DECOR_NAME_RE = re.compile(r"\bmount\b|\bcoral\b|aquarium|fishtank|bounty", re.I)
EDIBLE_NAME_RE = re.compile(
    r"sushi|soup|\bstew\b|fillet|cooked|roasted|\broll\b|\bslice\b|"
    r"elder guardian slab|slab of elder guardian|salad|"
    r"\brings\b|fried|encrusted|stuffed|braised|boiled|glazed|baked|\bjam\b|\bpie\b|"
    r"bread|wrapped|skewer|on a stick|\bcut\b|tentacle|guardian tail|pickled", re.I)
# Only names with no reliable fish tag; the tagged raw_fish species (incl. UA's pike/
# perch/lionfish) are already caught by FISH_TAG_RE. Excludes plants (pickerelweed) and
# relics (thrasher_tooth) that merely share a mob's name.
FISH_NAME_RE = re.compile(r"goldfish|jellyfish|\bminnow\b|nautilus|\bsquid\b", re.I)
# Loot = the catch oddments (junk / treasure / crate). Anything catch-shaped that
# isn't food/gear/tackle/decor/ship lands here; loot_kind() then splits the flavor.
LOOT_NAME_RE = re.compile(
    r"driftwood|tin can|\bboot\b|message in a bottle|\bbottle\b|fish bones|\bbones?\b|"
    r"algae|\bkelp\b|\bleech\b|\breed\b|debris|\brag\b|lockbox|treasure|\bchest\b|"
    r"\bcrate\b|present|\bbox\b|sherd|fragment|\btooth\b|\bdisc\b|pottery|\bscale\b|"
    r"\bshard\b|\bpearl\b|relic", re.I)

# Within loot: crate (the jackpot container) > treasure (the outward hook) > junk.
CRATE_RE = re.compile(r"lockbox|treasure|\bcrate\b|present|jolly|\bchest\b|\bbox\b", re.I)
TREASURE_RE = re.compile(
    r"message in a bottle|\bbottle\b|\bpearl\b|relic|\bmap\b|sherd|fragment|\btooth\b|"
    r"\bdisc\b|pottery|\bscale\b|\bshard\b", re.I)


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


def categorize(modid: str, kind: str, name: str, item_id: str, tags: set[str]) -> str:
    blob = " ".join(tags)
    n = name.lower()

    # 1. Tag-driven signals win — they're the mods' own declared truth.
    if GEAR_TAG_RE.search(blob):
        return "gear"
    if TACKLE_TAG_RE.search(blob):
        return "bait_tackle"
    if DECOR_TAG_RE.search(blob):
        return "decor"
    if kind == "block":
        return "nonitem"
    if EDIBLE_NAME_RE.search(n):
        return "edible"
    if FISH_TAG_RE.search(blob):
        return "fish"
    if item_id == "aquaculture:minnow":
        return "fish"
    if EDIBLE_TAG_RE.search(blob):
        return "edible"

    # 2. Whole-mod calls: Small Ships is "the place" (§6), never a catch.
    if modid == "smallships" or SHIP_RE.search(n):
        return "nonitem"

    # 3. Hard non-item names: spawn eggs, buckets, metals, combat gear, blocks.
    if NONITEM_NAME_RE.search(n):
        return "nonitem"

    # 4. Name-driven catch categories (order = priority).
    if GEAR_NAME_RE.search(n):
        return "gear"
    if TACKLE_NAME_RE.search(n):
        return "bait_tackle"
    if DECOR_NAME_RE.search(n):
        return "decor"
    if EDIBLE_NAME_RE.search(n):
        return "edible"
    if FISH_NAME_RE.search(n):
        return "fish"
    if re.search(r"\bturtle\b", n):  # turtle mobs (soup already caught by edible)
        return "nonitem"
    # Loot is only ever a held item — a name match on a *block* (UA's driftwood wood
    # set, tooth brick set, storage chests) is a building block, not a fished oddment.
    if kind == "item" and LOOT_NAME_RE.search(n):
        return "loot"
    return "nonitem"


def loot_kind(name: str) -> str:
    """Split a loot item into junk / treasure / crate (feeds SEA_SPEC §4.4 pools)."""
    n = name.lower()
    if CRATE_RE.search(n):
        return "crate"
    if TREASURE_RE.search(n):
        return "treasure"
    return "junk"


CATEGORY_ORDER = [
    ("fish", "Fish species"),
    ("edible", "Edible — cooked / prepared (overlaps lane 03)"),
    ("bait_tackle", "Bait & tackle"),
    ("gear", "Rods & gear"),
    ("loot", "Loot — junk / treasure / crate"),
    ("decor", "Decor — mounts / corals / aquaria"),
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
            catch_tags = sorted(t for t in all_tags if CATCH_TAG_WORDS.search(t))
            category = categorize(r["modid"], r["kind"], r["name"], r["id"], set(all_tags))
            lk = loot_kind(r["name"]) if category == "loot" else ""
            rows.append({**r, "category": category, "loot_kind": lk,
                         "catch_tags": ";".join(catch_tags)})

    # catches.csv (everything, with category)
    out_csv = CATALOG_DIR / "catches.csv"
    with out_csv.open("w", newline="", encoding="utf-8") as fh:
        w = csv.DictWriter(
            fh, fieldnames=["modid", "kind", "id", "name", "category", "loot_kind", "catch_tags"])
        w.writeheader()
        for r in sorted(rows, key=lambda r: (r["category"], r["modid"], r["id"])):
            w.writerow({k: r[k] for k in w.fieldnames})

    # CATCHES.md (grouped, catch categories only)
    by_cat: dict[str, list] = defaultdict(list)
    for r in rows:
        by_cat[r["category"]].append(r)
    counts = {cat: len(items) for cat, items in by_cat.items()}

    md = ["# Catch view — Lane 02 fishing & oceans", "",
          "Generated by `sea/scripts/classify_catch.py`. **Heuristic** (mod item-tags "
          "+ name patterns) — a design aid for the §4 catch matrix and §5 reward tiers, "
          "not in-game truth. Rarity is authored, not scraped: see "
          "[RARE_INGREDIENTS.md](../../RARE_INGREDIENTS.md). Re-run after the mod set "
          "changes.", "",
          "| category | count |", "|----------|------:|"]
    for cat, label in CATEGORY_ORDER:
        md.append(f"| {label} | {counts.get(cat, 0)} |")
    md.append(f"| _non-item (ships/blocks/metals/gear)_ | {counts.get('nonitem', 0)} |")
    md.append("")

    for cat, label in CATEGORY_ORDER:
        items = sorted(by_cat.get(cat, []), key=lambda r: (r["modid"], r["name"].lower()))
        if not items:
            continue
        if cat == "loot":
            md += [f"## {label} ({len(items)})", ""]
            for lk in ("junk", "treasure", "crate"):
                sub = [r for r in items if r["loot_kind"] == lk]
                if not sub:
                    continue
                md += [f"### {lk} ({len(sub)})", "", "| mod | id | name |", "|-----|----|------|"]
                for r in sub:
                    nm = r["name"].replace("|", "\\|")
                    md.append(f"| {r['modid']} | `{r['id']}` | {nm} |")
                md.append("")
            continue
        md += [f"## {label} ({len(items)})", "", "| mod | id | name |", "|-----|----|------|"]
        for r in items:
            nm = r["name"].replace("|", "\\|")
            md.append(f"| {r['modid']} | `{r['id']}` | {nm} |")
        md.append("")

    (CATALOG_DIR / "CATCHES.md").write_text("\n".join(md) + "\n", encoding="utf-8")

    total_catch = sum(counts.get(c, 0) for c, _ in CATEGORY_ORDER)
    print(f"classified {len(rows)} entries: {total_catch} catch-relevant, "
          f"{counts.get('nonitem', 0)} non-item → {CATALOG_DIR}")
    for cat, label in CATEGORY_ORDER:
        print(f"  {label:44} {counts.get(cat, 0)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
