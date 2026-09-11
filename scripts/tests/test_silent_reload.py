"""Tests for the silent-reload primitive in scripts/deploy/lib-safe-restart.sh.

Silent reload applies a datapack-only change to a live world with `/reload` and
no kick. These tests source the shell library with stubbed console/`is-running`
hooks and real rsync over temp dirs, so the datapack change detection, worldgen
refusal, and post-reload liveness check are exercised without a real container.
"""

from __future__ import annotations

import os
import subprocess
import tempfile
import time
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LIB = ROOT / "scripts" / "deploy" / "lib-safe-restart.sh"

# Sources the lib, replaces the two container-touching hooks with stubs that
# record every console command, then runs nh_silent_reload. Stubs are defined
# AFTER the source so they win.
HARNESS = r"""
set -euo pipefail
source "$LIB"
nh_is_running() { [ "${STUB_RUNNING:-1}" = "1" ]; }
# Async reload log seams. The forward-path check (first call) sees STUB_RELOAD_LOG;
# any later call (the rollback's compensating-reload check) sees a clean log,
# modelling a world whose restored good datapacks re-parse without error.
nh_log_cursor() { echo "CURSOR"; }
nh_container_log_since() {
  [ "${STUB_LOG_OK:-1}" = "1" ] || return 1
  if [ ! -f "$CMD_LOG.read" ]; then
    touch "$CMD_LOG.read"
    printf '%s\n' "${STUB_RELOAD_LOG:-}"
  fi
  [ "${STUB_RELOAD_COMPLETE:-1}" != "1" ] || printf '%s\n' 'Loaded 100 advancements'
  return 0
}
nh_console() {
  printf '%s\n' "$1" >> "$CMD_LOG"
  if [ "$1" = "list" ]; then
    STUB_LIST_COUNT=$(( ${STUB_LIST_COUNT:-0} + 1 ))
    [ "${STUB_LIST_FAIL_AFTER:-99}" -ge "$STUB_LIST_COUNT" ]
    return
  fi
  if [ "$1" = "reload" ]; then
    [ "${STUB_RELOAD_OK:-1}" = "1" ] || return 1
    [ -z "${STUB_RELOAD_OUTPUT:-}" ] || printf '%s\n' "$STUB_RELOAD_OUTPUT"
    return
  fi
  return 0
}
rsync() {
  local arg has_delete=0 has_dry_run=0
  for arg in "$@"; do
    [ "$arg" = "--delete" ] && has_delete=1
    [[ "$arg" == -*n* ]] && has_dry_run=1
  done
  if [ "${STUB_FAIL_MIRROR:-0}" = "1" ] \
      && [ "$has_delete" = "1" ] \
      && [ "$has_dry_run" = "0" ] \
      && [ "${STUB_MIRROR_FAILED:-0}" = "0" ]; then
    STUB_MIRROR_FAILED=1
    command rsync "$@"
    return 1
  fi
  command rsync "$@"
}
nh_silent_reload
"""


