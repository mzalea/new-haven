"""Canary history imports preserve real ancestors without copying account/config state."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]/'pr-agent'))
import bootstrap


class CanaryHistoryTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.control = self.root/'control'
        self.control.mkdir()
        self.command(self.control, 'init', '--quiet', '--template=')
        (self.control/'tracked').write_text('historical bytes')
        self.parent = self.commit()
        (self.control/'tracked').write_text('current bytes')
        self.head = self.commit()
        self.workspace = self.root/'canary'
        self.workspace.mkdir()
        (self.workspace/'tracked').write_text('current bytes')

    def command(self, root, *args):
        return subprocess.check_output(['git', '-C', str(root), *args], text=True, stderr=subprocess.DEVNULL).strip()

    def commit(self):
        self.command(self.control, 'add', '.')
        self.command(self.control, '-c', 'user.name=Test', '-c', 'user.email=test@localhost',
                     'commit', '--quiet', '-m', 'history')
        return self.command(self.control, 'rev-parse', 'HEAD')

    def test_import_keeps_exact_head_and_parents_without_config_hooks_or_alternates(self):
        self.command(self.control, 'config', 'http.extraHeader', 'not-a-real-credential')
        self.command(self.control, 'config', 'credential.helper', 'unsafe-helper-must-not-copy')
        hooks = self.control/'.git/hooks'
        hooks.mkdir()
        (hooks/'post-checkout').write_text('must not copy')
        with patch.object(bootstrap, 'CONTROL', self.control):
            evidence = bootstrap.import_history(self.head, self.workspace)
        self.assertEqual(self.command(self.workspace, 'rev-parse', 'HEAD'), self.head)
        self.assertEqual(self.command(self.workspace, 'rev-parse', 'HEAD^'), self.parent)
        self.assertEqual(self.command(self.workspace, 'show', self.parent+':tracked'), 'historical bytes')
        self.assertEqual((self.workspace/'tracked').read_text(), 'current bytes')
        config = (self.workspace/'.git/config').read_text()
        for forbidden in ('extraHeader', 'credential', 'unsafe-helper', 'not-a-real-credential', 'remote'):
            self.assertNotIn(forbidden, config)
        self.assertFalse((self.workspace/'.git/hooks').exists())
        self.assertFalse((self.workspace/'.git/objects/info/alternates').exists())
        self.assertFalse((self.workspace/'.git/FETCH_HEAD').exists())
        self.assertEqual(evidence['history_head_sha'], self.head)
        self.assertGreater(evidence['history_bundle_bytes'], 0)
        self.assertLess(evidence['history_bundle_bytes'], bootstrap.MAX_HISTORY_BUNDLE)
        self.assertEqual(len(evidence['history_bundle_sha256']), 64)
        self.assertFalse(list(self.root.glob('nh-history-*')))

    def test_wrong_head_or_excess_history_fails_before_destination_creation(self):
        with patch.object(bootstrap, 'CONTROL', self.control):
            with self.assertRaisesRegex(ValueError, 'exact trusted source HEAD'):
                bootstrap.import_history(self.parent, self.workspace)
            with patch.object(bootstrap, 'MAX_HISTORY_BUNDLE', 1):
                with self.assertRaisesRegex(ValueError, '64MiB'):
                    bootstrap.import_history(self.head, self.workspace)
        self.assertFalse((self.workspace/'.git').exists())

    def test_shallow_history_cannot_silently_omit_regressions(self):
        shallow = self.root/'shallow'
        subprocess.run(['git', 'clone', '--quiet', '--depth=1', self.control.as_uri(), str(shallow)], check=True)
        with patch.object(bootstrap, 'CONTROL', shallow):
            with self.assertRaisesRegex(ValueError, 'Complete trusted history'):
                bootstrap.import_history(self.head, self.workspace)
        self.assertFalse((self.workspace/'.git').exists())


if __name__ == '__main__':
    unittest.main()
