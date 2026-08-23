import hashlib
import importlib.util
import unittest
from pathlib import Path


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


if __name__ == "__main__":
    unittest.main()
