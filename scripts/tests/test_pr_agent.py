"""PR-agent policy and transaction tests; no network, model calls or runtime writes."""
import json
import copy
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch, Mock

ROOT = Path(__file__).resolve().parents[2]
AGENT = ROOT/'scripts/pr-agent'
sys.path.insert(0, str(AGENT))
import core as policy
import controller
import executor
import verify_tools

HEAD, BASE = 'a'*40, 'b'*40
MANIFEST = {'gooddog': {'ci': True, 'prebuilt': False},
            'newhaven-core': {'ci': True, 'prebuilt': False},
            'newhaven-trees': {'ci': False, 'prebuilt': True}}


def result(**changes):
    value = dict(summary='Reviewed', fixes=[], blockers=[], decisions=[], tests=[], human_cases=[], patch='')
    value.update(changes)
    return value


def state(**changes):
    value = dict(schema=1, pr=413, head=HEAD, base=BASE, ticket='c'*32, passes=1,
                 tests=['repository'], image='sha256:'+'c'*64, status='working', controller_url='https://example.test/run', log=[])
    value.update(changes)
    return value


class AgentPolicyTests(unittest.TestCase):
    def test_exact_identity_rejects_symbolic_refs_and_wrong_length(self):
        for ref in ('main', 'HEAD', 'refs/heads/main', 'a'*39, 'a'*41, 'A'*40):
            with self.subTest(ref=ref), self.assertRaises(ValueError):
                policy.sha(ref)
        self.assertEqual(policy.sha('0123456789abcdef'*2+'01234567'),
                         '0123456789abcdef'*2+'01234567')

    def test_all_runtime_fallback_paths_require_humans(self):
        for path in ['mods-vendored/dependency.jar', 'mods/newhaven-trees/build/libs/trees.jar', 'pack/worldgen/noise.json']:
            with self.subTest(path=path):
                self.assertTrue(policy.human_required([path]))

    def test_unknown_test_id_cannot_be_a_command(self):
        for test in ('rm -rf /', 'mod:fake', 'repository;curl x', '../test'):
            with self.subTest(test=test), self.assertRaises(ValueError):
                policy.selection([], MANIFEST, [test])

    def test_required_checks_cannot_be_waived_and_dependency_order_is_stable(self):
        selected = policy.selection(['mods/newhaven-core/src/main/java/X.java'], MANIFEST)
        self.assertEqual(selected, ['repository', 'pack-version', 'mod:gooddog', 'mod:newhaven-core'])
        self.assertIn('mod:newhaven-core', policy.selection(['mods/gooddog/src/main/X.java'], MANIFEST))
        self.assertEqual(policy.selection(['docs/a.md'], MANIFEST), ['repository', 'pack-version'])
        self.assertEqual(set(policy.selection(['unknown-file'], MANIFEST)), set(policy.catalog(MANIFEST)))

    def test_runtime_gameplay_requires_human_case_but_test_docs_changes_do_not(self):
        self.assertTrue(policy.human_required(['mods/newhaven-core/src/main/java/X.java']))
        self.assertTrue(policy.human_required(['pack/datapacks/a/data/a/recipe/x.json']))
        self.assertFalse(policy.human_required(['mods/newhaven-core/src/test/java/X.java', 'docs/a.md']))

    def test_pack_conflict_preserves_main_settings_and_next_version(self):
        a = 'version = "0.4.0-midsummer.25"\nphase = "summer"\n'
        b = '# main comment\nversion = "0.4.0-midsummer.24"\nphase = "summer"\n'
        self.assertEqual(policy.pack_conflict(a, b), b.replace('.24', '.25'))
        self.assertIn('.25', policy.pack_conflict(a.replace('.25', '.24'), b))
        with self.assertRaises(ValueError):
            policy.pack_conflict(a, b.replace('summer"', 'winter"'))

    def test_patch_path_boundaries(self):
        for path in ('../x', '/etc/passwd', 'mods/x/../a', '.github/workflows/ci.yml',
                     'scripts/release/prod.py', 'scripts/pr-agent/core.py', 'AGENTS.md',
                     'server/config-overrides/x.toml', 'mods/x/.codex/config.toml',
                     'mods/manifest.toml', 'pack/version.toml'):
            self.assertFalse(policy.editable(path), path)
        for path in ('mods/newhaven-core/src/main/java/X.java', 'scripts/tests/test_x.py',
                     'pack/datapacks/a/data/a/recipe/x.json'):
            self.assertTrue(policy.editable(path), path)

    def test_schema_rejects_invented_ready_and_commands(self):
        with self.assertRaises(ValueError):
            policy.validate_result(result(ready=True), MANIFEST)
        with self.assertRaises(ValueError):
            policy.validate_result(result(tests=['curl secret']), MANIFEST)
        self.assertEqual(policy.validate_result(result(), MANIFEST), result())

    def test_evidence_requires_all_ids_exact_identity_and_zero_real_exits(self):
        s = state()
        e = dict(s, control=BASE, run_id='99', complete=True,
                 results=[{'id': 'repository', 'exit': 0}])
        self.assertTrue(policy.exact_evidence(e, s, BASE, 99))
        for key, wrong in [('head', BASE), ('base', HEAD), ('pr', 414), ('ticket', 'd'*32),
                           ('control', HEAD), ('image', 'sha256:'+'d'*64), ('run_id', '100'), ('tests', []),
                           ('results', []), ('results', [{'id':'repository','exit':True}]),
                           ('results', [{'id':'repository','exit':1}]), ('complete', False)]:
            bad = dict(e, **{key:wrong})
            self.assertFalse(policy.exact_evidence(bad, s, BASE, 99), key)

    def test_ready_does_not_mean_merge_and_human_prose_is_not_a_pass(self):
        self.assertEqual(policy.status(state(result=result()), True), 'ready-for-review')
        for key in ('blockers', 'decisions'):
            self.assertEqual(policy.status(state(result=result(**{key:['x']})), True), 'automated-blocked')
        self.assertEqual(policy.status(state(result=result(human_cases=['Tester says pass'])), True), 'human-pending')
        self.assertEqual(policy.status(state(result=result()), False), 'working')

    def test_state_roundtrip_and_invalid_state(self):
        s = state(result=result())
        self.assertEqual(policy.decode_state(policy.render(s)), s)
        self.assertIsNone(policy.decode_state('someone says ready'))
        self.assertIsNone(policy.decode_state(policy.MARKER+'\n<!-- nh-state://// -->'))
        self.assertIsNone(policy.decode_state(policy.MARKER+'\n'+policy.encode_state(state(passes=999))))

    def test_container_is_offline_nonprivileged_and_has_no_tokens_or_host_sockets(self):
        with patch.dict(os.environ, {'GH_TOKEN':'sensitive'}):
            cmd = executor.docker_command('sha256:'+'c'*64, Path('/tmp/work'), 'repository', MANIFEST, 'test', base=BASE, head=HEAD)
            self.assertNotIn('GH_TOKEN', controller.clean_env())
        joined = ' '.join(cmd)
        self.assertIn('--network=none', cmd)
        self.assertIn('--cap-drop=ALL', cmd)
        self.assertIn('--read-only', cmd)
        self.assertIn('--pull=never', cmd)
        self.assertIn('/work:rw,exec,nosuid,size=4g,uid=', joined)
        self.assertIn('/home/agent:rw,exec,nosuid,size=6g,uid=', joined)
        mounts = [cmd[i+1] for i, value in enumerate(cmd) if value == '--mount']
        self.assertTrue(all(value.endswith(',readonly') for value in mounts))
        self.assertTrue(any('target=/source,readonly' in value for value in mounts))
        for bad in ('sensitive', 'docker.sock', '/srv/new-haven', '/opt/new-haven', '--privileged'):
            self.assertNotIn(bad, joined)
        with self.assertRaises(ValueError):
            executor.docker_command('ubuntu:latest', Path('/tmp/work'), 'repository', MANIFEST, 'test', base=BASE, head=HEAD)

    def test_stale_publish_never_mutates_github(self):
        api = controller.GitHub('owner/repo')
        api.current = Mock(return_value=False)
        api.api = Mock()
        with self.assertRaises(ValueError):
            api.publish(state())
        api.api.assert_not_called()


class AgentTransactionTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.directory = Path(self.temp.name)/'repo'
        self.directory.mkdir()
        self.git('init', '-q')
        self.git('config', 'user.name', 'Test')
        self.git('config', 'user.email', 'test@example.test')
        self.git('config', 'core.hooksPath', '/dev/null')
        p = self.directory/'mods/example/src/main'
        p.mkdir(parents=True)
        (p/'value.txt').write_text('old\n')
        self.git('add', '.')
        self.git('commit', '-qm', 'base')

    def tearDown(self):
        self.temp.cleanup()

    def git(self, *args):
        return subprocess.check_output(['git', *args], cwd=self.directory, stderr=subprocess.DEVNULL).decode().strip()

    def test_safe_patch_applies_but_protected_patch_does_not_write(self):
        patch_text = 'diff --git a/mods/example/src/main/value.txt b/mods/example/src/main/value.txt\n--- a/mods/example/src/main/value.txt\n+++ b/mods/example/src/main/value.txt\n@@ -1 +1 @@\n-old\n+new\n'
        self.assertTrue(controller.apply_patch(self.directory, patch_text))
        self.assertEqual((self.directory/'mods/example/src/main/value.txt').read_text(), 'new\n')
        bad = 'diff --git a/.github/workflows/evil.yml b/.github/workflows/evil.yml\nnew file mode 100644\n--- /dev/null\n+++ b/.github/workflows/evil.yml\n@@ -0,0 +1 @@\n+evil\n'
        with self.assertRaises(ValueError):
            controller.apply_patch(self.directory, bad)
        self.assertFalse((self.directory/'.github/workflows/evil.yml').exists())

    def test_symlink_patch_is_rejected(self):
        text = 'diff --git a/mods/example/src/main/link b/mods/example/src/main/link\nnew file mode 120000\n--- /dev/null\n+++ b/mods/example/src/main/link\n@@ -0,0 +1 @@\n+/etc/passwd\n'
        with self.assertRaises(ValueError):
            controller.apply_patch(self.directory, text)

    def test_model_added_gameplay_requires_human_and_mod_checks_from_final_head(self):
        base = self.git('rev-parse', 'HEAD')
        (self.directory/'README.md').write_text('Documentation-only PR\n')
        self.git('add', 'README.md')
        self.git('commit', '-qm', 'Docs-only PR')
        head = self.git('rev-parse', 'HEAD')
        state_value = state(head=head, base=base, passes=0)
        api = Mock()
        api.current.return_value = True
        newpath = 'mods/newhaven-core/src/main/java/Added.java'
        proposed = ('diff --git a/'+newpath+' b/'+newpath+'\nnew file mode 100644\n'
                    '--- /dev/null\n+++ b/'+newpath+'\n@@ -0,0 +1 @@\n+// gameplay repair\n')
        def local_checkout(_api, _state, destination):
            subprocess.run(['git','clone','-q',str(self.directory),str(destination)], check=True)
            subprocess.run(['git','config','user.name','Test'], cwd=destination, check=True)
            subprocess.run(['git','config','user.email','test@example.test'], cwd=destination, check=True)
        real_git = controller.git
        def no_remote(directory, *args, **kwargs):
            if args[0] == 'push':
                return ''
            return real_git(directory, *args, **kwargs)
        root = Path(self.temp.name)/'repair'
        root.mkdir()
        with patch.object(controller, 'checkout', side_effect=local_checkout), \
             patch.object(controller, 'plan', return_value=result(patch=proposed)), \
             patch.object(controller, 'git', side_effect=no_remote):
            controller.repair(api, state_value, {'title':'Docs','body':'','head':{'ref':'source'}}, root)
        self.assertEqual(set(state_value['final_paths']), {'README.md', newpath})
        self.assertIn('mod:newhaven-core', state_value['tests'])
        self.assertIn('mod:gooddog', state_value['tests'])
        self.assertTrue(state_value['result']['human_cases'])
        self.assertEqual(policy.status(state_value, tests_passed=True), 'human-pending')
        self.assertNotEqual(state_value['head'], head)

    def test_snapshot_excludes_credentials_config_git_and_injected_instructions(self):
        for path in ('.codex/config.toml', 'mods/example/AGENTS.md', 'secret.env'):
            target = self.directory/path
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text('do not include')
        self.git('add', '.')
        self.git('commit', '-qm', 'context fixtures')
        snapshot = Path(self.temp.name)/'snapshot'
        controller.snapshot(self.directory, snapshot, {'pr':413})
        self.assertFalse((snapshot/'.git').exists())
        self.assertFalse((snapshot/'.codex').exists())
        self.assertFalse((snapshot/'secret.env').exists())
        self.assertFalse((snapshot/'mods/example/AGENTS.md').exists())
        self.assertIn('trusted review prompt', (snapshot/'AGENTS.md').read_text())

    def test_full_repair_resolves_obvious_merge_and_discards_concurrent_human_update(self):
        pack = self.directory/'pack'
        pack.mkdir()
        (pack/'version.toml').write_text('version = "0.4.0-midsummer.23"\n')
        self.git('add', '.')
        self.git('commit', '-qm', 'pack baseline')
        self.git('checkout', '-qb', 'source')
        (pack/'version.toml').write_text('version = "0.4.0-midsummer.25"\n')
        self.git('commit', '-qam', 'PR')
        head = self.git('rev-parse', 'HEAD')
        self.git('checkout', '-qb', 'target', 'HEAD~1')
        (pack/'version.toml').write_text('version = "0.4.0-midsummer.24"\n')
        self.git('commit', '-qam', 'main')
        base = self.git('rev-parse', 'HEAD')
        s = state(head=head, base=base)
        api = Mock()
        api.current.return_value = False
        def local_checkout(_api, st, destination):
            subprocess.run(['git','clone','-q',str(self.directory),str(destination)], check=True)
            subprocess.run(['git','checkout','-q','--detach',st['head']], cwd=destination, check=True)
            subprocess.run(['git','config','user.name','Test'], cwd=destination, check=True)
            subprocess.run(['git','config','user.email','test@example.test'], cwd=destination, check=True)
        root = Path(self.temp.name)/'run'
        root.mkdir()
        with patch.object(controller, 'checkout', side_effect=local_checkout), patch.object(controller, 'plan', return_value=result()):
            with self.assertRaisesRegex(ValueError, 'Human updated'):
                controller.repair(api, s, {'title':'Test','body':'','head':{'ref':'source'}}, root)
        self.assertEqual((root/'checkout/pack/version.toml').read_text(), 'version = "0.4.0-midsummer.25"\n')
        self.assertEqual(self.git('rev-parse','source'), head)


class AgentLifecycleTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.event_path = Path(self.temp.name)/'event.json'
        self.env = patch.dict(os.environ, {
            'GITHUB_REPOSITORY':'owner/repo', 'GITHUB_EVENT_PATH':str(self.event_path),
            'GITHUB_RUN_ID':'22', 'GITHUB_EVENT_NAME':'workflow_run', 'RUNNER_TEMP':self.temp.name,
        })
        self.env.start()
        self.api = Mock()
        self.api.repo = 'owner/repo'
        self.api.pr.return_value = {'head':{'sha':HEAD}, 'base':{'sha':BASE}}
        self.old = state(result=result())
        self.api.previous.return_value = ({'id':1}, self.old)
        self.api.default_branch.return_value = 'main'
        self.api.current.return_value = True
        self.evidence = dict(self.old, control=BASE, run_id='33', complete=True,
                             results=[{'id':'repository','exit':0}])
        self.record = dict(head_sha=BASE, id=33, html_url='https://example.test/33', conclusion='success')
        self.event_path.write_text(json.dumps({'workflow_run':{'id':33}}))

    def tearDown(self):
        self.env.stop()
        self.temp.cleanup()

    def call(self):
        with patch.object(controller, 'GitHub', return_value=self.api), \
             patch.object(controller, 'evidence_from_run', return_value=(self.evidence, self.record)), \
             patch.object(controller, 'repair') as repair:
            controller.main()
            return repair

    def test_completed_exact_head_success_resumes_without_model_or_wait(self):
        repair = self.call()
        repair.assert_not_called()
        self.assertEqual(self.api.publish.call_args.args[0]['status'], 'ready-for-review')
        self.api.api.assert_not_called()

    def test_stale_head_or_base_never_publishes_or_repairs(self):
        for field in ('head', 'base'):
            self.api.reset_mock()
            pr = {'head':{'sha':HEAD}, 'base':{'sha':BASE}}
            pr[field]['sha'] = 'd'*40
            self.api.pr.return_value = pr
            repair = self.call()
            repair.assert_not_called()
            self.api.publish.assert_not_called()

    def test_failure_exhausts_budget_without_another_agent_or_ci_dispatch(self):
        self.old['passes'] = policy.MAX_PASSES
        self.record['conclusion'] = 'failure'
        self.evidence['results'][0]['exit'] = 1
        repair = self.call()
        repair.assert_not_called()
        self.api.api.assert_not_called()
        self.assertEqual(self.api.publish.call_args.args[0]['status'], 'automated-blocked')

    def test_image_auth_or_executor_prerequisite_failure_does_not_spend_another_pass(self):
        self.record['conclusion'] = 'failure'
        self.evidence['error'] = 'Missing immutable image'
        repair = self.call()
        repair.assert_not_called()
        self.api.api.assert_not_called()
        self.assertIn('prerequisite', self.api.publish.call_args.args[0]['error'])

    def test_first_failure_saves_state_then_dispatches_and_returns(self):
        self.record['conclusion'] = 'failure'
        self.evidence['results'][0]['exit'] = 1
        repair = self.call()
        repair.assert_called_once()
        self.assertEqual(self.api.api.call_count, 1)
        args = self.api.api.call_args
        self.assertEqual(args.args[0], 'actions/workflows/pr-agent-tests.yml/dispatches')
        ticket = args.args[2]['inputs']['ticket']
        self.assertNotEqual(ticket, 'c'*32)
        self.assertEqual(self.api.publish.call_args.args[0]['ticket'], ticket)

    def test_human_pending_is_not_a_green_readiness_check(self):
        self.old['result']['human_cases'] = ['Authenticate to exact beta candidate and exercise changed interaction.']
        self.call()
        self.assertEqual(self.api.publish.call_args.args[0]['status'], 'human-pending')

    def test_wrong_control_revision_does_not_count_as_success(self):
        self.record['head_sha'] = HEAD
        self.old['passes'] = policy.MAX_PASSES
        self.call()
        self.assertEqual(self.api.publish.call_args.args[0]['status'], 'automated-blocked')

    def test_ineligible_pr_posts_blocker_without_candidate_execution(self):
        os.environ['GITHUB_EVENT_NAME'] = 'pull_request_target'
        self.event_path.write_text(json.dumps({'number':413,'sender':{'login':'external-user'}}))
        for reason in ['draft', 'fork', 'paused', 'non-collaborator']:
            self.api.pr.side_effect = controller.EligibilityError(reason, dict(state='open', head={'sha':HEAD}, base={'sha':BASE}))
            repair = self.call()
            repair.assert_not_called()
            self.api.authorized.assert_not_called()
            published = self.api.publish.call_args.args[0]
            self.assertTrue(published['eligibility_blocked'])
            self.assertEqual(published['status'], 'automated-blocked')
            self.assertEqual(published['head'], HEAD)

    def test_duplicate_pull_request_event_does_not_repeat_work(self):
        os.environ['GITHUB_EVENT_NAME'] = 'pull_request_target'
        self.event_path.write_text(json.dumps({'number':413,'sender':{'login':'author'}}))
        repair = self.call()
        repair.assert_not_called()
        self.api.publish.assert_not_called()
        self.api.api.assert_not_called()

