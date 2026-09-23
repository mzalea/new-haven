import importlib.util
import unittest
from pathlib import Path


MODULE_PATH = Path(__file__).parents[1] / "ci" / "check-pack-version.py"
SPEC = importlib.util.spec_from_file_location("check_pack_version", MODULE_PATH)
assert SPEC and SPEC.loader
cpv = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(cpv)

CLIENT_MODS = ["newhaven-core", "tempo"]


class ClientVisibleTests(unittest.TestCase):
    def test_flags_the_client_visible_inputs(self) -> None:
        changed = [
            "client/modpack/pack.toml",
            "server/compose.yml",
            "server/beta/compose.yml",
            "scripts/gen-client-pack.sh",
            "mods/newhaven-core/src/Main.java",
            "mods/tempo/build.gradle",
        ]
        self.assertEqual(cpv.client_visible(changed, CLIENT_MODS), changed)

    def test_ignores_server_side_and_infra_paths(self) -> None:
        changed = [
            "pack/datapacks/zz_newhaven_diet/data/x.json",  # drift-proven, server-side
            "docs/delivery.md",
            ".github/workflows/ci.yml",
            "apps/pipeline-dashboard/src/collect.ts",
            "scripts/verify-delivery.py",
            "mods/newhaven-villagers/src/X.java",  # not a client mod in this fixture
            "server/config-overrides/mod.toml",
        ]
        self.assertEqual(cpv.client_visible(changed, CLIENT_MODS), [])

    def test_mod_name_is_anchored_not_prefix_matched(self) -> None:
        # "tempo" must not match "tempo-extras"
        self.assertEqual(cpv.client_visible(["mods/tempo-extras/x.java"], CLIENT_MODS), [])


class VersionParseTests(unittest.TestCase):
    def test_reads_the_version_string(self) -> None:
        content = '# pack identity\nversion = "0.4.0-midsummer.1"\nphase = "beta"\n'
        self.assertEqual(cpv.version_of(content), "0.4.0-midsummer.1")

    def test_missing_version_is_none(self) -> None:
        self.assertIsNone(cpv.version_of("phase = 'x'\n"))


if __name__ == "__main__":
    unittest.main()
