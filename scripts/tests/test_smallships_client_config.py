from __future__ import annotations

import importlib.util
import sys
import tempfile
import tomllib
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts" / "sync-smallships-client-config.py"


def load_module(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


sync = load_module("smallships_client_config", SCRIPT)


class SmallShipsClientConfigTests(unittest.TestCase):
    def test_fresh_prod_and_beta_profiles_receive_exact_server_config(self) -> None:
        source = ROOT / "server" / "config-overrides" / "smallships-common.toml"
        expected = source.read_bytes()

        with tempfile.TemporaryDirectory() as temp_dir:
            temp = Path(temp_dir)
            for channel, compose in (
                ("prod", ROOT / "server" / "compose.yml"),
                ("beta", ROOT / "server" / "beta" / "compose.yml"),
            ):
                pack = temp / channel
                destination = sync.sync_config(compose, pack)
                self.assertEqual(destination.read_bytes(), expected)
                self.assertEqual(destination, pack / sync.MANAGED_PATH)
                self.assertFalse(
                    (pack / "config/defaultoptions/extra/config/smallships-common.toml").exists()
                )
                self.assertEqual(sync.resolve_server_config(compose), source.resolve())

        parsed = tomllib.loads(expected.decode("utf-8"))
        modifiers = parsed["Ship"]["General"]["Modifier"]
        self.assertEqual(modifiers["shipGeneralContainerModifier"], 2.0)
        self.assertEqual(modifiers["shipGeneralPaddlingModifier"], 4.0)
        self.assertEqual(modifiers["shipGeneralBiomeModifier"], 4.0)

    def test_rejects_partial_config_before_writing_default(self) -> None:
        with tempfile.TemporaryDirectory() as temp_dir:
            root = Path(temp_dir)
            config = root / "smallships-common.toml"
            config.write_text("schematicVersion = 5\n", encoding="utf-8")
            compose = root / "compose.yml"
            compose.write_text(
                f'    - "./{config.name}:/config/smallships-common.toml:ro"\n',
                encoding="utf-8",
            )
            pack = root / "pack"

            with self.assertRaisesRegex(ValueError, "missing required key"):
                sync.sync_config(compose, pack)
            self.assertFalse((pack / sync.MANAGED_PATH).exists())

    def test_rejects_invalid_config_value_types(self) -> None:
        source = ROOT / "server" / "config-overrides" / "smallships-common.toml"
        invalid = source.read_text(encoding="utf-8").replace(
            "shipGeneralContainerModifier = 2.0",
            'shipGeneralContainerModifier = "2.0"',
        )
        with self.assertRaisesRegex(ValueError, "invalid type.*shipGeneralContainerModifier"):
            sync.validate_config(invalid.encode(), source)

    def test_requires_exactly_one_read_only_channel_mount(self) -> None:
        with tempfile.TemporaryDirectory() as temp_dir:
            compose = Path(temp_dir) / "compose.yml"
            compose.write_text(
                '    - "./smallships-common.toml:/config/smallships-common.toml:rw"\n',
                encoding="utf-8",
            )

            with self.assertRaisesRegex(ValueError, "exactly one read-only"):
                sync.resolve_server_config(compose)

    def test_existing_profile_is_upgraded_without_touching_unrelated_preferences(self) -> None:
        source = ROOT / "server" / "config-overrides" / "smallships-common.toml"
        expected = source.read_text(encoding="utf-8")
        stale = (
            expected.replace(
                "shipGeneralContainerModifier = 2.0",
                "shipGeneralContainerModifier = 10.0",
            )
            .replace("shipGeneralPaddlingModifier = 4.0", "shipGeneralPaddlingModifier = 35.0")
            .replace("shipGeneralBiomeModifier = 4.0", "shipGeneralBiomeModifier = 20.0")
        )

        with tempfile.TemporaryDirectory() as temp_dir:
            pack = Path(temp_dir)
            managed = pack / sync.MANAGED_PATH
            managed.parent.mkdir(parents=True)
            managed.write_text(stale, encoding="utf-8")
            unrelated = managed.parent / "iris.properties"
            unrelated.write_text("enableShaders=false\n", encoding="utf-8")
            self.assertNotEqual(managed.read_text(encoding="utf-8"), expected)

            destination = sync.sync_config(ROOT / "server" / "compose.yml", pack)

            self.assertEqual(destination.read_text(encoding="utf-8"), expected)
            self.assertEqual(unrelated.read_text(encoding="utf-8"), "enableShaders=false\n")


if __name__ == "__main__":
    unittest.main()
