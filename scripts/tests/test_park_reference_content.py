"""Release exclusion and persistent-state preservation for parked features."""

import importlib.util
from pathlib import Path
import tempfile
import tomllib
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location(
    "park_reference_content", ROOT / "scripts/deploy/park-reference-content.py"
)
module = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(module)


class ParkReferenceContentTests(unittest.TestCase):
    def test_migration_archives_loadable_content_but_preserves_player_state(self):
        retired = {
            "config/ftbquests/quests/chapters/engineering.snbt": b"old quests",
            "config/ftbquests/quests/reward_tables/old.snbt": b"old rewards",
            "world/datapacks/newhaven_field_guide/data/old-book.json": b"old book",
            "mods/ftb-quests-neoforge-2101.1.27.jar": b"quests jar",
            "mods/ftb-library-neoforge-2101.1.32.jar": b"library jar",
            "mods/ftb-teams-neoforge-2101.1.10.jar": b"teams jar",
            "mods/Patchouli-1.21.1-93-NEOFORGE.jar": b"guide jar",
            "mods/plasmovoice-neoforge-1.21.1-2.1.13.jar": b"voice jar",
        }
        preserved = {
            "world/ftbquests/team.snbt": b"claimed rewards and progress",
            "world/ftbteams/team.snbt": b"membership",
            "world/data/newhaven_quest_firsts.dat": b"history",
            "world/playerdata/player.dat": b"inventory",
            "world/datapacks/operator/pack.mcmeta": b"operator data",
            "config/ftbquests/client.snbt": b"preferences",
            "mods/create.jar": b"unrelated mod",
            "mods/patchouli-addon.jar": b"unrelated addon",
            "mods/ftb-quests-addon.jar": b"unrelated addon",
            "mods/patchouli-addon.jar.disabled": b"unrelated disabled file",
        }
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            for name, data in (retired | preserved).items():
                path = root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(data)
            archive = module.park(root)
            for name, data in retired.items():
                self.assertFalse((root / name).exists())
                self.assertEqual((archive / name).read_bytes(), data)
            for name, data in preserved.items():
                self.assertEqual((root / name).read_bytes(), data)
            self.assertIsNone(module.park(root), "rerun must not disturb the archive")
            # A later handoff must not overwrite earlier archived definitions.
            new = root / "config/ftbquests/quests/chapters/new.snbt"
            new.parent.mkdir(parents=True)
            new.write_bytes(b"later definition")
            self.assertNotEqual(module.park(root), archive)
            self.assertEqual((archive / next(iter(retired))).read_bytes(), b"old quests")

    def test_symlinked_load_or_archive_paths_fail_before_any_move(self):
        for link in ("world", "mods", ".newhaven-parked", "config/ftbquests/quests"):
            with self.subTest(link=link), tempfile.TemporaryDirectory() as temp:
                root = Path(temp) / "data"
                outside = Path(temp) / "outside"
                root.mkdir()
                outside.mkdir()
                target = root / link
                target.parent.mkdir(parents=True, exist_ok=True)
                target.symlink_to(outside, target_is_directory=True)
                with self.assertRaises(ValueError):
                    module.park(root)
                self.assertEqual(list(outside.iterdir()), [])

    def test_clean_install_needs_no_archive(self):
        with tempfile.TemporaryDirectory() as temp:
            self.assertIsNone(module.park(Path(temp)))
            self.assertEqual(list(Path(temp).iterdir()), [])


class ReleaseContentTests(unittest.TestCase):
    def test_both_channels_exclude_quest_and_guide_load_paths(self):
        for name in ("server/compose.yml", "server/beta/compose.yml"):
            active = "\n".join(line for line in (ROOT / name).read_text().splitlines()
                               if not line.lstrip().startswith("#"))
            for token in ("ftb-quests", "ftb-library", "ftb-teams", "patchouli:",
                          "pack/config/ftbquests", "newhaven_field_guide"):
                self.assertNotIn(token, active, name)
        generator = (ROOT / "scripts/gen-client-pack.sh").read_text()
        self.assertNotIn("ftb_urls", generator)
        self.assertIn("rm -f mods/*.pw.toml mods/*.jar", generator)

    def test_core_has_no_quest_integrations_or_book_resources(self):
        core = ROOT / "mods/newhaven-core/src/main"
        metadata = tomllib.loads((core / "resources/META-INF/neoforge.mods.toml").read_text())
        self.assertFalse({"ftbquests", "patchouli"}.intersection(
            dep["modId"] for dep in metadata["dependencies"]["newhaven_core"]
        ))
        self.assertFalse(list((core / "java/com/newhaven/core/quests").glob("*.java")))
        self.assertFalse(list((core / "resources").glob("**/patchouli_books/**/*.json")))
        for source in (core / "java").rglob("*.java"):
            self.assertNotIn("OnboardingStats", source.read_text(), str(source))

    def test_migration_runs_in_stopped_activation_before_start(self):
        for script in ("beta-deploy.sh", "prod-deploy.sh"):
            text = (ROOT / "scripts/deploy" / script).read_text()
            self.assertLess(text.index('nh_handoff_phase "runtime-swap"'),
                            text.index('python3 "$SCRIPT_DIR/park-reference-content.py"'))
            self.assertLess(text.index('python3 "$SCRIPT_DIR/park-reference-content.py"'),
                            text.index("\nnh_start"))
        self.assertIn("scripts/deploy/park-reference-content.py", (
            ROOT / ".github/workflows/deploy-prod.yml").read_text())

    def test_unrelated_rail_balance_remains(self):
        config = tomllib.loads((ROOT / "server/config-overrides/create-server.toml").read_text())
        self.assertEqual(config["trains"]["maxTrackPlacementLength"], 64)
        self.assertEqual(config["trains"]["manualTrainSpeedModifier"], 1.0)
        self.assertFalse(list((ROOT / "pack/datapacks").glob(
            "*/data/create/recipe/sequenced_assembly/track.json")))

    def test_whispers_keep_their_private_command_path(self):
        source = (ROOT / "mods/newhaven-core/src/main/java/com/newhaven/core/mixin"
                  / "ServerChatWhisperColorMixin.java").read_text()
        self.assertIn("MSG_COMMAND_INCOMING", source)
        self.assertIn("MSG_COMMAND_OUTGOING", source)
        self.assertIn('method = "sendChatMessage"', source)


if __name__ == "__main__":
    unittest.main()
