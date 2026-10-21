"""Resolution guard for the newhaven-cooking-v1 baseline datapack (issue #97).

The cooking datapack ships the first catch-to-kitchen layer: four meals that a
mod (Farmer's Delight / Ocean's Delight) already knows how to cook, re-authored
at the mod's own recipe path so each one now REQUIRES a regional New Haven catch
as an extra ingredient. It also ships the four `#newhaven:*_fish` region tags the
recipes gate on.

This test asserts the whole layer resolves against what actually ships:

  (a) Every recipe result id and every literal `item` ingredient is a real,
      registered item in the pinned mod set. The registry below is transcribed
      from the shipped jars (FarmersDelight-1.21.1-1.3.2, oceansdelight 1.0.4,
      Aquaculture 2.7.21, Upgrade Aquatic 3ZycbXog) and the vanilla item set the
      recipes touch — the ground truth a CI runner can check without a server.

  (b) Every `#newhaven:*_fish` tag a recipe references is defined by this
      datapack, is non-empty, and every fish it lists is actually catchable —
      i.e. appears in the #128 fishing loot table (fish.json). A gate the player
      can never satisfy is a broken recipe.

  (c) Every mod/vanilla `#c:...`/`#minecraft:...` tag a recipe references is one
      the base (un-gated) mod recipe already used, so it is guaranteed to exist
      wherever the mod is loaded.

  (d) The datapack is structurally shippable: 1.21.1 pack_format, 1.21.1
      directory casing (`tags/item`, `recipe/...`), and clean JSON.
"""
import json
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
COOKING_PACK = REPO_ROOT / "pack/datapacks/newhaven-cooking-v1"
FISHING_PACK = REPO_ROOT / "pack/datapacks/newhaven-fishing-v1"
FISH_TABLE = FISHING_PACK / "data/aquaculture/loot_table/gameplay/fishing/fish.json"

# Items registered by the pinned mods (transcribed from the shipped jars) plus
# every vanilla item the surviving recipes reference. Every literal `item` id and
# every recipe `result` id must be in this set.
KNOWN_ITEMS = {
    # Farmer's Delight (FarmersDelight-1.21.1-1.3.2.jar)
    "farmersdelight:tomato_sauce",
    "farmersdelight:cod_slice",
    "farmersdelight:cooked_rice",
    "farmersdelight:fish_stew",
    "farmersdelight:mushroom_rice",
    # Ocean's Delight (oceansdelight-neoforge-1.0.4-1.21.1.jar)
    "oceansdelight:fugu_slice",
    "oceansdelight:fugu_roll",
    "oceansdelight:kelp_encrusted_cod",
    # Naturalist 2.0.2 / 5VOUtmLM (registered plain item, inspected in the pinned jar)
    "naturalist:fat",
    # Vanilla items the recipes touch
    "minecraft:brown_mushroom",
    "minecraft:red_mushroom",
    "minecraft:carrot",
    "minecraft:potato",
    "minecraft:kelp",
    "minecraft:candle",
    "minecraft:torch",
    "minecraft:string",
    "minecraft:stick",
}

# Tags the base (un-gated) mod recipes already consumed. Because the mod ships a
# recipe using these, the tag is guaranteed present wherever the mod is loaded.
KNOWN_EXTERNAL_TAGS = {
    "c:foods/safe_raw_fish",
    "c:crops/onion",
    "c:crops/rice",
    "c:eggs",
}

# The four region tags this datapack defines and the recipes gate on.
REGION_TAGS = {
    "newhaven:cave_fish",
    "newhaven:deep_fish",
    "newhaven:reef_fish",
    "newhaven:wetland_fish",
}


def _iter_recipe_files():
    for path in (COOKING_PACK / "data").rglob("*.json"):
        if "/recipe/" in path.as_posix():
            yield path


def _collect_item_names(node):
    """Yield every loot-entry `name` (the item id) in a loot table."""
    if isinstance(node, dict):
        if node.get("type") == "minecraft:item" and isinstance(node.get("name"), str):
            yield node["name"]
        for value in node.values():
            yield from _collect_item_names(value)
    elif isinstance(node, list):
        for value in node:
            yield from _collect_item_names(value)


def _walk_ingredients(node, items, tags):
    """Collect literal item ids and tag ids from a recipe ingredient tree.

    Handles bare `{item}` / `{tag}` leaves and `neoforge:compound` children.
    """
    if isinstance(node, dict):
        if isinstance(node.get("item"), str):
            items.add(node["item"])
        if isinstance(node.get("tag"), str):
            tags.add(node["tag"])
        for value in node.values():
            _walk_ingredients(value, items, tags)
    elif isinstance(node, list):
        for value in node:
            _walk_ingredients(value, items, tags)


