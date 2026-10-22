"""Trusted producer boundary regressions; local mocks never claim actual qualification."""
from contextlib import ExitStack
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/release'))
sys.path.insert(0, str(ROOT/'scripts/pr-agent'))
import produce_acceptance as p
import bootstrap
import executor
import core


class ProducerTests(unittest.TestCase):
    def run_catalog(self, *, exit_code=0, inspection=b'false', cleanup_error=False):
        with tempfile.TemporaryDirectory() as temp, ExitStack() as stack:
            root = Path(temp); source = root/'source'; (source/'mods').mkdir(parents=True)
            (source/'mods/manifest.toml').write_text('[mods.example]\njar="example.jar"\n')
            output = root/'output'; output.mkdir()
            current = dict(test_image=p.m.QUALIFIED_TEST_IMAGE, source_sha='a'*40, production_source_sha='b'*40)
            stack.enter_context(patch.object(bootstrap, 'immutable_image'))
            history = stack.enter_context(patch.object(bootstrap, 'import_history'))
            stack.enter_context(patch.object(executor, 'collect_metadata'))
            command = stack.enter_context(patch.object(executor, 'docker_command', return_value=['docker', 'run']))
            stack.enter_context(patch.object(core, 'catalog', return_value={'repository': dict(seconds=10)}))
            stack.enter_context(patch.object(subprocess, 'check_output', return_value=inspection))
            calls = []
            def execute(argv, **kwargs):
                calls.append(argv)
                if argv[:2] == ['docker', 'rm']:
                    if cleanup_error: raise subprocess.CalledProcessError(1, argv)
                    return subprocess.CompletedProcess(argv, 0)
                return subprocess.CompletedProcess(argv, exit_code)
            stack.enter_context(patch.object(subprocess, 'run', side_effect=execute))
            if exit_code or inspection != b'false' or cleanup_error:
                with self.assertRaises(ValueError): p.offline_catalog(source, current, p.m.QUALIFIED_TEST_IMAGE, output)
            else:
                p.offline_catalog(source, current, p.m.QUALIFIED_TEST_IMAGE, output)
            command.assert_called_once_with(p.m.QUALIFIED_TEST_IMAGE, source, 'repository', {'example': {'jar': 'example.jar'}},
                                           command.call_args.args[4], base='b'*40, head='a'*40)
            history.assert_called_once_with('a'*40, source)
            self.assertEqual(calls[-1][:3], ['docker', 'rm', '--force'])
            return json.loads((output/'catalog.json').read_text())['results'][0]

    def test_actual_production_base_passed_and_cleanup_verified(self):
        row = self.run_catalog()
        self.assertEqual(row['exit'], 0); self.assertTrue(row['cleanup'])

    def test_failed_catalog_oom_and_failed_cleanup_cannot_emit_success(self):
        for kwargs in [dict(exit_code=1), dict(inspection=b'true'), dict(cleanup_error=True)]:
            with self.subTest(kwargs=kwargs): self.run_catalog(**kwargs)

    def test_registered_contract_without_real_driver_fails_closed(self):
        with patch.object(p.m, 'registry', return_value={'missing-driver': {}}), \
             patch.object(p.m, 'CONTRACTS', {'fixture': {'executions': {'missing-driver': {}}}}):
            with self.assertRaisesRegex(ValueError, 'driver missing'):
                p.execute_contracts(None, {'cases':[dict(id='fixture')]}, None)

    def test_mutated_unchanged_harness_cannot_produce_execution_row(self):
        import hashlib
        with tempfile.TemporaryDirectory() as temp:
            source = Path(temp); (source/'scripts').mkdir()
            harness = source/'scripts/unchanged-harness.py'
            harness.write_text('reviewed implementation')
            spec = dict(inputs={'scripts/unchanged-harness.py': hashlib.sha256(harness.read_bytes()).hexdigest()})
            calls = []
            with patch.object(p.m, 'registry', return_value={'journey': spec}), \
                 patch.object(p.m, 'CONTRACTS', {'fixture': {'executions': {'journey': spec}}}), \
                 patch.dict(p.DRIVERS, {'journey': lambda *args: calls.append(args) or {'id': 'journey'}}):
                self.assertEqual(len(p.execute_contracts(source, {'cases':[dict(id='fixture')]}, None)), 1)
                calls.clear(); harness.write_text('mutated implementation outside pending case paths')
                with self.assertRaisesRegex(ValueError, 'input bytes differ'):
                    p.execute_contracts(source, {'cases':[dict(id='fixture')]}, None)
                self.assertEqual(calls, [])

    def test_missing_symlink_unsafe_and_private_inputs_rejected_before_driver(self):
        import hashlib
        with tempfile.TemporaryDirectory() as temp:
            source = Path(temp); payload = source/'payload'; payload.write_text('input')
            sha = hashlib.sha256(payload.read_bytes()).hexdigest()
            (source/'link').symlink_to(payload)
            (source/'.env').write_text('input')
            for inputs in [{'missing': sha}, {'link': sha}, {'../payload': sha}, {'.env': sha}, {'payload': None}]:
                with self.subTest(inputs=inputs), self.assertRaises(ValueError):
                    p.verify_inputs(source, inputs)

    def test_producer_revokes_old_qualification_before_snapshot_failure(self):
        from contextlib import contextmanager
        import os
        import time
        with tempfile.TemporaryDirectory() as temp:
            beta = Path(temp)
            pin = dict(candidate_id='candidate', session_run='456', nonce='fixture', expires_at=time.time()+1000)
            session = dict(kind='session', pin=pin, candidate=dict(id='candidate', source_sha='a'*40))
            (beta/p.a.LEASE_FILE).write_text(json.dumps(dict(pin, latest_machine=dict(run_id='111', generation=1, state='passed'))))
            @contextmanager
            def failed_snapshot(*args):
                live = json.loads((beta/p.a.LEASE_FILE).read_text())
                self.assertEqual(live['latest_machine']['state'], 'pending')
                raise ValueError('snapshot health failure')
                yield
            session['candidate']['main_run'] = '100'
            env = dict(GITHUB_EVENT_NAME='workflow_dispatch', GITHUB_REF='refs/heads/main', GITHUB_RUN_ID='123',
                       GITHUB_RUN_ATTEMPT='1', GITHUB_SHA='a'*40, GITHUB_ACTOR_ID='1', GITHUB_ACTOR='FixtureOperator')
            with patch.dict(os.environ, env), patch.object(sys, 'argv', ['produce', '--session', '456', '--output', str(beta/'out')]), \
                 patch.object(p.a, 'trusted_run', return_value=dict(id=123, head_sha='a'*40, run_attempt=1)), \
                 patch.object(p.a, 'actor_for', return_value=dict(id=1, login='FixtureOperator')), \
                 patch.object(p.a, 'load_record', return_value=session), patch.object(p.a, 'beta_root', return_value=beta), \
                 patch.object(p.a, 'snapshot', side_effect=failed_snapshot):
                with self.assertRaisesRegex(ValueError, 'snapshot health failure'): p.main()
            live = json.loads((beta/p.a.LEASE_FILE).read_text())
            self.assertEqual(live['latest_machine'], dict(run_id='123', generation=2, state='failed'))
            self.assertFalse((beta/'out'/p.m.FILENAME).exists())

    def test_workflow_no_arbitrary_commands_or_issues_permission(self):
        import yaml
        workflow = yaml.safe_load((ROOT/p.m.WORKFLOW).read_text())
        self.assertEqual(workflow['permissions'], {'contents': 'read', 'actions': 'read'})
        self.assertFalse(workflow['jobs']['evidence']['steps'][0]['with']['persist-credentials'])
        self.assertNotIn('issues', workflow['permissions'])
        self.assertEqual(workflow['concurrency']['group'], 'build-refs/heads/main')


    def test_changed_image_rejected_before_any_container_or_history_operation(self):
        with patch.object(bootstrap,'immutable_image') as inspect:
            with self.assertRaises(ValueError):
                p.offline_catalog(Path('/unused'),dict(test_image='sha256:'+'f'*64),'sha256:'+'f'*64,Path('/unused'))
            inspect.assert_not_called()


if __name__ == '__main__': unittest.main()
