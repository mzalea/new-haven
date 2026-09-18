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

    def test_activation_copies_changed_bytes_even_when_size_and_mtime_match(self):
        # Stub only Git transport. The real promotion script, rsync and local
        # publication verifier run against disposable files, with no network wait.
        pack_repo = self.repo / "public"
        (pack_repo / ".git").mkdir(parents=True)
        sha = "a" * 40
        stage = pack_repo / "handoff/beta" / sha
        (stage / "mods").mkdir(parents=True)
        destination = pack_repo / "beta/mods"
        destination.mkdir(parents=True)
        fresh, stale = stage / "mods/fixture.jar", destination / "fixture.jar"
        fresh.write_bytes(b"new")
        stale.write_bytes(b"old")
        os.utime(stale, ns=(fresh.stat().st_atime_ns, fresh.stat().st_mtime_ns))
        pack = b'version = "test"\n'
        (stage / "pack.toml").write_bytes(pack)
        (stage / "status.json").write_text(json.dumps({"schema_version": 1, "kind": "client_publish",
            "channel": "beta", "version": "test", "source": {"sha": sha},
            "pack_toml_sha256": hashlib.sha256(pack).hexdigest()}))
        source = self.repo / "source"
        (source / "pack").mkdir(parents=True)
        (source / "pack/version.toml").write_text('version = "test"\n')
        binary = self.repo / "bin"
        binary.mkdir()
        git = binary / "git"
        git.write_text('#!/bin/sh\ncase "$*" in\n"config user.name") printf "Fixture\\n";;\n"config user.email") printf "fixture@example.invalid\\n";;\nesac\nexit 0\n')
        git.chmod(0o755)
        result = subprocess.run(["bash", str(ROOT / "scripts/promote-client-pack.sh"), "beta"],
            env={**os.environ, "PATH": str(binary) + os.pathsep + os.environ["PATH"],
                 "PACK_REPO": str(pack_repo), "NH_SOURCE_REPO": str(source), "NH_SOURCE_SHA": sha,
                 "NH_CLIENT_PUBLISH_TIMEOUT_BETA": "0"}, capture_output=True, text=True, timeout=30)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(stale.read_bytes(), b"new")


if __name__ == "__main__":
    unittest.main()
