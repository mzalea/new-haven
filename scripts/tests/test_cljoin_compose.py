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
import json
import os
import re
import tempfile
import unittest
from pathlib import Path
from unittest import mock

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
        self.assertIn(
            f'      - type: bind\n        source: "{DATA_DIR}"\n        target: /data\n',
            self.out,
        )

    def test_world_mount_uses_absolute_long_syntax_for_special_paths(self) -> None:
        path = "/cache/with:colon/space and #hash"
        out = cc.rewrite(BETA_TEXT, path, "25599", "25699")
        self.assertIn("      - type: bind\n", out)
        self.assertIn('source: "/cache/with:colon/space and #hash"', out)
        self.assertNotIn(f"- {path}:/data", out)

    def test_world_mount_rejects_compose_interpolation(self) -> None:
        with self.assertRaisesRegex(ValueError, "Compose interpolates"):
            cc.rewrite(BETA_TEXT, "/cache/$literal", "25599", "25699")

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

    def test_mount_target_cannot_resolve_through_symlink(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            root = Path(tempdir)
            source = root / "source.jar"
            source.touch()
            data = root / "data"
            data.mkdir()
            (data / "mods").symlink_to(root)
            text = f"      - {source}:/data/mods/source.jar:ro\n"
            with self.assertRaisesRegex(ValueError, "resolves through a symlink"):
                cc.precreate_mounts(text, str(data), tempdir)


class PlaceholderCleanupTest(unittest.TestCase):
    """A file placeholder created for a mount in one run must be removed on a later
    run whose compose no longer mounts it — the cached /data is reused, so a delisted
    jar would otherwise linger as a 0-byte stub and break the next boot."""

    def _compose(self, jars):
        lines = [f"      - {src}:/data/mods/{name}:ro" for name, src in jars]
        lines.append("      - {cfg}:/data/config/foo:ro".format(cfg=self.cfgdir))
        return "\n".join(lines) + "\n"

    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        base = Path(self.tmp.name)
        self.data = base / "data"
        self.data.mkdir()
        self.a = base / "a.jar"
        self.a.touch()
        self.b = base / "b.jar"
        self.b.touch()
        self.cfgdir = base / "cfgdir"
        self.cfgdir.mkdir()
        self.mods = self.data / "mods"

    def test_delisted_mount_placeholder_is_removed_next_run(self) -> None:
        cc.precreate_mounts(self._compose([("a.jar", self.a), ("b.jar", self.b)]),
                            str(self.data), self.tmp.name)
        self.assertTrue((self.mods / "a.jar").is_file())
        self.assertTrue((self.mods / "b.jar").is_file())

        # Second run: b.jar is no longer mounted.
        cc.precreate_mounts(self._compose([("a.jar", self.a)]), str(self.data), self.tmp.name)
        self.assertTrue((self.mods / "a.jar").is_file(), "still-mounted placeholder must survive")
        self.assertFalse((self.mods / "b.jar").exists(), "delisted placeholder must be pruned")

    def test_manifest_tracks_current_placeholders(self) -> None:
        cc.precreate_mounts(self._compose([("a.jar", self.a)]), str(self.data), self.tmp.name)
        manifest = json.loads((self.data / cc.PLACEHOLDER_MANIFEST).read_text())
        self.assertEqual(manifest, ["mods/a.jar"])

    def test_manifest_rejects_absolute_paths(self) -> None:
        manifest = self.data / cc.PLACEHOLDER_MANIFEST
        manifest.write_text(json.dumps([os.path.abspath(self.mods / "a.jar")]))
        self.mods.mkdir()
        (self.mods / "a.jar").touch()

        with self.assertRaisesRegex(ValueError, "must be relative"):
            cc.precreate_mounts(self._compose([("a.jar", self.a)]),
                                str(self.data), self.tmp.name)

    def test_manifest_cannot_delete_outside_cache(self) -> None:
        outside = Path(self.tmp.name) / "outside.jar"
        outside.touch()
        (self.data / cc.PLACEHOLDER_MANIFEST).write_text(json.dumps(["../outside.jar"]))

        with self.assertRaisesRegex(ValueError, "escapes smoke data root"):
            cc.precreate_mounts(self._compose([("a.jar", self.a)]), str(self.data), self.tmp.name)

        self.assertTrue(outside.exists())

    def test_malformed_manifest_fails_loud(self) -> None:
        (self.data / cc.PLACEHOLDER_MANIFEST).write_text("not json")
        with self.assertRaisesRegex(ValueError, "cannot read placeholder manifest"):
            cc.precreate_mounts(self._compose([("a.jar", self.a)]), str(self.data), self.tmp.name)

    def test_placeholder_delete_error_fails_loud(self) -> None:
        cc.precreate_mounts(self._compose([("a.jar", self.a), ("b.jar", self.b)]),
                            str(self.data), self.tmp.name)
        with mock.patch.object(cc.os, "remove", side_effect=PermissionError("denied")):
            with self.assertRaises(PermissionError):
                cc.precreate_mounts(self._compose([("a.jar", self.a)]),
                                    str(self.data), self.tmp.name)

    def test_non_empty_stub_is_never_deleted(self) -> None:
        # Guard: only truly-empty stubs are pruned. A real file at the path (e.g. an
        # itzg-written jar that ended up there) must be left alone.
        cc.precreate_mounts(self._compose([("a.jar", self.a), ("b.jar", self.b)]),
                            str(self.data), self.tmp.name)
        (self.mods / "b.jar").write_text("not empty")
        cc.precreate_mounts(self._compose([("a.jar", self.a)]), str(self.data), self.tmp.name)
        self.assertTrue((self.mods / "b.jar").exists(), "non-empty file must not be pruned")


class OverrideRestartPolicyTest(unittest.TestCase):
    def test_smoke_forces_restart_no(self) -> None:
        # beta compose is restart: unless-stopped; the ephemeral override must pin no.
        self.assertIn('restart: "no"', SMOKE_SCRIPT)

    def test_fixed_compose_identity_is_process_locked(self) -> None:
        lock = SMOKE_SCRIPT.index("flock -n 9")
        work = SMOKE_SCRIPT.index("WORK=\"")
        self.assertLess(lock, work)


class LauncherIsolationTest(unittest.TestCase):
    def test_prism_state_is_reflinked_not_symlinked(self) -> None:
        self.assertIn("cp -a --reflink=always", SMOKE_SCRIPT)
        self.assertNotIn("ln -sfn", SMOKE_SCRIPT)

    def test_clone_lives_on_prism_root_filesystem(self) -> None:
        # Reflinks are intra-filesystem: cloning into $WORK (which may be tmpfs /tmp)
        # can fail with "Invalid cross-device link". Nesting under PRISM_ROOT also works
        # when PRISM_ROOT itself is a mount point; placing it beside the root does not.
        self.assertIn('mktemp -d "$PRISM_ROOT/.nh-cljoin-prism.XXXXXX"', SMOKE_SCRIPT)
        self.assertNotIn('PRISM_APPDIR="$WORK/prism"', SMOKE_SCRIPT)
        self.assertIn("for name in libraries assets meta java; do", SMOKE_SCRIPT)
        self.assertNotIn('for entry in "$PRISM_ROOT"/*', SMOKE_SCRIPT)

    def test_cleanup_does_not_match_the_real_instance(self) -> None:
        self.assertNotIn('pkill -9 -f "instances/$PRISM_INSTANCE/natives"', SMOKE_SCRIPT)
        self.assertNotIn('pkill -9 -f -- "$PRISM_APPDIR"', SMOKE_SCRIPT)
        self.assertIn('kill -TERM -"$CLIENT_PGID"', SMOKE_SCRIPT)
        self.assertNotIn("/proc/", SMOKE_SCRIPT)

    def test_client_log_is_inside_the_cloned_root(self) -> None:
        assignment = 'CLIENT_LOG="$CLIENT_INSTANCE_DIR/.minecraft/logs/latest.log"'
        self.assertIn(assignment, SMOKE_SCRIPT)

    def test_client_adapter_receives_expected_hash(self) -> None:
        self.assertIn('"$REPO_ROOT/scripts/ci/cljoin-launch.py"', SMOKE_SCRIPT)
        self.assertIn('"$PRISM_INSTANCE" "$GAME_PORT" "$NH_EXPECTED_PACK_SHA256"', SMOKE_SCRIPT)


class WorkflowGateTest(unittest.TestCase):
    def test_exact_beta_publication_is_verified_before_smoke(self) -> None:
        publication = PROD_WORKFLOW.index("Verify beta published the exact promoted client pack")
        smoke = PROD_WORKFLOW.index("Client-join smoke test")
        self.assertLess(publication, smoke)
        self.assertIn('--source-sha "$BETA_SOURCE_SHA"', PROD_WORKFLOW)
        self.assertLess(PROD_WORKFLOW.index("verify-beta-candidate.py"),
                        PROD_WORKFLOW.index("python3 scripts/verify-client-pack.py"))
        self.assertIn('--target-sha "$EXPECTED_SOURCE_SHA"', PROD_WORKFLOW)

    def test_prod_deploy_needs_smoke(self) -> None:
        deploy = PROD_WORKFLOW.index("  deploy-prod:")
        needs = PROD_WORKFLOW[deploy:].split("\n", 3)[2]
        self.assertTrue(needs.strip().startswith("needs:"), needs)
        self.assertIn("client-join-smoke", needs)

    def test_disabled_gate_does_not_require_the_beta_runner(self) -> None:
        smoke = PROD_WORKFLOW.index("  client-join-smoke:")
        deploy = PROD_WORKFLOW.index("  deploy-prod:")
        smoke_job = PROD_WORKFLOW[smoke:deploy]
        deploy_job = PROD_WORKFLOW[deploy:]
        self.assertIn("vars.NH_CLIENT_JOIN_SMOKE != 'off'", smoke_job)
        self.assertNotIn("steps.gate.outputs", smoke_job)
        self.assertIn("needs.client-join-smoke.result == 'success'", deploy_job)
        self.assertIn(
            "needs.client-join-smoke.result == 'skipped' && vars.NH_CLIENT_JOIN_SMOKE == 'off'",
            deploy_job,
        )

    def test_verified_pack_sha_is_handed_to_the_smoke(self) -> None:
        # The verify step must emit the pack sha and export it; the smoke step must
        # receive it, so the join gate can prove exact-pack identity, not just compat.
        self.assertIn("--emit-pack-sha", PROD_WORKFLOW)
        self.assertIn('echo "NH_EXPECTED_PACK_SHA256=$PACK_SHA256" >> "$GITHUB_ENV"', PROD_WORKFLOW)
        smoke = PROD_WORKFLOW.index("Client-join smoke test")
        smoke_step = PROD_WORKFLOW[smoke:]
        self.assertNotIn("NH_EXPECTED_PACK_SHA256: ${{ env.NH_EXPECTED_PACK_SHA256 }}", smoke_step)
        self.assertIn('"${NH_EXPECTED_PACK_SHA256:-}" =~ ^[0-9a-f]{64}$', smoke_step)


if __name__ == "__main__":
    unittest.main()
