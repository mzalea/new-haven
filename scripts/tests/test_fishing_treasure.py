"""Regression guard for New Haven's fishing-treasure saddle bonus."""

import json
import unittest
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
TREASURE_TABLE = (
    REPO_ROOT
    / "pack/datapacks/zz_newhaven_loot_cleanup/data/minecraft/loot_table/gameplay/fishing/treasure.json"
)
VANILLA_TREASURE = {
    "minecraft:name_tag",
    "minecraft:saddle",
    "minecraft:bow",
    "minecraft:fishing_rod",
    "minecraft:book",
    "minecraft:nautilus_shell",
}


class FishingTreasureTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with TREASURE_TABLE.open(encoding="utf-8") as handle:
            cls.table = json.load(handle)

    def test_vanilla_treasure_pool_is_preserved(self):
        entries = self.table["pools"][0]["entries"]
        self.assertEqual({entry["name"] for entry in entries}, VANILLA_TREASURE)
        self.assertEqual(self.table["pools"][0]["rolls"], 1.0)

    def test_saddle_bonus_is_independent_and_rare(self):
        bonus_pool = self.table["pools"][1]
        self.assertEqual(bonus_pool["rolls"], 1.0)
        self.assertEqual(len(bonus_pool["entries"]), 1)

        saddle = bonus_pool["entries"][0]
        self.assertEqual(saddle["name"], "minecraft:saddle")
        self.assertEqual(
            saddle["conditions"],
            [{"condition": "minecraft:random_chance", "chance": 0.1}],
        )


if __name__ == "__main__":
    unittest.main()
