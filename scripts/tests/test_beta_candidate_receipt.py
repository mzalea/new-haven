"""A new beta runtime is verified before its previous receipt is advanced."""
import hashlib
import json
from pathlib import Path
import shutil
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'scripts/release'))
import deliver
import runtime
from plan import configured


class BetaCandidateReceiptTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.source = Path(self.temporary.name) / 'source'
        self.beta = Path(self.temporary.name) / 'beta'
        self.image = 'sha256:' + 'a' * 64
        files = {
            'mods/manifest.toml': '[mods.demo]\njar="demo.jar"\ndeploy_beta=true\n',
            'mods/demo/build/libs/demo.jar': 'verified jar',
            'mods-vendored/library.jar': 'library',
            'pack/worldgen/terrain.zip': 'terrain',
            'pack/datapacks/demo/pack.mcmeta': '{"pack":{"pack_format":48}}',
            'pack/datapacks/demo/data/demo/recipe/meal.json': '{"type":"old"}',
            'server/config-overrides/demo.toml': 'limit=1\n',
            'server/beta/compose.yml': f'  image: example@{self.image}\nvolumes: ["/datapacks-src/demo"]\n',
            'server/server-icon.png': 'icon',
        }
        for name, content in files.items():
            for root in (self.source, self.beta):
                path = root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(content)
        self.live = self.beta / 'server/beta/data/world/datapacks/demo'
        shutil.copytree(self.beta / 'pack/datapacks/demo', self.live)
        self.docker = patch.object(runtime.subprocess, 'check_output', return_value=self.image + '\n')
        self.docker.start()
        self.addCleanup(self.docker.stop)
        self.previous = runtime.receipt(self.source, self.beta, self.manifest(), 'beta')
        self.receipt_path = self.beta / '.newhaven-runtime.json'
        self.receipt_path.write_text(json.dumps(self.previous))
        self.old_receipt = self.receipt_path.read_bytes()
        # Simulate a successful installation that has not yet passed its join proof.
        for root in (self.source, self.beta):
            (root / 'server/config-overrides/demo.toml').write_text('limit=2\n')
        self.candidate = self.manifest()
        self.environment = {'NH_BETA_ROOT': str(self.beta)}

    def manifest(self):
        files = {str(path.relative_to(self.source)): hashlib.sha256(path.read_bytes()).hexdigest()
                 for path in self.source.rglob('*') if path.is_file()}
        return dict(files=files, source_sha='b'*40, run_id='42')

    def test_pack_names_exclude_compose_mount_options_quotes_and_comments(self):
        (self.source / 'server/beta/compose.yml').write_text(
            '# Example /datapacks-src/not-a-pack\n'
            'volumes:\n  - "./pack/demo:/datapacks-src/demo:ro"\n')
        self.assertEqual(configured(self.source, channel='beta'), {'demo'})

    def test_post_handoff_checks_new_candidate_without_advancing_old_receipt(self):
        with patch.object(deliver, 'wait_beta_health') as health:
            deliver.beta_health(self.candidate, self.environment, candidate_source=self.source)
            health.assert_called_once()
        self.assertEqual(self.receipt_path.read_bytes(), self.old_receipt)

    def test_promotion_still_rejects_drift_against_existing_beta_receipt(self):
        with patch.object(deliver, 'wait_beta_health') as health:
            with self.assertRaisesRegex(ValueError, 'runtime drifted'):
                deliver.beta_health(self.candidate, self.environment)
            health.assert_not_called()

    def test_exact_already_installed_candidate_can_retry_without_receipt_write(self):
        deliver.observe_beta_baseline(self.source, self.beta, self.candidate, self.previous)
        self.assertEqual(self.receipt_path.read_bytes(), self.old_receipt)

    def test_candidate_retry_rejects_missing_changed_and_extra_managed_files(self):
        path = self.beta / 'server/config-overrides/demo.toml'
        for content in (None, 'unexpected operator edit'):
            with self.subTest(content=content):
                if content is None:
                    path.unlink()
                else:
                    path.write_text(content)
                with self.assertRaisesRegex(ValueError, 'not installed exactly'):
                    deliver.observe_beta_baseline(self.source, self.beta, self.candidate, self.previous)
                path.write_text('limit=2\n')
        (self.beta / 'server/config-overrides/extra.toml').write_text('unreviewed=true')
        with self.assertRaisesRegex(ValueError, 'not installed exactly'):
            deliver.observe_beta_baseline(self.source, self.beta, self.candidate, self.previous)

    def test_candidate_retry_rejects_missing_and_extra_live_datapack_files(self):
        recipe = self.live / 'data/demo/recipe/meal.json'
        recipe.unlink()
        with self.assertRaisesRegex(ValueError, 'Live datapack differs'):
            deliver.observe_beta_baseline(self.source, self.beta, self.candidate, self.previous)
        shutil.copyfile(self.source / 'pack/datapacks/demo/data/demo/recipe/meal.json', recipe)
        (self.live / 'extra.json').write_text('{}')
        with self.assertRaisesRegex(ValueError, 'Live datapack differs'):
            deliver.observe_beta_baseline(self.source, self.beta, self.candidate, self.previous)

    def test_quarantine_still_blocks_post_handoff_candidate_verification(self):
        (self.beta / 'server/beta/data/.newhaven-handoff-failure.json').write_text('{}')
        with patch.object(deliver, 'wait_beta_health') as health:
            with self.assertRaisesRegex(ValueError, 'quarantined'):
                deliver.beta_health(self.candidate, self.environment, candidate_source=self.source)
            health.assert_not_called()


if __name__ == '__main__':
    unittest.main()
