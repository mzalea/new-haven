"""Regression guard for the newhaven-fishing-v1 baseline datapack (issue #91).

Locks the two contracts the fishing baseline must never regress:

  (a) No Neptunium item appears in ANY newhaven-fishing-v1 loot table. The pack
      deliberately removes every Neptunium fishing route (fish/junk/neptunium and
      the lockbox), matching zz_newhaven_loot_cleanup + aquaculture-common.toml.

  (b) There is exactly ONE canonical chef/rare-fish tag contract. The datapack
      defines #newhaven:rare_fish, the FTB "Rare Catch" quest consumes that same
      tag, every fish it lists is actually catchable from fish.json, and the
      rival name (#newhaven:chef_fish) appears nowhere in the tree.

It also asserts every JSON file the datapack ships parses.
"""
import json
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
FISHING_PACK = REPO_ROOT / "pack/datapacks/newhaven-fishing-v1"
LOOT_DIR = FISHING_PACK / "data/aquaculture/loot_table"
RARE_FISH_TAG = FISHING_PACK / "data/newhaven/tags/item/rare_fish.json"
FISH_TABLE = LOOT_DIR / "gameplay/fishing/fish.json"
FTB_FISHING_QUEST = REPO_ROOT / "pack/config/ftbquests/quests/chapters/fishing.snbt"

CANONICAL_TAG = "#newhaven:rare_fish"
REJECTED_TAG = "#newhaven:chef_fish"


def _iter_strings(node):
    """Yield every string value anywhere in a nested JSON structure."""
    if isinstance(node, dict):
        for value in node.values():
            yield from _iter_strings(value)
    elif isinstance(node, list):
        for value in node:
            yield from _iter_strings(value)
    elif isinstance(node, str):
        yield node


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


class FishingBaselineTest(unittest.TestCase):
    def test_datapack_present(self):
        self.assertTrue(FISHING_PACK.is_dir(), f"missing datapack: {FISHING_PACK}")

    def test_all_datapack_json_parses(self):
        json_files = list(FISHING_PACK.rglob("*.json")) + [FISHING_PACK / "pack.mcmeta"]
        self.assertTrue(json_files, "no JSON files found in newhaven-fishing-v1")
        for path in json_files:
            with self.subTest(path=str(path.relative_to(REPO_ROOT))):
                with path.open(encoding="utf-8") as handle:
                    json.load(handle)

    def test_no_neptunium_anywhere_in_fishing_tables(self):
        """No Neptunium can be dropped by any fishing table.

        We inspect the ids that actually award items — loot-entry `name`s plus any
        `item`/`tag` references — not the `random_sequence` path, which legitimately
        contains the segment "neptunium" as the emptied table's own identifier.
        """
        offenders = []
        for path in LOOT_DIR.rglob("*.json"):
            with path.open(encoding="utf-8") as handle:
                data = json.load(handle)

            def _scan(node):
                if isinstance(node, dict):
                    for key, value in node.items():
                        if (
                            (key == "name" and node.get("type") == "minecraft:item")
                            or key in ("item", "tag")
                        ) and isinstance(value, str):
                            if "neptunium" in value.lower():
                                offenders.append(
                                    f"{path.relative_to(REPO_ROOT)}: {value}"
                                )
                        else:
                            _scan(value)
                elif isinstance(node, list):
                    for value in node:
                        _scan(value)

            _scan(data)
        self.assertEqual(
            offenders, [], f"Neptunium leaked into fishing loot tables: {offenders}"
        )

    def test_canonical_rare_fish_tag_resolves(self):
        self.assertTrue(RARE_FISH_TAG.is_file(), f"missing tag: {RARE_FISH_TAG}")
        with RARE_FISH_TAG.open(encoding="utf-8") as handle:
            tag = json.load(handle)
        values = tag.get("values")
        self.assertIsInstance(values, list, "rare_fish tag must have a values list")
        self.assertTrue(values, "rare_fish tag must not be empty")
        for value in values:
            self.assertIsInstance(value, str)
            self.assertIn(":", value, f"tag value is not a resource location: {value}")

    def test_rare_fish_entries_are_catchable(self):
        """Every fish in the tag must actually appear in the fish loot table."""
        with RARE_FISH_TAG.open(encoding="utf-8") as handle:
            tag_values = set(json.load(handle)["values"])
        with FISH_TABLE.open(encoding="utf-8") as handle:
            catchable = set(_collect_item_names(json.load(handle)))
        missing = tag_values - catchable
        self.assertEqual(
            missing, set(), f"rare_fish tag lists fish not catchable in fish.json: {missing}"
        )

    def test_ftb_quest_consumes_canonical_tag(self):
        text = FTB_FISHING_QUEST.read_text(encoding="utf-8")
        self.assertIn(
            CANONICAL_TAG,
            text,
            f"FTB fishing quest must consume {CANONICAL_TAG}",
        )

    def test_no_rival_chef_fish_tag_contract(self):
        """Exactly one contract: the rejected chef_fish name must appear nowhere."""
        search_roots = [FISHING_PACK, REPO_ROOT / "pack/config/ftbquests"]
        offenders = []
        for root in search_roots:
            for path in root.rglob("*"):
                if not path.is_file():
                    continue
                try:
                    text = path.read_text(encoding="utf-8")
                except (UnicodeDecodeError, OSError):
                    continue
                if REJECTED_TAG in text:
                    offenders.append(str(path.relative_to(REPO_ROOT)))
        self.assertEqual(
            offenders, [], f"rival tag {REJECTED_TAG} still referenced in: {offenders}"
        )


if __name__ == "__main__":
    unittest.main()
