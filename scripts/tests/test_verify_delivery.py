import hashlib
import importlib.util
import json
import subprocess
import tempfile
import unittest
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


if __name__ == "__main__":
    unittest.main()
