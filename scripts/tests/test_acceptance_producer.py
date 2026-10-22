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
            current = dict(source_sha='a'*40, production_source_sha='b'*40)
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
                with self.assertRaises(ValueError): p.offline_catalog(source, current, 'image-fixture', output)
            else:
                p.offline_catalog(source, current, 'image-fixture', output)
            command.assert_called_once_with('image-fixture', source, 'repository', {'example': {'jar': 'example.jar'}},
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
        with patch.object(p.m, 'registry', return_value={'missing-driver': {}}):
            with self.assertRaisesRegex(ValueError, 'driver missing'):
                p.execute_contracts(None, None, None)

    def test_workflow_no_arbitrary_commands_or_issues_permission(self):
        import yaml
        workflow = yaml.safe_load((ROOT/p.m.WORKFLOW).read_text())
        self.assertEqual(workflow['permissions'], {'contents': 'read', 'actions': 'read'})
        self.assertFalse(workflow['jobs']['evidence']['steps'][0]['with']['persist-credentials'])
        self.assertNotIn('issues', workflow['permissions'])
        self.assertEqual(workflow['concurrency']['group'], 'build-refs/heads/main')


if __name__ == '__main__': unittest.main()
