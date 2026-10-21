"""Real-Git policy regressions; no candidate code, Docker or network execution."""
import contextlib
import io
import importlib.util
import inspect
import shutil
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/pr-agent'))
import core
import executor
import pack_version


class PackVersionTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.git('init', '--quiet')
        for path, content in {
            'mods/manifest.toml':'[mods.example]\nclient = true\n',
            'mods/example/src/main/Example.java':'original\n',
            'pack/version.toml':'version = "1.0.0"\n',
            'server/compose.yml':'services: {}\n',
            'server/beta/compose.yml':'services: {}\n',
            # Any accidental candidate import/execution must fail the regression.
            'scripts/ci/check-pack-version.py':'raise RuntimeError("candidate policy executed")\n',
            'scripts/ci/mod-manifest.py':'raise RuntimeError("candidate helper executed")\n',
            'docs/note.md':'old\n',
        }.items():
            self.write(path, content)
        self.base = self.commit()
        self.trusted_manifest = self.root/'trusted-manifest'
        self.trusted_manifest.write_text('[mods.example]\nclient = true\n')

    def tearDown(self):
        self.temp.cleanup()

    def git(self, *args):
        return subprocess.check_output(['git', '-C', str(self.root), *args], text=True, stderr=subprocess.DEVNULL).strip()

    def write(self, path, content):
        target = self.root/path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content)

    def commit(self):
        self.git('add', '--all')
        self.git('-c', 'user.name=Test', '-c', 'user.email=test@localhost', 'commit', '--quiet', '-m', 'fixture')
        return self.git('rev-parse', 'HEAD')

    def check(self, head, base=None):
        with contextlib.redirect_stdout(io.StringIO()):
            return pack_version.check(base or self.base, head, self.root,
                ROOT/'scripts/ci/check-pack-version.py', self.trusted_manifest)

    def test_changed_client_mod_requires_bump_even_if_candidate_disables_policy(self):
        self.write('mods/example/src/main/Example.java', 'changed\n')
        self.assertEqual(self.check(self.commit()), 1)

    def test_touched_version_with_unchanged_string_fails(self):
        self.write('mods/example/src/main/Example.java', 'changed\n')
        self.write('pack/version.toml', '# touched\nversion = "1.0.0"\n')
        self.assertEqual(self.check(self.commit()), 1)

    def test_actual_version_bump_passes_and_uses_committed_not_workspace_bytes(self):
        self.write('mods/example/src/main/Example.java', 'changed\n')
        self.write('pack/version.toml', 'version = "1.0.1"\n')
        head = self.commit()
        self.write('pack/version.toml', 'version = "1.0.0"\n')
        self.assertEqual(self.check(head), 0)

    def test_docs_only_passes_without_bump(self):
        self.write('docs/note.md', 'updated\n')
        self.assertEqual(self.check(self.commit()), 0)

    def test_synthetic_bootstrap_base_equals_head_passes(self):
        self.assertEqual(self.check(self.base, self.base), 0)

    def test_rejects_wrong_head_and_non_sha_base(self):
        self.write('docs/note.md', 'updated\n')
        self.commit()
        with self.assertRaisesRegex(ValueError, 'HEAD differs'):
            self.check(self.base)
        with self.assertRaisesRegex(ValueError, 'Exact validated'):
            self.check(self.base, 'main')

    def test_removing_client_flag_cannot_erase_base_requirement(self):
        self.write('mods/example/src/main/Example.java', 'changed\n')
        self.write('mods/manifest.toml', '[mods.example]\nclient = false\n')
        self.assertEqual(self.check(self.commit()), 1)

    def test_executor_passes_actual_state_base_and_rejects_omitted_mandatory_test(self):
        base, head = 'a'*40, 'b'*40
        image = 'sha256:'+'c'*64
        event = self.root/'event.json'
        event.write_text(json.dumps(dict(inputs=dict(pr='1', base=base, head=head, ticket='d'*32),
                                        sender={'login':'github-actions[bot]'})))
        api = Mock()
        api.default_branch.return_value = 'main'
        api.current.return_value = True
        for tests in (['repository'], ['repository', 'pack-version']):
            api.previous.return_value = (None, dict(pr=1, base=base, head=head, ticket='d'*32,
                                                   image=image, tests=tests))
            with patch.dict(os.environ, dict(GITHUB_REPOSITORY='test/repo', GITHUB_EVENT_PATH=str(event),
                    GITHUB_REF_NAME='main', GITHUB_RUN_ID='1', RUNNER_TEMP=str(self.root),
                    NH_AGENT_OUTPUT=str(self.root), NH_PR_TEST_IMAGE=image)), \
                 patch.object(executor, 'GitHub', return_value=api), \
                 patch.object(executor, 'git', side_effect=[base, 'docs/note.md']), \
                 patch.object(executor, 'checkout'), \
                 patch.object(executor, 'collect_metadata', return_value='e'*64), \
                 patch.object(executor.subprocess, 'check_output', return_value=image), \
                 patch.object(executor.subprocess, 'run', return_value=Mock(returncode=0, stdout=b'false')), \
                 patch.object(executor, 'docker_command', wraps=executor.docker_command) as command:
                if tests == ['repository']:
                    with self.assertRaises(SystemExit):
                        executor.main()
                    command.assert_not_called()
                else:
                    executor.main()
                    calls = [call for call in command.call_args_list if call.args[2] == 'pack-version']
                    self.assertEqual(len(calls), 1)
                    self.assertEqual(calls[0].kwargs, {'base':base, 'head':head})

    def test_actual_trusted_policy_imports_from_executor_mount_layout(self):
        command = executor.docker_command('sha256:'+'c'*64, self.root, 'pack-version', {}, 'test',
                                          base='a'*40, head='b'*40)
        mounts = [command[i+1] for i, word in enumerate(command) if word == '--mount']
        policy_mount = next(mount for mount in mounts if 'source='+str(ROOT/'scripts/ci/check-pack-version.py')+',' in mount)
        fields = dict(part.split('=', 1) for part in policy_mount.split(',') if '=' in part)
        target = Path(fields['target'])
        self.assertEqual(target, inspect.signature(pack_version.check).parameters['policy'].default)
        self.assertIn('readonly', policy_mount.split(','))
        # Real source and real import, no policy/Path mocks. Reproduce container's
        # relative layout under an isolated root and assert its computed repo root;
        # the old shallow mount incorrectly resolves above this /policy directory.
        mounted = self.root/'container'/target.relative_to('/')
        mounted.parent.mkdir(parents=True)
        shutil.copyfile(fields['source'], mounted)
        spec = importlib.util.spec_from_file_location('mounted_trusted_version_policy', mounted)
        policy = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(policy)
        self.assertEqual(policy.REPO_ROOT, self.root/'container/policy')
        self.assertEqual(policy.version_of('version = "1.2.3"'), '1.2.3')

    def test_mandatory_id_and_container_identity_are_not_model_choice(self):
        self.assertIn('pack-version', core.selection(['docs/note.md'], {}))
        base, head = 'a'*40, 'b'*40
        with patch.dict(os.environ, {'GH_TOKEN':'must-not-leak'}):
            command = executor.docker_command('sha256:'+'c'*64, self.root, 'pack-version', {}, 'test', base=base, head=head)
        self.assertEqual(command[-6:], ['python', '/control/pack_version.py', '--base', base, '--head', head])
        self.assertIn('--network=none', command)
        self.assertNotIn('must-not-leak', ' '.join(command))
        mounts = [command[i+1] for i, word in enumerate(command) if word == '--mount']
        self.assertTrue(all(mount.endswith(',readonly') for mount in mounts))
        self.assertTrue(any('target=/policy/scripts/ci/check-pack-version.py,readonly' in mount for mount in mounts))
        with self.assertRaises(ValueError):
            executor.docker_command('sha256:'+'c'*64, self.root, 'pack-version', {}, 'test', base='main', head=head)


if __name__ == '__main__':
    unittest.main()
