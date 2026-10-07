"""Whether prod's runtime swap can actually be undone.

prod rsyncs jars, config, datapacks and compose.yml BEFORE the save-safe stop, so
a failed handoff has no previous server to start -- `up -d` would start the code
that just failed. snapshot-runtime.sh captures those inputs first.

The property the whole design rests on is that a hardlinked snapshot survives the
writers that come after it. That is only true while every writer REPLACES files
(rsync temp+rename, compose.yml.next then mv) rather than editing in place, so it
is tested directly against real rsync rather than assumed.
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
SCRIPT = ROOT / "scripts" / "deploy" / "snapshot-runtime.sh"


class SnapshotRuntimeTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, ignore_errors=True)
        self.root = self.tmp / "prod"

        # The things a prod deploy overwrites...
        self.write("server/compose.yml", "services: {minecraft: {image: old}}\n")
        self.write("server/config-overrides/create-server.toml", "old = true\n")
        self.write("pack/datapacks/zz_test/pack.mcmeta", '{"pack": {}}\n')
        self.write("pack/datapacks/zz_test/data/m/recipe/a.json", '{"old": true}')
        self.write("mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar", "OLDJAR")
        self.write("mods-vendored/dynamictrees-nh1.jar", "OLDVENDORED")
        # ...and the things it must not touch.
        self.write("server/data/world/region/r.0.0.mca", "PLAYER WORLD")
        self.write("server/data/world/datapacks/zz_test/pack.mcmeta", '{"pack": {}}\n')
        self.write("server/discord-bot/.env", "TOKEN=secret")

        self.snapshot_dir = self.root / ".newhaven-rollback"

    def write(self, rel: str, text: str) -> Path:
        path = self.root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text)
        return path

    def run_script(self, mode: str, root: Path | None = None) -> subprocess.CompletedProcess:
        env = dict(os.environ, NH_PROD_ROOT=str(root or self.root))
        return subprocess.run(["bash", str(SCRIPT), mode],
                              capture_output=True, text=True, env=env)

    def snapshot(self) -> subprocess.CompletedProcess:
        result = self.run_script("snapshot")
        self.assertEqual(result.returncode, 0, result.stderr)
        return result

    # --- what is captured -----------------------------------------------------

    def test_captures_exactly_what_a_deploy_overwrites(self) -> None:
        self.snapshot()
        for rel in ("server/compose.yml",
                    "server/config-overrides/create-server.toml",
                    "pack/datapacks/zz_test/data/m/recipe/a.json",
                    "mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar",
                    "mods-vendored/dynamictrees-nh1.jar"):
            self.assertTrue((self.snapshot_dir / rel).exists(), rel)

    def test_never_captures_the_world(self) -> None:
        # The one thing a rollback must never undo: real player time.
        self.snapshot()
        self.assertFalse((self.snapshot_dir / "server/data").exists())
        self.assertEqual(self.run_script("verify").returncode, 0)

    def test_does_not_capture_stateful_trees(self) -> None:
        # The bot carries its own secrets and SQLite state.
        self.snapshot()
        self.assertFalse((self.snapshot_dir / "server/discord-bot").exists())

    def test_manifest_lists_every_captured_input(self) -> None:
        self.snapshot()
        manifest = json.loads((self.snapshot_dir / "manifest.json").read_text())
        self.assertIn("server/compose.yml", manifest["inputs"])
        self.assertIn("mods/newhaven-core/build/libs", manifest["inputs"])
        self.assertTrue(manifest["captured_at"].endswith("Z"))
        for entry in manifest["inputs"]:
            self.assertFalse(entry.startswith("server/data"), entry)

    # --- the hardlink property ------------------------------------------------

    def test_snapshot_is_hardlinked_not_copied(self) -> None:
        self.snapshot()
        live = self.root / "server/config-overrides/create-server.toml"
        kept = self.snapshot_dir / "server/config-overrides/create-server.toml"
        self.assertEqual(live.stat().st_ino, kept.stat().st_ino)

    def test_a_normal_rsync_over_the_live_tree_leaves_the_snapshot_intact(self) -> None:
        # This is the deploy's actual write pattern. rsync replaces via temp+rename,
        # so the live path gets a new inode and the snapshot keeps the old bytes.
        self.snapshot()
        incoming = self.tmp / "incoming"
        (incoming / "zz_test/data/m/recipe").mkdir(parents=True)
        (incoming / "zz_test/pack.mcmeta").write_text('{"pack": {}}\n')
        (incoming / "zz_test/data/m/recipe/a.json").write_text('{"new": true, "n": 1}')
        subprocess.run(["rsync", "-az", "--delete",
                        f"{incoming}/", f"{self.root}/pack/datapacks/"], check=True)

        live = self.root / "pack/datapacks/zz_test/data/m/recipe/a.json"
        kept = self.snapshot_dir / "pack/datapacks/zz_test/data/m/recipe/a.json"
        self.assertEqual(live.read_text(), '{"new": true, "n": 1}')
        self.assertEqual(kept.read_text(), '{"old": true}')

    def test_an_inplace_rsync_would_corrupt_the_snapshot(self) -> None:
        # Documents WHY deploy-prod.yml must never gain --inplace: it writes through
        # the shared inode, so the snapshot silently becomes the new bytes. Asserted
        # so the hazard is a known, tested property rather than a comment.
        self.snapshot()
        incoming = self.tmp / "incoming"
        (incoming / "zz_test/data/m/recipe").mkdir(parents=True)
        (incoming / "zz_test/pack.mcmeta").write_text('{"pack": {}}\n')
        (incoming / "zz_test/data/m/recipe/a.json").write_text('{"new": true, "n": 1}')
        subprocess.run(["rsync", "-a", "--inplace",
                        f"{incoming}/", f"{self.root}/pack/datapacks/"], check=True)
        kept = self.snapshot_dir / "pack/datapacks/zz_test/data/m/recipe/a.json"
        self.assertEqual(kept.read_text(), '{"new": true, "n": 1}',
                         "if this ever fails, --inplace became safe and the guard can relax")

    # --- restore --------------------------------------------------------------

    def land_like_a_deploy(self, rel: str, text: str) -> None:
        """Replace a live file the way the deploy does, never in place.

        rsync writes a temp file and renames; compose.yml is staged as
        compose.yml.next and moved. Both give the live path a NEW inode. Writing
        through the existing inode (a plain truncate, or rsync --inplace) would
        also rewrite the snapshot, which is the hazard
        test_an_inplace_rsync_would_corrupt_the_snapshot pins down.
        """
        path = self.root / rel
        staged = path.with_name(path.name + ".next")
        staged.write_text(text)
        staged.replace(path)

    def test_restore_puts_back_every_input_after_a_deploy_lands(self) -> None:
        self.snapshot()
        # A deploy lands: a same-size datapack edit, a new jar, a new compose.
        self.land_like_a_deploy("pack/datapacks/zz_test/data/m/recipe/a.json",
                                '{"new": true}')
        self.land_like_a_deploy("mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar",
                                "NEWJAR")
        self.land_like_a_deploy("server/compose.yml",
                                "services: {minecraft: {image: new}}\n")

        result = self.run_script("restore")
        self.assertEqual(result.returncode, 0, result.stderr)
        # the same-size datapack edit is why restore checksums rather than trusting
        # size+mtime: hardlinked entries carry the ORIGINAL mtimes
        self.assertEqual((self.root / "pack/datapacks/zz_test/data/m/recipe/a.json").read_text(),
                         '{"old": true}')
        self.assertEqual((self.root / "mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar").read_text(),
                         "OLDJAR")
        self.assertIn("image: old", (self.root / "server/compose.yml").read_text())

    def test_restore_is_a_noop_for_inputs_the_deploy_never_replaced(self) -> None:
        # The common case: most files are identical across a deploy, so they still
        # share the snapshot's inode. `cp` refuses to copy a file onto itself, so
        # this has to be recognised rather than treated as an error.
        self.snapshot()
        self.land_like_a_deploy("mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar", "NEWJAR")
        result = self.run_script("restore")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("unchanged server/compose.yml", result.stdout)
        self.assertIn("image: old", (self.root / "server/compose.yml").read_text())

    def test_restore_puts_back_a_vendored_jar_the_deploy_swapped(self) -> None:
        # deploy-prod rsyncs mods-vendored without --delete: a new patched jar lands
        # beside the old one and the new compose mounts it. The rollback must leave
        # only the jar the old compose mounts.
        self.snapshot()
        self.write("mods-vendored/dynamictrees-nh2.jar", "NEWVENDORED")
        self.land_like_a_deploy("mods-vendored/dynamictrees-nh1.jar", "CHANGED")
        self.assertEqual(self.run_script("restore").returncode, 0)
        self.assertFalse((self.root / "mods-vendored/dynamictrees-nh2.jar").exists())
        self.assertEqual((self.root / "mods-vendored/dynamictrees-nh1.jar").read_text(), "OLDVENDORED")

    def test_restore_removes_files_the_deploy_added(self) -> None:
        self.snapshot()
        (self.root / "pack/datapacks/zz_test/data/m/recipe/added.json").write_text("{}")
        self.assertEqual(self.run_script("restore").returncode, 0)
        self.assertFalse((self.root / "pack/datapacks/zz_test/data/m/recipe/added.json").exists())

    def test_restore_never_writes_the_world(self) -> None:
        self.snapshot()
        world = self.root / "server/data/world/region/r.0.0.mca"
        before = (world.read_text(), world.stat().st_mtime_ns)
        self.assertEqual(self.run_script("restore").returncode, 0)
        self.assertEqual((world.read_text(), world.stat().st_mtime_ns), before)

    def test_restore_refuses_without_a_snapshot(self) -> None:
        result = self.run_script("restore")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("nothing to restore", result.stderr)

    def test_restore_refuses_an_incomplete_snapshot_before_writing_anything(self) -> None:
        self.snapshot()
        shutil.rmtree(self.snapshot_dir / "pack/datapacks")
        (self.root / "server/compose.yml").write_text("services: {minecraft: {image: new}}\n")
        result = self.run_script("restore")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("incomplete", result.stderr)
        # the set is validated before the first write, so compose was not touched
        self.assertIn("image: new", (self.root / "server/compose.yml").read_text())

    # --- re-snapshotting and safety rails -------------------------------------

    def test_resnapshot_replaces_rather_than_merges(self) -> None:
        self.snapshot()
        os.remove(self.root / "server/config-overrides/create-server.toml")
        self.snapshot()
        self.assertFalse((self.snapshot_dir / "server/config-overrides/create-server.toml").exists())
        self.assertFalse((self.root / ".newhaven-rollback.staging").exists())

    def test_refuses_an_empty_or_missing_root(self) -> None:
        empty = self.tmp / "empty"
        empty.mkdir()
        self.assertNotEqual(self.run_script("snapshot", root=empty).returncode, 0)
        self.assertNotEqual(self.run_script("snapshot", root=self.tmp / "absent").returncode, 0)

    def test_refuses_a_dangerous_root(self) -> None:
        env = dict(os.environ, NH_PROD_ROOT="/")
        result = subprocess.run(["bash", str(SCRIPT), "snapshot"],
                                capture_output=True, text=True, env=env)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("refusing to operate", result.stderr)

    def test_verify_rejects_a_snapshot_containing_the_world(self) -> None:
        self.snapshot()
        (self.snapshot_dir / "server/data/world").mkdir(parents=True)
        result = self.run_script("verify")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("world tree", result.stderr)


class DeployWritePatternTests(unittest.TestCase):
    """The snapshot is only reversible while prod's writers replace, not edit."""

    def test_no_prod_deploy_step_uses_rsync_inplace(self) -> None:
        body = (ROOT / ".github" / "workflows" / "deploy-prod.yml").read_text()
        self.assertNotIn("--inplace", body)

    def _prod_step_names(self) -> list[str]:
        import yaml
        workflow = yaml.safe_load((ROOT / ".github" / "workflows" / "deploy-prod.yml").read_text())
        return [step.get("name") or "" for step in workflow["jobs"]["deploy-prod"]["steps"]]

    def test_the_snapshot_runs_before_the_first_write_to_the_runtime_tree(self) -> None:
        # The ordering IS the feature. A snapshot taken after any of these captures
        # the new bytes and would "roll back" to the broken deploy.
        steps = self._prod_step_names()
        snapshot = next(i for i, n in enumerate(steps) if n.startswith("Snapshot the runtime"))
        for writer in ("Rsync built jars into the prod bind-mount paths",
                       "Rsync config + datapacks into prod",
                       "Rsync prod compose to the VPS (validate before the restart)",
                       "Publish exact client and hand off prod atomically"):
            self.assertLess(snapshot, steps.index(writer), writer)

    def test_the_snapshot_script_reaches_the_vps(self) -> None:
        body = (ROOT / ".github" / "workflows" / "deploy-prod.yml").read_text()
        ship = body.split("- name: Ship deploy scripts to the VPS", 1)[1].split("- name:", 1)[0]
        self.assertIn("scripts/deploy/snapshot-runtime.sh", ship)

    def test_backups_exclude_the_snapshot(self) -> None:
        # Hardlinks cost nothing on disk but tar would store the content again,
        # doubling every recovery archive.
        backup = (ROOT / "scripts" / "deploy" / "backup-prod.py").read_text()
        self.assertIn(".newhaven-rollback", backup)


if __name__ == "__main__":
    unittest.main()
