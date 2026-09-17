"""Promotion reuse must prove all evidence; every uncertainty runs normal tests."""
import copy
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import subprocess
import tempfile
import textwrap
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("reuse", ROOT / "scripts/ci/reuse-promotion-ci.py")
reuse = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(reuse)
REPOSITORY = "mzalea/new-haven"


class ReuseEvidenceTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name)
        self.git("init", "-q")
        (self.repo / "pack").mkdir()
        (self.repo / "pack/version.toml").write_text('version = "test"\n')
        (self.repo / "runtime.txt").write_text("tested")
        self.git("add", ".")
        tree = self.git("write-tree")
        self.beta_sha = self.git("commit-tree", tree, "-m", "tested main")
        self.merge_sha = self.git("commit-tree", tree, "-p", self.beta_sha, "-m", "promotion merge")
        (self.repo / "runtime.txt").write_text("untested")
        self.git("add", ".")
        self.changed_sha = self.git("commit-tree", self.git("write-tree"), "-p", self.beta_sha, "-m", "changed")
        self.event = {"pull_request": {
            "base": {"ref": "release/prod", "repo": {"full_name": REPOSITORY}},
            "head": {"repo": {"full_name": REPOSITORY}}}}
        self.marker = {"schema_version": 1, "kind": "server_deploy", "channel": "beta",
                       "source": {"sha": self.beta_sha, "kind": "github", "dirty": False},
                       "version": "test", "health_verified_at": "2026-09-17T00:00:00Z"}
        self.run = {"id": 100, "run_attempt": 1, "path": ".github/workflows/ci.yml",
                    "event": "push", "head_branch": "main", "head_sha": self.beta_sha,
                    "head_repository": {"full_name": REPOSITORY},
                    "status": "completed", "conclusion": "success"}
        self.jobs = {"total_count": 2, "jobs": [
            {"name": "ci complete", "status": "completed", "conclusion": "success"},
            {"name": "irrelevant mod", "status": "completed", "conclusion": "skipped"}]}
        self.pack = b'version = "test"\n'
        self.client = {**self.marker, "kind": "client_publish",
                       "pack_toml_sha256": hashlib.sha256(self.pack).hexdigest()}

    def git(self, *args):
        return subprocess.check_output(["git", "-C", str(self.repo),
            "-c", "user.name=Test", "-c", "user.email=test@example.invalid", *args], text=True).strip()

    def decision(self, *, event_name="pull_request", event=None, target=None,
                 markers=None, runs=None, jobs=None, public=None, current=999):
        runs = runs if runs is not None else [self.run]
        snapshots = markers if markers is not None else [self.marker, self.marker]
        api = [ {"workflow_runs": runs}, jobs if jobs is not None else self.jobs,
                {"workflow_runs": runs} ]
        with patch.object(reuse.beta, "healthy_beta_marker", side_effect=snapshots), \
             patch.object(reuse, "github_json", side_effect=api), \
             patch.object(reuse.publication, "fetch", side_effect=public if public is not None else [
                 json.dumps(self.client).encode(), self.pack]):
            return reuse.decide(self.repo, target or self.merge_sha, event_name,
                                event if event is not None else self.event, REPOSITORY, str(self.repo), current)

    def test_reuses_identical_tree_with_clean_beta_publication_and_main_ci(self):
        evidence, reason = self.decision()
        self.assertNotEqual(self.merge_sha, self.beta_sha)
        self.assertEqual(evidence["target_sha"], self.merge_sha)
        self.assertEqual(evidence["beta_sha"], self.beta_sha)
        self.assertEqual(evidence["ci_run_id"], 100)
        self.assertEqual(evidence["pack_sha256"], hashlib.sha256(self.pack).hexdigest())

    def test_normal_pr_push_and_fork_never_query_reuse_evidence(self):
        main_pr = copy.deepcopy(self.event)
        main_pr["pull_request"]["base"]["ref"] = "main"
        fork = copy.deepcopy(self.event)
        fork["pull_request"]["head"]["repo"]["full_name"] = "someone/fork"
        with patch.object(reuse, "github_json") as api, \
             patch.object(reuse.beta, "healthy_beta_marker") as beta:
            for name, event in (("push", self.event), ("pull_request", main_pr),
                                ("pull_request", fork), ("pull_request", []),
                                ("pull_request", {"pull_request": {}})):
                with self.subTest(event=event):
                    evidence, _ = reuse.decide(self.repo, self.merge_sha, name, event,
                                               REPOSITORY, str(self.repo), 999)
                    self.assertIsNone(evidence)
            api.assert_not_called()
            beta.assert_not_called()

    def test_changed_tree_and_invalid_server_marker_force_full_ci(self):
        evidence, _ = self.decision(target=self.changed_sha)
        self.assertIsNone(evidence)
        for patch_value in ({"kind": "client_publish"}, {"channel": "prod"},
                            {"health_verified_at": ""},
                            {"source": {**self.marker["source"], "dirty": True}},
                            {"version": "wrong"}):
            with self.subTest(patch_value=patch_value):
                evidence, _ = self.decision(markers=[{**self.marker, **patch_value}])
                self.assertIsNone(evidence)

    def test_missing_or_wrong_ci_evidence_forces_full_ci(self):
        for changes in ({"conclusion": "failure"}, {"conclusion": "cancelled"},
                        {"status": "in_progress"}, {"event": "pull_request"},
                        {"head_branch": "release/prod"}, {"head_sha": "0" * 40},
                        {"path": ".github/workflows/deploy-beta.yml"},
                        {"head_repository": {"full_name": "someone/fork"}},
                        {"run_attempt": 0}, {"id": 999}):
            with self.subTest(changes=changes):
                evidence, _ = self.decision(runs=[{**self.run, **changes}])
                self.assertIsNone(evidence)
        self.assertIsNone(self.decision(runs=[])[0])

    def test_newer_failed_run_is_not_replaced_by_older_green_run(self):
        failed = {**self.run, "id": 101, "conclusion": "failure"}
        self.assertIsNone(self.decision(runs=[self.run, failed])[0])

    def test_missing_gate_partial_jobs_or_failed_job_force_full_ci(self):
        for jobs in ({"total_count": 3, "jobs": self.jobs["jobs"]},
                     {"total_count": 0, "jobs": []},
                     {"total_count": 1, "jobs": [self.jobs["jobs"][1]]},
                     {"total_count": 1, "jobs": [{"name": "ci complete", "status": "completed", "conclusion": "skipped"}]},
                     {"total_count": 2, "jobs": [self.jobs["jobs"][0],
                         {"name": "build", "status": "completed", "conclusion": "failure"}]}):
            with self.subTest(jobs=jobs):
                self.assertIsNone(self.decision(jobs=jobs)[0])

    def test_dirty_stale_or_corrupt_publication_forces_full_ci(self):
        for client in ({**self.client, "source": {**self.client["source"], "dirty": True}},
                       {**self.client, "source": {**self.client["source"], "sha": "0" * 40}},
                       {**self.client, "pack_toml_sha256": "0" * 64}):
            with self.subTest(client=client):
                self.assertIsNone(self.decision(public=[json.dumps(client).encode(), self.pack])[0])
        self.assertIsNone(self.decision(public=[b"not json"])[0])

    def test_beta_change_or_ci_rerun_during_read_forces_full_ci(self):
        self.assertIsNone(self.decision(markers=[self.marker, {**self.marker, "completed_at": "later"}])[0])
        for latest in ({**self.run, "id": 101}, {**self.run, "run_attempt": 2}):
            with patch.object(reuse.beta, "healthy_beta_marker", return_value=self.marker), \
                 patch.object(reuse.publication, "fetch", side_effect=[json.dumps(self.client).encode(), self.pack]), \
                 patch.object(reuse, "github_json", side_effect=[
                     {"workflow_runs": [self.run]}, self.jobs, {"workflow_runs": [latest]}]):
                self.assertIsNone(reuse.decide(self.repo, self.merge_sha, "pull_request", self.event,
                                               REPOSITORY, str(self.repo), 999)[0])

    def test_api_outage_and_beta_unavailable_force_full_ci(self):
        for seam, error in (("api", subprocess.TimeoutExpired("gh", 15)),
                            ("api", ValueError("GitHub unavailable")),
                            ("beta", ValueError("beta handoff is quarantined")),
                            ("beta", OSError("marker unavailable"))):
            with self.subTest(seam=seam, error=error), \
                 patch.object(reuse.beta, "healthy_beta_marker", return_value=self.marker,
                              side_effect=error if seam == "beta" else None), \
                 patch.object(reuse, "github_json", side_effect=error if seam == "api" else None):
                evidence, reason = reuse.decide(self.repo, self.merge_sha, "pull_request", self.event,
                                                REPOSITORY, str(self.repo), 999)
                self.assertIsNone(evidence)
                self.assertTrue(reason)

    def test_cli_writes_explicit_fallback_output(self):
        event = self.repo / "event.json"
        event.write_text("broken JSON")
        output = self.repo / "output"
        with patch("sys.argv", ["reuse", "--repo", str(self.repo), "--event", str(event),
                                "--target-sha", self.merge_sha, "--repository", REPOSITORY,
                                "--beta-root", str(self.repo)]), \
             patch.dict(os.environ, {"GITHUB_OUTPUT": str(output), "GITHUB_STEP_SUMMARY": ""}):
            reuse.main()
        self.assertEqual(output.read_text(), "reuse_ci=false\n")


