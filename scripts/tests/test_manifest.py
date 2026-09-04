from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("mod_manifest", ROOT / "scripts" / "ci" / "mod-manifest.py")
assert SPEC and SPEC.loader
mod_manifest = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(mod_manifest)

MANIFEST = ROOT / "mods" / "manifest.toml"


class ManifestTests(unittest.TestCase):
    def setUp(self) -> None:
        self.mods = mod_manifest.load(MANIFEST)

    def test_repo_manifest_verifies_clean(self) -> None:
        self.assertEqual(mod_manifest.verify(self.mods, ROOT), [])

    def test_ci_matrix_matches_gradle_mods(self) -> None:
        ci_mods = set(mod_manifest.select(self.mods, ["ci"]))
        gradle_mods = {
            child.name
            for child in (ROOT / "mods").iterdir()
            if (child / "gradlew").is_file()
        }
        self.assertEqual(ci_mods, gradle_mods)

    def test_deploy_sets_are_buildable(self) -> None:
        for lane in ("deploy_beta", "deploy_prod"):
            for mod in mod_manifest.select(self.mods, [lane]):
                entry = self.mods[mod]
                self.assertTrue(
                    entry.get("ci") or entry.get("prebuilt"),
                    f"{mod} is {lane} but neither ci nor prebuilt",
                )

    def test_deploy_sets_are_not_empty(self) -> None:
        self.assertTrue(mod_manifest.select(self.mods, ["deploy_beta"]))
        self.assertTrue(mod_manifest.select(self.mods, ["deploy_prod"]))

    def test_client_mods_name_their_jar(self) -> None:
        for mod in mod_manifest.select(self.mods, ["client"]):
            jar = self.mods[mod].get("jar", "")
            self.assertTrue(jar.endswith(".jar"), f"{mod}: client set but jar={jar!r}")

    def test_negated_flag_selection(self) -> None:
        client_build = mod_manifest.select(self.mods, ["client", "!prebuilt"])
        self.assertIn("newhaven-core", client_build)
        self.assertNotIn("newhaven-trees", client_build)

    def test_list_preserves_manifest_order(self) -> None:
        listed = mod_manifest.select(self.mods, ["ci"])
        manifest_order = [m for m in self.mods if self.mods[m].get("ci")]
        self.assertEqual(listed, manifest_order)


if __name__ == "__main__":
    unittest.main()
