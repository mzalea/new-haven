"""Recovery fixtures: WAL data, real bind sources, safe extraction and stop hold."""
import importlib.util
from contextlib import closing
import fcntl
import io
import json
import os
from pathlib import Path
import sqlite3
import subprocess
import sys
import tarfile
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("backup", ROOT / "scripts/deploy/backup-prod.py")
backup = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(backup)


def fixture_tmp_parent(root=ROOT):
    # These real backup subprocess fixtures need the production 1GiB reserve.
    # Keep /tmp's 1GiB cap and production checks intact; use bounded /work instead.
    parent = root/'.dev'
    if parent.is_symlink():
        raise ValueError('Backup test .dev directory must not be a symlink')
    parent.mkdir(exist_ok=True)
    parent = parent/'test-tmp'
    if parent.is_symlink():
        raise ValueError('Backup test temporary parent must not be a symlink')
    parent.mkdir(mode=0o700, exist_ok=True)
    return parent


class BackupFixtureDirectoryTests(unittest.TestCase):
    def test_fixture_parent_rejects_symlinked_dev_or_test_tmp(self):
        for component in ('.dev', '.dev/test-tmp'):
            with self.subTest(component=component), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                outside = root/'outside'
                outside.mkdir()
                link = root/component
                link.parent.mkdir(exist_ok=True)
                link.symlink_to(outside, target_is_directory=True)
                with self.assertRaisesRegex(ValueError, 'symlink'):
                    fixture_tmp_parent(root)
                self.assertEqual(list(outside.iterdir()), [])


