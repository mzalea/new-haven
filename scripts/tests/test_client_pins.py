import importlib.util
from pathlib import Path
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("pins", ROOT / "scripts/ci/verify-client-pins.py")
pins = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(pins)


class ClientPinTests(unittest.TestCase):
    def test_repo_pins_are_exact_and_identical_between_channels(self):
        generator = (ROOT / "scripts/gen-client-pack.sh").read_text()
        beta = pins.expected_pins(generator, (ROOT / "server/beta/compose.yml").read_text())
        prod = pins.expected_pins(generator, (ROOT / "server/compose.yml").read_text())
        self.assertEqual(beta, prod)
        self.assertGreater(len(beta), 100)

    def test_server_only_slugs_come_from_the_generator(self):
        generator = 'CLIENT_ONLY=()\nSHADERPACKS=()\nRESOURCEPACKS=()\nEXCLUDE_SERVER_ONLY="spark cobblegen"\n'
        compose = ("      MODRINTH_PROJECTS: |\n"
                   "        create:abcdefgh\n"
                   "        spark:v5qtqRQi\n"
                   "        cobblegen:K4IinUMI\n")
        self.assertEqual(pins.expected_pins(generator, compose), {"create": "abcdefgh"})
        with self.assertRaisesRegex(ValueError, "EXCLUDE_SERVER_ONLY"):
            pins.expected_pins(generator.replace("EXCLUDE_SERVER_ONLY", "X"), compose)

    def test_repo_server_only_mods_are_not_expected_on_the_client(self):
        generator = (ROOT / "scripts/gen-client-pack.sh").read_text()
        expected = pins.expected_pins(generator, (ROOT / "server/compose.yml").read_text())
        for slug in ("bluemap", "chunky", "servercore", "spark", "cobblegen"):
            self.assertNotIn(slug, expected)

    def test_implicit_dependency_missing_mod_and_resolved_version_drift_fail(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "mods").mkdir()
            metadata = root / "mods/example.pw.toml"
            metadata.write_text('[update.modrinth]\nversion="abcdefgh"\n')
            self.assertEqual(pins.verify(root, {"example": "abcdefgh"}), 1)
            for expected in ({}, {"example": "different"}, {"example": "abcdefgh", "missing": "12345678"}):
                with self.subTest(expected=expected), self.assertRaises(ValueError):
                    pins.verify(root, expected)

    def test_resource_pack_metafiles_are_pinned_too(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "resourcepacks").mkdir()
            (root / "resourcepacks/better-leaves.pw.toml").write_text('[update.modrinth]\nversion="w4ReEpuG"\n')
            self.assertEqual(pins.verify(root, {"better-leaves": "w4ReEpuG"}), 1)
            with self.assertRaisesRegex(ValueError, "extra=\\['better-leaves'\\]"):
                pins.verify(root, {})

    def test_seed_game_version_must_match_compose(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "pack.toml").write_text('[versions]\nminecraft="1.21.1"\nneoforge="21.1.235"\n')
            compose = '      VERSION: "1.21.1"\n      NEOFORGE_VERSION: "21.1.235"\n'
            pins.verify_game_versions(root, compose)
            with self.assertRaisesRegex(ValueError, "update the seed"):
                pins.verify_game_versions(root, compose.replace("235", "236"))


if __name__ == "__main__":
    unittest.main()
