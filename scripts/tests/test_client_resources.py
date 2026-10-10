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


class BundledResourcePackTests(unittest.TestCase):
    def make_pack(self, root: Path, bundled: str, enabled: list[str]) -> list[str]:
        (root / "resourcepacks").mkdir(parents=True)
        (root / "config").mkdir()
        (root / "resourcepacks" / "better-leaves.pw.toml").write_text(
            f'name = "Better Leaves"\nfilename = "{bundled}"\nside = "client"\n',
            encoding="utf-8",
        )
        config = root / "config" / "defaultoptions-common.toml"
        config.write_text(
            f"defaultResourcePacks = {json.dumps(enabled)}\n", encoding="utf-8"
        )
        return VALIDATOR.validate_activation_config(config)

    def test_repo_defaults_enable_fixes_first(self):
        configured = VALIDATOR.validate_activation_config(
            ROOT / "client" / "config" / "defaultoptions-common.toml"
        )
        self.assertEqual(configured[0], VALIDATOR.ENABLED_ID)
        self.assertIn("file/Better-Leaves-9.6.zip", configured)

    def test_enabled_pack_must_be_bundled_under_that_name(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            configured = self.make_pack(
                root,
                "Better-Leaves-9.7.zip",
                [VALIDATOR.ENABLED_ID, "file/Better-Leaves-9.6.zip"],
            )
            with self.assertRaisesRegex(ValueError, "differ"):
                VALIDATOR.validate_bundled_resource_packs(root, configured)

    def test_bundled_pack_must_be_enabled(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            configured = self.make_pack(
                root, "Better-Leaves-9.6.zip", [VALIDATOR.ENABLED_ID]
            )
            with self.assertRaisesRegex(ValueError, "bundled-not-enabled"):
                VALIDATOR.validate_bundled_resource_packs(root, configured)

    def test_matching_bundled_pack_passes(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            configured = self.make_pack(
                root,
                "Better-Leaves-9.6.zip",
                [VALIDATOR.ENABLED_ID, "file/Better-Leaves-9.6.zip"],
            )
            VALIDATOR.validate_bundled_resource_packs(root, configured)

    def test_fixes_must_come_first(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            with self.assertRaisesRegex(ValueError, "must start with"):
                self.make_pack(
                    root,
                    "Better-Leaves-9.6.zip",
                    ["file/Better-Leaves-9.6.zip", VALIDATOR.ENABLED_ID],
                )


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
