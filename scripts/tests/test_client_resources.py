import importlib.util
import json
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
VALIDATOR_PATH = ROOT / "scripts" / "ci" / "validate-client-resources.py"
SPEC = importlib.util.spec_from_file_location(
    "validate_client_resources", VALIDATOR_PATH
)
VALIDATOR = importlib.util.module_from_spec(SPEC)
assert SPEC.loader is not None
SPEC.loader.exec_module(VALIDATOR)


class ClientResourceTests(unittest.TestCase):
    def test_pack_owned_resource_overrides(self):
        result = subprocess.run(
            ["python3", "scripts/ci/validate-client-resources.py"],
            cwd=ROOT,
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(result.returncode, 0, result.stderr)

    def make_profile(self, root: Path) -> None:
        config = root / "config"
        config.mkdir(parents=True)
        shutil.copyfile(
            ROOT / "client" / "config" / "defaultoptions-common.toml",
            config / "defaultoptions-common.toml",
        )
        shutil.copytree(
            ROOT / "client" / "resourcepacks" / "newhaven-client-fixes",
            root / "resourcepacks" / "newhaven-client-fixes",
        )

    def test_fresh_profile_uses_resource_pack_journal_migration(self):
        with tempfile.TemporaryDirectory() as temporary:
            profile = Path(temporary)
            self.make_profile(profile)

            self.assertTrue(VALIDATOR.resource_pack_defaults_pending(profile))
            self.assertFalse((profile / "options.txt").exists())

    def test_existing_profile_preserves_options_and_migrates_once(self):
        with tempfile.TemporaryDirectory() as temporary:
            profile = Path(temporary)
            self.make_profile(profile)
            options = profile / "options.txt"
            original_options = 'gamma:0.75\nresourcePacks:["file/personal"]\n'
            options.write_text(original_options, encoding="utf-8")
            journal = profile / "defaultoptions.journal.json"
            journal.write_text(
                json.dumps({"journal": [{"id": "options"}, {"id": "key-mappings"}]}),
                encoding="utf-8",
            )

            self.assertTrue(VALIDATOR.resource_pack_defaults_pending(profile))
            self.assertEqual(options.read_text(encoding="utf-8"), original_options)

            journal.write_text(
                json.dumps({"journal": [{"id": "resource-packs"}]}),
                encoding="utf-8",
            )
            self.assertFalse(VALIDATOR.resource_pack_defaults_pending(profile))
            self.assertEqual(options.read_text(encoding="utf-8"), original_options)


class ShaderpackSelectionTests(unittest.TestCase):
    def make_pack(self, root: Path, bundled: str, selected: str) -> None:
        (root / "shaderpacks").mkdir(parents=True)
        (root / "config").mkdir()
        (root / "shaderpacks" / "sildurs.pw.toml").write_text(
            f'name = "Sildurs"\nfilename = "{bundled}"\nside = "client"\n', encoding="utf-8"
        )
        (root / "config" / "iris.properties").write_text(
            f"enableShaders=true\nshaderPack={selected}\n", encoding="utf-8"
        )

    def test_selected_shaderpack_must_be_bundled(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            self.make_pack(root, "Sildurs v1.20 Fancy.zip", "Sildurs v1.19 Fancy.zip")
            with self.assertRaisesRegex(ValueError, "not a bundled shaderpack"):
                VALIDATOR.validate_shaderpack_selection(root)

    def test_matching_shaderpack_passes(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            self.make_pack(root, "Sildurs v1.20 Fancy.zip", "Sildurs v1.20 Fancy.zip")
            VALIDATOR.validate_shaderpack_selection(root)


if __name__ == "__main__":
    unittest.main()
