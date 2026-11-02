"""Bootstrap negative-path tests; these are not service-account activation evidence."""
import io
from pathlib import Path
import sys
import tarfile
import tempfile
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]/'pr-agent'))
import bootstrap
import preflight


class BootstrapTests(unittest.TestCase):
    def test_no_service_account_impersonation(self):
        with patch.object(sys, 'argv', ['bootstrap', '--source', 'a'*40, '--output', '/tmp/no-write']), \
             patch.object(bootstrap.pwd, 'getpwuid', return_value=Mock(pw_name='michael')), \
             patch.object(bootstrap, 'reviewed_source') as source:
            with self.assertRaisesRegex(ValueError, 'directly as existing newhaven'):
                bootstrap.main()
            source.assert_not_called()

    def test_unreviewed_revision_never_reaches_build(self):
        for revision in ('main', 'a'*40):
            with patch.object(bootstrap, 'git', return_value='b'*40), \
                 patch.object(bootstrap.subprocess, 'check_output') as archive:
                with self.assertRaises(ValueError):
                    bootstrap.reviewed_source(revision)
                archive.assert_not_called()

    def test_archive_rejects_escape_symlinks(self):
        content = io.BytesIO()
        with tarfile.open(fileobj=content, mode='w') as archive:
            item = tarfile.TarInfo('escape')
            item.type = tarfile.SYMTYPE
            item.linkname = '/home/runner/.codex/auth.json'
            archive.addfile(item)
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(tarfile.FilterError):
                bootstrap.extract_source(content.getvalue(), Path(directory))

    def test_missing_codex_does_not_hide_docker_diagnosis(self):
        calls = []
        def run(command, **kwargs):
            calls.append(command)
            if command[0] == 'codex':
                raise FileNotFoundError()
            return Mock(stdout=b'24.0.0', returncode=0)
        with patch.object(preflight.shutil, 'which', side_effect=lambda tool: None if tool == 'codex' else tool), \
             patch.object(preflight.subprocess, 'run', side_effect=run), \
             patch.dict(preflight.os.environ, {'NH_CODEX_BIN':'codex', 'NH_PR_TEST_IMAGE':''}):
            self.assertEqual(preflight.main(), 1)
        self.assertTrue(any(command[:2] == ['docker', 'info'] for command in calls))


if __name__ == '__main__':
    unittest.main()
