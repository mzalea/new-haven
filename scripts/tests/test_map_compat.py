"""Regression: an optional dependency still constrains an installed OPAC jar."""
import importlib.util
import io
from pathlib import Path
import re
import subprocess
import tempfile
import unittest
from unittest.mock import patch

SPEC = importlib.util.spec_from_file_location(
    "map_compat", Path(__file__).resolve().parents[1] / "verify-map-compat.py")
compat = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(compat)


class MapCompatTests(unittest.TestCase):
    def test_generated_pin_drift_and_jar_hash_fail_before_publication(self):
        root = Path(__file__).resolve().parents[2]
        compose = root / "server/beta/compose.yml"
        pin = re.search(r"^        open-parties-and-claims:(\w+)$", compose.read_text(), re.M)[1]
        with tempfile.TemporaryDirectory() as directory:
            pack = Path(directory)
            (pack / "mods").mkdir()
            manifest = pack / "mods/open-parties-and-claims.pw.toml"
            manifest.write_text('[update.modrinth]\nversion="stalePin"\n')
            with patch.object(compat.urllib.request, "urlopen") as fetch:
                with self.assertRaisesRegex(ValueError, "differs from compose"):
                    compat.verify(compose, pack)
                fetch.assert_not_called()
            manifest.write_text(f'[update.modrinth]\nversion="{pin}"\n'
                                '[download]\nurl="https://example.test/opac.jar"\n'
                                'hash-format="sha512"\nhash="wrong"\n')
            with patch.object(compat.urllib.request, "urlopen", return_value=io.BytesIO(b"jar")):
                with self.assertRaisesRegex(ValueError, "jar hash mismatch"):
                    compat.verify(compose, pack)

    def test_compiled_opac_api_matches_both_channel_pins(self):
        root = Path(__file__).resolve().parents[2]
        gradle = (root / "mods/newhaven-core/build.gradle").read_text()
        for channel in ("server/compose.yml", "server/beta/compose.yml"):
            pin = re.search(r"^        open-parties-and-claims:(\w+)$", (root / channel).read_text(), re.M)[1]
            self.assertIn(f"compileOnly 'maven.modrinth:open-parties-and-claims:{pin}'", gradle)
            self.assertIn(f"runtimeOnly 'maven.modrinth:open-parties-and-claims:{pin}'", gradle)

    def test_installed_optional_dependency_rejects_reported_pair(self):
        metadata = [{"mods": [{"modId": "xaerominimap", "version": "26.5.0"}],
                     "dependencies": {"xaerominimap": [{
                         "modId": "openpartiesandclaims", "type": "optional",
                         "versionRange": "[0.31.6,)"}]}}]
        with self.assertRaisesRegex(ValueError, "got 0.29.3"):
            compat.verify_dependencies(metadata, {"openpartiesandclaims": "0.29.3"})
        compat.verify_dependencies(metadata, {"openpartiesandclaims": "0.31.6"})

    def test_loader_and_cross_map_ranges(self):
        for version, spec, expected in (
            ("21.1.235", "[21.0.110-beta,21.2.0)", True),
            ("21.2.0", "[21.0.110-beta,21.2.0)", False),
            ("1.21.1", "[1.21, 1.21.1]", True),
            ("1.21.1", "1.21.1", True),
            ("1.44.2", "[1.44.0,)", True),
            ("26.5.0", "[26.4.0,)", True),
            ("0.29.3", "[0.31.6,)", False),
        ):
            with self.subTest(version=version, spec=spec):
                self.assertEqual(compat.accepts(version, spec), expected)

    def test_generator_cannot_override_server_map_pin(self):
        # Exercise the real CLIENT_ONLY array, including bash comments, rather
        # than maintaining another list of client-only mods in this test.
        root = Path(__file__).resolve().parents[2]
        script = (root / "scripts/gen-client-pack.sh").read_text()
        array = re.search(r"^CLIENT_ONLY=\(.*?^\)", script, re.M | re.S)[0]
        entries = subprocess.check_output(
            ["bash", "-c", array + '\nprintf "%s\\n" "${CLIENT_ONLY[@]}"'], text=True).splitlines()
        for channel in ("server/compose.yml", "server/beta/compose.yml"):
            pins = set(re.findall(r"^        ([a-z0-9-]+):", (root / channel).read_text(), re.M))
            self.assertFalse(pins & {entry.split("=")[0] for entry in entries})


if __name__ == "__main__":
    unittest.main()
