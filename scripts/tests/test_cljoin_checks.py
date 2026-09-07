"""Guard for scripts/ci/cljoin-checks.py — the two runtime assertions the client-join
smoke relies on:

  * player-online must match a WHOLE name (a substring match would accept the wrong
    client as "our" join), and
  * pack-applied must confirm the launched instance applied the EXACT promoted pack
    (the packwiz.json sha), not a mod-compatible cache it already held.
"""
from __future__ import annotations

import importlib.util
import json
import os
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location(
    "cljoin_checks", ROOT / "scripts" / "ci" / "cljoin-checks.py"
)
assert SPEC and SPEC.loader
cc = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(cc)

SHA_A = "a" * 64
SHA_B = "b" * 64


class ExactPlayerMatchTest(unittest.TestCase):
    ONE = "There are 1 of a max of 20 players online: SmokeBot"
    MANY = "There are 3 of a max of 20 players online: Bob, SmokeBot, Alice"
    NONE = "There are 0 of a max of 20 players online: "

    def test_exact_name_present(self) -> None:
        self.assertTrue(cc.is_online(self.ONE, "SmokeBot"))
        self.assertTrue(cc.is_online(self.MANY, "SmokeBot"))

    def test_substring_does_not_match(self) -> None:
        # The reason grep was wrong: a longer name that contains ours must NOT pass.
        self.assertFalse(cc.is_online("... players online: SmokeBottington", "SmokeBot"))
        self.assertFalse(cc.is_online("... players online: SmokeBot_2", "SmokeBot"))
        # And our name must not be satisfied by a shorter prefix that is online.
        self.assertFalse(cc.is_online("... players online: Smoke", "SmokeBot"))

    def test_empty_and_missing(self) -> None:
        self.assertFalse(cc.is_online(self.NONE, "SmokeBot"))
        self.assertFalse(cc.is_online("unrelated rcon output", "SmokeBot"))
        self.assertEqual(cc.online_players(self.NONE), [])

    def test_parses_full_roster(self) -> None:
        self.assertEqual(cc.online_players(self.MANY), ["Bob", "SmokeBot", "Alice"])

    def test_strips_color_codes(self) -> None:
        self.assertTrue(cc.is_online("players online: §aSmokeBot§r", "SmokeBot"))


class PackIdentityTest(unittest.TestCase):
    def _packwiz(self, value=SHA_A, htype="sha256"):
        return {"packFileHash": {"type": htype, "value": value}, "cachedSide": "client"}

    def test_matches_expected(self) -> None:
        self.assertTrue(cc.pack_applied_matches(self._packwiz(SHA_A), SHA_A))

    def test_rejects_a_different_but_compatible_cache(self) -> None:
        # The whole point: a valid, loadable pack whose SHA differs is a stale cache.
        self.assertFalse(cc.pack_applied_matches(self._packwiz(SHA_A), SHA_B))

    def test_bad_shapes_raise(self) -> None:
        for bad in ({}, {"packFileHash": {}}, {"packFileHash": {"type": "md5", "value": SHA_A}},
                    {"packFileHash": {"type": "sha256", "value": "xyz"}}, [1, 2, 3]):
            with self.assertRaises(ValueError):
                cc.applied_pack_sha256(bad)

    def test_cli_pack_applied_matches(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "packwiz.json"
            path.write_text(json.dumps(self._packwiz(SHA_A)), encoding="utf-8")
            self.assertEqual(cc.main(["cljoin-checks.py", "pack-applied", str(path), SHA_A]), 0)
            self.assertEqual(cc.main(["cljoin-checks.py", "pack-applied", str(path), SHA_B]), 1)
            # No expected sha -> passes as long as an applied pack is present.
            self.assertEqual(cc.main(["cljoin-checks.py", "pack-applied", str(path)]), 0)

    def test_cli_pack_applied_missing_file(self) -> None:
        self.assertEqual(
            cc.main(["cljoin-checks.py", "pack-applied", "/no/such/packwiz.json", SHA_A]), 1
        )

    def test_reset_pack_hash_preserves_file_inventory(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "packwiz.json"
            packwiz = self._packwiz(SHA_A)
            packwiz["cachedFiles"] = {"mods/example.jar": {"hash": "keep"}}
            path.write_text(json.dumps(packwiz), encoding="utf-8")

            cc.reset_pack_hash(str(path))

            reset = json.loads(path.read_text(encoding="utf-8"))
            self.assertIsNone(reset["packFileHash"])
            self.assertEqual(reset["cachedFiles"], packwiz["cachedFiles"])

    def test_reset_pack_hash_missing_file_is_allowed(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            cc.reset_pack_hash(str(Path(tmp) / "packwiz.json"))

    def test_cli_reset_pack_hash_reports_malformed_state(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "packwiz.json"
            path.write_text("not json", encoding="utf-8")
            self.assertEqual(cc.main(["cljoin-checks.py", "reset-pack-hash", str(path)]), 1)

    def test_reset_pack_hash_replaces_file_atomically(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "packwiz.json"
            path.write_text(json.dumps(self._packwiz(SHA_A)), encoding="utf-8")
            old_inode = os.stat(path).st_ino

            cc.reset_pack_hash(str(path))

            self.assertNotEqual(os.stat(path).st_ino, old_inode)


if __name__ == "__main__":
    unittest.main()