class AgentPublisherTests(unittest.TestCase):
    def test_eligibility_rejections_carry_exact_metadata_for_blocking_result(self):
        base = dict(state='open', draft=False, base={'ref':'main','sha':BASE},
                    head={'sha':HEAD, 'repo':{'full_name':'owner/repo'}}, labels=[], user={'login':'author'})
        for kind in ('draft', 'fork', 'paused', 'non-collaborator'):
            pr = copy.deepcopy(base)
            if kind == 'draft': pr['draft'] = True
            if kind == 'fork': pr['head']['repo']['full_name'] = 'external/repo'
            if kind == 'paused': pr['labels'] = [{'name':'agent: paused'}]
            api = controller.GitHub('owner/repo')
            api.default_branch = Mock(return_value='main')
            api.api = Mock(return_value=pr)
            api.authorized = Mock(side_effect=ValueError('no write') if kind == 'non-collaborator' else None)
            with self.subTest(kind=kind), self.assertRaises(controller.EligibilityError) as caught:
                api.pr(413)
            self.assertEqual(caught.exception.pr['head']['sha'], HEAD)

    def test_repository_root_endpoint_has_no_trailing_slash(self):
        api = controller.GitHub('owner/repo')
        with patch.object(controller, 'run', return_value=b'{"default_branch":"main"}') as request:
            self.assertEqual(api.default_branch(), 'main')
        self.assertEqual(request.call_args.args[0][-1], 'repos/owner/repo')

    def test_reuses_bot_check_instead_of_leaving_pending_duplicates(self):
        api = controller.GitHub('owner/repo')
        api.current = Mock(return_value=True)
        api.previous = Mock(return_value=({'id':7}, state()))
        def respond(path, method='GET', data=None):
            if path.startswith('commits/'):
                return {'check_runs':[{'id':8,'app':{'slug':'github-actions'}}]}
            return {}
        api.api = Mock(side_effect=respond)
        with tempfile.TemporaryDirectory() as temporary, patch.dict(os.environ, {'RUNNER_TEMP':temporary}):
            api.publish(state(status='ready-for-review', result=result()))
        calls = api.api.call_args_list
        check_calls = [c for c in calls if c.args[0].startswith('check-runs')]
        self.assertEqual(len(check_calls), 1)
        self.assertEqual(check_calls[0].args[0:2], ('check-runs/8', 'PATCH'))
        self.assertNotIn('head_sha', check_calls[0].args[2])
        self.assertEqual(check_calls[0].args[2]['conclusion'], 'success')

    def test_state_parse_failure_is_not_a_fresh_budget(self):
        api = controller.GitHub('owner/repo')
        api.comments = Mock(return_value=[{'user':{'login':controller.BOT},'body':policy.MARKER+' corrupt'}])
        with self.assertRaisesRegex(ValueError, 'Malformed bot state'):
            api.previous(413)

