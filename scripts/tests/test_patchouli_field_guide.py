import json
import unittest
from pathlib import Path


class PatchouliFieldGuideTest(unittest.TestCase):
    def test_recipe_uses_patchouli_1_21_book_component(self):
        root = Path(__file__).resolve().parents[2]
        path = root / "pack/datapacks/newhaven_field_guide/data/newhaven/recipe/field_guide_book.json"
        recipe = json.loads(path.read_text())

        self.assertEqual(recipe["result"]["id"], "patchouli:guide_book")
        self.assertEqual(recipe["result"]["components"], {
            "patchouli:book": "newhaven:field_guide",
        })


if __name__ == "__main__":
    unittest.main()
