"""Real evidence decoding and trusted dispatch lifecycle, without GitHub mutations."""
import copy
import io
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch
import zipfile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/pr-agent'))
import controller
import handoff

HEAD, BASE = 'a'*40, 'b'*40
IMAGE, TICKET = 'sha256:'+'c'*64, 'd'*32


class CompletionTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.event = Path(self.temp.name)/'event.json'
        self.event.write_text(json.dumps(dict(sender={'login':controller.BOT}, inputs={'pr':'426','evidence_run_id':'33'})))
        self.env = patch.dict(os.environ, dict(GITHUB_REPOSITORY='owner/repo', GITHUB_EVENT_PATH=str(self.event),
            GITHUB_EVENT_NAME='workflow_dispatch', GITHUB_REF_NAME='main', GITHUB_RUN_ID='44', RUNNER_TEMP=self.temp.name))
        self.env.start()
        self.addCleanup(self.env.stop)
        self.state = dict(schema=1, pr=426, head=HEAD, base=BASE, ticket=TICKET, passes=1,
            tests=['repository'], image=IMAGE, status='working', result={'summary':'Already reviewed'}, log=[])
        self.evidence = dict(pr=426, head=HEAD, base=BASE, ticket=TICKET, tests=['repository'], image=IMAGE,
            control=BASE, run_id='33', complete=True, results=[dict(id='repository', exit=0)])
        self.record = dict(id=33, workflow_id=9, event='workflow_dispatch', head_branch='main', head_sha=BASE,
            repository={'full_name':'owner/repo'}, status='completed', conclusion='success', html_url='https://example.test/33',
            display_title=f'PR agent tests #426 {HEAD} {BASE} {TICKET}')
        self.api = Mock()
        self.api.repo = 'owner/repo'
        self.api.default_branch.return_value = 'main'
        self.api.previous.return_value = (None, self.state)
        self.api.pr.return_value = dict(head={'sha':HEAD}, base={'sha':BASE})
        self.api.current.return_value = True
        self.statuses = []
        self.artifacts = [{'id':12, 'name':'pr-agent-evidence', 'expired':False, 'size_in_bytes':800}]
        self.api.api.side_effect = self.request

    def request(self, path, method='GET', data=None):
        if method == 'POST':
            return {}
        if path == 'actions/runs/33':
            if self.statuses:
                self.record['status'] = self.statuses.pop(0)
            return copy.deepcopy(self.record)
        if path == 'actions/workflows/pr-agent-tests.yml':
            return {'id':9}
        if path == 'actions/runs/33/artifacts':
            self.assertEqual(self.record['status'], 'completed', 'artifact cannot bypass final run status')
            return {'artifacts':self.artifacts}
        self.fail('Unexpected API request '+path)

    def artifact(self, *args, **kwargs):
        out = io.BytesIO()
        with zipfile.ZipFile(out, 'w') as archive:
            archive.writestr('evidence.json', json.dumps(self.evidence))
        return out.getvalue()

    def call(self, repair_effect=None):
        with patch.object(controller, 'GitHub', return_value=self.api), \
             patch.object(controller, 'run', side_effect=self.artifact), \
             patch.object(controller.time, 'sleep') as sleep, \
             patch.object(controller, 'repair', side_effect=repair_effect) as repair:
            controller.main()
            return repair, sleep

    def test_success_dispatch_decodes_actual_artifact_without_model_or_reset(self):
        repair, _ = self.call()
        repair.assert_not_called()
        self.assertEqual(self.state['status'], 'ready-for-review')
        self.assertEqual(self.state['passes'], 1)
        self.assertEqual(self.state['processed_evidence_run_id'], 33)
        self.assertFalse(any(c.args[1:] and c.args[1] == 'POST' for c in self.api.api.call_args_list))

    def test_early_dispatch_polls_final_status_before_reading_evidence(self):
        self.statuses = ['in_progress', 'in_progress', 'completed']
        repair, sleep = self.call()
        repair.assert_not_called()
        self.assertEqual(sleep.call_count, 2)
        self.assertEqual(self.state['status'], 'ready-for-review')

    def test_pending_timeout_is_bounded_and_never_models_publishes_or_dispatches(self):
        self.record['status'] = 'in_progress'
        with patch.object(controller, 'GitHub', return_value=self.api), \
             patch.object(controller.time, 'sleep') as sleep, patch.object(controller, 'repair') as repair:
            with self.assertRaisesRegex(controller.EvidencePending, 'retry the same evidence_run_id'):
                controller.main()
        self.assertEqual(sleep.call_count, 6)
        self.assertEqual(sum(c.args[0] == 'actions/runs/33' for c in self.api.api.call_args_list), 7)
        repair.assert_not_called()
        self.api.publish.assert_not_called()
        self.api.previous.assert_not_called()
        self.assertFalse(any(c.args[0].endswith('/artifacts') for c in self.api.api.call_args_list))

    def test_explicit_duplicate_and_native_event_publish_only_once(self):
        self.call()
        repair, _ = self.call()
        repair.assert_not_called()
        os.environ['GITHUB_EVENT_NAME'] = 'workflow_run'
        self.event.write_text(json.dumps({'workflow_run':{'id':33}}))
        repair, _ = self.call()
        repair.assert_not_called()
        self.assertEqual(self.api.publish.call_count, 1)

    def test_failed_exact_evidence_gets_only_remaining_bounded_repair_then_duplicates_stop(self):
        self.record['conclusion'] = 'failure'
        self.evidence['results'][0]['exit'] = 1
        def repair(api, state, pr, temporary):
            state['passes'] += 1
        model, _ = self.call(repair)
        model.assert_called_once()
        self.assertEqual(self.state['passes'], 2)
        self.assertEqual(self.state['processed_evidence_run_id'], 33)
        posts = [c for c in self.api.api.call_args_list if len(c.args)>1 and c.args[1]=='POST']
        self.assertEqual(len(posts), 1)
        self.assertEqual(posts[0].args[0], 'actions/workflows/pr-agent-tests.yml/dispatches')
        # New ticket makes old completion stale; persisted consumed ID also protects
        # the same ticket if a controller stopped before replacement dispatch.
        self.state['ticket'] = TICKET
        self.api.publish.reset_mock()
        model, _ = self.call()
        model.assert_not_called()
        self.api.publish.assert_not_called()
        self.assertEqual(self.state['passes'], 2)

    def test_mismatched_success_or_failure_never_authorizes_repair(self):
        original = copy.deepcopy(self.evidence)
        for conclusion in ('success', 'failure'):
            for key, value in [('image','sha256:'+'f'*64), ('control',HEAD), ('run_id','999'),
                               ('tests',[]), ('complete',False), ('results',[{'id':'repository','exit':True}])]:
                self.evidence = copy.deepcopy(original)
                self.record['conclusion'] = conclusion
                if conclusion == 'failure':
                    self.evidence['results'][0]['exit'] = 1
                self.evidence[key] = value
                self.state.pop('processed_evidence_run_id', None)
                self.state.pop('error', None)
                with self.subTest(conclusion=conclusion, key=key):
                    model, _ = self.call()
                    model.assert_not_called()
                    self.assertEqual(self.state['status'], 'automated-blocked')

    def test_exhausted_failure_or_executor_error_never_models(self):
        self.record['conclusion'] = 'failure'
        self.evidence['results'][0]['exit'] = 1
        self.state['passes'] = 2
        model, _ = self.call()
        model.assert_not_called()
        self.assertEqual(self.state['status'], 'automated-blocked')

    def test_untrusted_origins_fail_before_poll_or_artifact(self):
        for field, value in [('workflow_id',99),('event','push'),('head_branch','evil'),
                             ('repository',{'full_name':'other/repo'}),('display_title','forged')]:
            original = self.record[field]
            self.record[field] = value
            self.record['status'] = 'in_progress'
            with self.subTest(field=field), patch.object(controller, 'GitHub', return_value=self.api), \
                 patch.object(controller.time, 'sleep') as sleep:
                with self.assertRaises(ValueError):
                    controller.main()
                sleep.assert_not_called()
            self.record[field] = original
        self.api.publish.assert_not_called()

    def test_wrong_ref_or_actor_or_pr_cannot_resume(self):
        os.environ['GITHUB_REF_NAME'] = 'other'
        with self.assertRaisesRegex(ValueError, 'default-branch'):
            self.call()
        os.environ['GITHUB_REF_NAME'] = 'main'
        self.event.write_text(json.dumps(dict(sender={'login':'outsider'}, inputs={'pr':'426','evidence_run_id':'33'})))
        self.api.authorized.side_effect = ValueError('no write permission')
        with self.assertRaisesRegex(ValueError, 'no write'):
            self.call()
        self.event.write_text(json.dumps(dict(sender={'login':controller.BOT}, inputs={'pr':'999','evidence_run_id':'33'})))
        with self.assertRaisesRegex(ValueError, 'different PR'):
            self.call()
        self.api.publish.assert_not_called()

    def test_missing_artifact_blocks_without_model_and_stale_head_does_not_publish(self):
        self.artifacts = []
        model, _ = self.call()
        model.assert_not_called()
        self.assertEqual(self.state['status'], 'automated-blocked')
        self.api.publish.reset_mock()
        self.api.pr.return_value['head']['sha'] = 'f'*40
        model, _ = self.call()
        model.assert_not_called()
        self.api.publish.assert_not_called()