class WorkflowRoutingTests(unittest.TestCase):
    def test_only_verified_reuse_skips_jobs_and_remote_gradle_cache_is_gone(self):
        text = (ROOT / ".github/workflows/ci.yml").read_text()
        self.assertNotIn("actions/cache@", text)
        for job, next_job in (("changes", "check-mods"), ("dashboard-tests", "ci-complete")):
            section = text.split(f"\n  {job}:", 1)[1].split(f"\n  {next_job}:", 1)[0]
            self.assertIn("if: needs.pipeline-block.outputs.reuse_ci != 'true'", section)
        self.assertIn("if: github.event_name == 'pull_request' && github.base_ref == 'release/prod'", text)

    def test_final_gate_rejects_partial_normal_runs_and_any_failure(self):
        text = (ROOT / ".github/workflows/ci.yml").read_text()
        script = textwrap.dedent(text.split("      - name: Fail if any needed job failed\n        run: |\n", 1)[1])
        for reused, block, changes, dashboard, failed, expected in (
            ("true", "success", "skipped", "skipped", "false", 0),
            ("false", "success", "success", "success", "false", 0),
            ("false", "success", "skipped", "success", "false", 1),
            ("false", "success", "success", "skipped", "false", 1),
            ("true", "failure", "skipped", "skipped", "true", 1),
            ("false", "success", "success", "success", "true", 1),
        ):
            rendered = script
            for key, value in {
                "contains(needs.*.result, 'failure') || contains(needs.*.result, 'cancelled')": failed,
                "needs.pipeline-block.outputs.reuse_ci": reused,
                "needs.pipeline-block.result": block,
                "needs.changes.result": changes,
                "needs.dashboard-tests.result": dashboard,
            }.items():
                rendered = rendered.replace("${{ " + key + " }}", value)
            with self.subTest(reused=reused, changes=changes, dashboard=dashboard, failed=failed):
                result = subprocess.run(["bash", "-c", rendered], capture_output=True, text=True)
                self.assertEqual(result.returncode, expected, result.stderr)


if __name__ == "__main__":
    unittest.main()
