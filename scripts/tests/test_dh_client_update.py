"""Real Packwiz update test; set PACKWIZ_BOOTSTRAP and PACKWIZ_INSTALLER to cached JARs."""

import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[2]
FIX = "mods/irisscalefix-1.3.1.jar"
CONFIG = "config/DistantHorizons.toml"


@unittest.skipUnless(
    os.environ.get("PACKWIZ_BOOTSTRAP") and os.environ.get("PACKWIZ_INSTALLER"),
    "requires cached Packwiz bootstrap/installer JARs (no downloads)",
)
class DhClientUpdateTests(unittest.TestCase):
    def test_existing_profile_reset_local_jar_adoption_and_later_updates(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            pack = root / "pack"
            profile = root / "profile"
            pack.mkdir()
            profile.mkdir()

            def publish(files, version):
                entries = []
                for name, contents in files.items():
                    path = pack / name
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_bytes(contents)
                    digest = hashlib.sha256(contents).hexdigest()
                    entries.append(f'[[files]]\nfile = "{name}"\nhash = "{digest}"\n')
                index = 'hash-format = "sha256"\n' + "\n".join(entries)
                (pack / "index.toml").write_text(index, encoding="utf-8")
                digest = hashlib.sha256(index.encode()).hexdigest()
                (pack / "pack.toml").write_text(
                    f'name = "DH update test"\nversion = "{version}"\n'
                    'pack-format = "packwiz:1.1.0"\n'
                    '[index]\nfile = "index.toml"\nhash-format = "sha256"\n'
                    f'hash = "{digest}"\n[versions]\nminecraft = "1.21.1"\n'
                    'neoforge = "21.1.235"\n', encoding="utf-8",
                )

            def sync():
                result = subprocess.run(
                    [os.environ.get("JAVA", "java"), "-Djava.awt.headless=true", "-jar",
                     str(Path(os.environ["PACKWIZ_BOOTSTRAP"]).resolve()),
                     "--bootstrap-no-update", "--bootstrap-main-jar",
                     str(Path(os.environ["PACKWIZ_INSTALLER"]).resolve()),
                     "-g", "-s", "client", (pack / "pack.toml").as_uri()],
                    cwd=profile, capture_output=True, text=True, timeout=60,
                )
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

            old = b'[client.advanced.debugging]\nrendererMode = "DISABLED"\n'
            publish({CONFIG: old}, "before")
            sync()
            # Model DH rewriting its managed config, plus the owner's local fix.
            (profile / CONFIG).write_bytes(old + b"# personal changes\n")
            (profile / "mods").mkdir()
            shutil.copyfile(ROOT / "mods-vendored" / Path(FIX).name, profile / FIX)
            baseline = (ROOT / "client" / CONFIG).read_bytes()
            fix = (profile / FIX).read_bytes()
            publish({CONFIG: baseline, FIX: fix}, "baseline")
            sync()
            self.assertEqual((profile / CONFIG).read_bytes(), baseline)
            self.assertEqual((profile / FIX).read_bytes(), fix)
            self.assertEqual(list((profile / "mods").glob("*.jar")), [profile / FIX])
            manifest = json.loads((profile / "packwiz.json").read_text())
            self.assertIn(FIX, manifest["cachedFiles"])

            # A later unrelated pack release must not reset player preferences.
            personal = baseline.replace(b"lodChunkRenderDistanceRadius = 128",
                                        b"lodChunkRenderDistanceRadius = 64")
            self.assertNotEqual(personal, baseline)
            (profile / CONFIG).write_bytes(personal)
            publish({CONFIG: baseline, FIX: fix, "unrelated.txt": b"next release"}, "later")
            sync()
            self.assertEqual((profile / CONFIG).read_bytes(), personal)
            self.assertEqual((profile / FIX).read_bytes(), fix)

            # Managed means a future deliberate pack removal cleans up the fix.
            publish({CONFIG: baseline}, "removed")
            sync()
            self.assertFalse((profile / FIX).exists())


if __name__ == "__main__":
    unittest.main()
