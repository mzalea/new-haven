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
        # gen-client-pack.sh decides what players install
        self.assertEqual(classify(["scripts/gen-client-pack.sh"]), "full")

    def test_manifest_tooling_is_never_a_noop(self) -> None:
        # mod-manifest.py decides which mods ship
        self.assertEqual(classify(["scripts/ci/mod-manifest.py"]), "full")

    def test_client_tree_is_never_a_noop(self) -> None:
        self.assertEqual(classify(["client/config/jei/blacklist.json"]), "full")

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



class WorkflowWiringTests(unittest.TestCase):
    """Both channels must classify through the same script, and prod must gate on it."""

    def _workflow(self, name: str) -> str:
        return (ROOT / ".github" / "workflows" / name).read_text(encoding="utf-8")

    def test_both_channels_use_the_shared_classifier(self) -> None:
        for name in ("deploy-beta.yml", "deploy-prod.yml"):
            self.assertIn("scripts/ci/classify-change.py", self._workflow(name), name)

    def test_neither_channel_keeps_its_own_inline_classifier(self) -> None:
        # the inline rules drifted out of sync once already by simply never
        # existing on prod; a second copy must not reappear
        for name in ("deploy-beta.yml", "deploy-prod.yml"):
            body = self._workflow(name)
            self.assertNotIn("only_datapacks", body, name)
            self.assertNotIn("all_nonship", body, name)

    def test_prod_restarts_only_on_a_full_change(self) -> None:
        # `!= noop` would send a datapack-only promotion down the restart path,
        # which is the exact cost reload-datapacks exists to avoid. The expensive
        # smoke job must be skipped on the same terms, not just the deploy.
        body = self._workflow("deploy-prod.yml")
        for job in ("client-join-smoke:", "deploy-prod:"):
            section = body.split(f"\n  {job}", 1)[1].split("runs-on:", 1)[0]
            self.assertIn("needs.detect.outputs.mode == 'full'", section, job)
            self.assertNotIn("mode != 'noop'", section, job)

    def test_prod_detect_refuses_an_unrecognised_mode(self) -> None:
        # every prod job selects on an exact mode, so an unknown value would skip
        # all of them and promote nothing at all, silently.
        detect = self._workflow("deploy-prod.yml").split("\n  client-join-smoke:", 1)[0]
        self.assertIn("full|datapack|noop", detect)

    def test_prod_reloads_datapacks_instead_of_restarting(self) -> None:
        body = self._workflow("deploy-prod.yml")
        self.assertIn("reload-datapacks:", body)
        job = self._reload_job(body)
        self.assertIn("needs.detect.outputs.mode == 'datapack'", job)
        # the script must reach the VPS, or the reload runs a stale copy of it
        self.assertIn("scripts/deploy/silent-reload.sh scripts/deploy/lib-safe-restart.sh", job)
        self.assertIn("silent-reload.sh' prod", job)
        # and the datapacks themselves must be mirrored, deletions included
        self.assertIn("--delete", job)
        self.assertIn("pack/datapacks/", job)

    def test_prod_datapack_reload_advances_the_deploy_marker(self) -> None:
        # pack/datapacks is a MANAGED_TREE in verify-delivery.py, compared against git
        # at the marker's revision. Mirroring new datapacks without advancing the
        # marker is permanent managed-drift, which blocks the next promotion.
        job = self._reload_job(self._workflow("deploy-prod.yml"))
        # silent-reload.sh writes the marker itself, after the reload is confirmed
        # against the live console. The workflow's job is to hand it the same
        # NH_SOURCE_* / NH_VERSION contract the full deploy's activate leg gets --
        # without a source SHA the script logs a warning and records nothing.
        for var in ("NH_SOURCE_SHA=", "NH_SOURCE_TREE_SHA=", "NH_VERSION=",
                    "NH_SOURCE_KIND=github", "NH_WORKFLOW_RUN_ID="):
            self.assertIn(var, job, var)

    def test_prod_datapack_reload_refuses_a_quarantined_or_unhealthy_prod(self) -> None:
        # this lane has no stopped window and no quarantine baton, so there is
        # nothing to recover with if it operates on a broken prod
        job = self._reload_job(self._workflow("deploy-prod.yml"))
        self.assertIn(".newhaven-handoff-failure.json", job)
        self.assertIn("State.Health.Status", job)
        # guarded before the first byte is written, not only before the marker write
        self.assertLess(job.index("refusing to reload datapacks"), job.index("rsync"))

    def test_beta_hands_the_reload_a_revision_to_record(self) -> None:
        # beta's reload had no NH_SOURCE_* at all, so the marker never moved and
        # verify-delivery.py went on resolving drift against a revision beta was no
        # longer running. Same contract as prod, minus the SSH hop.
        body = self._workflow("deploy-beta.yml")
        step = body.split("- name: Silent reload", 1)[1].split("- name:", 1)[0]
        self.assertIn("NH_SOURCE_SHA:", step)
        self.assertIn("NH_WORKFLOW_RUN_ID:", step)

    def _reload_job(self, body: str) -> str:
        return body.split("\n  reload-datapacks:", 1)[1].split("\n  record-noop:", 1)[0]

    def test_prod_records_a_noop_promotion_instead_of_leaving_the_marker_stale(self) -> None:
        body = self._workflow("deploy-prod.yml")
        self.assertIn("record-noop:", body)
        job = body.split("\n  record-noop:", 1)[1]
        self.assertIn("needs.detect.outputs.mode == 'noop'", job)
        self.assertIn("record-noop.sh' prod", job)
        # The refusal guards moved into the shared script when beta started using
        # it too; assert them where they now live rather than dropping the cover.
        script = (ROOT / "scripts" / "deploy" / "record-noop.sh").read_text(encoding="utf-8")
        self.assertIn("refusing to refresh the marker", script)
        self.assertIn(".newhaven-handoff-failure.json", script)

if __name__ == "__main__":
    unittest.main()
