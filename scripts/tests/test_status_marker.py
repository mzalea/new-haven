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


if __name__ == "__main__":
    unittest.main()
