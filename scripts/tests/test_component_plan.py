"""Git-history regression cases for selective deployment decisions and receipts."""
import copy
import importlib.util
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("component_plan", ROOT / "scripts/deploy/component-plan.py")
planner = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(planner)

COMPOSE = """services:
  minecraft:
    image: minecraft:test
    environment:
      VERSION: "1.21.1"
      NEOFORGE_VERSION: "21.1.235"
      MODRINTH_PROJECTS: |
        sodium:abcdefgh
        spark:12345678
      DATAPACKS: |
        /datapacks-src/example
"""
RECIPE = "pack/datapacks/example/data/example/recipe/sample.json"


class ComponentPlanTests(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.repo = Path(temporary.name) / "source"
        self.repo.mkdir()
        self.state_path = Path(temporary.name) / "receipt.json"
        self.git("init", "-q")
        self.write("server/compose.yml", COMPOSE + "  discord-bot:\n    image: bot:test\n")
        self.write("server/beta/compose.yml", COMPOSE)
        self.write("pack/version.toml", 'version = "test"\n')
        self.write("mods/manifest.toml", "\n".join(
            f'[mods.{mod}]\njar="{mod}.jar"\ndeploy_beta=true\ndeploy_prod=true\nclient=true\n'
            for mod in ("gooddog", "newhaven-core")))
        for mod in ("gooddog", "newhaven-core"):
            self.write(f"mods/{mod}/src/main/Example.java", "original")
            self.write(f"mods/{mod}/build/libs/{mod}.jar", "artifact")
        self.write("server/discord-bot/src/bot.ts", "original")
        self.write("client/config/settings.toml", "original")
        self.write("pack/datapacks/example/pack.mcmeta", '{}')
        self.write(RECIPE, '{}')
        self.initial = self.revision()
        plan = self.plan(self.initial, state=None)
        self.applied = self.save(plan, "server", "data", "client", "bot")

    def git(self, *args):
        env = {**os.environ, "GIT_AUTHOR_NAME": "Test", "GIT_COMMITTER_NAME": "Test",
               "GIT_AUTHOR_EMAIL": "test@example.invalid", "GIT_COMMITTER_EMAIL": "test@example.invalid"}
        return subprocess.check_output(["git", "-C", str(self.repo), *args], env=env, text=True).strip()

    def write(self, path, contents):
        target = self.repo / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(contents)

    def revision(self):
        self.git("add", ".")
        return self.git("commit-tree", self.git("write-tree"), "-m", "fixture")

    def plan(self, sha, *, state="applied", channel="prod", snapshot="none"):
        if state == "applied":
            state = self.applied
        return planner.make_plan(self.repo, sha, channel,
                                 {"state": copy.deepcopy(state), "quarantined": False}, snapshot)

    def save(self, plan, *components):
        return planner.record(self.state_path, plan, components, plan["source_sha"], "a" * 64, self.repo)

    def changed(self, *paths):
        for path in paths:
            self.write(path, "changed")
        return self.plan(self.revision())

    def actions(self, plan):
        return {name for name, value in plan["actions"].items() if value and name != "build_mods"}

    def test_bootstrap_is_full_and_snapshot_is_opt_in(self):
        plan = self.plan(self.initial, state=None)
        self.assertEqual(self.actions(plan), {"server", "data", "client", "bot", "smoke"})
        self.assertEqual(plan["world_snapshot"], "none")
        self.assertEqual(self.plan(self.initial, state=None, snapshot="stopped")["world_snapshot"], "stopped")

    def test_docs_advance_evaluation_without_rewriting_component_provenance(self):
        plan = self.changed("docs/runbook.md")
        self.assertEqual(self.actions(plan), set())
        self.assertEqual(plan["actions"]["build_mods"], [])
        result = self.save(plan)
        self.assertEqual(result["components"], self.applied["components"])
        self.assertEqual(result["evaluated_source"]["sha"], plan["source_sha"])
        planner.verify_evaluation(self.repo, plan["source_sha"], result, "prod")

    def test_bot_only(self):
        plan = self.changed("server/discord-bot/src/bot.ts")
        self.assertEqual(self.actions(plan), {"bot"})
        self.assertEqual(plan["actions"]["build_mods"], [])
        state = self.save(plan, "bot")
        self.assertEqual(state["components"]["server"], self.applied["components"]["server"])

    def test_new_bot_build_input_is_not_ignored(self):
        self.assertEqual(self.actions(self.changed("server/discord-bot/start.sh")), {"bot"})

    def test_client_only_has_smoke_but_no_restart(self):
        plan = self.changed("client/config/settings.toml")
        self.assertEqual(self.actions(plan), {"client", "smoke"})
        self.assertEqual(plan["actions"]["build_mods"], [])

    def test_server_config_only(self):
        self.assertEqual(self.actions(self.changed("server/config-overrides/example.toml")), {"server", "smoke"})

    def test_manifest_interpreter_changes_affect_server_and_client(self):
        self.assertEqual(self.actions(self.changed("scripts/ci/mod-manifest.py")), {"server", "client", "smoke"})

    def test_recipe_reload_and_mixed_bot_client_changes(self):
        self.assertEqual(self.actions(self.changed(RECIPE)), {"data", "reload"})
        self.assertEqual(self.actions(self.changed("server/discord-bot/src/bot.ts", "client/config/settings.toml")),
                         {"data", "reload", "bot", "client", "smoke"})

    def test_restart_absorbs_reload(self):
        plan = self.changed(RECIPE, "server/config-overrides/example.toml")
        self.assertEqual(self.actions(plan), {"server", "data", "smoke"})

    def test_function_and_pack_removal_require_restart(self):
        plan = self.changed("pack/datapacks/example/data/example/function/start.mcfunction")
        self.assertEqual(self.actions(plan), {"server", "data", "smoke"})
        (self.repo / "pack/datapacks/example/pack.mcmeta").unlink()
        self.assertTrue(self.plan(self.revision())["actions"]["server"])

    def test_reload_requires_existing_complete_packs(self):
        before = {RECIPE: "old", "pack/datapacks/example/pack.mcmeta": "same"}
        self.assertTrue(planner.reload_safe(before, {**before, RECIPE: "new"}))
        self.assertFalse(planner.reload_safe({}, {RECIPE: "new"}))
        self.assertFalse(planner.reload_safe(before, {RECIPE: "new"}))
        self.assertFalse(planner.reload_safe(before, {**before, "pack/datapacks/new/data/a/recipe/b.json": "new"}))

    def test_dependency_changes_build_dependency_before_dependent(self):
        plan = self.changed("mods/gooddog/src/main/Example.java")
        self.assertEqual(self.actions(plan), {"server", "client", "smoke"})
        self.assertEqual(plan["actions"]["build_mods"], ["gooddog", "newhaven-core"])
        plan = self.changed("mods/newhaven-core/buildSrc/logic.kts")
        self.assertEqual(plan["actions"]["build_mods"], ["gooddog", "newhaven-core"])

    def test_partial_success_keeps_failed_component_pending_on_unrelated_commit(self):
        plan = self.changed("server/discord-bot/src/bot.ts", "client/config/settings.toml")
        partial = self.save(plan, "client")
        for field in ("evaluated_source", "completed_at", "inputs_by_channel"):
            self.assertNotIn(field, partial)
        self.write("docs/runbook.md", "later")
        next_plan = self.plan(self.revision(), state=partial)
        self.assertEqual(self.actions(next_plan), {"bot"})
        completed = self.save(next_plan, "bot")
        self.assertEqual(completed["components"]["client"]["source_sha"], plan["source_sha"])

    def test_failed_deploy_is_not_hidden_by_later_docs_commit(self):
        self.changed("server/config-overrides/example.toml")
        self.assertTrue(self.changed("docs/runbook.md")["actions"]["server"])

    def test_failed_mutation_then_source_revert_still_requires_repair(self):
        for path, component in ((RECIPE, "data"), ("server/discord-bot/src/bot.ts", "bot"),
                                ("client/config/settings.toml", "client")):
            with self.subTest(component=component):
                planner.atomic_json(self.state_path, self.applied)
                plan = self.changed(path)
                planner.mark_uncertain(self.state_path, plan, component)
                uncertain = planner.read_json(self.state_path)
                self.assertNotIn("evaluated_source", uncertain)
                reverted = self.plan(self.initial, state=uncertain)
                self.assertTrue(reverted["actions"][component])
                if component == "data":
                    self.assertTrue(reverted["actions"]["server"])
                    self.assertFalse(reverted["actions"]["reload"])

    def test_missing_data_receipt_forces_restart(self):
        state = copy.deepcopy(self.applied)
        del state["components"]["data"]
        plan = self.plan(self.initial, state=state)
        self.assertTrue(plan["actions"]["server"])
        self.assertFalse(plan["actions"]["reload"])

    def test_unknown_runtime_path_fails_closed(self):
        with self.assertRaisesRegex(ValueError, "unclassified"):
            self.changed("server/new-runtime.conf")

    def test_new_compose_structure_fails_closed(self):
        self.write("server/compose.yml", COMPOSE + "networks:\n  default:\n    internal: true\n")
        with self.assertRaisesRegex(ValueError, "unclassified"):
            self.plan(self.revision())

    def test_game_version_change_updates_client_too(self):
        self.write("server/compose.yml", COMPOSE.replace("21.1.235", "21.1.236") + "  discord-bot:\n    image: bot:test\n")
        self.assertEqual(self.actions(self.plan(self.revision())), {"server", "client", "smoke"})

    def test_bot_compose_change_does_not_restart_minecraft(self):
        self.write("server/compose.yml", COMPOSE + "  discord-bot:\n    image: bot:next\n")
        self.assertEqual(self.actions(self.plan(self.revision())), {"bot"})

    def test_malformed_and_cross_channel_receipts_fail(self):
        for bad in ({}, [], {**self.applied, "schema_version": True},
                    {**self.applied, "channel": "beta"},
                    {**self.applied, "components": {"server": {"input_hash": 1, "source_sha": None}}}):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                self.plan(self.initial, state=bad)
        for bad in ("null", "[]", "false", "{"):
            self.state_path.write_text(bad)
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                planner.read_json(self.state_path)

    def test_quarantine_blocks_planning(self):
        with self.assertRaisesRegex(ValueError, "quarantined"):
            planner.make_plan(self.repo, self.initial, "prod", {"quarantined": True})

    def test_explicit_recovery_rebuilds_pair_and_accounts_for_failed_candidate_packs(self):
        self.write("server/compose.yml", COMPOSE.replace("/datapacks-src/example", "/datapacks-src/example\n        /datapacks-src/introduced")
                   + "  discord-bot:\n    image: bot:test\n")
        self.write("pack/datapacks/introduced/pack.mcmeta", "{}")
        failed = self.revision()
        observed = {"state": self.applied, "quarantined": True, "failure": {
            "schema_version": 1, "kind": "handoff_failure", "channel": "prod",
            "source": {"sha": failed, "kind": "github", "dirty": False}}}
        with self.assertRaisesRegex(ValueError, "quarantined"):
            planner.make_plan(self.repo, self.initial, "prod", observed)
        recovered = planner.make_plan(self.repo, self.initial, "prod", observed, recover=True)
        self.assertEqual(self.actions(recovered), {"server", "data", "client", "smoke"})
        self.assertEqual(recovered["actions"]["build_mods"], ["gooddog", "newhaven-core"])
        self.assertIn("introduced", recovered["previous_datapacks"])
        self.assertNotIn("introduced", recovered["inputs"]["configured_datapacks"])

    def test_recovery_needs_real_quarantine_provenance(self):
        for observed in ({"state": self.applied, "quarantined": False},
                         {"state": self.applied, "quarantined": True, "failure": {}}):
            with self.subTest(observed=observed), self.assertRaises(ValueError):
                planner.make_plan(self.repo, self.initial, "prod", observed, recover=True)

    def test_missing_snapshot_fields_are_not_assumed_clean(self):
        for observed in ({}, {"state": None}, {"state": None, "quarantined": "false"},
                         {"quarantined": False}, []):
            with self.subTest(observed=observed), self.assertRaises(ValueError):
                planner.make_plan(self.repo, self.initial, "prod", observed)

    def test_missing_runtime_directory_and_symlinked_receipt_fail(self):
        with self.assertRaisesRegex(ValueError, "runtime data directory"):
            planner.snapshot(self.repo / "missing", "prod")
        self.state_path.unlink()
        self.state_path.symlink_to(self.repo / "missing")
        with self.assertRaisesRegex(ValueError, "symlink"):
            planner.read_json(self.state_path)

    def test_stale_plan_cannot_overwrite_newer_receipt(self):
        first = self.changed("server/discord-bot/src/bot.ts")
        self.write("server/discord-bot/src/bot.ts", "newer")
        second = self.plan(self.revision())
        self.save(second, "bot")
        previous_bytes = self.state_path.read_bytes()
        with self.assertRaisesRegex(ValueError, "changed after planning"):
            self.save(first, "bot")
        self.assertEqual(self.state_path.read_bytes(), previous_bytes)

    def test_cannot_stamp_unplanned_components(self):
        plan = self.changed("docs/runbook.md")
        with self.assertRaisesRegex(ValueError, "unplanned"):
            self.save(plan, "server")

    def test_provenance_is_readable_but_plans_remain_private(self):
        self.assertEqual(self.state_path.stat().st_mode & 0o777, 0o644)
        path = self.state_path.with_name("plan.json")
        planner.atomic_json(path, self.plan(self.initial))
        self.assertEqual(path.stat().st_mode & 0o777, 0o600)

    def test_failed_receipt_write_preserves_previous_success(self):
        plan = self.changed("client/config/settings.toml")
        before = self.state_path.read_bytes()
        with self.assertRaisesRegex(ValueError, "publication identity"):
            planner.record(self.state_path, plan, ["client"])
        self.assertEqual(self.state_path.read_bytes(), before)

    def test_beta_has_no_managed_bot(self):
        plan = self.plan(self.initial, state=None, channel="beta")
        self.assertFalse(plan["actions"]["bot"])
        self.assertIsNone(plan["inputs"]["hashes"]["bot"])

    def test_recovery_uses_applied_client_identity_after_bot_only_release(self):
        spec = importlib.util.spec_from_file_location("recovery", ROOT / "scripts/validate-client-recovery.py")
        recovery = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(recovery)
        plan = self.changed("server/discord-bot/src/bot.ts")
        state = self.save(plan, "bot")
        contract = recovery.recovery_contract(state, "prod")
        self.assertEqual(contract["source_sha"], self.initial)
        self.assertEqual(contract["pack_sha256"], "a" * 64)
        del state["evaluated_source"]
        with self.assertRaisesRegex(ValueError, "incomplete"):
            recovery.recovery_contract(state, "prod")

    def test_beta_compatibility_does_not_certify_unevaluated_prod_only_inputs(self):
        plan = self.plan(self.initial, state=None, channel="beta")
        beta_path = self.state_path.with_name("beta.json")
        beta = planner.record(beta_path, plan, ["server", "data", "client"], self.initial, "a" * 64, self.repo)
        planner.verify_evaluation(self.repo, self.initial, beta, "beta")
        self.write("server/discord-bot/src/bot.ts", "not yet evaluated on main")
        with self.assertRaisesRegex(ValueError, "prod inputs were not evaluated"):
            planner.verify_evaluation(self.repo, self.revision(), beta, "beta")


if __name__ == "__main__":
    unittest.main()
