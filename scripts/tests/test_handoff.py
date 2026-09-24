from __future__ import annotations

import json
import importlib.util
import os
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
RECOVERY_SPEC = importlib.util.spec_from_file_location("validate_client_recovery", ROOT / "scripts" / "validate-client-recovery.py")
assert RECOVERY_SPEC and RECOVERY_SPEC.loader
validate_client_recovery = importlib.util.module_from_spec(RECOVERY_SPEC)
RECOVERY_SPEC.loader.exec_module(validate_client_recovery)


class ClientServerHandoffTests(unittest.TestCase):
    def test_publication_failure_never_runs_server_command(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            gate = temp / "gate.sh"
            command = temp / "server.sh"
            touched = temp / "server-touched"
            gate.write_text("#!/usr/bin/env bash\nexit 42\n", encoding="utf-8")
            command.write_text(f"#!/usr/bin/env bash\ntouch {touched}\n", encoding="utf-8")
            gate.chmod(0o755)
            command.chmod(0o755)

            result = subprocess.run(
                ["bash", str(ROOT / "scripts" / "client-server-handoff.sh"), "beta", str(command)],
                env={**os.environ, "NH_PUBLISH_GATE": str(gate), "NH_HANDOFF_LOCK_ROOT": str(temp / "locks")},
                check=False,
            )

            self.assertEqual(result.returncode, 42)
            self.assertFalse(touched.exists())

    def test_verified_stage_is_exposed_to_prepare_not_live_publication(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            gate = temp / "gate.sh"
            observed = temp / "observed"
            gate.write_text("#!/usr/bin/env bash\nexit 0\n", encoding="utf-8")
            gate.chmod(0o755)
            result = subprocess.run(
                [
                    "bash",
                    str(ROOT / "scripts" / "client-server-handoff.sh"),
                    "beta",
                    "bash",
                    "-c",
                    f"printf '%s:%s' \"$NH_CLIENT_STAGED_VERIFIED\" \"${{NH_CLIENT_PUBLICATION_VERIFIED:-}}\" > '{observed}'",
                ],
                env={**os.environ, "NH_PUBLISH_GATE": str(gate), "NH_HANDOFF_LOCK_ROOT": str(temp / "locks")},
                check=False,
            )
            self.assertEqual(result.returncode, 0)
            self.assertEqual(observed.read_text(encoding="utf-8"), "1:")

    def test_failed_armed_handoff_stops_server_and_writes_actionable_state(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            marker = temp / "failure.json"
            stop_log = temp / "stop.log"
            harness = f"""
set -euo pipefail
source '{ROOT / 'scripts' / 'deploy' / 'lib-safe-restart.sh'}'
_compose() {{ printf '%s\\n' "$*" >> '{stop_log}'; }}
export NH_STATUS_WRITER='{ROOT / 'scripts' / 'deploy' / 'write-status-marker.py'}'
export NH_STOP_GRACE=30 NH_SERVICE=minecraft NH_CONTAINER=test
export NH_VERSION=1.2.3 NH_SOURCE_SHA={'a' * 40} NH_SOURCE_KIND=github NH_SOURCE_DIRTY=false
export NH_CLIENT_PUBLICATION_VERIFIED=1
nh_arm_quarantine '{marker}' beta
nh_handoff_phase target-startup
false
"""
            result = subprocess.run(["bash", "-c", harness], check=False)

            self.assertEqual(result.returncode, 1)
            payload = json.loads(marker.read_text(encoding="utf-8"))
            self.assertEqual(payload["kind"], "handoff_failure")
            self.assertEqual(payload["channel"], "beta")
            self.assertEqual(payload["failure"]["stage"], "target-startup")
            self.assertIn("do not restart the previous server", payload["failure"]["action"])
            self.assertIn("stop -t 30 minecraft", stop_log.read_text(encoding="utf-8"))

    def test_pre_stop_failure_restores_autosave_without_stopping_server(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            console_log = temp / "console.log"
            stop_log = temp / "stop.log"
            harness = f"""
set -euo pipefail
source '{ROOT / 'scripts' / 'deploy' / 'lib-safe-restart.sh'}'
nh_is_running() {{ return 0; }}
nh_console() {{ printf '%s\\n' "$1" >> '{console_log}'; }}
_compose() {{ printf '%s\\n' "$*" >> '{stop_log}'; }}
nh_arm_live_preservation
false
"""
            result = subprocess.run(["bash", "-c", harness], check=False)
            self.assertEqual(result.returncode, 1)
            self.assertIn("save-on", console_log.read_text(encoding="utf-8"))
            self.assertFalse(stop_log.exists())

    def test_workflows_stage_then_stop_then_promote_then_activate(self) -> None:
        for workflow_name, deploy_script in (("deploy-beta.yml", "beta-deploy.sh"), ("deploy-prod.yml", "prod-deploy.sh")):
            workflow = (ROOT / ".github" / "workflows" / workflow_name).read_text(encoding="utf-8")
            prepare = workflow.index(f"{deploy_script}' prepare") if workflow_name == "deploy-prod.yml" else workflow.index(f"{deploy_script} prepare")
            promote = workflow.index("promote-client-pack.sh")
            activate = workflow.index(f"{deploy_script}' activate") if workflow_name == "deploy-prod.yml" else workflow.index(f"{deploy_script} activate")
            self.assertLess(prepare, promote)
            self.assertLess(promote, activate)

    def test_git_credentials_reset_lower_precedence_helpers(self) -> None:
        for script_name in ("publish-client-pack-gate.sh", "promote-client-pack.sh"):
            script = (ROOT / "scripts" / script_name).read_text(encoding="utf-8")
            self.assertIn("GIT_CONFIG_COUNT=2", script)
            self.assertIn("GIT_CONFIG_GLOBAL=/dev/null", script)
            self.assertIn("GIT_CONFIG_SYSTEM=/dev/null", script)
            self.assertIn("GIT_CONFIG_VALUE_0=", script)
            self.assertIn("!gh auth git-credential", script)
            self.assertNotIn("credential.helper store", script)


class RecoveryMarkerTests(unittest.TestCase):
    def test_accepts_clean_deployed_server_marker(self) -> None:
        marker = {
            "schema_version": 1,
            "kind": "server_deploy",
            "channel": "beta",
            "version": "1.2.3",
            "source": {"sha": "a" * 40, "dirty": False, "kind": "github"},
            "health_verified_at": "2026-08-23T00:00:00Z",
        }
        self.assertEqual(validate_client_recovery.validate_marker(marker, "beta"), [])

    def test_rejects_undeployed_or_dirty_recovery_marker(self) -> None:
        marker = {
            "schema_version": 1,
            "kind": "client_publish",
            "channel": "prod",
            "version": "1.2.3",
            "source": {"sha": "a" * 40, "dirty": True},
        }
        errors = validate_client_recovery.validate_marker(marker, "beta")
        self.assertTrue(any("kind" in error for error in errors))
        self.assertTrue(any("channel" in error for error in errors))
        self.assertTrue(any("clean deployment" in error for error in errors))


if __name__ == "__main__":
    unittest.main()


class FailureStateWriterTests(unittest.TestCase):
    """nh_write_failure_state must work with NH_VERSION unset.

    Regression: it invoked write-status-marker.py with --version "" and no
    --repo, so outside CI the writer could not resolve a version and exited.
    That made nh_mark_stopped fail after the server had already stopped, which
    tripped the quarantine and left `activate` refusing to run (it requires the
    durable stopped-handoff marker this writes).
    """

    LIB = ROOT / "scripts" / "deploy" / "lib-safe-restart.sh"
    WRITER = ROOT / "scripts" / "deploy" / "write-status-marker.py"

    def _run(self, marker: Path, env_extra: dict[str, str]):
        env = {k: v for k, v in os.environ.items() if k != "NH_VERSION"}
        env["NH_STATUS_WRITER"] = str(self.WRITER)
        env.update(env_extra)
        return subprocess.run(
            ["bash", "-c",
             f'source "{self.LIB}"; '
             f'nh_write_failure_state "{marker}" beta server-stop "msg" "action"'],
            capture_output=True, text=True, env=env,
        )

    def test_marker_written_without_nh_version(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            marker = Path(tempdir) / "failure.json"
            result = self._run(marker, {})
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertTrue(marker.exists(), "durable stopped-handoff marker not written")
            data = json.loads(marker.read_text(encoding="utf-8"))
            self.assertEqual(data["kind"], "handoff_failure")
            self.assertEqual(data["channel"], "beta")
            # falls back to pack/version.toml rather than failing
            self.assertTrue(data["version"], "version should resolve from pack/version.toml")

    def test_explicit_nh_version_still_wins(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            marker = Path(tempdir) / "failure.json"
            result = self._run(marker, {"NH_VERSION": "9.9.9-test"})
            self.assertEqual(result.returncode, 0, result.stderr)
            data = json.loads(marker.read_text(encoding="utf-8"))
            self.assertEqual(data["version"], "9.9.9-test")


class HandoffProgressTests(unittest.TestCase):
    """The normal stopped window must be reported as progress, not as a failure.

    Before this, nh_handoff_phase only assigned a shell variable and the phase
    reached disk solely through the quarantine trap, so a healthy deploy left no
    trace at all and the dashboard read the stopped window as FAILED.
    """

    LIB = ROOT / "scripts" / "deploy" / "lib-safe-restart.sh"
    WRITER = ROOT / "scripts" / "deploy" / "write-status-marker.py"

    def _harness(self, temp: Path, body: str) -> subprocess.CompletedProcess:
        data = temp / "data"
        data.mkdir(exist_ok=True)
        marker = data / ".newhaven-handoff-failure.json"
        script = f"""
set -euo pipefail
source '{self.LIB}'
_compose() {{ :; }}
export NH_STATUS_WRITER='{self.WRITER}'
export NH_STOP_GRACE=30 NH_SERVICE=minecraft NH_CONTAINER=test
export NH_VERSION=1.2.3 NH_SOURCE_SHA={'a' * 40} NH_SOURCE_KIND=github NH_SOURCE_DIRTY=false
export NH_CLIENT_PUBLICATION_VERIFIED=1
MARKER='{marker}'
{body}
"""
        return subprocess.run(["bash", "-c", script], check=False,
                              capture_output=True, text=True)

    def _paths(self, temp: Path) -> tuple[Path, Path]:
        return (temp / "data" / ".newhaven-handoff-failure.json",
                temp / "data" / ".newhaven-handoff-progress.json")

    def test_arming_publishes_the_deploy_immediately(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            result = self._harness(temp, 'nh_arm_quarantine "$MARKER" beta\nnh_complete_handoff "$MARKER"\n')
            self.assertEqual(result.returncode, 0, result.stderr)
            # removed by complete, so capture it mid-flight instead
            result = self._harness(temp, 'nh_arm_quarantine "$MARKER" beta\n')
            self.assertEqual(result.returncode, 0, result.stderr)
            _, progress = self._paths(temp)
            payload = json.loads(progress.read_text(encoding="utf-8"))
            self.assertEqual(payload["kind"], "handoff_progress")
            self.assertEqual(payload["channel"], "beta")
            self.assertEqual(payload["phase"], "pre-stop")
            self.assertTrue(payload["started_at"])

    def test_phases_accumulate_across_the_handoff(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            result = self._harness(temp, """
nh_arm_quarantine "$MARKER" beta
nh_handoff_phase server-stop
nh_mark_stopped "$MARKER" beta
nh_handoff_phase runtime-swap
""")
            self.assertEqual(result.returncode, 0, result.stderr)
            failure, progress = self._paths(temp)
            payload = json.loads(progress.read_text(encoding="utf-8"))
            self.assertEqual([p["name"] for p in payload["phases"]],
                             ["pre-stop", "server-stop", "client-activation", "runtime-swap"])
            self.assertEqual(payload["phase"], "runtime-swap")
            # the stopped baton still exists; activate refuses to run without it
            self.assertTrue(failure.exists())
            self.assertEqual(json.loads(failure.read_text(encoding="utf-8"))["kind"],
                             "handoff_failure")

    def test_quarantine_removes_progress_and_keeps_the_failure_marker(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            result = self._harness(temp, """
nh_arm_quarantine "$MARKER" beta
nh_handoff_phase target-startup
false
""")
            self.assertEqual(result.returncode, 1)
            failure, progress = self._paths(temp)
            self.assertFalse(progress.exists(), "a real quarantine must go loud immediately")
            payload = json.loads(failure.read_text(encoding="utf-8"))
            self.assertEqual(payload["failure"]["stage"], "target-startup")

    def test_completion_removes_both_markers(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            result = self._harness(temp, """
nh_arm_quarantine "$MARKER" beta
nh_mark_stopped "$MARKER" beta
nh_complete_handoff "$MARKER"
""")
            self.assertEqual(result.returncode, 0, result.stderr)
            failure, progress = self._paths(temp)
            self.assertFalse(failure.exists())
            self.assertFalse(progress.exists())

    def test_progress_failure_never_aborts_the_deploy(self) -> None:
        # an unexpected marker basename must refuse to derive a path to rm, and
        # the deploy must carry on regardless
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            data = temp / "data"
            data.mkdir()
            odd = data / "failure.json"
            script = f"""
set -euo pipefail
source '{self.LIB}'
_compose() {{ :; }}
export NH_STATUS_WRITER='{self.WRITER}'
export NH_STOP_GRACE=30 NH_SERVICE=minecraft NH_CONTAINER=test
export NH_CLIENT_PUBLICATION_VERIFIED=1
nh_arm_quarantine '{odd}' beta
nh_handoff_phase server-stop
nh_complete_handoff '{odd}'
echo SURVIVED
"""
            result = subprocess.run(["bash", "-c", script], check=False,
                                    capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertIn("SURVIVED", result.stdout)
            self.assertEqual(list(data.glob("*progress*")), [])


class HandoffRearmPhaseTests(HandoffProgressTests):
    """activate re-arms against an already-stopped server; that is not pre-stop.

    The first real deploy recorded pre-stop twice, the second in the middle of the
    trail, because arming always published pre-stop.
    """

    def test_prepare_then_activate_records_one_pre_stop(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            # prepare leg
            self._harness(temp, """
nh_arm_quarantine "$MARKER" beta
nh_handoff_phase server-stop
nh_mark_stopped "$MARKER" beta
""")
            # activate leg: re-arms with the stopped marker already present
            result = self._harness(temp, """
nh_arm_quarantine "$MARKER" beta
nh_handoff_phase runtime-swap
nh_handoff_phase target-startup
""")
            self.assertEqual(result.returncode, 0, result.stderr)
            _, progress = self._paths(temp)
            names = [p["name"] for p in json.loads(progress.read_text(encoding="utf-8"))["phases"]]
            self.assertEqual(names.count("pre-stop"), 1, f"one pre-stop expected, got {names}")
            self.assertEqual(names, ["pre-stop", "server-stop", "client-activation",
                                     "runtime-swap", "target-startup"])

    def test_rearm_still_quarantines_with_a_real_phase(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            self._harness(temp, 'nh_arm_quarantine "$MARKER" beta\nnh_mark_stopped "$MARKER" beta\n')
            result = self._harness(temp, """
nh_arm_quarantine "$MARKER" beta
nh_handoff_phase target-startup
false
""")
            self.assertEqual(result.returncode, 1)
            failure, _ = self._paths(temp)
            payload = json.loads(failure.read_text(encoding="utf-8"))
            self.assertEqual(payload["failure"]["stage"], "target-startup")
