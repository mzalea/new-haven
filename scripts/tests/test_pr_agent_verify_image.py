"""Offline image approval transactions; mocks do not establish real cache validity."""
from contextlib import ExitStack
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]/'pr-agent'))
import bootstrap

IMAGE = 'sha256:'+'c'*64
SOURCE = 'a'*40
BUILD = 'b'*40


class VerifyImageTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.workspace = self.root/'source'
        self.workspace.mkdir()
        self.output = self.root/'image.json'
        self.output.write_text('stale approval must disappear')
        self.stack = ExitStack()
        self.addCleanup(self.stack.close)
        self.addCleanup(self.temp.cleanup)
        # Numeric container UIDs need no passwd entry; this unit fixture owns its metadata identity.
        self.stack.enter_context(patch.object(bootstrap.pwd, 'getpwuid', return_value=Mock(pw_name='fixture-owner')))
        self.stack.enter_context(patch.object(bootstrap, 'immutable_image'))
        self.stack.enter_context(patch.object(bootstrap, 'import_history', return_value={'history_head_sha':SOURCE}))
        self.stack.enter_context(patch.object(bootstrap, 'collect_metadata', return_value='e'*64))
        self.stack.enter_context(patch.object(bootstrap, 'catalog', return_value={
            'repository':{'seconds':30}, 'pack-version':{'seconds':30}}))
        self.command = self.stack.enter_context(patch.object(bootstrap, 'docker_command', return_value=['offline-test']))
        self.mode = 'pass'
        self.cleanups = []
        self.tests = 0
        self.stack.enter_context(patch.object(bootstrap.subprocess, 'run', side_effect=self.run_command))

    def run_command(self, command, **kwargs):
        if command[0] == 'offline-test':
            self.tests += 1
            kwargs['stdout'].write(b'x'*2000+b'failure diagnostic end')
            if self.mode == 'timeout':
                raise subprocess.TimeoutExpired(command, 30)
            return Mock(returncode=1 if self.mode == 'test-fail' else 0)
        if command[:2] == ['docker', 'inspect']:
            if self.mode == 'inspect-fail':
                raise subprocess.CalledProcessError(1, command)
            return Mock(stdout=b'true' if self.mode == 'oom' else b'false')
        if command[:2] == ['docker', 'rm']:
            self.cleanups.append(command[-1])
            self.assertFalse(self.output.exists(), 'approval must not precede cleanup')
            if self.mode == 'cleanup-fail' and self.tests == 2:
                raise subprocess.CalledProcessError(1, command)
            return Mock(returncode=0)
        self.fail('Unexpected command: '+str(command))

    def verify(self):
        return bootstrap.offline_catalog(IMAGE, SOURCE, b'trusted source archive', self.workspace,
            self.output, operation='verify-image', image_build_source=BUILD)

    def test_complete_catalog_and_cleanup_precede_approval_and_keep_provenance(self):
        self.assertEqual(self.verify(), IMAGE)
        record = json.loads(self.output.read_text())
        self.assertTrue(record['complete'])
        self.assertEqual(record['owner'], 'fixture-owner')
        self.assertEqual([x['id'] for x in record['offline_results']], ['repository', 'pack-version'])
        self.assertEqual(len(self.cleanups), 2)
        self.assertEqual(record['source_sha'], SOURCE)
        self.assertEqual(record['control_sha'], SOURCE)
        self.assertEqual(record['image_build_source_sha'], BUILD)
        self.assertEqual(record['image_build_source_basis'], 'operator-declared-unverified')
        self.assertEqual(record['canary_base'], record['canary_head'])
        self.assertFalse(record['activation_enabled'])
        for call in self.command.call_args_list:
            self.assertEqual(call.kwargs, {'base':SOURCE, 'head':SOURCE})

    def test_failure_timeout_oom_inspection_or_final_cleanup_never_approves(self):
        for mode in ('test-fail', 'timeout', 'oom', 'inspect-fail', 'cleanup-fail'):
            with self.subTest(mode=mode):
                self.mode = mode
                self.tests = 0
                self.cleanups.clear()
                self.output.write_text('old approval')
                with self.assertRaisesRegex(ValueError, 'remains unapproved'):
                    self.verify()
                self.assertFalse(self.output.exists())
                record = json.loads((self.root/'image-canary.json').read_text())
                self.assertFalse(record['complete'])
                result = record['offline_results'][-1]
                self.assertTrue(result['tail'].endswith('failure diagnostic end'))
                self.assertLessEqual(len(result['tail']), 1200)
                self.assertTrue(self.cleanups)
                if mode == 'cleanup-fail':
                    self.assertFalse(result['cleanup_passed'])
                    self.assertEqual(self.tests, 2)


