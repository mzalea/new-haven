import hashlib
import importlib.util
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock


MODULE_PATH = Path(__file__).parents[1] / "verify-client-pack.py"
SPEC = importlib.util.spec_from_file_location("verify_client_pack", MODULE_PATH)
assert SPEC and SPEC.loader
verify_client_pack = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(verify_client_pack)


class VerifyClientPackTests(unittest.TestCase):
    def test_accepts_exact_publication(self) -> None:
        pack = b'name = "New Haven"\nversion = "test"\n'
        marker = {
            "schema_version": 1,
            "kind": "client_publish",
            "channel": "beta",
            "version": "test",
            "source": {"sha": "abc"},
            "pack_toml_sha256": hashlib.sha256(pack).hexdigest(),
        }
        self.assertEqual(verify_client_pack.validate_publication(marker, pack, "beta", "abc", "test"), [])

    def test_require_clean_rejects_dirty_or_non_github_publication(self) -> None:
        pack = b'version = "test"\n'
        marker = {"schema_version": 1, "kind": "client_publish", "channel": "beta", "version": "test",
                  "source": {"sha": "abc", "kind": "github", "dirty": False},
                  "pack_toml_sha256": hashlib.sha256(pack).hexdigest()}
        self.assertEqual(verify_client_pack.validate_publication(marker, pack, "beta", "abc", "test", True), [])
        marker["source"]["dirty"] = True
        self.assertIn("publication is not a clean GitHub revision",
                      verify_client_pack.validate_publication(marker, pack, "beta", "abc", "test", True))

    def test_same_source_sha_cannot_substitute_stale_artifact_bytes(self) -> None:
        pack = b'version = "test"\nname = "stale"\n'
        marker = {"schema_version": 1, "kind": "client_publish", "channel": "beta", "version": "test",
                  "source": {"sha": "abc"}, "pack_toml_sha256": hashlib.sha256(pack).hexdigest()}
        expected = hashlib.sha256(b'version = "test"\nname = "current"\n').hexdigest()
        self.assertEqual(verify_client_pack.validate_publication(marker, pack, "beta", "abc", "test"), [])
        self.assertIn("public pack.toml differs from the expected artifact",
                      verify_client_pack.validate_publication(marker, pack, "beta", "abc", "test", expected_pack_sha=expected))

    def test_rejects_stale_sha(self) -> None:
        pack = b"pack"
        marker = {
            "schema_version": 1,
            "kind": "client_publish",
            "channel": "beta",
            "version": "test",
            "source": {"sha": "old"},
            "pack_toml_sha256": hashlib.sha256(pack).hexdigest(),
        }
        errors = verify_client_pack.validate_publication(marker, pack, "beta", "new", "test")
        self.assertTrue(any("marker SHA" in error for error in errors))

    def test_rejects_pack_from_different_pages_release(self) -> None:
        marker = {
            "schema_version": 1,
            "kind": "client_publish",
            "channel": "beta",
            "version": "test",
            "source": {"sha": "abc"},
            "pack_toml_sha256": hashlib.sha256(b"expected").hexdigest(),
        }
        errors = verify_client_pack.validate_publication(marker, b"stale", "beta", "abc", "test")
        self.assertIn("public pack.toml does not match the publication marker", errors)

    def test_rejects_wrong_schema_channel_version_and_malformed_hash(self) -> None:
        marker = {
            "schema_version": 2,
            "kind": "client_publish",
            "channel": "prod",
            "version": "old",
            "source": {"sha": "abc"},
            "pack_toml_sha256": "not-a-hash",
        }
        errors = verify_client_pack.validate_publication(marker, b"pack", "beta", "abc", "new")
        self.assertTrue(any("schema_version" in error for error in errors))
        self.assertTrue(any("marker channel" in error for error in errors))
        self.assertTrue(any("marker version" in error for error in errors))
        self.assertTrue(any("lowercase SHA-256" in error for error in errors))

    def test_rejects_pack_toml_with_wrong_version(self) -> None:
        pack = b'version = "old"\n'
        marker = {
            "schema_version": 1,
            "kind": "client_publish",
            "channel": "beta",
            "version": "new",
            "source": {"sha": "abc"},
            "pack_toml_sha256": hashlib.sha256(pack).hexdigest(),
        }
        errors = verify_client_pack.validate_publication(marker, pack, "beta", "abc", "new")
        self.assertTrue(any("pack.toml version" in error for error in errors))

    def test_emits_the_validated_pack_hash(self) -> None:
        pack = b'version = "test"\n'
        digest = hashlib.sha256(pack).hexdigest()
        marker = {
            "schema_version": 1,
            "kind": "client_publish",
            "channel": "beta",
            "version": "test",
            "source": {"sha": "abc"},
            "pack_toml_sha256": digest,
        }
        with tempfile.TemporaryDirectory() as tempdir:
            root = Path(tempdir)
            marker_path = root / "status.json"
            pack_path = root / "pack.toml"
            output_path = root / "pack.sha256"
            marker_path.write_text(json.dumps(marker), encoding="utf-8")
            pack_path.write_bytes(pack)
            argv = [
                "verify-client-pack.py", "--marker-file", str(marker_path),
                "--pack-file", str(pack_path), "--channel", "beta",
                "--source-sha", "abc", "--version", "test",
                "--emit-pack-sha", str(output_path),
            ]
            with mock.patch.object(sys, "argv", argv):
                self.assertEqual(verify_client_pack.main(), 0)
            self.assertEqual(output_path.read_text(encoding="utf-8"), f"{digest}\n")


if __name__ == "__main__":
    unittest.main()
