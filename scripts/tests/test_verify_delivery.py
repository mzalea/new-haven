import hashlib
import importlib.util
import json
import subprocess
import tempfile
import unittest
import unittest.mock
from pathlib import Path


MODULE_PATH = Path(__file__).parents[1] / "verify-delivery.py"
SPEC = importlib.util.spec_from_file_location("verify_delivery", MODULE_PATH)
assert SPEC and SPEC.loader
vd = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(vd)


def git(repo: Path, *args: str) -> str:
    return subprocess.check_output(
        ["git", "-C", str(repo), "-c", "user.email=t@t", "-c", "user.name=t", *args],
        text=True).strip()


class DriftFixture(unittest.TestCase):
    """A miniature repo that doubles as the live beta root, mirroring the
    real layout: managed trees, a compose with custom + vendored jar mounts,
    and a deploy marker recording the deployed revision and jar hashes."""

    def setUp(self) -> None:
        self.tempdir = tempfile.TemporaryDirectory()
        self.addCleanup(self.tempdir.cleanup)
        self.root = Path(self.tempdir.name)
        git(self.root, "init", "-q")

        (self.root / "server/config-overrides").mkdir(parents=True)
        (self.root / "server/config-overrides/mod.toml").write_text("a = 1\n")
        (self.root / "pack/datapacks/dp/data").mkdir(parents=True)
        (self.root / "pack/datapacks/dp/data/fn.json").write_text("{}\n")
        (self.root / "mods/core/build/libs").mkdir(parents=True)
        (self.root / "mods/core/build/libs/core-0.1.0.jar").write_bytes(b"core")
        (self.root / "mods-vendored").mkdir()
        (self.root / "mods-vendored/framework-1.jar").write_bytes(b"vendored")
        (self.root / "server/beta").mkdir(parents=True)
        (self.root / "server/beta/compose.yml").write_text(
            "services:\n  minecraft:\n    volumes:\n"
            "      - ../../mods/core/build/libs/core-0.1.0.jar:/data/mods/core.jar:ro\n"
            "      - ../../mods-vendored/framework-1.jar:/data/mods/framework.jar:ro\n")
        # Build outputs are gitignored in the real repo; mirror that.
        (self.root / ".gitignore").write_text("mods/*/build/\n")
        git(self.root, "add", ".")
        git(self.root, "commit", "-qm", "deployed revision")
        self.sha = git(self.root, "rev-parse", "HEAD")

        data = self.root / "server/beta/data"
        data.mkdir(parents=True)
        marker = {
            "schema_version": 1, "kind": "server_deploy", "channel": "beta",
            "version": "1.0", "completed_at": "2026-09-19T00:00:00Z",
            "source": {"sha": self.sha, "kind": "github", "dirty": False,
                       "tree_sha": git(self.root, "rev-parse", "HEAD^{tree}")},
            "jars": {
                "core.jar": hashlib.sha256(b"core").hexdigest(),
                "framework.jar": hashlib.sha256(b"vendored").hexdigest(),
            },
        }
        (data / ".newhaven-deploy.json").write_text(json.dumps(marker))

        self.allowlist = self.root / "allow.toml"
        self.allowlist.write_text("")
        vd.CHANNELS["beta"]["root"] = str(self.root)

    def drift(self) -> dict:
        return vd.collect_drift("beta", self.root, self.allowlist)

    def test_clean_when_live_matches_git_and_marker(self) -> None:
        report = self.drift()
        self.assertEqual(report["drift"], [])
        self.assertEqual(report["deployed"]["sha"], self.sha)

    def test_edited_managed_file_is_drift_even_uncommitted(self) -> None:
        (self.root / "server/config-overrides/mod.toml").write_text("a = 2\n")
        kinds = [f["kind"] for f in self.drift()["drift"]]
        self.assertEqual(kinds, ["managed-drift"])

    def test_live_extra_in_mirrored_tree_is_drift(self) -> None:
        (self.root / "pack/datapacks/dp/stale.json").write_text("{}")
        kinds = [f["kind"] for f in self.drift()["drift"]]
        self.assertEqual(kinds, ["managed-extra"])

    def test_deleted_managed_file_is_drift(self) -> None:
        (self.root / "server/config-overrides/mod.toml").unlink()
        kinds = [f["kind"] for f in self.drift()["drift"]]
        self.assertEqual(kinds, ["managed-missing"])

    def test_stale_jar_rebuild_without_redeploy_is_drift(self) -> None:
        (self.root / "mods/core/build/libs/core-0.1.0.jar").write_bytes(b"rebuilt")
        kinds = [f["kind"] for f in self.drift()["drift"]]
        self.assertEqual(kinds, ["jar-drift"])

    def test_vendored_jar_differing_from_git_is_drift(self) -> None:
        (self.root / "mods-vendored/framework-1.jar").write_bytes(b"swapped")
        kinds = sorted(f["kind"] for f in self.drift()["drift"])
        # differs from both the deploy marker and the git blob
        self.assertEqual(kinds, ["jar-drift", "vendored-drift"])

    def test_allowlist_reclassifies_with_reason(self) -> None:
        (self.root / "server/config-overrides/mod.toml").write_text("a = 2\n")
        self.allowlist.write_text(
            '[[allow]]\npath = "server/config-overrides/*.toml"\n'
            'channels = ["beta"]\nreason = "test divergence"\n')
        report = self.drift()
        self.assertEqual(report["drift"], [])
        self.assertIn("test divergence", report["expected"][0]["detail"])

    def test_quarantine_marker_fails_the_run(self) -> None:
        (self.root / "server/beta/data/.newhaven-handoff-failure.json").write_text(
            json.dumps({"failure": {"message": "boom"}}))
        report = self.drift()
        self.assertEqual(report["drift"][0]["kind"], "quarantine")

    def test_missing_marker_is_unverifiable_not_clean(self) -> None:
        (self.root / "server/beta/data/.newhaven-deploy.json").unlink()
        with self.assertRaises(vd.Unverifiable):
            self.drift()

    def test_marker_without_jar_hashes_notes_instead_of_failing(self) -> None:
        data = self.root / "server/beta/data/.newhaven-deploy.json"
        marker = json.loads(data.read_text())
        del marker["jars"]
        data.write_text(json.dumps(marker))
        report = self.drift()
        self.assertEqual(report["drift"], [])
        self.assertEqual(len(report["errors"]), 2)  # both jars unrecorded


