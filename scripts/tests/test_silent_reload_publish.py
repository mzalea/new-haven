"""What a silent reload leaves behind, end to end through silent-reload.sh.

test_silent_reload.py covers nh_silent_reload, the primitive that mirrors packs
into the live world and confirms `/reload`. These cover the two things the wrapper
must do *after* that succeeds, both of which were missing and neither of which is
cosmetic:

  1. Publish the reloaded packs to the runtime mirror the compose bind-mounts as
     /datapacks-src. itzg re-copies that into the world on every start, so a reload
     that skipped it survived only until the next restart.
  2. Advance the deploy marker. pack/datapacks is a MANAGED_TREE in
     verify-delivery.py, compared live-vs-git-at-the-marker's-revision, so a
     reloaded revision the marker does not name reads as drift forever.

These run the real script against a synthetic repo and a synthetic runtime root,
with `docker` stubbed on PATH, so the paths, the ordering and the failure
behaviour are exercised rather than asserted from source strings.
"""

from __future__ import annotations

import json
import os
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEPLOY = ROOT / "scripts" / "deploy"

COMPOSE = """\
services:
  minecraft:
    container_name: new-haven-beta
    environment:
      DATAPACKS: |
        /datapacks-src/zz_newhaven_test
    volumes:
      - ./data:/data
"""

# Answers every call the reload path makes. `list` proves the console is alive,
# `reload` is the command under test, and the log carries the completion line
# nh_confirm_reload looks for. STUB_FAIL_RELOAD makes the world reject the change
# the way a datapack parse error would.
DOCKER_STUB = """\
#!/usr/bin/env bash
case "$*" in
  *"inspect"*"State.Running"*) echo true ;;
  *"inspect"*"StartedAt"*)     echo 2026-01-01T00:00:00Z ;;
  *logs*)
    if [ "${STUB_FAIL_RELOAD:-0}" = 1 ]; then
      echo "Couldn't parse data file zz_newhaven_test:recipe/a"
    else
      echo "Loaded 100 advancements"
    fi ;;
  *exec*reload*) echo Reloading! ;;
  *exec*list*)   echo "There are 0 of a max of 20 players online:" ;;
  *) : ;;
esac
exit 0
"""

PACK = "zz_newhaven_test"


class SilentReloadPublishTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, ignore_errors=True)

        # A synthetic repo that owns a copy of the scripts, so REPO_ROOT (derived
        # from the script's own location) is this tree and not the real checkout.
        self.repo = self.tmp / "repo"
        (self.repo / "scripts" / "deploy").mkdir(parents=True)
        for name in ("silent-reload.sh", "lib-safe-restart.sh", "write-status-marker.py"):
            shutil.copy(DEPLOY / name, self.repo / "scripts" / "deploy" / name)
        (self.repo / "pack" / "version.toml").parent.mkdir(parents=True, exist_ok=True)
        (self.repo / "pack" / "version.toml").write_text('version = "9.9.9-test"\n')
        self.src = self.repo / "pack" / "datapacks" / PACK / "data" / "m" / "recipe"
        self.src.mkdir(parents=True)
        (self.src / "a.json").write_text('{"new": true}')
        mcmeta = '{"pack": {"pack_format": 48, "description": "test"}}'
        (self.repo / "pack" / "datapacks" / PACK / "pack.mcmeta").write_text(mcmeta)

        # The runtime root: compose, the live world, and the stale runtime mirror.
        self.root = self.tmp / "beta-home"
        (self.root / "server" / "beta").mkdir(parents=True)
        (self.root / "server" / "beta" / "compose.yml").write_text(COMPOSE)
        self.world = self.root / "server" / "beta" / "data" / "world" / "datapacks" / PACK
        (self.world / "data" / "m" / "recipe").mkdir(parents=True)
        (self.world / "data" / "m" / "recipe" / "a.json").write_text('{"old": true}')
        (self.world / "pack.mcmeta").write_text(mcmeta)
        self.mirror = self.root / "pack" / "datapacks" / PACK / "data" / "m" / "recipe"
        self.mirror.mkdir(parents=True)
        (self.mirror / "a.json").write_text('{"old": true}')
        (self.mirror.parent.parent / "pack.mcmeta").write_text(mcmeta)

        bindir = self.tmp / "bin"
        bindir.mkdir()
        (bindir / "docker").write_text(DOCKER_STUB)
        (bindir / "docker").chmod(0o755)
        self.bindir = bindir

        self.marker = self.root / "server" / "beta" / "data" / ".newhaven-deploy.json"

    def run_reload(self, **env) -> subprocess.CompletedProcess:
        environ = dict(os.environ)
        environ.update({
            "PATH": f"{self.bindir}:{environ['PATH']}",
            "NH_BETA_ROOT": str(self.root),
            "NH_HANDOFF_LOCK_ROOT": str(self.tmp / "locks"),
            "NH_RELOAD_CONFIRM_DELAY": "0",
            "NH_RELOAD_CONFIRM_TIMEOUT": "2",
            "NH_CONSOLE_TIMEOUT": "0",
        })
        environ.update(env)
        return subprocess.run(
            ["bash", str(self.repo / "scripts" / "deploy" / "silent-reload.sh"), "beta"],
            capture_output=True, text=True, env=environ)

    # --- the paths the script will touch, before it touches any of them --------

    def test_resolve_seam_reports_mirror_and_marker(self) -> None:
        out = self.run_reload(NH_RESOLVE_ONLY="1").stdout
        resolved = dict(line.split("=", 1) for line in out.strip().splitlines())
        self.assertEqual(resolved["NH_DATAPACK_MIRROR"], str(self.root / "pack/datapacks"))
        self.assertEqual(resolved["NH_DEPLOY_MARKER"], str(self.marker))
        # the reload source is the script's own tree, never the runtime mirror --
        # using the mirror would reload whatever the runtime already had
        self.assertEqual(resolved["NH_DATAPACKS_SRC"], str(self.repo / "pack/datapacks"))
        self.assertNotEqual(resolved["NH_DATAPACKS_SRC"], resolved["NH_DATAPACK_MIRROR"])

    # --- the success path ------------------------------------------------------

    def test_reload_publishes_to_the_mirror_and_records_the_revision(self) -> None:
        result = self.run_reload(NH_SOURCE_SHA="a" * 40, NH_SOURCE_KIND="github")
        self.assertEqual(result.returncode, 0, result.stderr)

        # the live world got the change (the primitive's job)
        self.assertEqual((self.world / "data/m/recipe/a.json").read_text(), '{"new": true}')
        # ...and so did the mirror itzg re-copies on the next start, so a restart
        # cannot silently revert it
        self.assertEqual((self.mirror / "a.json").read_text(), '{"new": true}')

        payload = json.loads(self.marker.read_text())
        self.assertEqual(payload["kind"], "server_deploy")
        self.assertEqual(payload["channel"], "beta")
        self.assertEqual(payload["source"]["sha"], "a" * 40)
        self.assertEqual(payload["version"], "9.9.9-test")

    def test_a_same_size_edit_reaches_the_mirror(self) -> None:
        # rsync's default quick check skips a file whose size and mtime both match.
        # A fresh CI checkout normally makes the source newer and hides that, but the
        # mirror is what the next restart copies into the world, so the copy compares
        # content. This fixture pins both mtimes to force the case.
        os.utime(self.src / "a.json", (0, 0))
        os.utime(self.mirror / "a.json", (0, 0))
        self.assertEqual((self.src / "a.json").stat().st_size,
                         (self.mirror / "a.json").stat().st_size)
        result = self.run_reload(NH_SOURCE_SHA="a" * 40)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual((self.mirror / "a.json").read_text(), '{"new": true}')

    def test_mirror_deletions_propagate(self) -> None:
        # a datapack file dropped from the repo must leave the mirror too, or the
        # next restart re-copies a file the revision no longer contains
        (self.mirror / "gone.json").write_text("{}")
        (self.world / "data/m/recipe/gone.json").write_text("{}")
        result = self.run_reload(NH_SOURCE_SHA="a" * 40)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertFalse((self.mirror / "gone.json").exists())

    # --- the failure path ------------------------------------------------------

    def test_a_failed_reload_leaves_mirror_and_marker_untouched(self) -> None:
        # nh_silent_reload rolls the live world back. If the mirror had already
        # moved forward, the next restart would re-apply the change that just
        # failed to parse -- so publishing must happen after, never before.
        result = self.run_reload(NH_SOURCE_SHA="a" * 40, STUB_FAIL_RELOAD="1")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual((self.world / "data/m/recipe/a.json").read_text(), '{"old": true}')
        self.assertEqual((self.mirror / "a.json").read_text(), '{"old": true}')
        self.assertFalse(self.marker.exists())

    def test_a_hand_run_reload_says_what_it_could_not_record(self) -> None:
        # No revision to name, so writing a null-SHA marker would be worse than
        # leaving the old one. It must still say the drift is coming.
        result = self.run_reload()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertFalse(self.marker.exists())
        self.assertIn("NH_SOURCE_SHA is unset", result.stdout + result.stderr)
        self.assertIn("drift", result.stdout + result.stderr)
        # the mirror is still published -- that is about surviving a restart, not
        # about recording a revision
        self.assertEqual((self.mirror / "a.json").read_text(), '{"new": true}')


if __name__ == "__main__":
    unittest.main()


class SharedMarkerWriterTests(unittest.TestCase):
    """One deploy-marker implementation, not one per caller.

    beta-deploy.sh and prod-deploy.sh carried byte-identical copies differing only
    in marker path, channel and repo root. The reload path needs the same semantics,
    and a third copy is how the three drift apart.
    """

    def _read(self, name: str) -> str:
        return (DEPLOY / name).read_text(encoding="utf-8")

    def test_every_caller_goes_through_the_shared_helper(self) -> None:
        lib = self._read("lib-safe-restart.sh")
        self.assertIn("nh_write_deploy_marker()", lib)
        for name in ("beta-deploy.sh", "prod-deploy.sh", "silent-reload.sh"):
            self.assertIn("nh_write_deploy_marker", self._read(name), name)

    def test_no_caller_builds_its_own_server_deploy_marker(self) -> None:
        for name in ("beta-deploy.sh", "prod-deploy.sh", "silent-reload.sh"):
            self.assertNotIn("--kind server_deploy", self._read(name), name)
