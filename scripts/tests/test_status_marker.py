import hashlib
import importlib.util
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock


MODULE_PATH = Path(__file__).parents[1] / "deploy" / "write-status-marker.py"
SPEC = importlib.util.spec_from_file_location("write_status_marker", MODULE_PATH)
assert SPEC and SPEC.loader
marker = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(marker)


class TreeShaTests(unittest.TestCase):
    def test_explicit_tree_sha_wins_and_is_validated(self) -> None:
        good = "a" * 40
        self.assertEqual(marker.infer_tree_sha(None, None, good), good)
        self.assertEqual(marker.infer_tree_sha(None, None, good.upper()), good)
        for bad in ("short", "g" * 40, ""):
            self.assertIsNone(marker.infer_tree_sha(None, "sha", bad or None))

    def test_inferred_from_real_repo(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            repo = Path(tempdir)
            subprocess.run(["git", "init", "-q", str(repo)], check=True)
            (repo / "file").write_text("content", encoding="utf-8")
            env_args = ["-c", "user.email=t@t", "-c", "user.name=t"]
            subprocess.run(["git", "-C", str(repo), *env_args, "add", "."], check=True)
            subprocess.run(["git", "-C", str(repo), *env_args, "commit", "-qm", "one"], check=True)
            sha = subprocess.check_output(["git", "-C", str(repo), "rev-parse", "HEAD"], text=True).strip()
            tree = subprocess.check_output(["git", "-C", str(repo), "rev-parse", "HEAD^{tree}"], text=True).strip()
            self.assertEqual(marker.infer_tree_sha(repo, sha, None), tree)

    def test_missing_repo_or_sha_yields_null_not_error(self) -> None:
        self.assertIsNone(marker.infer_tree_sha(Path("/nonexistent"), "abc", None))
        self.assertIsNone(marker.infer_tree_sha(None, "abc", None))
        with tempfile.TemporaryDirectory() as tempdir:
            self.assertIsNone(marker.infer_tree_sha(Path(tempdir), None, None))
            # a directory that is not a git repo must not raise
            self.assertIsNone(marker.infer_tree_sha(Path(tempdir), "abc", None))


class MountedJarTests(unittest.TestCase):
    def write_compose(self, root: Path, lines: list[str]) -> Path:
        compose = root / "server" / "compose.yml"
        compose.parent.mkdir(parents=True)
        compose.write_text("\n".join(lines) + "\n", encoding="utf-8")
        return compose

    def test_hashes_custom_and_vendored_mounts_and_records_gaps(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            root = Path(tempdir)
            jar = root / "mods" / "core" / "build" / "libs" / "core-0.1.0.jar"
            jar.parent.mkdir(parents=True)
            jar.write_bytes(b"core bytes")
            vendored = root / "mods-vendored" / "framework-1.jar"
            vendored.parent.mkdir(parents=True)
            vendored.write_bytes(b"vendored bytes")
            compose = self.write_compose(root, [
                "services:",
                "  minecraft:",
                "    volumes:",
                "      - ../mods/core/build/libs/core-0.1.0.jar:/data/mods/core.jar:ro",
                "      - ../mods-vendored/framework-1.jar:/data/mods/framework.jar:ro",
                "      # - ../mods/parked/build/libs/parked-0.1.0.jar:/data/mods/parked.jar:ro",
                "      - ../mods-vendored/missing.jar:/data/mods/missing.jar:ro",
                "      - ./data:/data",
            ])
            jars = marker.mounted_jar_hashes(compose)
            self.assertEqual(jars, {
                "core.jar": hashlib.sha256(b"core bytes").hexdigest(),
                "framework.jar": hashlib.sha256(b"vendored bytes").hexdigest(),
                "missing.jar": None,
            })

    def test_server_deploy_payload_carries_jars_and_tree(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            root = Path(tempdir)
            jar = root / "mods-vendored" / "only.jar"
            jar.parent.mkdir(parents=True)
            jar.write_bytes(b"bytes")
            compose = self.write_compose(root, [
                "      - ../mods-vendored/only.jar:/data/mods/only.jar:ro",
            ])
            out = root / "marker.json"
            argv = [
                "write-status-marker.py", "--kind", "server_deploy", "--channel", "beta",
                "--output", str(out), "--version", "1.0", "--source-sha", "abc",
                "--tree-sha", "b" * 40, "--compose", str(compose),
            ]
            with mock.patch.object(sys, "argv", argv):
                self.assertEqual(marker.main(), 0)
            payload = json.loads(out.read_text(encoding="utf-8"))
            self.assertEqual(payload["source"]["tree_sha"], "b" * 40)
            self.assertEqual(payload["jars"], {"only.jar": hashlib.sha256(b"bytes").hexdigest()})

    def test_old_readers_shape_is_preserved(self) -> None:
        # No compose, no tree: the marker keeps its original keys and adds
        # only source.tree_sha=null — existing readers must not break.
        with tempfile.TemporaryDirectory() as tempdir:
            out = Path(tempdir) / "marker.json"
            argv = [
                "write-status-marker.py", "--kind", "server_deploy", "--channel", "prod",
                "--output", str(out), "--version", "1.0", "--source-sha", "abc",
            ]
            with mock.patch.object(sys, "argv", argv):
                self.assertEqual(marker.main(), 0)
            payload = json.loads(out.read_text(encoding="utf-8"))
            self.assertNotIn("jars", payload)
            self.assertIsNone(payload["source"]["tree_sha"])
            self.assertEqual(payload["source"]["sha"], "abc")
            self.assertIn("health_verified_at", payload)


class HandoffProgressPayloadTests(unittest.TestCase):
    """handoff_progress carries a deploy across the prepare/activate process split."""

    def _write(self, output, phase, sha):
        subprocess.run(
            [sys.executable, str(MODULE_PATH), "--kind", "handoff_progress",
             "--channel", "beta", "--output", str(output), "--phase", phase,
             "--source-sha", sha, "--version", "1.2.3-test"],
            check=True, capture_output=True)
        return json.loads(output.read_text(encoding="utf-8"))

    def test_started_at_survives_the_prepare_activate_split(self):
        with tempfile.TemporaryDirectory() as tempdir:
            out = Path(tempdir) / "progress.json"
            first = self._write(out, "pre-stop", "a" * 40)
            second = self._write(out, "runtime-swap", "a" * 40)
            self.assertEqual(second["started_at"], first["started_at"])
            self.assertEqual(second["phase"], "runtime-swap")
            self.assertEqual([p["name"] for p in second["phases"]],
                             ["pre-stop", "runtime-swap"])

    def test_a_different_source_starts_a_new_deploy(self):
        with tempfile.TemporaryDirectory() as tempdir:
            out = Path(tempdir) / "progress.json"
            self._write(out, "pre-stop", "a" * 40)
            second = self._write(out, "pre-stop", "b" * 40)
            self.assertEqual([p["name"] for p in second["phases"]], ["pre-stop"])

    def test_phase_history_is_capped(self):
        with tempfile.TemporaryDirectory() as tempdir:
            out = Path(tempdir) / "progress.json"
            for index in range(marker.PHASE_HISTORY_LIMIT + 5):
                payload = self._write(out, f"phase-{index}", "a" * 40)
            self.assertEqual(len(payload["phases"]), marker.PHASE_HISTORY_LIMIT)
            self.assertEqual(payload["phases"][-1]["name"],
                             f"phase-{marker.PHASE_HISTORY_LIMIT + 4}")

    def test_corrupt_previous_marker_does_not_break_the_write(self):
        with tempfile.TemporaryDirectory() as tempdir:
            out = Path(tempdir) / "progress.json"
            out.write_text("{not json", encoding="utf-8")
            payload = self._write(out, "pre-stop", "a" * 40)
            self.assertEqual(payload["phase"], "pre-stop")
            self.assertTrue(payload["started_at"])

    def test_progress_payload_carries_no_failure_block(self):
        with tempfile.TemporaryDirectory() as tempdir:
            out = Path(tempdir) / "progress.json"
            payload = self._write(out, "pre-stop", "a" * 40)
            self.assertNotIn("failure", payload)
            self.assertEqual(payload["kind"], "handoff_progress")


class DeployDurationTests(unittest.TestCase):
    """server_deploy folds in the handoff's own timing, and never fails doing it.

    A marker write failure keeps the channel quarantined, so a missing or corrupt
    progress file must cost a duration readout and nothing else.
    """

    def _server_deploy(self, output, progress_file):
        return subprocess.run(
            [sys.executable, str(MODULE_PATH), "--kind", "server_deploy",
             "--channel", "beta", "--output", str(output), "--version", "1.2.3-test",
             "--source-sha", "a" * 40, "--progress-file", str(progress_file)],
            capture_output=True, text=True)

    def _progress(self, path, seconds_ago):
        from datetime import datetime, timedelta, timezone
        now = datetime.now(timezone.utc).replace(microsecond=0)
        started = (now - timedelta(seconds=seconds_ago)).isoformat().replace("+00:00", "Z")
        path.write_text(json.dumps({
            "started_at": started, "phase": "deployment-marker",
            "source": {"sha": "a" * 40},
            "phases": [{"name": "pre-stop", "at": started}],
        }), encoding="utf-8")

    def test_duration_and_phases_are_folded_in(self):
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            progress = temp / "progress.json"
            self._progress(progress, 432)
            out = temp / "deploy.json"
            result = self._server_deploy(out, progress)
            self.assertEqual(result.returncode, 0, result.stderr)
            payload = json.loads(out.read_text(encoding="utf-8"))
            # The subprocess can cross a wall-clock second after the fixture is
            # written. Verify the folded timestamps rather than assuming it cannot.
            started = json.loads(progress.read_text())["started_at"]
            self.assertEqual(payload["started_at"], started)
            self.assertGreaterEqual(payload["duration_seconds"], 432)
            elapsed = marker.parse_utc(payload["completed_at"]) - marker.parse_utc(started)
            self.assertEqual(payload["duration_seconds"], int(elapsed.total_seconds()))
            self.assertEqual([p["name"] for p in payload["phases"]], ["pre-stop"])

    def test_corrupt_progress_file_still_writes_a_valid_marker(self):
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            progress = temp / "progress.json"
            progress.write_text("{not json", encoding="utf-8")
            out = temp / "deploy.json"
            result = self._server_deploy(out, progress)
            self.assertEqual(result.returncode, 0, result.stderr)
            payload = json.loads(out.read_text(encoding="utf-8"))
            self.assertNotIn("duration_seconds", payload)
            self.assertEqual(payload["kind"], "server_deploy")
            self.assertIn("health_verified_at", payload)

    def test_missing_progress_file_still_writes_a_valid_marker(self):
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            out = temp / "deploy.json"
            result = self._server_deploy(out, temp / "absent.json")
            self.assertEqual(result.returncode, 0, result.stderr)
            payload = json.loads(out.read_text(encoding="utf-8"))
            self.assertNotIn("duration_seconds", payload)
            self.assertEqual(payload["kind"], "server_deploy")


if __name__ == "__main__":
    unittest.main()
