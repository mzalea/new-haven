"""Exercise transaction ordering, interruption and restart guards without Docker."""
import importlib.util
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import shutil
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("selective", ROOT / "scripts/deploy/selective-deploy.py")
selective = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(selective)


def plan(*selected, channel="prod"):
    return {"channel": channel, "source_sha": "a" * 40, "world_snapshot": "none",
            "actions": {name: name in selected for name in ("server", "data", "client", "bot", "reload", "smoke")}}


class TransactionTests(unittest.TestCase):
    def process(self, events, responses=10):
        class Input(io.StringIO):
            def write(self, value):
                events.append(json.loads(value)["action"])
                return super().write(value)
        return SimpleNamespace(stdin=Input(), stdout=io.StringIO('{"ok": true}\n' * responses))

    def test_selective_action_matrix_never_touches_unselected_components(self):
        cases = [((), ["finish"]), (("bot",), ["bot", "finish"]),
                 (("data", "reload"), ["reload", "finish"]),
                 (("client",), ["client-begin", "publish", "client", "finish"]),
                 (("server", "data", "client", "bot"), ["prepare", "publish", "activate", "bot", "finish"])]
        for selected, expected in cases:
            with self.subTest(selected=selected):
                events = []
                selective.transact(self.process(events), plan(*selected), lambda: events.append("publish") or {})
                self.assertEqual(events, expected)

    def test_failed_prepare_never_activates_client(self):
        events = []
        with self.assertRaisesRegex(ValueError, "transaction failed"):
            selective.transact(self.process(events, responses=1), plan("server", "client"), lambda: events.append("publish"))
        self.assertEqual(events, ["prepare"])

    def test_failed_publication_never_starts_target_or_stamps_success(self):
        events = []
        def fail():
            events.append("publish")
            raise RuntimeError("publication failed")
        with self.assertRaisesRegex(RuntimeError, "publication failed"):
            selective.transact(self.process(events), plan("server", "client"), fail)
        self.assertEqual(events, ["prepare", "publish"])

    def test_failed_client_receipt_prevents_later_bot_and_finish(self):
        events = []
        with self.assertRaises(ValueError):
            selective.transact(self.process(events, responses=2), plan("client", "bot"), lambda: {})
        self.assertEqual(events, ["client-begin", "client"])

    def test_production_restart_needs_exact_approval_and_beta_does_not(self):
        for approved in ("", "b" * 40, "true"):
            with self.subTest(approved=approved), self.assertRaisesRegex(ValueError, "HOLD"):
                selective.runtime.require_restart_approval(plan("server"), approved)
        selective.runtime.require_restart_approval(plan("server"), "a" * 40)
        selective.runtime.require_restart_approval(plan("server", channel="beta"), "")
        selective.runtime.require_restart_approval(plan("bot", "client"), "")

    def test_coordinator_holds_before_any_build_stage_or_publication(self):
        args = SimpleNamespace(repo=ROOT, root=Path("/unused"), host="", channel="prod",
                               world_snapshot="none", output=None, execute=True, approved_restart_sha="")
        with patch.object(selective, "run", return_value="a" * 40) as run, \
             patch.object(selective.Target, "snapshot", return_value={}), \
             patch.object(selective.planner, "make_plan", return_value=plan("server")), \
             patch.object(selective, "build_inputs") as build, patch.object(selective.Target, "stage") as stage:
            with self.assertRaisesRegex(ValueError, "HOLD"):
                selective.deploy(args)
            self.assertEqual(run.call_count, 1)  # only git rev-parse
            build.assert_not_called()
            stage.assert_not_called()

    def test_target_independently_holds_before_reading_runtime_or_running_docker(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            stage = root / ".newhaven-staging/release"
            stage.mkdir(parents=True)
            (stage / "plan.json").write_text(json.dumps(plan("server")))
            with patch.object(selective.runtime, "run") as run:
                with self.assertRaisesRegex(ValueError, "HOLD"):
                    selective.runtime.Runtime(root, stage, "")
                run.assert_not_called()

    def test_invalid_phase_cannot_start_a_server(self):
        runtime = selective.runtime.Runtime.__new__(selective.runtime.Runtime)
        runtime.plan = plan("server")
        runtime.prepared = False
        runtime.activated = False
        with patch.object(runtime, "shell") as shell:
            with self.assertRaisesRegex(ValueError, "stopped server"):
                runtime.activate({})
            shell.assert_not_called()

    def test_staging_preserves_jars_but_not_build_caches(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / "source"
            for name in ("mods/core/build/libs/core.jar", "mods/core/build/classes/cache.class", "mods/core/.gradle/cache"):
                path = source / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text("fixture")
            destination = root / "target"
            selective.Target(root, "").stage(source, destination)
            self.assertTrue((destination / "mods/core/build/libs/core.jar").is_file())
            self.assertFalse((destination / "mods/core/build/classes/cache.class").exists())
            self.assertFalse((destination / "mods/core/.gradle/cache").exists())


class EmptyWindowTests(unittest.TestCase):
    def execute(self, first, second, *, fail_list=False):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory) / "commands"
            counter = Path(directory) / "count"
            # Files are synthetic test state. No Docker, accounts, or live console.
            script = r'''
source "$1"
export NH_CONSOLE=rcon NH_CONTAINER=fixture NH_REQUIRE_EMPTY=1 NH_COUNTDOWN=0
nh_is_running() { return 0; }
nh_console() {
  printf '%s\n' "$1" >> "$LOG"
  if [[ "$1" == list ]]; then
    [[ "$FAIL_LIST" != 1 ]] || return 1
    if [[ -e "$COUNT" ]]; then printf '%s\n' "$SECOND"; else touch "$COUNT"; printf '%s\n' "$FIRST"; fi
  fi
}
nh_arm_live_preservation
nh_pre_stop_save
'''
            import os
            result = subprocess.run(["bash", "-c", script, "test", ROOT / "scripts/deploy/lib-safe-restart.sh"],
                env={**os.environ, "LOG": str(log), "COUNT": str(counter), "FIRST": first, "SECOND": second,
                     "FAIL_LIST": "1" if fail_list else "0"}, capture_output=True, text=True)
            return result.returncode, log.read_text().splitlines()

    def test_occupied_unknown_or_unreachable_server_is_never_frozen_or_kicked(self):
        empty = "There are 0 of a max of 20 players online: "
        for reply, failed in (("There are 1 of a max of 20 players online: Player", False),
                              ("", False), (empty, True), ("There are 0 of a max of 20 players online: Player", False)):
            with self.subTest(reply=reply, failed=failed):
                status, calls = self.execute(reply, empty, fail_list=failed)
                self.assertNotEqual(status, 0)
                self.assertNotIn("save-off", calls)
                self.assertFalse(any(call.startswith("kick ") for call in calls))
                self.assertIn("save-on", calls)

    def test_join_during_countdown_aborts_before_save_off(self):
        status, calls = self.execute("There are 0 of a max of 20 players online: ",
                                     "There are 1 of a max of 20 players online: Player")
        self.assertNotEqual(status, 0)
        self.assertEqual(calls.count("list"), 2)
        self.assertNotIn("save-off", calls)

    def test_empty_window_keeps_the_save_safe_sequence(self):
        reply = "There are 0 of a max of 20 players online: "
        status, calls = self.execute(reply, reply)
        self.assertEqual(status, 0)
        self.assertEqual(calls.count("list"), 2)
        self.assertLess(calls.index("save-all flush"), calls.index("save-off"))

    def test_rcon_reset_sequence_is_not_mistaken_for_an_unknown_player_count(self):
        reply = "There are 0 of a max of 20 players online: \n\x1b[0m"
        status, _ = self.execute(reply, reply)
        self.assertEqual(status, 0)


class RuntimeFileTests(unittest.TestCase):
    def setUp(self):
        spec = importlib.util.spec_from_file_location("plan_fixtures", ROOT / "scripts/tests/test_component_plan.py")
        fixtures = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(fixtures)
        self.fixture = fixtures.ComponentPlanTests("test_bot_only")
        self.fixture.setUp()
        self.addCleanup(self.fixture.doCleanups)
        source = self.fixture.repo
        for name in ("pack/worldgen", "mods-vendored", "server/config-overrides"):
            (source / name).mkdir(parents=True, exist_ok=True)
        self.fixture.write("server/server-icon.png", "fixture")
        self.fixture.write("server/compose.yml", fixtures.COMPOSE.replace("    image: minecraft:test\n",
            '    image: minecraft:test\n    container_name: new-haven\n    volumes:\n      - "./data:/data"\n')
            + "  discord-bot:\n    image: bot:test\n")
        self.root = source.parent / "runtime"
        shutil.copytree(source, self.root, ignore=shutil.ignore_patterns(".git"))
        data = self.root / "server/data"
        (data / "world").mkdir(parents=True)
        selective.planner.atomic_json(data / ".newhaven-components.json", self.fixture.applied)
        self.plan = self.fixture.changed("server/config-overrides/changed.toml", "client/config/settings.toml")
        self.plan["client_identity"] = {"sha": self.plan["source_sha"], "hash": "a" * 64}
        self.plan["base_observation_hash"] = selective.planner.digest(selective.planner.snapshot(data, "prod"))
        self.stage = self.root / ".newhaven-staging/candidate"
        shutil.copytree(source, self.stage, ignore=shutil.ignore_patterns(".git"))
        selective.planner.atomic_json(self.stage / "plan.json", self.plan)
        self.artifacts = {mod: hashlib.sha256((self.stage / f"mods/{mod}/build/libs/{jar}").read_bytes()).hexdigest()
                          for mod, jar in self.plan["inputs"]["jars"].items()}
        selective.planner.atomic_json(self.stage / "artifacts.json", self.artifacts)
        selective.planner.atomic_json(self.stage / "stage-manifest.json", {
            "plan.json": hashlib.sha256((self.stage / "plan.json").read_bytes()).hexdigest()})
        self.runtime = selective.runtime.Runtime(self.root, self.stage, self.plan["source_sha"])
        self.commands = []
        self.bad_hash = False
        self.stopped = False
        self.wrong_root = False
        original = selective.runtime.run

        def run(*args, **kwargs):
            self.commands.append(tuple(str(arg) for arg in args))
            if args[:2] == ("docker", "inspect"):
                if "{{json .Mounts}}" in args:
                    source = self.root / ("wrong-data" if self.wrong_root else "server/data")
                    return json.dumps([{"Type": "bind", "Source": str(source), "Destination": "/data"}])
                if "{{.State.Restarting}}" in args:
                    return "false"
                if "{{.State.Running}} {{.State.Restarting}}" in args:
                    return "false false" if self.stopped else "true false"
                return "false unhealthy" if self.stopped else "true healthy"
            if args[:2] == ("docker", "exec"):
                mod = Path(args[-1]).stem
                return ("0" * 64 if self.bad_hash else self.artifacts[mod]) + "  " + str(args[-1])
            return original(*args, **kwargs)

        def shell(script, *args):
            self.commands.append(("shell", script))
            if "nh_mark_stopped" in script:
                self.runtime.failure.write_text(json.dumps({"schema_version": 1, "kind": "handoff_failure",
                    "channel": "prod", "source": {"sha": self.plan["source_sha"], "kind": "github", "dirty": False}}))
            if "nh_graceful_stop" in script:
                self.stopped = True
            if "nh_start;" in script:
                self.stopped = False

        def client(identity, staged=False):
            self.runtime.client = identity

        self.addCleanup(patch.stopall)
        patch.object(selective.runtime, "run", side_effect=run).start()
        patch.object(self.runtime, "shell", side_effect=shell).start()
        patch.object(self.runtime, "verify_client", side_effect=client).start()

    def test_real_file_swap_and_receipts_happen_after_prepare_and_verified_start(self):
        source = self.stage / "pack/datapacks/example/data/example/recipe/sample.json"
        stale = self.root / "server/data/world/datapacks/example/data/example/recipe/sample.json"
        stale.parent.mkdir(parents=True)
        stale.write_text("[]")  # Same size and timestamp, different bytes.
        os.utime(stale, ns=(source.stat().st_atime_ns, source.stat().st_mtime_ns))
        self.runtime.check()
        self.runtime.command({"action": "prepare"})
        self.assertTrue(self.runtime.failure.exists())
        self.assertFalse((self.root / "server/config-overrides/changed.toml").exists())
        self.runtime.command({"action": "activate", "client": {"sha": self.plan["source_sha"], "hash": "a" * 64}})
        self.runtime.command({"action": "finish"})
        state = selective.planner.read_json(self.runtime.state)
        self.assertEqual(state["components"]["server"]["artifacts"], self.artifacts)
        self.assertEqual(state["components"]["bot"], self.fixture.applied["components"]["bot"])
        self.assertEqual(state["evaluated_source"]["sha"], self.plan["source_sha"])
        self.assertTrue((self.stage / "rollback/server/compose.yml").exists())
        self.assertFalse(self.runtime.failure.exists())
        self.assertEqual(stale.read_bytes(), source.read_bytes())

    def test_running_byte_mismatch_retains_quarantine_and_previous_receipt(self):
        self.runtime.check()
        self.runtime.prepare()
        previous = self.runtime.state.read_bytes()
        self.bad_hash = True
        with self.assertRaisesRegex(ValueError, "running container artifact differs"):
            self.runtime.activate({"sha": self.plan["source_sha"], "hash": "a" * 64})
        self.assertTrue(self.runtime.failure.exists())
        self.assertFalse(self.runtime.activated)
        self.assertEqual(self.runtime.state.read_bytes(), previous)

    def test_candidate_cannot_redirect_the_live_world_or_container(self):
        compose = self.stage / "server/compose.yml"
        original = compose.read_text()
        for before, after in (("./data:/data", "./throwaway:/data"),
                              ("container_name: new-haven", "container_name: another-server"),
                              ('      VERSION:', '      LEVEL: "another-world"\n      VERSION:')):
            with self.subTest(after=after):
                compose.write_text(original.replace(before, after))
                with self.assertRaisesRegex(ValueError, "runtime migration"):
                    self.runtime.check()
                self.assertFalse(self.runtime.prepared)

    def test_wrong_permanent_root_is_rejected_even_when_container_is_healthy(self):
        self.wrong_root = True
        with self.assertRaisesRegex(ValueError, "data root does not belong"):
            self.runtime.check()

    def test_forward_recovery_requires_stopped_quarantine_and_reestablishes_health(self):
        self.runtime.failure.write_text(json.dumps({"schema_version": 1, "kind": "handoff_failure", "channel": "prod",
            "source": {"sha": self.fixture.initial, "kind": "github", "dirty": False}}))
        self.runtime.plan["recovery"] = True
        self.runtime.plan["base_observation_hash"] = selective.planner.digest(selective.planner.snapshot(self.runtime.data, "prod"))
        selective.planner.atomic_json(self.stage / "plan.json", self.runtime.plan)
        selective.planner.atomic_json(self.stage / "stage-manifest.json", {
            "plan.json": hashlib.sha256((self.stage / "plan.json").read_bytes()).hexdigest()})
        with self.assertRaisesRegex(ValueError, "already stopped"):
            self.runtime.check()
        self.stopped = True
        self.runtime.check()
        self.runtime.prepare()
        self.assertFalse(any("nh_pre_stop_save" in command[1] for command in self.commands if command[0] == "shell"))
        self.runtime.activate(self.runtime.plan["client_identity"])
        self.runtime.command({"action": "finish"})
        self.assertFalse(self.stopped)
        self.assertFalse(self.runtime.failure.exists())


if __name__ == "__main__":
    unittest.main()