class CookingBaselineTest(unittest.TestCase):
    def test_datapack_present(self):
        self.assertTrue(COOKING_PACK.is_dir(), f"missing datapack: {COOKING_PACK}")

    def test_all_datapack_json_parses(self):
        json_files = list(COOKING_PACK.rglob("*.json")) + [COOKING_PACK / "pack.mcmeta"]
        self.assertTrue(json_files, "no JSON files found in newhaven-cooking-v1")
        for path in json_files:
            with self.subTest(path=str(path.relative_to(REPO_ROOT))):
                with path.open(encoding="utf-8") as handle:
                    json.load(handle)

    def test_pack_format_is_1_21_1(self):
        with (COOKING_PACK / "pack.mcmeta").open(encoding="utf-8") as handle:
            meta = json.load(handle)
        self.assertEqual(
            meta["pack"]["pack_format"], 48, "1.21.1 datapacks use pack_format 48"
        )

    def test_directory_casing_is_1_21_1(self):
        """1.21.1 flattened to singular dirs: `tags/item`, `recipe/...`, `loot_table`."""
        legacy = []
        for path in COOKING_PACK.rglob("*.json"):
            parts = path.relative_to(COOKING_PACK).parts
            # Check resource-type directories, not valid nested IDs such as advancement/recipes/.
            if len(parts) < 3 or parts[0] != "data":
                continue
            resource_type = parts[2]
            if resource_type in ("recipes", "loot_tables") or (
                resource_type == "tags" and len(parts) > 3 and parts[3] == "items"
            ):
                legacy.append(str(path.relative_to(REPO_ROOT)))
        self.assertEqual(legacy, [], f"pre-1.21 directory casing: {legacy}")

    def test_every_recipe_result_and_item_is_registered(self):
        offenders = []
        for path in _iter_recipe_files():
            with path.open(encoding="utf-8") as handle:
                recipe = json.load(handle)
            rel = path.relative_to(REPO_ROOT)

            result = recipe.get("result", {})
            result_id = result.get("id") if isinstance(result, dict) else None
            if result_id and result_id not in KNOWN_ITEMS:
                offenders.append(f"{rel}: unknown result {result_id}")

            items, _tags = set(), set()
            _walk_ingredients(recipe.get("ingredients", []), items, _tags)
            for item in items:
                if item not in KNOWN_ITEMS:
                    offenders.append(f"{rel}: unknown item {item}")
        self.assertEqual(offenders, [], f"unresolved item ids: {offenders}")

    def test_every_tag_reference_resolves(self):
        """Region tags must be datapack-defined; external tags must be known."""
        offenders = []
        for path in _iter_recipe_files():
            with path.open(encoding="utf-8") as handle:
                recipe = json.load(handle)
            rel = path.relative_to(REPO_ROOT)
            _items, tags = set(), set()
            _walk_ingredients(recipe.get("ingredients", []), _items, tags)
            for tag in tags:
                if tag.startswith("newhaven:"):
                    if tag not in REGION_TAGS:
                        offenders.append(f"{rel}: unknown region tag {tag}")
                elif tag not in KNOWN_EXTERNAL_TAGS:
                    offenders.append(f"{rel}: unvetted external tag {tag}")
        self.assertEqual(offenders, [], f"unresolved tags: {offenders}")

    def test_region_tags_defined_and_nonempty(self):
        for tag in REGION_TAGS:
            _ns, name = tag.split(":")
            path = COOKING_PACK / "data/newhaven/tags/item" / f"{name}.json"
            self.assertTrue(path.is_file(), f"missing region tag file: {path}")
            with path.open(encoding="utf-8") as handle:
                values = json.load(handle).get("values")
            self.assertTrue(values, f"region tag {tag} must be non-empty")

    def test_region_tag_fish_are_catchable(self):
        """Every fish a region tag lists must appear in the #128 fishing table."""
        with FISH_TABLE.open(encoding="utf-8") as handle:
            catchable = set(_collect_item_names(json.load(handle)))
        offenders = []
        for tag in REGION_TAGS:
            _ns, name = tag.split(":")
            path = COOKING_PACK / "data/newhaven/tags/item" / f"{name}.json"
            with path.open(encoding="utf-8") as handle:
                for fish in json.load(handle)["values"]:
                    if fish not in catchable:
                        offenders.append(f"{tag}: {fish} not catchable in fish.json")
        self.assertEqual(offenders, [], f"uncatchable gated fish: {offenders}")

    def test_every_region_tag_is_used_by_a_recipe(self):
        """No dead region tag: each defined tag must gate a shipped recipe."""
        used = set()
        for path in _iter_recipe_files():
            with path.open(encoding="utf-8") as handle:
                recipe = json.load(handle)
            _items, tags = set(), set()
            _walk_ingredients(recipe.get("ingredients", []), _items, tags)
            used |= {t for t in tags if t.startswith("newhaven:")}
        unused = REGION_TAGS - used
        self.assertEqual(unused, set(), f"region tags defined but never gated: {unused}")


if __name__ == "__main__":
    unittest.main()