class SilentReloadTests(unittest.TestCase):
    def test_compose_allowlists_preserve_beta_prod_difference(self) -> None:
        def configured(compose: Path) -> set[str]:
            result = subprocess.run(
                ["bash", "-c", 'source "$LIB"; nh_configured_datapacks "$COMPOSE"'],
                env={**os.environ, "LIB": str(LIB), "COMPOSE": str(compose)},
                capture_output=True,
                text=True,
                check=False,
            )
            self.assertEqual(result.returncode, 0, result.stderr)
            return set(result.stdout.splitlines())

        beta = configured(ROOT / "server" / "beta" / "compose.yml")
        prod = configured(ROOT / "server" / "compose.yml")
        self.assertIn("zz_newhaven_crop_yield", beta)
        self.assertNotIn("zz_newhaven_crop_yield", prod)
        self.assertIn("newhaven-cooking-v1", beta & prod)

    def _run(self, *, live: dict, repo: dict, **env):
        """Run nh_silent_reload against temp repo (src) and world (dst) trees.

        `live` and `repo` map datapack-relative paths -> file contents; `live`
        seeds the running world's datapacks dir, `repo` seeds the checkout.
        Returns (returncode, stdout, stderr, console_commands, dst_dir).
        """
        with tempfile.TemporaryDirectory() as td:
            temp = Path(td)
            src = temp / "src"
            dst = temp / "dst"
            for tree, spec in ((src, repo), (dst, live)):
                for rel, content in spec.items():
                    path = tree / rel
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text(content, encoding="utf-8")
                for pack_name in {Path(rel).parts[0] for rel in spec}:
                    metadata = tree / pack_name / "pack.mcmeta"
                    if not metadata.exists():
                        metadata.write_text("{}", encoding="utf-8")
            src.mkdir(exist_ok=True)
            dst.mkdir(exist_ok=True)
            cmd_log = temp / "console.log"
            cmd_log.write_text("", encoding="utf-8")

            result = subprocess.run(
                ["bash", "-c", HARNESS],
                env={
                    **os.environ,
                    "LIB": str(LIB),
                    "CMD_LOG": str(cmd_log),
                    "NH_CONTAINER": "test-mc",
                    "NH_CONSOLE": "pipe",
                    "NH_DATAPACKS_SRC": str(src),
                    "NH_WORLD_DATAPACKS": str(dst),
                    "NH_CONFIGURED_DATAPACKS": "z_pack\nactive",
                    "NH_RELOAD_CONFIRM_DELAY": "0",
                    "NH_RELOAD_CONFIRM_TIMEOUT": "0",
                    "TMPDIR": str(temp),
                    **{k: str(v) for k, v in env.items()},
                },
                capture_output=True,
                text=True,
                check=False,
            )
            commands = cmd_log.read_text(encoding="utf-8").split()
            # Read dst back before the temp dir is cleaned up.
            applied = {
                str(p.relative_to(dst)): p.read_text(encoding="utf-8")
                for p in dst.rglob("*")
                if p.is_file()
            }
            return result.returncode, result.stdout, result.stderr, commands, applied

    def test_recipe_change_reloads_without_kicking(self) -> None:
        rc, _out, _err, cmds, applied = self._run(
            live={"z_pack/data/ns/recipe/foo.json": '{"result":"old"}'},
            repo={"z_pack/data/ns/recipe/foo.json": '{"result":"new"}'},
        )
        self.assertEqual(rc, 0)
        self.assertIn("reload", cmds)
        self.assertIn("list", cmds)  # post-reload health check ran
        # No player-disrupting command was ever issued.
        for banned in ("save-off", "kick"):
            self.assertNotIn(banned, cmds)
        # The change was actually applied to the live world.
        self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"result":"new"}')

    def test_same_size_edit_is_detected_and_applied(self) -> None:
        # Identical byte length: only a checksum comparison catches this.
        rc, out, _err, cmds, applied = self._run(
            live={"z_pack/data/ns/recipe/foo.json": '{"a":1}'},
            repo={"z_pack/data/ns/recipe/foo.json": '{"a":2}'},
        )
        self.assertEqual(rc, 0)
        self.assertIn("reload", cmds)
        self.assertIn("foo.json", out)  # reported as a change, not silently skipped
        self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":2}')

    def test_missing_reload_completion_restores_files(self) -> None:
        for env in ({"STUB_LOG_OK": "0"}, {"STUB_RELOAD_COMPLETE": "0"}):
            with self.subTest(env=env):
                rc, out, err, cmds, applied = self._run(
                    live={"z_pack/data/ns/recipe/foo.json": '{"a":1}'},
                    repo={"z_pack/data/ns/recipe/foo.json": '{"a":2}'},
                    **env,
                )
                self.assertNotEqual(rc, 0)
                self.assertIn("could not be verified", err)
                self.assertIn("Backup retained", out)
                self.assertEqual(cmds.count("reload"), 2)
                self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":1}')

    def test_worldgen_change_is_refused_before_reload(self) -> None:
        rc, _out, err, cmds, applied = self._run(
            live={"z_pack/data/ns/recipe/keep.json": "{}"},
            repo={
                "z_pack/data/ns/recipe/keep.json": "{}",
                "z_pack/data/ns/worldgen/biome/new_biome.json": "{}",
            },
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("worldgen", err.lower())
        self.assertNotIn("reload", cmds)  # refused before touching the world
        # Fail-closed: the worldgen file was NOT mirrored into the live world.
        self.assertNotIn("z_pack/data/ns/worldgen/biome/new_biome.json", applied)

    def test_worldgen_refused_within_a_large_change_set(self) -> None:
        # Regression: a `printf "$changes" | grep -q` guard fails OPEN here.
        # grep -q exits on the first match and SIGPIPEs printf; under pipefail
        # the pipeline then reports failure exactly when worldgen IS present, so
        # the refusal is skipped. Only reproduces when the change set is bigger
        # than the pipe buffer, so seed thousands of reloadable files alongside
        # one worldgen file.
        live = {"z_pack/data/ns/worldgen/biome/target.json": "{}"}
        repo = {f"z_pack/data/ns/recipe/r{i}.json": f'{{"i":{i}}}' for i in range(5000)}
        repo["z_pack/data/ns/worldgen/biome/target.json"] = '{"changed":true}'
        rc, _out, err, cmds, _applied = self._run(live=live, repo=repo)
        self.assertNotEqual(rc, 0, "worldgen refusal must fire even for a large change set")
        self.assertIn("worldgen", err.lower())
        self.assertNotIn("reload", cmds)

    def test_biome_modifier_change_is_refused(self) -> None:
        rc, _out, err, cmds, _applied = self._run(
            live={"z_pack/pack.mcmeta": "{}"},
            repo={"z_pack/data/ns/neoforge/biome_modifier/spawns.json": "{}"},
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("worldgen", err.lower())
        self.assertNotIn("reload", cmds)

    def test_structure_modifier_change_is_refused(self) -> None:
        rc, _out, err, cmds, _applied = self._run(
            live={"z_pack/data/ns/neoforge/structure_modifier/villages.json": "{}"},
            repo={"z_pack/data/ns/neoforge/structure_modifier/villages.json": '{"replace":true}'},
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("worldgen", err.lower())
        self.assertNotIn("reload", cmds)

    def test_biome_tag_change_is_not_worldgen(self) -> None:
        # data/<ns>/tags/worldgen/biome/*.json is a biome TAG — reloadable data,
        # not a worldgen definition. It must NOT trigger the worldgen refusal.
        rc, _out, _err, cmds, applied = self._run(
            live={"z_pack/data/sereneseasons/tags/worldgen/biome/tropical.json": '{"values":[]}'},
            repo={"z_pack/data/sereneseasons/tags/worldgen/biome/tropical.json": '{"values":["minecraft:jungle"]}'},
        )
        self.assertEqual(rc, 0)
        self.assertIn("reload", cmds)
        self.assertEqual(
            applied["z_pack/data/sereneseasons/tags/worldgen/biome/tropical.json"],
            '{"values":["minecraft:jungle"]}',
        )

    def test_no_change_is_a_noop(self) -> None:
        rc, out, _err, cmds, _applied = self._run(
            live={"z_pack/data/ns/recipe/foo.json": "{}"},
            repo={"z_pack/data/ns/recipe/foo.json": "{}"},
        )
        self.assertEqual(rc, 0)
        self.assertNotIn("reload", cmds)
        self.assertIn("no repository datapack changes", out.lower())

    def test_source_only_pack_is_not_introduced_to_channel(self) -> None:
        rc, _out, _err, cmds, applied = self._run(
            live={"active/pack.mcmeta": "{}", "active/data/ns/recipe/keep.json": "{}"},
            repo={
                "active/pack.mcmeta": "{}",
                "active/data/ns/recipe/keep.json": "{}",
                "not_deployed/pack.mcmeta": "{}",
                "not_deployed/data/ns/recipe/new.json": "{}",
            },
        )
        self.assertEqual(rc, 0)
        self.assertNotIn("reload", cmds)
        self.assertNotIn("not_deployed/data/ns/recipe/new.json", applied)

    def test_stale_live_pack_is_not_updated(self) -> None:
        rc, _out, _err, cmds, applied = self._run(
            live={
                "active/data/ns/recipe/keep.json": "{}",
                "stale/data/ns/recipe/foo.json": '{"a":1}',
            },
            repo={
                "active/data/ns/recipe/keep.json": "{}",
                "stale/data/ns/recipe/foo.json": '{"a":2}',
            },
        )
        self.assertEqual(rc, 0)
        self.assertNotIn("reload", cmds)
        self.assertEqual(applied["stale/data/ns/recipe/foo.json"], '{"a":1}')

    def test_reload_command_failure_restores_live_files(self) -> None:
        rc, _out, err, cmds, applied = self._run(
            live={"z_pack/pack.mcmeta": "{}", "z_pack/data/ns/recipe/foo.json": '{"a":1}'},
            repo={"z_pack/pack.mcmeta": "{}", "z_pack/data/ns/recipe/foo.json": '{"a":2}'},
            STUB_RELOAD_OK="0",
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("rolling back", err.lower())
        self.assertIn("reload", cmds)
        self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":1}')

    def test_reload_failure_response_restores_live_files(self) -> None:
        rc, _out, err, cmds, applied = self._run(
            live={"z_pack/data/ns/recipe/foo.json": '{"a":1}'},
            repo={"z_pack/data/ns/recipe/foo.json": '{"a":2}'},
            STUB_RELOAD_OUTPUT="Reload failed!",
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("reported failure", err.lower())
        self.assertEqual(cmds.count("reload"), 2)  # attempted reload + restored-data reload
        self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":1}')

    def test_reload_failure_restores_deleted_files(self) -> None:
        rc, _out, _err, _cmds, applied = self._run(
            live={
                "z_pack/data/ns/recipe/keep.json": "{}",
                "z_pack/data/ns/recipe/removed.json": '{"old":true}',
            },
            repo={"z_pack/data/ns/recipe/keep.json": "{}"},
            STUB_RELOAD_OK="0",
        )
        self.assertNotEqual(rc, 0)
        self.assertEqual(applied["z_pack/data/ns/recipe/removed.json"], '{"old":true}')

    def test_mirror_error_rolls_back_partial_write(self) -> None:
        rc, out, err, cmds, applied = self._run(
            live={"z_pack/data/ns/recipe/foo.json": '{"a":1}'},
            repo={"z_pack/data/ns/recipe/foo.json": '{"a":2}'},
            STUB_FAIL_MIRROR="1",
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("failed mirroring", err.lower())
        self.assertIn("rollback restored", out.lower())
        self.assertEqual(cmds.count("reload"), 1)  # restored-data reload only
        self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":1}')

    def test_structure_template_change_is_refused(self) -> None:
        rc, _out, err, cmds, applied = self._run(
            live={"z_pack/data/ns/structure/house.nbt": "old"},
            repo={"z_pack/data/ns/structure/house.nbt": "new"},
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("worldgen", err.lower())
        self.assertNotIn("reload", cmds)
        self.assertEqual(applied["z_pack/data/ns/structure/house.nbt"], "old")

    def test_live_pack_symlink_is_refused(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            temp = Path(td)
            src = temp / "src" / "z_pack"
            dst = temp / "dst" / "z_pack"
            outside = temp / "outside"
            src.mkdir(parents=True)
            dst.mkdir(parents=True)
            outside.mkdir()
            (src / "pack.mcmeta").write_text("{}", encoding="utf-8")
            (dst / "pack.mcmeta").write_text("{}", encoding="utf-8")
            (src / "data").mkdir()
            (outside / "recipe.json").write_text("old", encoding="utf-8")
            (dst / "data").symlink_to(outside, target_is_directory=True)
            cmd_log = temp / "console.log"
            cmd_log.write_text("", encoding="utf-8")

            result = subprocess.run(
                ["bash", "-c", HARNESS],
                env={
                    **os.environ,
                    "LIB": str(LIB),
                    "CMD_LOG": str(cmd_log),
                    "NH_CONTAINER": "test-mc",
                    "NH_CONSOLE": "pipe",
                    "NH_DATAPACKS_SRC": str(src.parent),
                    "NH_WORLD_DATAPACKS": str(dst.parent),
                    "NH_CONFIGURED_DATAPACKS": "z_pack",
                    "NH_RELOAD_CONFIRM_DELAY": "0",
                    "TMPDIR": str(temp),
                },
                capture_output=True,
                text=True,
                check=False,
            )

            self.assertNotEqual(result.returncode, 0)
            self.assertIn("symlink", result.stderr.lower())
            self.assertEqual((outside / "recipe.json").read_text(encoding="utf-8"), "old")

    def test_backup_cleanup_refuses_unexpected_path(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            victim = Path(td) / "do-not-delete"
            victim.mkdir()
            result = subprocess.run(
                [
                    "bash",
                    "-c",
                    'source "$LIB"; nh_remove_reload_backup "$VICTIM" "$PARENT"',
                ],
                env={
                    **os.environ,
                    "LIB": str(LIB),
                    "VICTIM": str(victim),
                    "PARENT": str(victim.parent),
                },
                capture_output=True,
                text=True,
                check=False,
            )

            self.assertNotEqual(result.returncode, 0)
            self.assertIn("refusing to remove", result.stderr.lower())
            self.assertTrue(victim.is_dir())

    def test_refuses_when_server_is_down(self) -> None:
        rc, _out, err, cmds, _applied = self._run(
            live={"z_pack/data/ns/recipe/foo.json": "{}"},
            repo={"z_pack/data/ns/recipe/foo.json": '{"x":1}'},
            STUB_RUNNING="0",
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("not running", err.lower())
        self.assertNotIn("reload", cmds)

    def test_dies_when_world_stops_answering_after_reload(self) -> None:
        rc, _out, err, cmds, _applied = self._run(
            live={"z_pack/data/ns/recipe/foo.json": "{}"},
            repo={"z_pack/data/ns/recipe/foo.json": '{"x":1}'},
            STUB_LIST_FAIL_AFTER="1",
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("reload", cmds)  # reload was attempted
        self.assertIn("unavailable", err.lower())
        self.assertEqual(_applied["z_pack/data/ns/recipe/foo.json"], "{}")

    def test_delayed_parse_error_attributed_to_change_rolls_back(self) -> None:
        # The reload command returns clean, but the async reload logs a parse
        # error naming the pack we just changed. That is proof the change broke,
        # so it must roll back BEFORE the backup is deleted — not report success.
        rc, _out, err, cmds, applied = self._run(
            live={"z_pack/pack.mcmeta": "{}", "z_pack/data/ns/recipe/foo.json": '{"a":1}'},
            repo={"z_pack/pack.mcmeta": "{}", "z_pack/data/ns/recipe/foo.json": '{"a":2}'},
            STUB_RELOAD_LOG=(
                "[12:00:01] [Server thread/ERROR]: Couldn't parse data file "
                "ns:recipe/foo from file/z_pack"
            ),
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("failed to parse", err.lower())
        # Forward reload + compensating rollback reload.
        self.assertEqual(cmds.count("reload"), 2)
        self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":1}')

    def test_unrelated_reload_error_does_not_roll_back(self) -> None:
        # A parse error for a DIFFERENT pack (one /reload re-emits for data we did
        # not touch) must not be attributed to our change: the reload succeeds and
        # the change stays applied.
        rc, _out, _err, cmds, applied = self._run(
            live={"z_pack/data/ns/recipe/foo.json": '{"a":1}'},
            repo={"z_pack/data/ns/recipe/foo.json": '{"a":2}'},
            STUB_RELOAD_LOG=(
                "[12:00:01] [Server thread/ERROR]: Couldn't parse data file "
                "other:recipe/x from file/other_wildlife_pack"
            ),
        )
        self.assertEqual(rc, 0)
        self.assertEqual(cmds.count("reload"), 1)
        self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":2}')

    def test_rollback_reload_failure_retains_backup_with_evidence(self) -> None:
        # Forward reload fails -> rollback restores the files, but the compensating
        # reload also fails. The restored datapacks are on disk yet not loaded, so
        # the backup must be RETAINED and its location logged for recovery.
        rc, out, _err, cmds, applied = self._run(
            live={"z_pack/pack.mcmeta": "{}", "z_pack/data/ns/recipe/foo.json": '{"a":1}'},
            repo={"z_pack/pack.mcmeta": "{}", "z_pack/data/ns/recipe/foo.json": '{"a":2}'},
            STUB_RELOAD_OK="0",
        )
        self.assertNotEqual(rc, 0)
        self.assertIn("backup retained", out.lower())
        self.assertEqual(cmds.count("reload"), 2)  # forward + compensating attempt
        self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":1}')

    def test_console_command_aborts_on_deadline(self) -> None:
        # A wedged container must not hang the console forever: nh_console bounds
        # every round-trip with NH_CONSOLE_TIMEOUT.
        with tempfile.TemporaryDirectory() as td:
            fake_bin = Path(td) / "bin"
            fake_bin.mkdir()
            docker = fake_bin / "docker"
            docker.write_text("#!/usr/bin/env bash\nsleep 30\n", encoding="utf-8")
            docker.chmod(0o755)
            start = time.monotonic()
            result = subprocess.run(
                ["bash", "-c", 'source "$LIB"; nh_console list'],
                env={
                    **os.environ,
                    "PATH": f"{fake_bin}:{os.environ['PATH']}",
                    "LIB": str(LIB),
                    "NH_CONSOLE": "pipe",
                    "NH_SERVICE": "mc",
                    "NH_CONTAINER": "x",
                    "NH_COMPOSE_FILE": "/dev/null",
                    "NH_CONSOLE_TIMEOUT": "1",
                },
                capture_output=True,
                text=True,
                check=False,
            )
            elapsed = time.monotonic() - start
            self.assertNotEqual(result.returncode, 0)
            self.assertLess(elapsed, 10, "nh_console must abort on the deadline, not hang")

    def test_concurrent_reload_is_serialized_by_lock(self) -> None:
        # A silent reload must not run while a full deploy (or another reload)
        # holds the per-channel lock. Hold the lock in a background process and
        # confirm the reload refuses rather than racing a concurrent mirror.
        with tempfile.TemporaryDirectory() as td:
            lock = Path(td) / "beta.lock"
            lock.write_text("", encoding="utf-8")
            holder = subprocess.Popen(
                ["bash", "-c", f'exec 9>"{lock}"; flock 9; sleep 5'],
            )
            try:
                time.sleep(0.7)  # let the holder acquire first
                rc, _out, err, cmds, applied = self._run(
                    live={"z_pack/data/ns/recipe/foo.json": '{"a":1}'},
                    repo={"z_pack/data/ns/recipe/foo.json": '{"a":2}'},
                    NH_RELOAD_LOCK=str(lock),
                    NH_RELOAD_LOCK_TIMEOUT="1",
                )
            finally:
                holder.terminate()
                holder.wait()
            self.assertNotEqual(rc, 0)
            self.assertIn("concurrently", err.lower())
            self.assertNotIn("reload", cmds)  # never touched the live world
            self.assertEqual(applied["z_pack/data/ns/recipe/foo.json"], '{"a":1}')

    def _resolve(self, channel: str, root: Path) -> dict:
        wrapper = ROOT / "scripts" / "deploy" / "silent-reload.sh"
        root_var = "NH_PROD_ROOT" if channel == "prod" else "NH_BETA_ROOT"
        result = subprocess.run(
            ["bash", str(wrapper), channel],
            env={**os.environ, root_var: str(root), "NH_RESOLVE_ONLY": "1"},
            capture_output=True,
            text=True,
            check=False,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        return dict(
            line.split("=", 1) for line in result.stdout.splitlines() if "=" in line
        )

    def test_prod_world_path_follows_server_level_compose(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            (root / "server").mkdir()
            (root / "server" / "compose.yml").write_text("services: {}\n", encoding="utf-8")
            resolved = self._resolve("prod", root)
            self.assertEqual(resolved["NH_COMPOSE_FILE"], f"{root}/server/compose.yml")
            self.assertEqual(
                resolved["NH_WORLD_DATAPACKS"], f"{root}/server/data/world/datapacks"
            )

    def test_prod_world_path_follows_root_level_compose(self) -> None:
        # The fallback compose location must move the world path with it.
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            (root / "compose.yml").write_text("services: {}\n", encoding="utf-8")
            resolved = self._resolve("prod", root)
            self.assertEqual(resolved["NH_COMPOSE_FILE"], f"{root}/compose.yml")
            self.assertEqual(
                resolved["NH_WORLD_DATAPACKS"], f"{root}/data/world/datapacks"
            )


if __name__ == "__main__":
    unittest.main()