class HandoffTests(unittest.TestCase):
    def test_signal_is_after_upload_and_has_only_required_actions_write(self):
        # Parse actual workflow structure; candidate commands do not own this step.
        import yaml
        workflow = yaml.safe_load((ROOT/'.github/workflows/pr-agent-tests.yml').read_text())
        steps = workflow['jobs']['tests']['steps']
        upload = next(i for i, step in enumerate(steps) if step.get('uses','').startswith('actions/upload-artifact@'))
        signal = next(i for i, step in enumerate(steps) if 'handoff.py' in step.get('run',''))
        self.assertGreater(signal, upload)
        self.assertEqual(steps[signal]['if'], 'always()')
        self.assertEqual(workflow['permissions']['actions'], 'write')
        self.assertEqual(workflow['permissions']['contents'], 'read')

    def test_signal_dispatch_retry_is_bounded_and_cannot_use_stale_state(self):
        with tempfile.TemporaryDirectory() as directory:
            event = Path(directory)/'event.json'
            event.write_text(json.dumps(dict(sender={'login':controller.BOT},inputs=dict(pr='426',head=HEAD,base=BASE,ticket=TICKET))))
            api=Mock(repo='owner/repo')
            api.default_branch.return_value='main'
            api.previous.return_value=(None, dict(pr=426,head=HEAD,base=BASE,ticket=TICKET))
            api.current.return_value=True
            with patch.dict(os.environ,dict(GITHUB_REPOSITORY='owner/repo',GITHUB_EVENT_PATH=str(event),
                    GITHUB_EVENT_NAME='workflow_dispatch',GITHUB_REF_NAME='main',GITHUB_RUN_ID='33')), \
                 patch.object(handoff,'GitHub',return_value=api), patch.object(handoff.time,'sleep') as sleep:
                api.api.side_effect=[subprocess.CalledProcessError(1,['gh']),None]
                handoff.main()
                self.assertEqual(api.api.call_count,2)
                self.assertEqual(api.api.call_args.args[2],{'ref':'main','inputs':{'pr':'426','evidence_run_id':'33'}})
                api.api.reset_mock()
                api.api.side_effect=subprocess.CalledProcessError(1,['gh'])
                with self.assertRaises(subprocess.CalledProcessError): handoff.main()
                self.assertEqual(api.api.call_count,3)
                api.api.reset_mock()
                api.current.return_value=False
                handoff.main()
                api.api.assert_not_called()


if __name__ == '__main__':
    unittest.main()
