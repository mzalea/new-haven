"""Guard for scripts/ci/cljoin-compose.py — the load-bearing rewrite that turns the
beta server compose into the isolated client-join smoke compose.

The rewrite is what keeps the smoke server from ever touching a real server: it must
rename the container, collapse the published ports to throwaway loopback, and redirect
the world mount to a throwaway dir — while leaving the mod set (MODRINTH_PROJECTS +
every custom/vendored jar mount) byte-for-byte intact. A silent miss on any of those
anchors would boot a server that collides with beta's ports or writes beta's world.
These run against the REAL beta compose so a compose refactor that moves an anchor
fails here instead of at deploy time.
"""
from __future__ import annotations

import importlib.util
import re
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location(
    "cljoin_compose", ROOT / "scripts" / "ci" / "cljoin-compose.py"
)
assert SPEC and SPEC.loader
cc = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(cc)

BETA_TEXT = (ROOT / "server" / "beta" / "compose.yml").read_text(encoding="utf-8")
SMOKE_SCRIPT = (ROOT / "scripts" / "ci" / "client-join-smoke.sh").read_text(
    encoding="utf-8"
)
PROD_WORKFLOW = (ROOT / ".github" / "workflows" / "deploy-prod.yml").read_text(
    encoding="utf-8"
)
DATA_DIR = "/cache/nh-cljoin/server-data"


class RewriteTest(unittest.TestCase):
    def setUp(self) -> None:
        self.out = cc.rewrite(BETA_TEXT, DATA_DIR, "25599", "25699")

    def test_container_renamed_and_real_name_gone(self) -> None:
        self.assertIn(f"container_name: {cc.SMOKE_CONTAINER}", self.out)
        self.assertNotRegex(self.out, r"(?m)^    container_name: new-haven-beta$")

    def test_ports_are_throwaway_loopback_only(self) -> None:
        block = re.search(r"(?m)^    ports:\n((?:      -.*\n)+)", self.out)
        self.assertIsNotNone(block, "ports block missing after rewrite")
        lines = [ln.strip() for ln in block.group(1).splitlines()]
        self.assertEqual(
            lines,
            ['- "127.0.0.1:25599:25565"', '- "127.0.0.1:25699:25575"'],
        )
        # No non-loopback publish survived (e.g. the bluemap 8101 or voice UDP).
        # (8101 still appears in a header comment; assert the publish line is gone.)
        self.assertNotIn('- "8101:8100"', self.out)
        self.assertNotIn("25565/udp", self.out)

    def test_world_mount_redirected(self) -> None:
        self.assertNotIn("      - ./data:/data\n", self.out)
        self.assertIn(f"      - {DATA_DIR}:/data\n", self.out)

    def test_mod_set_preserved(self) -> None:
        # The whole point: the mod set is inherited unchanged. Every custom jar mount
        # and the MODRINTH_PROJECTS list must survive verbatim.
        for mount in re.findall(r"[^\n]*build/libs/[^\n]*", BETA_TEXT):
            self.assertIn(mount, self.out)
        self.assertEqual(
            BETA_TEXT.count("MODRINTH_PROJECTS"), self.out.count("MODRINTH_PROJECTS")
        )

    def test_missing_container_anchor_raises(self) -> None:
        with self.assertRaises(ValueError):
            cc.rewrite(BETA_TEXT.replace("container_name: new-haven-beta", "x:"),
                       DATA_DIR, "25599", "25699")

    def test_missing_world_mount_raises(self) -> None:
        with self.assertRaises(ValueError):
            cc.rewrite(BETA_TEXT.replace("      - ./data:/data\n", ""),
                        DATA_DIR, "25599", "25699")

    def test_duplicate_isolation_anchors_raise(self) -> None:
        with self.assertRaisesRegex(ValueError, "exactly one"):
            cc.rewrite(BETA_TEXT + cc.DATA_MOUNT, DATA_DIR, "25599", "25699")

    def test_ports_must_be_valid_numbers(self) -> None:
        with self.assertRaisesRegex(ValueError, "invalid game port"):
            cc.rewrite(BETA_TEXT, DATA_DIR, "not-a-port", "25699")
        with self.assertRaisesRegex(ValueError, "invalid RCON port"):
            cc.rewrite(BETA_TEXT, DATA_DIR, "25599", "70000")

    def test_missing_bind_source_raises(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            text = "      - ./missing.jar:/data/mods/missing.jar:ro\n"
            with self.assertRaisesRegex(ValueError, "bind source not found"):
                cc.precreate_mounts(text, f"{tempdir}/data", tempdir)

    def test_mount_target_cannot_escape_data_root(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            source = Path(tempdir) / "source.jar"
            source.touch()
            text = f"      - {source}:/data/../../escaped:ro\n"
            with self.assertRaisesRegex(ValueError, "escapes smoke data root"):
                cc.precreate_mounts(text, f"{tempdir}/data", tempdir)


class LauncherIsolationTest(unittest.TestCase):
    def test_prism_state_is_reflinked_not_symlinked(self) -> None:
        self.assertIn("cp -a --reflink=always", SMOKE_SCRIPT)
        self.assertNotIn("ln -sfn", SMOKE_SCRIPT)

    def test_cleanup_does_not_match_the_real_instance(self) -> None:
        self.assertNotIn('pkill -9 -f "instances/$PRISM_INSTANCE/natives"', SMOKE_SCRIPT)
        self.assertIn('pkill -9 -f -- "$PRISM_APPDIR"', SMOKE_SCRIPT)

    def test_client_log_is_inside_the_cloned_root(self) -> None:
        assignment = 'CLIENT_LOG="$CLIENT_INSTANCE_DIR/.minecraft/logs/latest.log"'
        self.assertIn(assignment, SMOKE_SCRIPT)


class WorkflowGateTest(unittest.TestCase):
    def test_exact_beta_publication_is_verified_before_smoke(self) -> None:
        publication = PROD_WORKFLOW.index("Verify beta published the exact promoted client pack")
        smoke = PROD_WORKFLOW.index("Client-join smoke test")
        self.assertLess(publication, smoke)
        self.assertIn('--source-sha "$EXPECTED_SOURCE_SHA"', PROD_WORKFLOW)

    def test_prod_deploy_needs_smoke(self) -> None:
        deploy = PROD_WORKFLOW.index("  deploy-prod:")
        self.assertIn("    needs: client-join-smoke", PROD_WORKFLOW[deploy:])


if __name__ == "__main__":
    unittest.main()
