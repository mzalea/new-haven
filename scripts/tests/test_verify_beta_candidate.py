"""A merge-created commit is acceptable only when its complete tree was deployed."""
import importlib.util
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("candidate", ROOT / "scripts/ci/verify-beta-candidate.py")
candidate = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(candidate)


class CandidateTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name)
        self.git("init", "-q")
        (self.repo / "runtime.txt").write_text("tested release")
        self.git("add", "runtime.txt")
        tree = self.git("write-tree")
        self.beta = self.git("commit-tree", tree, "-m", "beta candidate")
        self.promotion = self.git("commit-tree", tree, "-p", self.beta, "-m", "promotion identity")
        (self.repo / "runtime.txt").write_text("untested release")
        self.git("add", "runtime.txt")
        self.changed = self.git("commit-tree", self.git("write-tree"), "-p", self.beta, "-m", "different runtime")
        self.marker = {"schema_version": 1, "kind": "server_deploy", "channel": "beta",
                       "source": {"sha": self.beta, "kind": "github", "dirty": False},
                       "version": "test", "health_verified_at": "2026-09-17T00:00:00Z"}

    def git(self, *args):
        return subprocess.check_output([
            "git", "-C", str(self.repo), "-c", "user.name=Test", "-c", "user.email=test@example.invalid",
            *args], text=True).strip()

    def test_accepts_exact_sha_and_same_tree_promotion(self):
        self.assertNotEqual(self.beta, self.promotion)
        for target in (self.beta, self.promotion):
            self.assertEqual(candidate.matching_beta_sha(self.repo, target, self.marker), self.beta)

    def test_rejects_changed_descendant_even_with_same_version(self):
        with self.assertRaisesRegex(ValueError, "differs"):
            candidate.matching_beta_sha(self.repo, self.changed, self.marker)

    def test_rejects_unclean_missing_health_wrong_channel_and_bad_sha_before_git(self):
        variants = [[], {**self.marker, "channel": "prod"},
                    {**self.marker, "health_verified_at": ""},
                    {**self.marker, "source": {**self.marker["source"], "dirty": True}},
                    {**self.marker, "source": {**self.marker["source"], "sha": "HEAD"}}]
        with patch.object(candidate.subprocess, "check_output") as git:
            for marker in variants:
                with self.subTest(marker=marker), self.assertRaises(ValueError):
                    candidate.matching_beta_sha(self.repo, self.promotion, marker)
            git.assert_not_called()

    def test_rejects_target_ref_expression(self):
        with self.assertRaisesRegex(ValueError, "exact Git commit"):
            candidate.matching_beta_sha(self.repo, "main", self.marker)

    def test_cli_rejects_quarantine_before_any_docker_or_git_command(self):
        data = self.repo / "server/beta/data"
        data.mkdir(parents=True)
        (data / ".newhaven-handoff-failure.json").write_text("{}")
        argv = ["verify", "--repo", str(self.repo), "--target-sha", self.promotion,
                "--beta-root", str(self.repo)]
        with patch("sys.argv", argv), patch.object(candidate.subprocess, "check_output") as commands:
            with self.assertRaisesRegex(ValueError, "quarantined"):
                candidate.main()
            commands.assert_not_called()

    def test_cli_requires_current_container_health(self):
        data = self.repo / "server/beta/data"
        data.mkdir(parents=True)
        (data / ".newhaven-deploy.json").write_text(json.dumps(self.marker))
        argv = ["verify", "--repo", str(self.repo), "--target-sha", self.promotion,
                "--beta-root", str(self.repo)]
        with patch("sys.argv", argv), \
             patch.object(candidate.subprocess, "check_output", return_value="true unhealthy\n") as commands:
            with self.assertRaisesRegex(ValueError, "running and healthy"):
                candidate.main()
            self.assertEqual(commands.call_count, 1)


if __name__ == "__main__":
    unittest.main()