class ContractFixture(unittest.TestCase):
    """Contract composition with all external seams patched: the point under
    test is that every check reports, failures compose into a refusal, and a
    crashed check fails loudly instead of passing silently."""

    def setUp(self) -> None:
        self.tempdir = tempfile.TemporaryDirectory()
        self.addCleanup(self.tempdir.cleanup)
        self.repo = Path(self.tempdir.name)
        git(self.repo, "init", "-q")
        (self.repo / "f").write_text("x")
        (self.repo / "scripts/deploy").mkdir(parents=True)
        (self.repo / "scripts/deploy/backup-prod.py").write_text("# coverage plan stub\n")
        git(self.repo, "add", ".")
        git(self.repo, "commit", "-qm", "candidate")
        self.sha = git(self.repo, "rev-parse", "HEAD")

        self.patches = {
            "healthy_beta_marker": lambda root: {"source": {"sha": "beta" * 10}},
            "matching_beta_sha": lambda repo, target, marker: "b" * 40,
            "gh_json": lambda endpoint: {"workflow_runs": [
                {"id": 1, "event": "push", "status": "completed", "conclusion": "success"}]},
            "gh_variable": lambda name: "on",
            "ssh_run": lambda host, script, stdin="": "",
            "collect_drift": lambda channel, repo, allowlist: {"drift": [], "expected": []},
            "block_rc": 0,
        }

    def run_patched(self) -> dict:
        real_run = vd.subprocess.run

        def fake_run(argv, **kwargs):
            if any("check-pipeline-block.py" in str(a) for a in argv):
                class R:
                    returncode = self.patches["block_rc"]
                    stdout = "blocked" if self.patches["block_rc"] else ""
                return R()
            return real_run(argv, **kwargs)

        with unittest.mock.patch.object(vd._beta_mod, "healthy_beta_marker", self.patches["healthy_beta_marker"]), \
             unittest.mock.patch.object(vd._beta_mod, "matching_beta_sha", self.patches["matching_beta_sha"]), \
             unittest.mock.patch.object(vd, "gh_json", self.patches["gh_json"]), \
             unittest.mock.patch.object(vd, "gh_variable", self.patches["gh_variable"]), \
             unittest.mock.patch.object(vd, "ssh_run", self.patches["ssh_run"]), \
             unittest.mock.patch.object(vd, "collect_drift", self.patches["collect_drift"]), \
             unittest.mock.patch.object(vd.subprocess, "run", fake_run):
            return vd.run_contract(self.sha, self.repo)

    def test_all_green_passes_with_full_checklist(self) -> None:
        report = self.run_patched()
        self.assertTrue(report["pass"])
        names = [c["check"] for c in report["checks"]]
        self.assertEqual(names, [
            "beta_ran_it", "candidate_tree_green", "beta_drift_clean",
            "no_pipeline_block", "backup_age",
            "restore_proof_fresh", "join_gate_armed"])
        self.assertTrue(all(c["pass"] for c in report["checks"]))

    def test_single_failure_refuses_promotion(self) -> None:
        self.patches["block_rc"] = 1
        report = self.run_patched()
        self.assertFalse(report["pass"])
        failing = [c["check"] for c in report["checks"] if not c["pass"]]
        self.assertEqual(failing, ["no_pipeline_block"])

    def test_backup_age_is_advisory_and_never_blocks(self) -> None:
        # backups are taken on demand (#275); a stale or missing archive must be
        # reported, not enforced, or the promotion gate silently means less
        original = self.patches["ssh_run"]

        def no_archive(target, command, stdin=None):
            if command.lstrip().startswith("ls -t"):
                return ""
            return original(target, command, stdin=stdin)

        self.patches["ssh_run"] = no_archive
        self.addCleanup(lambda: self.patches.__setitem__("ssh_run", original))
        report = self.run_patched()
        by_name = {c["check"]: c for c in report["checks"]}
        self.assertTrue(report["pass"], "a missing backup must not refuse a promotion")
        self.assertTrue(by_name["backup_age"]["pass"])
        self.assertTrue(by_name["backup_age"]["advisory"])
        self.assertIn("no recovery archive", by_name["backup_age"]["evidence"])

    def test_no_beta_proof_fails_dependent_checks_not_crashes(self) -> None:
        def raise_it(root):
            raise ValueError("beta handoff is quarantined")
        self.patches["healthy_beta_marker"] = raise_it
        report = self.run_patched()
        self.assertFalse(report["pass"])
        by_name = {c["check"]: c for c in report["checks"]}
        self.assertFalse(by_name["beta_ran_it"]["pass"])
        self.assertIn("quarantined", by_name["beta_ran_it"]["evidence"])
        self.assertFalse(by_name["candidate_tree_green"]["pass"])

    def test_operator_block_fails_contract(self) -> None:
        self.patches["block_rc"] = 1
        report = self.run_patched()
        by_name = {c["check"]: c for c in report["checks"]}
        self.assertFalse(by_name["no_pipeline_block"]["pass"])

    def test_bootstrap_grace_without_archive_then_hard_requirement(self) -> None:
        # no archive on the VPS -> bootstrap pass
        report = self.run_patched()
        by_name = {c["check"]: c for c in report["checks"]}
        self.assertTrue(by_name["restore_proof_fresh"]["pass"])
        self.assertIn("bootstrap", by_name["restore_proof_fresh"]["evidence"])
        # pointer set, but the archive it names is gone -> dangling pointer,
        # not a claim about a file nobody looked at
        self.patches["ssh_run"] = lambda host, script, stdin="": (
            "/opt/new-haven/backups/x.tar\n" if "backups/latest" in script
            else "no" if script.lstrip().startswith("test -f") else "")
        report = self.run_patched()
        by_name = {c["check"]: c for c in report["checks"]}
        self.assertTrue(by_name["restore_proof_fresh"]["pass"])
        self.assertIn("dangling", by_name["restore_proof_fresh"]["evidence"])
        self.assertIn("/opt/new-haven/backups/x.tar", by_name["restore_proof_fresh"]["evidence"])
        self.assertNotIn("pre-#248", by_name["restore_proof_fresh"]["evidence"])
        # pointer set, file present, pre-#248 archive (no recovery manifest)
        # -> still bootstrap grace
        self.patches["ssh_run"] = lambda host, script, stdin="": (
            "/opt/new-haven/backups/x.tar\n" if "backups/latest" in script
            else "yes" if script.lstrip().startswith("test -f")
            else "no" if "-tf" in script else "")
        report = self.run_patched()
        by_name = {c["check"]: c for c in report["checks"]}
        self.assertTrue(by_name["restore_proof_fresh"]["pass"])
        self.assertIn("pre-#248", by_name["restore_proof_fresh"]["evidence"])
        # drillable archive exists, no drill recorded -> hard fail
        self.patches["ssh_run"] = lambda host, script, stdin="": (
            "/opt/new-haven/backups/x.tar\n" if "backups/latest" in script
            else "yes" if script.lstrip().startswith("test -f")
            else "yes" if "-tf" in script else "")
        with unittest.mock.patch.object(vd, "RESTORE_PROOF", Path(self.tempdir.name) / "nope.json"):
            report = self.run_patched()
        by_name = {c["check"]: c for c in report["checks"]}
        self.assertFalse(by_name["restore_proof_fresh"]["pass"])

    def test_unresolvable_candidate_is_unverifiable(self) -> None:
        with self.assertRaises(vd.Unverifiable):
            vd.run_contract("deadbeef", self.repo)


