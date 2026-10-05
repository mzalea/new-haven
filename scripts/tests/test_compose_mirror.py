from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location(
    "check_compose_mirror", ROOT / "scripts" / "ci" / "check-compose-mirror.py"
)
assert SPEC and SPEC.loader
ccm = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(ccm)

BETA_TEXT = (ROOT / "server" / "beta" / "compose.yml").read_text(encoding="utf-8")


def _beta_variant(tmpdir: str, old: str, new: str) -> Path:
    assert old in BETA_TEXT, f"fixture mutation target {old!r} not found in beta compose"
    path = Path(tmpdir) / "beta.yml"
    path.write_text(BETA_TEXT.replace(old, new), encoding="utf-8")
    return path


class ComposeMirrorTests(unittest.TestCase):
    def test_repo_composes_mirror_clean(self) -> None:
        self.assertEqual(ccm.mirror_problems(), [])

    def test_repo_mounts_match_manifest(self) -> None:
        self.assertEqual(ccm.mount_problems(), [])

    def test_env_value_drift_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            mut = _beta_variant(tmp, 'SPAWN_PROTECTION: "16"', 'SPAWN_PROTECTION: "0"')
            self.assertTrue(ccm.mirror_problems(beta_path=mut))

    def test_dropped_mount_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            mut = _beta_variant(
                tmp, '      - "../config-overrides/vinery.toml:/config/vinery.toml:ro"\n', ""
            )
            self.assertTrue(ccm.mirror_problems(beta_path=mut))

    def test_undocumented_extra_line_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            mut = _beta_variant(
                tmp,
                "/datapacks-src/zz_newhaven_crop_yield",
                "/datapacks-src/zz_newhaven_crop_yield\n        /datapacks-src/zz_rogue_pack",
            )
            self.assertTrue(ccm.mirror_problems(beta_path=mut))

    def test_env_local_memory_delta_is_allowed(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            mut = _beta_variant(tmp, 'MEMORY: "8G"', 'MEMORY: "6G"')
            self.assertEqual(ccm.mirror_problems(beta_path=mut), [])

    def test_manifest_jar_mismatch_fails_mounts(self) -> None:
        manifest = (ROOT / "mods" / "manifest.toml").read_text(encoding="utf-8")
        with tempfile.TemporaryDirectory() as tmp:
            mut = Path(tmp) / "manifest.toml"
            mut.write_text(
                manifest.replace('jar = "tempo-0.1.0.jar"', 'jar = "tempo-0.2.0.jar"'),
                encoding="utf-8",
            )
            problems = ccm.mount_problems(manifest_path=mut)
            self.assertTrue(any("tempo" in p for p in problems))

    def test_unmanifested_mod_mount_fails(self) -> None:
        # A jar with no manifest entry must fail the mount check.
        with tempfile.TemporaryDirectory() as tmp:
            mut = _beta_variant(
                tmp,
                '      - ../../mods/newhaven-followers/build/libs/newhaven-followers-0.1.0.jar:/data/mods/newhaven-followers.jar:ro',
                '      - ../../mods/newhaven-followers/build/libs/newhaven-followers-0.1.0.jar:/data/mods/newhaven-followers.jar:ro\n'
                '      - ../../mods/retired-mod/build/libs/retired-mod-0.1.0.jar:/data/mods/retired-mod.jar:ro',
            )
            problems = ccm.mount_problems(beta_path=mut)
            self.assertTrue(any("retired-mod" in p for p in problems))


if __name__ == "__main__":
    unittest.main()
