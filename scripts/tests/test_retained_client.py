import hashlib
import importlib.util
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("retained", ROOT / "scripts/recover-published-tree.py")
retained = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(retained)


class RetainedClientTests(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.repo = Path(temporary.name)
        self.git("init", "-q", "-b", "main")

    def git(self, *args):
        env = {**os.environ, "GIT_AUTHOR_NAME": "Test", "GIT_COMMITTER_NAME": "Test",
               "GIT_AUTHOR_EMAIL": "test@example.invalid", "GIT_COMMITTER_EMAIL": "test@example.invalid"}
        return subprocess.check_output(["git", "-C", str(self.repo), *args], env=env, text=True).strip()

    def publish(self, sha, content, parent=None):
        beta = self.repo / "beta"
        beta.mkdir(exist_ok=True)
        (beta / "pack.toml").write_text(content)
        digest = hashlib.sha256(content.encode()).hexdigest()
        (beta / "status.json").write_text(json.dumps({"kind": "client_publish", "channel": "beta", "version": "test",
            "source": {"sha": sha, "kind": "github", "dirty": False}, "pack_toml_sha256": digest}))
        self.git("add", ".")
        revision = self.git("commit-tree", self.git("write-tree"), *(["-p", parent] if parent else []), "-m", "fixture")
        self.git("update-ref", "refs/heads/main", revision)
        return revision, digest

    def test_component_recovery_selects_exact_old_bytes_not_newer_same_source(self):
        first, digest = self.publish("a" * 40, "first")
        second, _ = self.publish("a" * 40, "different bytes", first)
        self.publish("b" * 40, "new release", second)
        self.assertEqual(retained.retained_revision(self.repo, "beta", "a" * 40, "test", digest), first)
        self.assertEqual(retained.retained_revision(self.repo, "beta", "a" * 40, "test"), second)
        with self.assertRaisesRegex(ValueError, "no matching retained"):
            retained.retained_revision(self.repo, "beta", "a" * 40, "test", "0" * 64)

    def test_missing_publication_never_falls_back_to_floating_generation(self):
        self.publish("b" * 40, "unrelated")
        with self.assertRaisesRegex(ValueError, "refusing to regenerate"):
            retained.retained_revision(self.repo, "beta", "a" * 40, "test")

    def test_retained_tree_verifies_the_index_and_every_indexed_file(self):
        path = self.repo / "mods/example.jar"
        path.parent.mkdir()
        path.write_bytes(b"retained artifact")
        file_hash = hashlib.sha256(path.read_bytes()).hexdigest()
        index = f'hash-format="sha256"\n[[files]]\nfile="mods/example.jar"\nhash="{file_hash}"\n'
        (self.repo / "index.toml").write_text(index)
        index_hash = hashlib.sha256(index.encode()).hexdigest()
        (self.repo / "pack.toml").write_text(f'[index]\nfile="index.toml"\nhash-format="sha256"\nhash="{index_hash}"\n')
        retained.verify_tree(self.repo)
        path.write_bytes(b"corrupted after publication")
        with self.assertRaisesRegex(ValueError, "file hash mismatch"):
            retained.verify_tree(self.repo)


if __name__ == "__main__":
    unittest.main()
