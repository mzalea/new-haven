"""Offline launch contracts; no account files, GUI, network, or game in unit tests."""
import hashlib
import io
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from types import SimpleNamespace
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("cljoin_launch", ROOT / "scripts/ci/cljoin-launch.py")
launch = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(launch)


class LaunchRulesTests(unittest.TestCase):
    def test_platform_rules_exclude_other_native_jars(self):
        self.assertTrue(launch.allowed({}))
        self.assertTrue(launch.allowed({"rules": [{"action": "allow", "os": {"name": "linux"}}]}))
        self.assertFalse(launch.allowed({"rules": [{"action": "allow", "os": {"name": "windows"}}]}))
        self.assertFalse(launch.allowed({"rules": [{"action": "allow", "os": {"arch": "aarch64"}}]}))
        self.assertFalse(launch.allowed({"rules": [{"action": "allow"}, {"action": "disallow"}]}))
        with self.assertRaises(ValueError):
            launch.allowed({"rules": [{"action": "allow", "features": {"unknown": True}}]})

    def test_prism_synthetic_native_names_use_maven_layout(self):
        self.assertEqual(launch.maven_path("org.lwjgl:lwjgl-natives-linux:3.3.3"),
                         Path("org/lwjgl/lwjgl-natives-linux/3.3.3/lwjgl-natives-linux-3.3.3.jar"))
        self.assertEqual(launch.maven_path("net.neoforged:neoforge:21.1.235:installer"),
                         Path("net/neoforged/neoforge/21.1.235/neoforge-21.1.235-installer.jar"))
        for name in ("a:../outside:1", "a:b:..", "a:b", "a:b:1:../../secret"):
            with self.subTest(name=name), self.assertRaises(ValueError):
                launch.maven_path(name)

    def test_unknown_tokens_fail_instead_of_silently_changing_arguments(self):
        self.assertEqual(launch.substitute("${path}/x", {"path": "a b"}), "a b/x")
        with self.assertRaises(ValueError):
            launch.substitute("${auth_real_token}", {})


class CachedLaunchTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name) / ".nh-cljoin-prism.test/prism"
        self.root.mkdir(parents=True)
        (self.root / ".newhaven-smoke-clone").touch()
        self.versions = {"minecraft": "1.21.1", "neoforge": "21.1.235"}
        self.components = [
            {"uid": "org.lwjgl3", "version": "3.3.3", "order": -1, "libraries": []},
            {"uid": "net.minecraft", "version": "1.21.1", "order": -2,
             "mainJar": {"name": "com.mojang:minecraft:1.21.1:client"},
             "assetIndex": {"id": "17"}, "libraries": [{"name": "example:shared:1"}]},
            {"uid": "net.neoforged", "version": "21.1.235", "order": 5,
             "libraries": [{"name": "example:shared:2"}],
             "mainClass": "io.github.zekerzhayard.forgewrapper.installer.Main",
             "minecraftArguments": "--username ${auth_player_name} --gameDir ${game_directory} --accessToken ${auth_access_token}"},
        ]
        for name in ("example:shared:2", "com.mojang:minecraft:1.21.1:client",
                     "net.neoforged:neoforge:21.1.235:installer"):
            self.write(Path("libraries") / launch.maven_path(name), b"jar")
        self.write(Path("java/java-runtime-delta/bin/java"), b"java")
        self.write(Path("assets/indexes/17.json"), b"{}")
        self.write(Path("instances/Beta/.minecraft/packwiz-installer-bootstrap.jar"), b"bootstrap")
        self.write(Path("instances/Beta/mmc-pack.json"), json.dumps({
            "components": [{"uid": c["uid"], "version": c["version"]} for c in self.components]
        }).encode())
        for component in self.components:
            self.write(Path("meta") / component["uid"] / (component["version"] + ".json"),
                       json.dumps(component).encode())

    def write(self, relative, data):
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)

    def test_offline_launch_uses_only_the_clone_and_replaces_old_library_versions(self):
        # Deliberately no accounts.json, launcher settings, or older shared:1 jar.
        args = launch.launch_command(self.root, "Beta", 25599, self.versions)
        self.assertEqual(args[args.index("--accessToken") + 1], "0")
        self.assertEqual(args[args.index("--username") + 1], "SmokeBot")
        self.assertEqual(args[args.index("--quickPlayMultiplayer") + 1], "127.0.0.1:25599")
        self.assertEqual(args[args.index("--gameDir") + 1], str(self.root / "instances/Beta/.minecraft"))
        self.assertIn("shared-2.jar", args[args.index("-cp") + 1])
        self.assertNotIn("shared-1.jar", args[args.index("-cp") + 1])

    def test_pack_loader_mismatch_is_rejected_before_launch(self):
        with self.assertRaisesRegex(ValueError, "versions do not match"):
            launch.launch_command(self.root, "Beta", 25599, {**self.versions, "neoforge": "21.1.1"})

    def test_missing_library_and_escaped_cache_are_rejected(self):
        path = self.root / "libraries" / launch.maven_path("example:shared:2")
        path.unlink()
        with self.assertRaisesRegex(ValueError, "cached file"):
            launch.launch_command(self.root, "Beta", 25599, self.versions)
        path.symlink_to("/dev/null")
        with self.assertRaisesRegex(ValueError, "cached file"):
            launch.launch_command(self.root, "Beta", 25599, self.versions)

    def test_cached_jar_hash_is_checked(self):
        lib = {"name": "example:shared:2", "downloads": {"artifact": {"sha1": hashlib.sha1(b"jar").hexdigest()}}}
        launch.library_file(self.root, lib)
        lib["downloads"]["artifact"]["sha1"] = "0" * 40
        with self.assertRaisesRegex(ValueError, "hash mismatch"):
            launch.library_file(self.root, lib)

    def test_instance_cannot_escape_clone(self):
        for instance in ("../real-profile", "/home/user", "Beta\nlaunch"):
            with self.subTest(instance=instance), self.assertRaises(ValueError):
                launch.launch_command(self.root, instance, 25599, self.versions)

    def test_installed_mod_bytes_and_unmanaged_jars_are_checked(self):
        game = self.root / "instances/Beta/.minecraft"
        self.write(Path("instances/Beta/.minecraft/mods/test.jar"), b"expected")
        state = {"cachedFiles": {"mods/test.pw.toml": {
            "cachedLocation": "mods/test.jar", "optionValue": True,
            "linkedFileHash": {"type": "sha512", "value": hashlib.sha512(b"expected").hexdigest()}
        }}}
        launch.verify_installed_mods(game, state)
        (game / "mods/test.jar").write_bytes(b"changed")
        with self.assertRaisesRegex(ValueError, "hash mismatch"):
            launch.verify_installed_mods(game, state)
        (game / "mods/test.jar").write_bytes(b"expected")
        (game / "mods/unmanaged.jar").write_bytes(b"extra")
        with self.assertRaisesRegex(ValueError, "mod set differs"):
            launch.verify_installed_mods(game, state)

    def test_dh_rendering_is_disabled_in_the_clone(self):
        game = self.root / "game"
        config = game / "config/DistantHorizons.toml"
        config.parent.mkdir(parents=True)
        # the shape the pack ships (key omitted) and the shape DH writes back (key set)
        for before in ('[client.advanced.debugging]\nlodOnlyMode = false\n',
                       '[client.advanced.debugging]\n\t\t\trendererMode = "DEFAULT"\n'):
            with self.subTest(before=before):
                config.write_text(before)
                launch.disable_dh_rendering(game)
                text = config.read_text()
                self.assertEqual(text.count("rendererMode"), 1)
                self.assertIn('rendererMode = "DISABLED"', text)
        config.write_text("[common.multiThreading]\n")
        with self.assertRaisesRegex(ValueError, "debugging"):
            launch.disable_dh_rendering(game)

    def test_install_runs_after_hash_reset_and_wrong_pack_never_launches(self):
        pack = b'[versions]\nminecraft="1.21.1"\nneoforge="21.1.235"\n'
        expected = hashlib.sha256(pack).hexdigest()
        state_file = self.root / "instances/Beta/.minecraft/packwiz.json"
        for applied in (expected, "0" * 64):
            phases = []

            def run(args, **kwargs):
                if args[-1] == "-version":
                    return SimpleNamespace(stderr='openjdk version "21.0.12"')
                if "reset-pack-hash" in args:
                    phases.append("reset")
                    return SimpleNamespace(returncode=0)
                self.assertIn("-jar", args)
                phases.append("install")
                self.write(Path("instances/Beta/.minecraft/mods/test.jar"), b"jar")
                self.write(Path("instances/Beta/.minecraft/config/DistantHorizons.toml"),
                           b'[client.advanced.debugging]\nrendererMode = "DEFAULT"\n')
                state_file.write_text(json.dumps({
                    "packFileHash": {"type": "sha256", "value": applied},
                    "cachedFiles": {"mods/test.jar": {"cachedLocation": "mods/test.jar",
                        "hash": {"type": "sha256", "value": hashlib.sha256(b"jar").hexdigest()}}}
                }))
                return SimpleNamespace(returncode=0)

            with self.subTest(applied=applied), \
                 patch.object(launch.sys, "argv", ["launch", str(self.root), "Beta", "25599", expected]), \
                 patch.object(launch.urllib.request, "urlopen", return_value=io.BytesIO(pack)), \
                 patch.object(launch.subprocess, "run", side_effect=run), \
                 patch.object(launch.os, "chdir"), \
                 patch.object(launch.os, "execv") as execute:
                if applied == expected:
                    launch.main()
                    execute.assert_called_once()
                    dh = (state_file.parent / "config/DistantHorizons.toml").read_text()
                    self.assertIn('rendererMode = "DISABLED"', dh)
                else:
                    with self.assertRaisesRegex(ValueError, "did not apply"):
                        launch.main()
                    execute.assert_not_called()
                self.assertEqual(phases, ["reset", "install"])


if __name__ == "__main__":
    unittest.main()