class BackupCoverageTests(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory(prefix='backup-', dir=fixture_tmp_parent())
        self.addCleanup(directory.cleanup)
        self.home = Path(directory.name)
        self.root = self.home / "runtime"
        files = {"server/data/world/region/r.0.0.mca": "world fixture",
                 "server/compose.yml": "services: {}",
                 "server/data/mods/core.jar": "",
                 "mods/core/build/libs/core.jar": "actual bind-mounted bytes",
                 "server/discord-bot/package.json": "{}",
                 "server/data/whitelist.json": "[]", "server/data/ops.json": "[]",
                 "server/data/banned-players.json": "[]", "server/data/banned-ips.json": "[]",
                 "server/data/server.properties": "test=true",
                 "server/data/events.jsonl": '{"fixture": true}\n',
                 "server/data/.newhaven-deploy.json": "{}"}
        for name, body in files.items():
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(body)
        state = self.root / "server/discord-bot/state"
        state.mkdir()
        self.database = sqlite3.connect(state / "bot.sqlite")
        self.addCleanup(self.database.close)
        self.database.execute("PRAGMA journal_mode=WAL")
        self.database.execute("PRAGMA wal_autocheckpoint=0")
        self.database.execute("CREATE TABLE fixture(value TEXT)")
        self.database.execute("INSERT INTO fixture VALUES('committed WAL row')")
        self.database.commit()
        os.mkfifo(self.root / "server/data/.console.in")
        self.mounts = [{"Type": "bind", "Source": str(self.root / "server/data"), "Destination": "/data"},
                       {"Type": "bind", "Source": str(self.root / "mods/core/build/libs/core.jar"), "Destination": "/data/mods/core.jar"}]
        self.archive = self.home / "recovery.tar"

    def test_backup_fixture_is_on_work_tree_and_per_test_directory_cleans_up(self):
        self.assertEqual(self.home.parent, ROOT/'.dev/test-tmp')
        with tempfile.TemporaryDirectory(dir=fixture_tmp_parent()) as temporary:
            path = Path(temporary)
            self.assertTrue(path.is_dir())
        self.assertFalse(path.exists())

    def test_complete_recovery_round_trip_includes_bind_bytes_metadata_and_wal(self):
        backup.create_archive(self.root, self.archive, self.mounts)
        restored = self.home / "isolated"
        manifest = backup.restore(self.archive, restored, self.root)
        self.assertEqual(manifest["world_consistency"], "stopped")
        self.assertEqual((restored / "mods/core/build/libs/core.jar").read_text(), "actual bind-mounted bytes")
        for name in ("whitelist.json", "ops.json", "banned-players.json", "banned-ips.json",
                     "server.properties", "events.jsonl", ".newhaven-deploy.json"):
            self.assertTrue((restored / "server/data" / name).is_file(), name)
        self.assertFalse((restored / "server/data/.console.in").exists())
        self.assertFalse((restored / "server/discord-bot/state/bot.sqlite-wal").exists())
        with closing(sqlite3.connect(restored / "server/discord-bot/state/bot.sqlite")) as database:
            self.assertEqual(database.execute("SELECT value FROM fixture").fetchall(), [("committed WAL row",)])
        # The original bot database stayed writable throughout; no service restart.
        self.database.execute("INSERT INTO fixture VALUES('still live')")
        self.database.commit()

    def test_zero_byte_bind_source_is_not_a_valid_backup(self):
        (self.root / "mods/core/build/libs/core.jar").write_bytes(b"")
        with self.assertRaisesRegex(ValueError, "empty/missing"):
            backup.create_archive(self.root, self.archive, self.mounts)
        self.assertFalse(self.archive.exists())

    def test_regular_hard_links_are_archived_as_self_contained_files(self):
        os.link(self.root / "server/data/server.properties", self.root / "server/data/properties-copy")
        backup.create_archive(self.root, self.archive, self.mounts)
        with tarfile.open(self.archive) as archive:
            self.assertTrue(archive.getmember("server/data/properties-copy").isfile())
            self.assertTrue(archive.getmember("server/data/server.properties").isfile())

    def test_unknown_mounts_and_external_or_symlinked_sources_fail_closed(self):
        outside = self.home / "outside.jar"
        outside.write_text("external")
        for mount in ({"Type": "volume", "Source": str(outside)}, {"Type": "bind", "Source": str(outside)}):
            with self.subTest(mount=mount), self.assertRaises(ValueError):
                backup.sources(self.root, self.mounts + [mount])
        path = self.root / "server/data/linked"
        path.symlink_to(outside)
        with self.assertRaisesRegex(ValueError, "symlink"):
            backup.create_archive(self.root, self.archive, self.mounts)

    def test_private_config_is_excluded_and_explicitly_required_separately(self):
        self.assertTrue(backup.excluded(Path("server/.env")))
        self.assertTrue(backup.excluded(Path("server/discord-bot/.env.local")))
        backup.create_archive(self.root, self.archive, self.mounts)
        manifest = backup.validate_archive(self.archive)
        self.assertEqual(manifest["private_configuration_required"], ["server/.env", "server/discord-bot/.env"])

    def test_restore_refuses_live_or_existing_destinations(self):
        backup.create_archive(self.root, self.archive, self.mounts)
        for target in (self.root, self.root / "restore", self.home):
            with self.subTest(target=target), self.assertRaisesRegex(ValueError, "new directory outside"):
                backup.restore(self.archive, target, self.root)

    def test_path_traversal_and_links_are_rejected_before_extraction(self):
        for name, kind in (("../../escape", tarfile.REGTYPE), ("linked", tarfile.SYMTYPE)):
            with self.subTest(name=name):
                with tarfile.open(self.archive, "w") as archive:
                    entry = tarfile.TarInfo(name)
                    entry.type = kind
                    entry.linkname = "/tmp/escape" if kind == tarfile.SYMTYPE else ""
                    archive.addfile(entry, io.BytesIO(b""))
                target = self.home / "isolated"
                with self.assertRaisesRegex(ValueError, "unsafe"):
                    backup.restore(self.archive, target, self.root)
                self.assertFalse(target.exists())

    def test_running_or_unknown_server_does_not_create_backup_or_stop_services(self):
        for state in ("true", "unknown", ""):
            with self.subTest(state=state), patch.object(backup, "docker", return_value=state) as docker:
                with self.assertRaisesRegex(ValueError, "HOLD"):
                    backup.stopped("new-haven")
                docker.assert_called_once_with("new-haven", "{{.State.Running}}")

    def test_failed_backup_keeps_previous_latest_and_archive(self):
        backups = self.root / "backups"
        backups.mkdir()
        (backups / "latest").write_text("previous good backup")
        previous = backups / "new-haven-prod-deploy-old.tar"
        previous.write_text("previous bytes")
        with patch.dict(os.environ, {"NH_PROD_ROOT": str(self.root), "NH_BACKUP_MODE": "local"}), \
             patch("sys.argv", ["backup-prod.py", "backup"]), \
             patch.object(backup, "docker", side_effect=[json.dumps(self.mounts), "false"]), \
             patch.object(backup, "create_archive", side_effect=OSError("disk full")):
            with self.assertRaisesRegex(OSError, "disk full"):
                backup.main()
        self.assertEqual((backups / "latest").read_text(), "previous good backup")
        self.assertEqual(previous.read_text(), "previous bytes")

    def test_snapshot_reuses_inherited_lock_without_releasing_the_coordinator_lock(self):
        binary = self.home / "bin"
        binary.mkdir()
        docker = binary / "docker"
        docker.write_text('''#!/usr/bin/env python3
import os, sys
if sys.argv[1:3] != ['inspect', '--format']:
    raise SystemExit('Unexpected mutating Docker command')
if sys.argv[3] == '{{.State.Running}}':
    print('false')
elif sys.argv[3] == '{{json .Mounts}}':
    print(os.environ['FIXTURE_MOUNTS'])
else:
    raise SystemExit('Unexpected Docker query')
''')
        docker.chmod(0o755)
        lock_path = self.root / "server/data/.newhaven-runtime.lock"
        with lock_path.open("a") as lock:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            env = {**os.environ, "PATH": str(binary) + os.pathsep + os.environ["PATH"],
                   "NH_PROD_ROOT": str(self.root), "NH_BACKUP_MODE": "local",
                   "NH_BACKUP_LOCAL_DIR": str(self.root / "backups"),
                   "NH_RUNTIME_LOCK_FD": str(lock.fileno()), "FIXTURE_MOUNTS": json.dumps(self.mounts)}
            result = subprocess.run([sys.executable, str(ROOT / "scripts/deploy/backup-prod.py"), "backup"],
                                    env=env, pass_fds=(lock.fileno(),), capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stderr)
            with lock_path.open("a") as contender:
                with self.assertRaises(BlockingIOError):
                    fcntl.flock(contender, fcntl.LOCK_EX | fcntl.LOCK_NB)
            archive = Path((self.root / "backups/latest").read_text().strip())
            self.assertEqual(backup.validate_archive(archive)["world_consistency"], "stopped")


if __name__ == "__main__":
    unittest.main()


class RegeneratedExclusionTests(BackupCoverageTests):
    """BlueMap's rendered tiles are derived output and must not be archived (#275)."""

    def test_bluemap_web_is_excluded_but_its_state_is_kept(self):
        web = self.root / "server/data/bluemap/web/maps/world/tiles/0/x0/z0.png"
        web.parent.mkdir(parents=True, exist_ok=True)
        web.write_text("rendered tile bytes")
        state = self.root / "server/data/bluemap/pluginState.json"
        state.write_text('{"kept": true}')

        backup.create_archive(self.root, self.archive, self.mounts)
        with tarfile.open(self.archive) as archive:
            names = set(archive.getnames())
            manifest = json.loads(archive.extractfile("recovery-manifest.json").read())

        self.assertNotIn("server/data/bluemap/web/maps/world/tiles/0/x0/z0.png", names)
        self.assertFalse([n for n in names if n.startswith("server/data/bluemap/web")],
                         "no rendered tile path may be archived")
        self.assertIn("server/data/bluemap/pluginState.json", names)
        self.assertIn("server/data/bluemap/web", manifest["regenerated_not_archived"])

    def test_estimate_ignores_excluded_inputs(self):
        paths, _ = backup.sources(self.root, self.mounts)
        before = backup.estimate_bytes(self.root, paths)
        web = self.root / "server/data/bluemap/web/big.png"
        web.parent.mkdir(parents=True, exist_ok=True)
        web.write_bytes(b"x" * 100_000)
        self.assertEqual(backup.estimate_bytes(self.root, paths), before,
                         "regenerated output must not inflate the space estimate")

    def test_estimate_counts_real_inputs(self):
        paths, _ = backup.sources(self.root, self.mounts)
        before = backup.estimate_bytes(self.root, paths)
        (self.root / "server/data/world/region/r.0.1.mca").write_bytes(b"y" * 50_000)
        self.assertEqual(backup.estimate_bytes(self.root, paths), before + 50_000)


class SpaceGuardTests(BackupCoverageTests):
    """#275: a mid-tar ENOSPC left a partial archive and a stopped prod server."""

    def _statvfs(self, free_bytes):
        class Result:
            f_frsize = 1
            f_bavail = free_bytes
        return Result()

    def test_insufficient_space_fails_before_writing_anything(self):
        backups = self.root / "backups"
        backups.mkdir()
        with patch.dict(os.environ, {"NH_PROD_ROOT": str(self.root), "NH_BACKUP_MODE": "local"}), \
             patch("sys.argv", ["backup-prod.py", "backup"]), \
             patch.object(backup, "docker", side_effect=[json.dumps(self.mounts), "false"]), \
             patch.object(backup.os, "statvfs", return_value=self._statvfs(1024)), \
             patch.object(backup, "create_archive") as create:
            with self.assertRaisesRegex(ValueError, "insufficient space"):
                backup.main()
        create.assert_not_called()
        self.assertEqual(list(backups.glob("*.tar*")), [],
                         "no archive or partial may be left behind")

    def test_prune_runs_before_the_write_so_peak_is_not_keep_plus_one(self):
        backups = self.root / "backups"
        backups.mkdir()
        for name in ("new-haven-prod-deploy-20260101-000000-aaaaaaaa.tar",
                     "new-haven-prod-deploy-20260102-000000-bbbbbbbb.tar",
                     "new-haven-prod-deploy-20260103-000000-cccccccc.tar"):
            (backups / name).write_text("archive bytes")
        seen = {}

        def record(root, output, mounts):
            seen["during_write"] = len(list(backups.glob("new-haven-prod-deploy-*.tar")))
            output.write_bytes(b"new archive")

        with patch.dict(os.environ, {"NH_PROD_ROOT": str(self.root), "NH_BACKUP_MODE": "local",
                                     "NH_BACKUP_KEEP": "2"}), \
             patch("sys.argv", ["backup-prod.py", "backup"]), \
             patch.object(backup, "docker", side_effect=[json.dumps(self.mounts), "false", "false"]), \
             patch.object(backup, "create_archive", side_effect=record):
            backup.main()

        # one survivor retained while the new one is written, never keep+1
        self.assertEqual(seen["during_write"], 1)
        self.assertEqual(len(list(backups.glob("new-haven-prod-deploy-*.tar"))), 2)

    def test_prune_never_removes_the_last_surviving_archive(self):
        backups = self.root / "backups"
        backups.mkdir()
        only = backups / "new-haven-prod-deploy-20260101-000000-aaaaaaaa.tar"
        only.write_text("the only archive")
        with patch.dict(os.environ, {"NH_PROD_ROOT": str(self.root), "NH_BACKUP_MODE": "local",
                                     "NH_BACKUP_KEEP": "1"}), \
             patch("sys.argv", ["backup-prod.py", "backup"]), \
             patch.object(backup, "docker", side_effect=[json.dumps(self.mounts), "false"]), \
             patch.object(backup, "create_archive", side_effect=OSError("disk full")):
            with self.assertRaises(OSError):
                backup.main()
        self.assertTrue(only.exists(), "a failed write must still leave something restorable")
