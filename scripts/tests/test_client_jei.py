import importlib.util
import json
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
VALIDATOR_PATH = ROOT / "scripts" / "ci" / "validate-client-jei.py"
SOURCE = ROOT / "client" / "config" / "jei" / "blacklist.json"

SPEC = importlib.util.spec_from_file_location("validate_client_jei", VALIDATOR_PATH)
VALIDATOR = importlib.util.module_from_spec(SPEC)
assert SPEC.loader is not None
SPEC.loader.exec_module(VALIDATOR)


class JeiBlacklistSourceTests(unittest.TestCase):
    def test_tracked_source_is_valid(self):
        result = subprocess.run(
            ["python3", str(VALIDATOR_PATH)],
            cwd=ROOT,
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(result.returncode, 0, result.stderr + result.stdout)

    def test_header_is_version_2(self):
        data = json.loads(SOURCE.read_text(encoding="utf-8"))
        self.assertEqual(data[0], {"version": 2})

    def test_entries_are_strict_item_stack_hides(self):
        data = json.loads(SOURCE.read_text(encoding="utf-8"))
        for entry in data[1:]:
            self.assertEqual(set(entry), {"hide_mode", "ingredient"})
            self.assertIn(entry["hide_mode"], {"SINGLE", "WILDCARD"})
            ingredient = entry["ingredient"]
            self.assertEqual(set(ingredient), {"type", "id"})
            self.assertEqual(ingredient["type"], "item_stack")
            self.assertIn(":", ingredient["id"])


class JeiBlacklistValidatorTests(unittest.TestCase):
    def _write(self, doc) -> Path:
        handle = tempfile.NamedTemporaryFile(
            "w", suffix=".json", delete=False, encoding="utf-8"
        )
        json.dump(doc, handle)
        handle.close()
        return Path(handle.name)

    def _reject(self, doc, needle: str) -> None:
        path = self._write(doc)
        try:
            with self.assertRaises(ValueError) as ctx:
                VALIDATOR.validate_blacklist(path)
            self.assertIn(needle, str(ctx.exception))
        finally:
            path.unlink()

    def test_accepts_minimal_valid(self):
        path = self._write(
            [
                {"version": 2},
                {
                    "hide_mode": "WILDCARD",
                    "ingredient": {"type": "item_stack", "id": "create:schematic"},
                },
            ]
        )
        try:
            VALIDATOR.validate_blacklist(path)
        finally:
            path.unlink()

    def test_rejects_missing_header(self):
        self._reject(
            [{"hide_mode": "SINGLE", "ingredient": {"type": "item_stack", "id": "a:b"}}],
            "first element",
        )

    def test_rejects_wrong_version(self):
        self._reject([{"version": 1}], "first element")

    def test_rejects_bad_hide_mode(self):
        self._reject(
            [
                {"version": 2},
                {"hide_mode": "NOPE", "ingredient": {"type": "item_stack", "id": "a:b"}},
            ],
            "hide_mode",
        )

    def test_rejects_extra_entry_key(self):
        self._reject(
            [
                {"version": 2},
                {
                    "hide_mode": "SINGLE",
                    "ingredient": {"type": "item_stack", "id": "a:b"},
                    "note": "x",
                },
            ],
            "keys must be exactly",
        )

    def test_rejects_count_on_item(self):
        self._reject(
            [
                {"version": 2},
                {
                    "hide_mode": "SINGLE",
                    "ingredient": {"type": "item_stack", "id": "a:b", "count": 1},
                },
            ],
            "item_stack ingredient must be only",
        )

    def test_rejects_bare_id(self):
        self._reject(
            [
                {"version": 2},
                {"hide_mode": "SINGLE", "ingredient": {"type": "item_stack", "id": "x"}},
            ],
            "namespace:path",
        )

    def test_rejects_unknown_type(self):
        self._reject(
            [
                {"version": 2},
                {"hide_mode": "SINGLE", "ingredient": {"type": "potion", "id": "a:b"}},
            ],
            "ingredient.type",
        )

    def test_rejects_duplicate(self):
        self._reject(
            [
                {"version": 2},
                {"hide_mode": "SINGLE", "ingredient": {"type": "item_stack", "id": "a:b"}},
                {"hide_mode": "SINGLE", "ingredient": {"type": "item_stack", "id": "a:b"}},
            ],
            "duplicate",
        )

    def test_pack_copy_must_match_source(self):
        with tempfile.TemporaryDirectory() as temporary:
            pack = Path(temporary)
            (pack / "config" / "jei").mkdir(parents=True)
            copied = pack / "config" / "jei" / "blacklist.json"
            copied.write_text(SOURCE.read_text(encoding="utf-8"), encoding="utf-8")
            VALIDATOR.validate_pack_copy(pack)

            copied.write_text("[{\"version\":2}]", encoding="utf-8")
            with self.assertRaises(ValueError):
                VALIDATOR.validate_pack_copy(pack)

    def test_pack_copy_missing_fails(self):
        with tempfile.TemporaryDirectory() as temporary:
            with self.assertRaises(ValueError):
                VALIDATOR.validate_pack_copy(Path(temporary))


if __name__ == "__main__":
    unittest.main()