class AgentEvidenceOriginTests(unittest.TestCase):
    def setUp(self):
        self.api = Mock()
        self.api.repo = 'owner/repo'
        self.api.default_branch.return_value = 'main'
        self.record = dict(workflow_id=9, event='workflow_dispatch', head_branch='main',
                           repository={'full_name':'owner/repo'}, status='completed',
                           display_title=f'PR agent tests #413 {HEAD} {BASE} '+ 'c'*32)
        self.artifacts = []
        def get(path):
            if path == 'actions/runs/33': return self.record
            if path == 'actions/workflows/pr-agent-tests.yml': return {'id':9}
            if path == 'actions/runs/33/artifacts': return {'artifacts':self.artifacts}
            raise AssertionError(path)
        self.api.api.side_effect = get
        self.event = {'workflow_run':{'id':33}}

    def test_missing_or_expired_evidence_produces_correlated_blocker(self):
        for artifacts in ([], [{'name':'pr-agent-evidence','expired':True,'size_in_bytes':100}]):
            self.artifacts = artifacts
            evidence, _ = controller.evidence_from_run(self.api, self.event)
            self.assertEqual(evidence['pr'], 413)
            self.assertEqual(evidence['head'], HEAD)
            self.assertFalse(evidence['complete'])
            self.assertIn('missing', evidence['error'])

    def test_wrong_workflow_repository_ref_or_event_is_rejected(self):
        for key, value in (('workflow_id',8), ('event','pull_request'), ('head_branch','attacker'),
                           ('repository',{'full_name':'other/repo'}), ('status','in_progress')):
            original = self.record[key]
            self.record[key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                controller.evidence_from_run(self.api, self.event)
            self.record[key] = original

    def test_malformed_zip_or_wrong_entry_never_extracts_files(self):
        import io, zipfile
        self.artifacts = [{'id':5,'name':'pr-agent-evidence','expired':False,'size_in_bytes':100}]
        payloads = [b'not a zip']
        stream = io.BytesIO()
        with zipfile.ZipFile(stream, 'w') as archive:
            archive.writestr('../evidence.json', '{}')
        payloads.append(stream.getvalue())
        for payload in payloads:
            with patch.object(controller, 'run', return_value=payload):
                evidence, _ = controller.evidence_from_run(self.api, self.event)
                self.assertFalse(evidence['complete'])
                self.assertIn('malformed', evidence['error'])

    def test_unrelated_run_without_correlation_does_not_touch_a_pr(self):
        self.record['display_title'] = 'unrelated report'
        with self.assertRaisesRegex(ValueError, 'correlation'):
            controller.evidence_from_run(self.api, self.event)


class AgentToolPinTests(unittest.TestCase):
    def test_tools_must_match_trusted_pins(self):
        tools = {'java':'temurin-21.0.12+101.0.LTS','node':'22.23.3','python':'3.12.15'}
        java = ('openjdk version "21.0.12.1" 2026-08-18 LTS\n'
                'OpenJDK Runtime Environment Temurin-21.0.12.1+1 (build 21.0.12.1+1-LTS)\n'
                'OpenJDK 64-Bit Server VM Temurin-21.0.12.1+1 (build 21.0.12.1+1-LTS, mixed mode, sharing)\n')
        verify_tools.verify(tools, java, 'v22.23.3', 'Python 3.12.15')
        for values in ((java, 'v20.0.0', 'Python 3.12.15'),
                       (java, 'v22.23.3', 'Python 3.13.0'),
                       ('OpenJDK 21.0.12+101', 'v22.23.3', 'Python 3.12.15')):
            with self.assertRaises(ValueError):
                verify_tools.verify(tools, *values)


class AgentResourceTests(unittest.TestCase):
    def test_subprocess_output_is_bounded(self):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory)/'output'
            with log.open('wb') as stream:
                process = subprocess.run([sys.executable, '-c',
                    'import sys; sys.stdout.buffer.write(b"x"*9000000)'], stdout=stream,
                    stderr=subprocess.DEVNULL, preexec_fn=executor.limit_output)
            self.assertNotEqual(process.returncode, 0)
            self.assertLessEqual(log.stat().st_size, 8_000_000)

    def test_offline_metadata_collector_reads_candidate_git_blobs_not_source_code(self):
        import io
        with tempfile.TemporaryDirectory() as directory:
            workspace = Path(directory)/'checkout'
            workspace.mkdir()
            def blob(_cwd, *args):
                self.assertEqual(args[0], 'show')
                if args[1] == 'HEAD:server/compose.yml':
                    return '      MODRINTH_PROJECTS: |\n        example:abcdefgh\n'
                self.assertEqual(args[1], 'HEAD:scripts/gen-client-pack.sh')
                return ''
            metadata = json.dumps([{'id':'abcdefgh','version_number':'1.2.3'}]).encode()
            with patch.object(executor, 'git', side_effect=blob), \
                 patch('urllib.request.urlopen', return_value=io.BytesIO(metadata)) as request:
                digest = executor.collect_metadata(workspace)
            self.assertEqual(len(digest), 64)
            self.assertTrue(request.call_args.args[0].startswith('https://api.modrinth.com/v2/versions?ids='))
            self.assertEqual(json.loads((workspace.parent/'modrinth-versions.json').read_text())['versions'],
                             {'abcdefgh':'1.2.3'})


if __name__ == '__main__':
    unittest.main()
