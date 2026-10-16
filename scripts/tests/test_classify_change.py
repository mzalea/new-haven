"""Change classification decides whether a push restarts a live server.

Guessing wrong toward "skip" silently ships nothing; guessing wrong toward
"full" only costs a restart. Every ambiguous case must therefore land on full.
"""
from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location(
    "classify_change", ROOT / "scripts" / "ci" / "classify-change.py")
assert SPEC and SPEC.loader
classify_change = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(classify_change)
classify = classify_change.classify


class ClassifyTests(unittest.TestCase):
    def test_empty_or_indeterminate_diff_is_full(self) -> None:
        self.assertEqual(classify([]), "full")
        self.assertEqual(classify(["", "   "]), "full")

    def test_mod_source_is_full(self) -> None:
        self.assertEqual(classify(["mods/newhaven-core/src/Main.java"]), "full")

    def test_compose_is_full(self) -> None:
        self.assertEqual(classify(["server/compose.yml"]), "full")

    def test_plain_datapack_is_a_silent_reload(self) -> None:
        self.assertEqual(classify(["pack/datapacks/zz_newhaven_diet/data/x/recipe/a.json"]),
                         "datapack")

    def test_worldgen_datapack_still_needs_a_restart(self) -> None:
        for path in (
            "pack/datapacks/zz_newhaven_structures/data/m/worldgen/structure_set/s.json",
            "pack/datapacks/x/data/m/dimension_type/d.json",
            "pack/datapacks/x/data/m/biome_modifier/b.json",
        ):
            self.assertEqual(classify([path]), "full", path)

    def test_datapack_mixed_with_shipping_content_is_full(self) -> None:
        self.assertEqual(
            classify(["pack/datapacks/x/data/m/recipe/a.json", "mods/tempo/src/T.java"]),
            "full")

    def test_datapack_alongside_non_shipping_paths_still_reloads(self) -> None:
        self.assertEqual(
            classify(["pack/datapacks/x/data/m/recipe/a.json", "docs/modlist.md"]),
            "datapack")

    def test_docs_and_dashboard_are_a_noop(self) -> None:
        self.assertEqual(classify(["docs/delivery.md",
                                   "apps/pipeline-dashboard/src/evaluate.ts"]), "noop")

    def test_deploy_mechanics_and_tests_are_a_noop(self) -> None:
        # how a deploy runs is not what the running server runs, and the VPS copy
        # is rsynced at the start of the next deploy
        self.assertEqual(classify(["scripts/deploy/lib-safe-restart.sh",
                                   "scripts/tests/test_handoff.py"]), "noop")

    def test_client_pack_generator_is_never_a_noop(self) -> None:
        # gen-client-pack.sh decides what players install, so the pack must publish
        self.assertEqual(classify(["scripts/gen-client-pack.sh"]), "client")

    def test_manifest_tooling_is_never_a_noop(self) -> None:
        # mod-manifest.py decides which mods ship
        self.assertEqual(classify(["scripts/ci/mod-manifest.py"]), "full")

    def test_client_tree_is_never_a_noop(self) -> None:
        self.assertEqual(classify(["client/config/jei/blacklist.json"]), "client")

    def test_the_distant_horizons_change_needs_no_restart(self) -> None:
        # the real change set from #326: client config, a client-only vendored jar,
        # the pack version, the pack generator and generated docs
        self.assertEqual(classify([
            "client/config/DistantHorizons.toml",
            "client/mods-client.md",
            "client/settings.md",
            "docs/modlist.md",
            "docs/modlists/modlist.csv",
            "mods-vendored/PATCHES.md",
            "mods-vendored/irisscalefix-1.3.1.jar",
            "pack/version.toml",
            "scripts/gen-client-pack.sh",
            "scripts/gen-modlists.py",
            "scripts/tests/test_dh_client_update.py",
        ]), "client")

    def test_a_vendored_jar_the_server_mounts_is_full(self) -> None:
        # read from the real composes: backpacked is both-sided and bind-mounted
        self.assertEqual(classify(["mods-vendored/backpacked-neoforge-1.21.1-3.0.5.jar"]), "full")
        self.assertEqual(classify(["mods-vendored/enhancedmobcap-1.0.0.jar"]), "full")

    def test_the_real_composes_mount_the_server_vendored_jars(self) -> None:
        jars = classify_change.server_vendored_jars()
        self.assertIsNotNone(jars)
        self.assertIn("letsdo-vinery-neoforge-1.5.3-nh1.jar", jars)
        self.assertNotIn("irisscalefix-1.3.1.jar", jars)

    def test_an_unreadable_compose_makes_every_vendored_jar_full(self) -> None:
        missing = (ROOT / "server" / "compose.yml", ROOT / "no-such-compose.yml")
        self.assertIsNone(classify_change.server_vendored_jars(missing))
        self.assertEqual(classify(["mods-vendored/irisscalefix-1.3.1.jar"], missing), "full")
        # client/ does not depend on the mounts, so it is still client-only
        self.assertEqual(classify(["client/config/x.toml"], missing), "client")

    def test_client_mixed_with_server_content_is_full(self) -> None:
        for other in ("mods/tempo/src/T.java", "server/compose.yml",
                      "server/config-overrides/x.toml", "scripts/ci/mod-manifest.py"):
            self.assertEqual(classify(["client/config/x.toml", other]), "full", other)

    def test_client_mixed_with_a_datapack_is_full(self) -> None:
        # one mode per push; the pack publish and the reload are separate lanes
        self.assertEqual(classify(["client/config/x.toml",
                                   "pack/datapacks/x/data/m/recipe/a.json"]), "full")

    def test_the_classifier_itself_is_a_noop(self) -> None:
        # it picks how a push is delivered, not what either side runs
        self.assertEqual(classify(["scripts/ci/classify-change.py",
                                   ".github/workflows/deploy-prod.yml"]), "noop")

    def test_the_three_transparency_commits_are_a_noop(self) -> None:
        # the real change set from #282, #283 and #284
        self.assertEqual(classify([
            "apps/pipeline-dashboard/src/collect.ts",
            "apps/pipeline-dashboard/web-src/app.ts",
            "apps/pipeline-dashboard/web/styles.css",
            "scripts/deploy/beta-deploy.sh",
            "scripts/deploy/lib-safe-restart.sh",
            "scripts/deploy/prod-deploy.sh",
            "scripts/deploy/write-status-marker.py",
            "scripts/tests/test_handoff.py",
        ]), "noop")




if __name__ == "__main__":
    unittest.main()