class RestoreProofGuards(unittest.TestCase):
    """The drill's refusal paths; the boot path itself is exercised by the
    real weekend drill against a live archive."""

    def proof(self, ssh_stub) -> dict:
        with unittest.mock.patch.object(vd, "ssh_run", ssh_stub):
            return vd.run_restore_proof(Path("."), None, keep=False)

    def test_no_archive_is_unverifiable(self) -> None:
        with self.assertRaises(vd.Unverifiable) as ctx:
            self.proof(lambda host, script, stdin="": "")
        self.assertIn("no archive", str(ctx.exception))

    def test_pre_248_archive_is_not_drillable(self) -> None:
        def stub(host, script, stdin=""):
            if "backups/latest" in script:
                return "/opt/new-haven/backups/old.tar\n"
            if "-tf" in script:
                return "no"
            return ""
        with self.assertRaises(vd.Unverifiable) as ctx:
            self.proof(stub)
        self.assertIn("pre-#248", str(ctx.exception))

    def test_insufficient_disk_refuses_before_fetching(self) -> None:
        def stub(host, script, stdin=""):
            if "backups/latest" in script:
                return "/opt/new-haven/backups/new.tar\n"
            if "-tf" in script:
                return "yes"
            if "stat -c" in script:
                return str(10**15)  # 1 PB archive
            return ""
        with self.assertRaises(vd.Unverifiable) as ctx:
            self.proof(stub)
        self.assertIn("insufficient disk", str(ctx.exception))


if __name__ == "__main__":
    unittest.main()