class VerifyImageInputTests(unittest.TestCase):
    def test_manual_verify_uses_explicit_candidate_and_does_not_touch_auth(self):
        with tempfile.TemporaryDirectory() as temp, ExitStack() as stack:
            stack.enter_context(patch.object(sys, 'argv', ['bootstrap', '--operation', 'verify-image',
                '--source', SOURCE, '--candidate-image', IMAGE, '--output', temp]))
            stack.enter_context(patch.object(bootstrap.pwd, 'getpwuid', return_value=Mock(pw_name='newhaven')))
            stack.enter_context(patch.object(bootstrap.os, 'getuid', return_value=1000))
            stack.enter_context(patch.object(bootstrap, 'reviewed_source'))
            prepare = stack.enter_context(patch.object(bootstrap, 'prepare_image', return_value=IMAGE))
            run = stack.enter_context(patch.object(bootstrap.subprocess, 'run'))
            stack.enter_context(patch.dict(bootstrap.os.environ, {'NH_PR_TEST_IMAGE':'other-image'}))
            self.assertEqual(bootstrap.main(), 0)
            self.assertEqual(prepare.call_args.kwargs['candidate'], IMAGE)
            run.assert_not_called()

    def test_no_tag_empty_missing_or_mismatched_image_is_accepted(self):
        for image in ('', 'debian:latest', 'sha256:short'):
            with patch.object(bootstrap.subprocess, 'check_output') as inspect:
                with self.assertRaises(ValueError):
                    bootstrap.immutable_image(image)
                inspect.assert_not_called()
        with patch.object(bootstrap.subprocess, 'check_output', return_value='sha256:'+'d'*64):
            with self.assertRaisesRegex(ValueError, 'does not match'):
                bootstrap.immutable_image(IMAGE)
        with patch.object(bootstrap.subprocess, 'check_output', side_effect=subprocess.CalledProcessError(1, ['docker'])):
            with self.assertRaises(subprocess.CalledProcessError):
                bootstrap.immutable_image(IMAGE)

    def test_verify_reuses_explicit_image_without_build_or_published_selection(self):
        with tempfile.TemporaryDirectory() as temp, ExitStack() as stack:
            output = Path(temp)/'image.json'
            stack.enter_context(patch.object(bootstrap, 'immutable_image'))
            source = stack.enter_context(patch.object(bootstrap, 'reviewed_source', return_value=b'archive'))
            stack.enter_context(patch.object(bootstrap, 'extract_source'))
            gate = stack.enter_context(patch.object(bootstrap, 'offline_catalog', return_value=IMAGE))
            run = stack.enter_context(patch.object(bootstrap.subprocess, 'run'))
            stack.enter_context(patch.dict(bootstrap.os.environ, {'NH_PR_TEST_IMAGE':'sha256:'+'f'*64}))
            self.assertEqual(bootstrap.prepare_image(SOURCE, output, candidate=IMAGE, image_build_source=BUILD), IMAGE)
            run.assert_not_called()
            source.assert_called_once_with(SOURCE)
            self.assertEqual(gate.call_args.args[:3], (IMAGE, SOURCE, b'archive'))
            self.assertEqual(gate.call_args.kwargs['operation'], 'verify-image')


if __name__ == '__main__':
    unittest.main()
