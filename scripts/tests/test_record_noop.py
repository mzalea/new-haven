"""A push that changes nothing must not block the next promotion.

`noop` pushes still advance the branch. Prod has recorded them in place since
#285; beta never did, so beta's deploy marker fell behind main on every docs- or
CI-only merge. That is not cosmetic: verify-delivery.py's beta_ran_it compares the
promotion candidate's TREE against beta's deployed tree, and a no-op push changes
the tree without changing the server. Two such merges were enough to make the
contract refuse an unrelated real promotion.

These drive the real script with `docker` stubbed on PATH, so the guards and the
marker contents are exercised rather than asserted from source strings.
"""

from __future__ import annotations

import json
import os
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEPLOY = ROOT / "scripts" / "deploy"
SCRIPT = DEPLOY / "record-noop.sh"

COMPOSE = """\
services:
  minecraft:
    container_name: new-haven-beta
    volumes:
      - ./data:/data
"""

# STUB_STATE is exactly what `docker inspect -f '{{.State.Running}} {{if .State.Health}}...'`
# prints: "true healthy", "true unhealthy", "false ", or "true " for no healthcheck.
DOCKER_STUB = """\
#!/usr/bin/env bash
case "$*" in
  *inspect*) printf '%s\\n' "${STUB_STATE:-true healthy}" ;;
  *) : ;;
esac
exit 0
"""


class RecordNoopTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, ignore_errors=True)

        # A synthetic repo owning a copy of the scripts, so REPO_ROOT is this tree.
        self.repo = self.tmp / "repo"
        (self.repo / "scripts" / "deploy").mkdir(parents=True)
        for name in ("record-noop.sh", "lib-safe-restart.sh", "write-status-marker.py"):
            shutil.copy(DEPLOY / name, self.repo / "scripts" / "deploy" / name)
        (self.repo / "pack").mkdir(parents=True)
        (self.repo / "pack" / "version.toml").write_text('version = "9.9.9-test"\n')

        self.root = self.tmp / "beta-home"
        (self.root / "server" / "beta" / "data").mkdir(parents=True)
        (self.root / "server" / "beta" / "compose.yml").write_text(COMPOSE)
        self.data = self.root / "server" / "beta" / "data"
        self.marker = self.data / ".newhaven-deploy.json"
        self.failure = self.data / ".newhaven-handoff-failure.json"

        bindir = self.tmp / "bin"
        bindir.mkdir()
        (bindir / "docker").write_text(DOCKER_STUB)
        (bindir / "docker").chmod(0o755)
        self.bindir = bindir

    def run_script(self, **env) -> subprocess.CompletedProcess:
        environ = dict(os.environ, PATH=f"{self.bindir}:{os.environ['PATH']}",
                       NH_BETA_ROOT=str(self.root))
        environ.setdefault("NH_SOURCE_SHA", "a" * 40)
        environ.update({k: v for k, v in env.items() if v is not None})
        for key, value in env.items():
            if value is None:
                environ.pop(key, None)
        return subprocess.run(
            ["bash", str(self.repo / "scripts" / "deploy" / "record-noop.sh"), "beta"],
            capture_output=True, text=True, env=environ)

    # --- the point of the whole thing -----------------------------------------

    def test_records_the_revision_without_touching_the_server(self) -> None:
        result = self.run_script()
        self.assertEqual(result.returncode, 0, result.stderr)
        payload = json.loads(self.marker.read_text())
        self.assertEqual(payload["kind"], "server_deploy")
        self.assertEqual(payload["channel"], "beta")
        self.assertEqual(payload["source"]["sha"], "a" * 40)
        self.assertEqual(payload["version"], "9.9.9-test")

    def test_a_second_noop_advances_the_marker_again(self) -> None:
        # The blocking case was cumulative: each no-op push left the marker further
        # behind. Recording must be repeatable, not one-shot.
        self.run_script(NH_SOURCE_SHA="a" * 40)
        self.run_script(NH_SOURCE_SHA="b" * 40)
        self.assertEqual(json.loads(self.marker.read_text())["source"]["sha"], "b" * 40)

    def test_the_marker_it_writes_is_the_same_shape_a_deploy_writes(self) -> None:
        # verify-delivery.py and the dashboard read this file without caring how it
        # was produced, so a missing key here is a broken gate, not a cosmetic gap.
        self.run_script()
        payload = json.loads(self.marker.read_text())
        for key in ("kind", "channel", "version", "source", "completed_at",
                    "health_verified_at"):
            self.assertIn(key, payload, key)
        self.assertIn("sha", payload["source"])

    # --- it must never claim a state nobody observed --------------------------

    def test_refuses_a_quarantined_channel(self) -> None:
        self.failure.write_text("{}")
        result = self.run_script()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("quarantined", result.stderr)
        self.assertFalse(self.marker.exists())

    def test_refuses_an_unhealthy_or_stopped_container(self) -> None:
        for state in ("true unhealthy", "false ", "true starting", "unknown"):
            with self.subTest(state=state):
                result = self.run_script(STUB_STATE=state)
                self.assertNotEqual(result.returncode, 0, state)
                self.assertIn("not healthy", result.stderr)
                self.assertFalse(self.marker.exists())

    def test_refuses_a_container_with_no_healthcheck(self) -> None:
        # Running is not healthy. Without a healthcheck there is nothing to observe,
        # so claiming health would be inventing evidence.
        result = self.run_script(STUB_STATE="true ")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("no healthcheck", result.stderr)
        self.assertFalse(self.marker.exists())

    def test_refuses_without_a_revision_to_record(self) -> None:
        result = self.run_script(NH_SOURCE_SHA=None)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("NH_SOURCE_SHA", result.stderr)
        self.assertFalse(self.marker.exists())

    def test_refuses_an_ephemeral_runner_checkout(self) -> None:
        fake = self.tmp / "actions-runner" / "_work" / "new-haven" / "new-haven"
        (fake / "server" / "beta" / "data").mkdir(parents=True)
        (fake / "server" / "beta" / "compose.yml").write_text(COMPOSE)
        result = self.run_script(NH_BETA_ROOT=str(fake))
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("ephemeral runner checkout", result.stderr)


class BothChannelsRecordTests(unittest.TestCase):
    """Neither channel may keep its own copy of this logic."""

    def _workflow(self, name: str) -> str:
        return (ROOT / ".github" / "workflows" / name).read_text(encoding="utf-8")

    def test_beta_records_a_noop_instead_of_only_echoing(self) -> None:
        body = self._workflow("deploy-beta.yml")
        step = body.split("mode == 'noop'", 1)[1]
        self.assertIn("scripts/deploy/record-noop.sh beta", step)
        self.assertIn("NH_SOURCE_SHA:", step)

    def test_prod_uses_the_shared_script_too(self) -> None:
        job = self._workflow("deploy-prod.yml").split("\n  publish-client:", 1)[1]
        self.assertIn("record-noop.sh' prod", job)
        # the inline marker construction it replaced must not come back
        self.assertNotIn("--kind server_deploy", job)

    def test_the_script_reaches_the_vps(self) -> None:
        # prod runs it over SSH from the synced tree, so it has to be shipped there
        # by both the publish-client job (client + noop) and the full deploy.
        body = self._workflow("deploy-prod.yml")
        noop_job = body.split("\n  publish-client:", 1)[1]
        self.assertIn("scripts/deploy/record-noop.sh scripts/deploy/lib-safe-restart.sh", noop_job)
        full = body.split("- name: Ship deploy scripts to the VPS", 1)[1].split("- name:", 1)[0]
        self.assertIn("record-noop.sh", full)


if __name__ == "__main__":
    unittest.main()
