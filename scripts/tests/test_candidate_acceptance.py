"""Candidate-bound acceptance security/behavior tests. All human results are TEST FIXTURES."""
import copy
from contextlib import contextmanager
import io
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/release'))
import acceptance as a
import deliver
from plan import fingerprint

REPO = 'mzalea/new-haven'
ACTOR = dict(login='test-human', id=1234, type='User')
SHA, TREE, DIGEST, PACK, KEY = 'a'*40, 'b'*40, 'c'*64, 'd'*64, 'e'*64


def workflow(run_id='456', path=a.WORKFLOW, **changes):
    now = time.time()
    result = dict(id=int(run_id), path=path, event='workflow_dispatch' if path == a.WORKFLOW else 'push',
                  head_branch='main', head_sha=SHA, repository={'full_name':REPO}, head_repository={'full_name':REPO},
                  status='completed', conclusion='success', run_attempt=1, actor=ACTOR,
                  triggering_actor=ACTOR.copy(), created_at=time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime(now-60)))
    result.update(changes)
    return result


class CandidateFixture(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(); self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name); self.source=self.root/'source';self.source.mkdir()
        self.beta=self.root/'beta';self.beta.mkdir()
        self.files = {
            'server/beta/compose.yml': 'volumes:\n  - ../pack/datapacks/base:/datapacks-src/base:ro\n',
            'server/compose.yml': 'volumes:\n  - ../pack/datapacks/base:/datapacks-src/base:ro\n',
            'mods/newhaven-core/src/main/java/FeedbackCommand.java': 'new feedback',
            'pack/datapacks/base/data/test/recipes/new.json': '{}',
            'pack/datapacks/base/pack.mcmeta': '{"pack":{"description":"pack"}}',
            '.github/workflows/ci.yml': 'current control',
        }
        import hashlib
        hashes={p:hashlib.sha256(s.encode()).hexdigest() for p,s in self.files.items()}
        for path, text in self.files.items():
            p=self.source/path;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text)
        self.manifest=dict(schema=1,source_sha=SHA,tree_sha=TREE,run_id='123',version='test-fixture',files=hashes)
        (self.source/'release.json').write_text(json.dumps(self.manifest))
        (self.source/'.release').mkdir()
        (self.source/'.release/client-evidence.json').write_text(json.dumps(dict(payload_sha256='f'*64,compatibility_key=KEY,input_sha256='1'*64)))
        self.proof=dict(schema=1,source_sha=SHA,tree_sha=TREE,run_id='123',client_join='passed',release_sha256=DIGEST,
                        pack_sha256=PACK,compatibility_key=KEY,trusted_main_run='123',client_publication=dict(source_sha=SHA,version='test-fixture'))
        self.beta_record=dict(schema=1,source_sha=SHA,run_id='123',container='new-haven-beta',compatibility=self.proof,files=hashes,configured_packs=['base'],metadata={})
        (self.beta/'.newhaven-runtime.json').write_text(json.dumps(self.beta_record))
        self.generation=(self.beta/'.newhaven-runtime.json').stat().st_mtime_ns
        before={**hashes,'mods/newhaven-core/src/main/java/FeedbackCommand.java':'0'*64,
                'pack/datapacks/base/data/test/recipes/new.json':'0'*64}
        self.production=dict(schema=1,source_sha='2'*40,files=before,configured_packs=['base'],metadata={})
        self.current=a.candidate(self.source,self.manifest,DIGEST,self.proof,self.beta_record,self.generation,self.production)
        self.current['evidence']=dict(main_run_url='https://github.com/'+REPO+'/actions/runs/123',
             release_artifact={'id':11},beta_proof_artifact={'id':12},builds={})
        now=time.time()
        self.pin=dict(candidate_id=self.current['id'],session_run='456',nonce='test-only-nonce',expires_at=now+1000)
        (self.beta/a.LEASE_FILE).write_text(json.dumps(self.pin))
        self.provenance=dict(run_id='789',attempt=1,head_sha=SHA,actor=dict(login=ACTOR['login'],id=ACTOR['id']))
        self.record=dict(schema=1,kind='acceptance',repository=REPO,provenance=self.provenance,
                        candidate=self.current,pin=copy.deepcopy(self.pin),recorded_at=now,expires_at=now+1000,state='ready',
                        results=[dict(id=c['id'],status='passed',actual='TEST FIXTURE: simulated observation, not a real human pass') for c in self.current['cases']])

        binding = dict(run_id=self.provenance['run_id'],generation=1,state='ready')
        self.record['result_binding'] = binding
        (self.beta/a.LEASE_FILE).write_text(json.dumps(dict(self.pin,latest_result=binding)))

    def gate(self, record=None, current=None):
        a.gate(record or self.record,current or self.current,self.beta)

    def test_build_inventory_requires_all_mods_exact_jars_and_required_gametests(self):
        manifest = self.source/'mods/manifest.toml'
        manifest.write_text('[mods.example]\njar="example.jar"\ngametest=true\n')
        jar = self.source/'mods/example/build/libs/example.jar'
        jar.parent.mkdir(parents=True); jar.write_bytes(b'test fixture jar')
        path = self.source/'.release/build-evidence.json'
        entry = dict(build='passed', gametest='passed', jar_sha256=a.sha256(jar))
        good = dict(schema=1, mods={'example':entry})
        path.write_text(json.dumps(good)); self.assertEqual(a.build_evidence(self.source), good)
        bad = [dict(schema=1, mods={}), dict(schema=1, mods={'other':entry}),
               dict(schema=1, mods={'example':dict(entry, gametest='not-required')}),
               dict(schema=1, mods={'example':dict(entry, build='failed')}),
               dict(schema=1, mods={'example':dict(entry, jar_sha256='0'*64)})]
        for value in bad:
            path.write_text(json.dumps(value))
            with self.subTest(value=value), self.assertRaises(ValueError): a.build_evidence(self.source)

    def test_exact_candidate_and_required_fixture_results_validate(self):
        self.gate()
        self.assertGreater(len(self.current['cases']),1)

    def test_machine_results_are_separate_and_reauthenticated_at_gate(self):
        case_id = self.current['cases'][0]['id']
        proof = dict(run_id='999', artifact={'id': 33}, sha256='f'*64, covered=[case_id], gaps={})
        self.record['session_run'] = '456'
        self.record['automated_results'] = proof
        self.record['results'] = [r for r in self.record['results'] if r['id'] != case_id]
        with patch.object(a, 'machine_proof', return_value=proof) as reload:
            self.gate()
            reload.assert_called_once_with('999', self.current, '456', self.record['expires_at'])
        self.assertNotIn(case_id, {r['id'] for r in self.record['results']})
        with patch.object(a, 'machine_proof', side_effect=ValueError('artifact expired')):
            with self.assertRaisesRegex(ValueError, 'expired'): self.gate()
        with patch.object(a, 'machine_proof', return_value={**proof, 'sha256': '0'*64}):
            with self.assertRaisesRegex(ValueError, 'revoked or changed'): self.gate()

    def test_new_failed_or_interrupted_machine_attempt_revokes_old_ready_record(self):
        session = dict(self.record, kind='session')
        with a.machine_attempt(self.beta, session, '999') as first:
            completed = a.finish_machine(self.beta, session, first, 'passed')
        proof = dict(run_id='999', artifact={'id':33}, sha256='f'*64, covered=[], gaps={}, machine_binding=completed)
        self.record['session_run'] = '456'
        self.record['automated_results'] = proof
        with patch.object(a, 'machine_proof', return_value=proof): self.gate()
        with self.assertRaisesRegex(ValueError, 'new qualification failed'):
            with a.machine_attempt(self.beta, session, '1000'):
                # A process killed at this point leaves durable PENDING. It
                # already invalidates the previously ready acceptance record.
                with self.assertRaisesRegex(ValueError, 'Machine evidence superseded'):
                    self.gate()
                raise ValueError('new qualification failed')
        live = json.loads((self.beta/a.LEASE_FILE).read_text())
        self.assertEqual(live['latest_machine']['state'], 'failed')
        self.assertEqual(live['latest_machine']['generation'], 2)
        with self.assertRaisesRegex(ValueError, 'Machine evidence superseded'): self.gate()
        with self.assertRaisesRegex(ValueError, 'NEW session'):
            a.begin_machine(self.beta, session, '1001')

    def test_process_exit_leaves_pending_machine_generation_and_rejects_old_ready(self):
        session = dict(self.record, kind='session')
        with a.machine_attempt(self.beta, session, '999') as binding:
            completed = a.finish_machine(self.beta, session, binding, 'passed')
        self.record['automated_results'] = dict(run_id='999', machine_binding=completed)
        script = ("import json,os,sys; sys.path.insert(0,sys.argv[1]); import acceptance as a; "
                  "from pathlib import Path; session=json.load(sys.stdin); "
                  "attempt=a.machine_attempt(Path(sys.argv[2]),session,'1000'); attempt.__enter__(); os._exit(23)")
        result = subprocess.run([sys.executable, '-c', script, str(ROOT/'scripts/release'), str(self.beta)],
                                input=json.dumps(session), text=True, capture_output=True, timeout=10)
        self.assertEqual(result.returncode, 23, result.stderr)
        live = json.loads((self.beta/a.LEASE_FILE).read_text())
        self.assertEqual(live['latest_machine'], dict(run_id='1000', generation=2, state='pending'))
        with self.assertRaisesRegex(ValueError, 'Machine evidence superseded'): self.gate()

    def test_machine_pending_revokes_prior_all_manual_ready_too(self):
        session = dict(self.record, kind='session')
        self.gate()
        a.begin_machine(self.beta, session, '999')
        with self.assertRaisesRegex(ValueError, 'Machine evidence superseded'): self.gate()
        # Manual observations cannot implicitly waive a pending machine attempt.
        with self.assertRaisesRegex(ValueError, 'Machine evidence superseded'):
            a.verify_machine(self.beta, None)

    def test_machine_artifact_actual_bytes_and_workflow_id_are_verified(self):
        now = time.time()
        producer = workflow('999', a.machine.WORKFLOW, event='workflow_dispatch', workflow_id=88)
        document = dict(test_image=a.machine.QUALIFIED_TEST_IMAGE, schema=1, kind='exact-candidate-tests', repository=REPO, candidate_id=self.current['id'],
                        machine_binding=dict(run_id='999', generation=1, state='passed'), session_run='456', control_sha=SHA, run_id='999', attempt=1,
                        recorded_at=now-1, expires_at=now+100, policy_sha256=self.current['policy_sha256'], executions=[])
        def artifact(run_id, name, directory):
            self.assertEqual(name, 'automated-acceptance')
            (directory/'automated-acceptance.json').write_text(json.dumps(document))
            return dict(id=33, expires_at='2099-01-01T00:00:00Z')
        with patch.object(a, 'trusted_run', return_value=producer), patch.object(a, 'download', side_effect=artifact), \
             patch.object(a, 'api', return_value=dict(path=a.machine.WORKFLOW, id=88)) as identity:
            result = a.machine_proof('999', self.current, '456', self.record['expires_at'])
            self.assertEqual(result['covered'], [])
            self.assertEqual(len(result['sha256']), 64)
            identity.assert_called_once()
            producer['workflow_id'] = 99
            with self.assertRaisesRegex(ValueError, 'workflow identity'):
                a.machine_proof('999', self.current, '456', self.record['expires_at'])
            producer['workflow_id'] = 88
            document['expires_at'] = self.record['expires_at']+1
            with self.assertRaisesRegex(ValueError, 'session interval'):
                a.machine_proof('999', self.current, '456', self.record['expires_at'])

    def test_unknown_machine_gap_still_requires_actual_manual_result(self):
        self.record['session_run'] = '456'
        proof = dict(run_id='999', artifact={'id': 33}, sha256='f'*64, covered=[], gaps={})
        self.record['automated_results'] = proof
        self.record['results'] = []
        with patch.object(a, 'machine_proof', return_value=proof):
            with self.assertRaisesRegex(ValueError, 'Every required human case'): self.gate()

    def test_full_production_pending_java_is_not_hidden_by_latest_recipe(self):
        ids={c['id'] for c in self.current['cases']}
        self.assertIn('gameplay.mod-newhaven-core',ids)
        self.assertIn('gameplay.data',ids)
        self.assertIn('feedback.roundtrip',ids)
        self.assertEqual(self.current['pending']['action'],'restart-manual')

    def test_runtime_and_prebuilt_paths_have_mandatory_cases_without_model_help(self):
        paths=['mods-vendored/fork.jar','mods/newhaven-trees/build/libs/tree.jar','pack/worldgen/world.zip','unknown/runtime.bin']
        cases=a.human_cases({'shipping':paths})
        covered={p for case in cases for p in case['paths']}
        self.assertEqual(covered,set(paths))
        self.assertIn('worldgen.transition',{c['id'] for c in cases})
        self.assertIn('runtime.other',{c['id'] for c in cases})

    def test_changed_source_archive_client_runtime_generation_and_baseline_block(self):
        for key,value in [('source_sha','9'*40),('tree_sha','9'*40),('main_run','999'),('release_sha256','9'*64),
                          ('pack_sha256','9'*64),('client_payload_sha256','9'*64),('compatibility_key','9'*64),
                          ('beta_receipt_sha256','9'*64),('beta_generation',self.generation+1),
                          ('production_baseline_sha256','9'*64),('policy_sha256','9'*64),('observer_sha256','9'*64)]:
            changed=copy.deepcopy(self.current);changed[key]=value
            with self.subTest(key=key),self.assertRaisesRegex(ValueError,'superseded'):self.gate(current=changed)

    def test_cases_and_pending_classification_cannot_be_removed(self):
        for key,value in [('cases',[]),('pending',dict(self.current['pending'],shipping=[]))]:
            changed=copy.deepcopy(self.current);changed[key]=value
            with self.subTest(key=key),self.assertRaisesRegex(ValueError,'superseded'):self.gate(current=changed)

    def test_candidate_self_hash_and_pin_nonce_are_checked(self):
        changed=copy.deepcopy(self.current);changed['id']='0'*64
        record=copy.deepcopy(self.record);record['candidate']=changed
        with self.assertRaisesRegex(ValueError,'superseded'):self.gate(record,changed)
        self.pin['nonce']='changed';(self.beta/a.LEASE_FILE).write_text(json.dumps(self.pin))
        with self.assertRaisesRegex(ValueError,'pin differs'):self.gate()

    def test_missing_failed_pending_unknown_duplicate_and_forged_results_block(self):
        values=[None,[],self.record['results'][:-1],self.record['results']+[self.record['results'][0]],
                [dict(r,status='failed') for r in self.record['results']],
                [dict(r,actual='') for r in self.record['results']],
                [dict(r,tester='someone-else') for r in self.record['results']],
                [dict(r,status='waived') for r in self.record['results']],
                [dict(r,id='made-up') for r in self.record['results']]]
        for results in values:
            record=copy.deepcopy(self.record);record['results']=results
            with self.subTest(results=results),self.assertRaises(ValueError):self.gate(record)
        record=copy.deepcopy(self.record);record['state']='human-pending'
        with self.assertRaisesRegex(ValueError,'pending|revoked'):self.gate(record)

    def test_expired_future_and_overlong_validity_block(self):
        now=time.time()
        for start,end in [(now-2000,now-1),(now+30,now+50),(now,now+a.LIFETIME+1)]:
            record=dict(self.record,recorded_at=start,expires_at=end)
            with self.subTest(start=start),self.assertRaisesRegex(ValueError,'expired'):self.gate(record)
        self.pin['expires_at']=now-1;(self.beta/a.LEASE_FILE).write_text(json.dumps(self.pin))
        self.record['pin']=self.pin
        with self.assertRaisesRegex(ValueError,'expired'):self.gate()

    def test_active_lease_blocks_beta_replacement_but_expiry_and_explicit_release_invalidate(self):
        with self.assertRaisesRegex(ValueError,'pinned'):a.check_pin(self.beta)
        a.check_pin(self.beta,now=self.pin['expires_at']+1)
        (self.beta/a.LEASE_FILE).unlink()
        with self.assertRaisesRegex(ValueError,'released'):self.gate()

    def test_missing_production_baseline_and_mismatched_installed_beta_block(self):
        with self.assertRaisesRegex(ValueError,'baseline missing'):
            a.candidate(self.source,self.manifest,DIGEST,self.proof,self.beta_record,self.generation,None)
        for key,value in [('source_sha','0'*40),('run_id','999'),('container','new-haven')]:
            with self.subTest(key=key),self.assertRaisesRegex(ValueError,'Installed beta'):
                a.candidate(self.source,self.manifest,DIGEST,self.proof,dict(self.beta_record,**{key:value}),self.generation,self.production)

    def test_summary_is_pending_until_actual_results_and_escapes_human_text(self):
        record=dict(self.record,state='human-pending',results=[])
        text=a.summary(record)
        self.assertIn('PENDING — no human result',text)
        self.assertNotIn('Acceptance is ready',text)
        self.assertIn('full pending action',text)
        record=copy.deepcopy(self.record);record['results'][0]['actual']='<script>|fake\nheading'
        text=a.summary(record)
        self.assertNotIn('<script>',text);self.assertIn('&lt;script&gt;',text)
        self.assertIn('Not production authorization',text)

    def test_prepare_creates_only_pending_session_and_allows_no_replacement(self):
        (self.beta/a.LEASE_FILE).unlink()
        @contextmanager
        def snapshot(_):yield self.current,self.beta
        out=self.root/'prepared'
        with patch.object(a,'current_dispatch',return_value=self.provenance),patch.object(a,'snapshot',snapshot),\
             patch.object(sys,'argv',['acceptance.py','prepare','--run','123','--output',str(out)]),patch('sys.stdout',new_callable=io.StringIO):
            a.main()
        record=json.loads((out/'session.json').read_text())
        self.assertEqual(record['results'],[]);self.assertEqual(record['state'],'human-pending')
        self.assertEqual(record['provenance']['actor']['login'],'test-human')
        self.assertFalse((out/'acceptance.json').exists())
        with self.assertRaisesRegex(ValueError,'pinned'):a.check_pin(self.beta)

    def test_failed_fixture_results_are_retained_but_workflow_fails(self):
        @contextmanager
        def snapshot(_):yield self.current,self.beta
        session=dict(self.record,kind='session',results=[],state='human-pending')
        failed=[dict(r,status='failed') for r in self.record['results']]
        out=self.root/'failed'
        with patch.object(a,'current_dispatch',return_value=self.provenance),patch.object(a,'snapshot',snapshot),\
             patch.object(a,'load_record',return_value=session),patch.dict(os.environ,{'HUMAN_RESULTS':json.dumps(failed)}),\
             patch.object(sys,'argv',['acceptance.py','record','--run','123','--session','456','--output',str(out)]),\
             patch('sys.stdout',new_callable=io.StringIO),self.assertRaisesRegex(ValueError,'Failed human'):
            a.main()
        record=json.loads((out/'acceptance.json').read_text());self.assertEqual(record['state'],'human-failed')
        with self.assertRaises(ValueError):self.gate(record)

    def test_later_failure_revokes_old_pass_and_requires_new_prepare_and_full_retest(self):
        old = copy.deepcopy(self.record)
        self.gate(old)
        session = dict(self.record, kind='session', results=[],state='human-pending')
        @contextmanager
        def snapshot(_):
            with a.lease_lock(self.beta): yield self.current,self.beta
        failed = [dict(r,status='failed') for r in old['results']]
        provenance = dict(self.provenance,run_id='790')
        with patch.object(a,'current_dispatch',return_value=provenance),patch.object(a,'snapshot',snapshot), \
             patch.object(a,'load_record',return_value=session),patch.dict(os.environ,{'HUMAN_RESULTS':json.dumps(failed)}), \
             patch.object(sys,'argv',['acceptance.py','record','--run','123','--session','456','--output',str(self.root/'failure')]), \
             patch('sys.stdout',new_callable=io.StringIO),self.assertRaisesRegex(ValueError,'Failed human'):
            a.main()
        live = json.loads((self.beta/a.LEASE_FILE).read_text())['latest_result']
        self.assertEqual(live,dict(run_id='790',generation=2,state='human-failed'))
        with self.assertRaisesRegex(ValueError,'superseded|revoked'): self.gate(old)
        with a.lease_lock(self.beta), self.assertRaisesRegex(ValueError,'NEW session'):
            a.begin_result(self.beta,session,dict(provenance,run_id='791'))
        # Explicit fresh prepare identity; these remain simulated TEST results.
        with a.lease_lock(self.beta):
            a.clear_pin(self.beta,session)
            fresh_pin = dict(self.pin,nonce='fresh-test-session',session_run='800')
            (self.beta/a.LEASE_FILE).write_text(json.dumps(fresh_pin))
            fresh_session = dict(session,pin=fresh_pin)
            new = a.begin_result(self.beta,fresh_session,dict(provenance,run_id='801'))
            bound = a.finish_result(self.beta,fresh_session,new,'ready')
        fresh = dict(old,pin=fresh_pin,result_binding=bound,provenance=dict(provenance,run_id='801'))
        self.gate(fresh)
        with self.assertRaises(ValueError):self.gate(old)

    def test_interrupted_or_malformed_record_revokes_ready_before_result_parsing(self):
        session = dict(self.record,kind='session')
        with a.lease_lock(self.beta):
            binding = a.begin_result(self.beta,session,dict(self.provenance,run_id='790'))
        self.assertEqual(binding['state'],'human-pending')
        with self.assertRaisesRegex(ValueError,'superseded|revoked'):self.gate()
        with a.lease_lock(self.beta),self.assertRaisesRegex(ValueError,'NEW session'):
            a.begin_result(self.beta,session,dict(self.provenance,run_id='791'))

    def test_promotion_rejects_acceptance_before_any_runtime_mutation(self):
        archive=self.root/'release.tar.gz';archive.write_bytes(b'test archive fixture')
        proofpath=self.root/'proof.json';proofpath.write_text(json.dumps(self.proof))
        mutations=[]
        @contextmanager
        def remote(*_):
            def invoke(action,proof=None):
                if action=='observe':return self.production
                mutations.append(action)
            yield invoke
        def extract(_archive,target):shutil.copytree(self.source,target);return self.manifest
        def command(*args,**kwargs):
            if any(str(arg).endswith('/prod.sh') for arg in args):mutations.append('prod')
            return ''
        with patch.dict(os.environ,{'GH_TOKEN':'TEST-FIXTURE-NOT-A-CREDENTIAL','AUTHORIZED_SOURCE_SHA':SHA,'AUTHORIZED_RUN_ID':'123','NH_BETA_ROOT':str(self.beta)},clear=True),\
             patch.object(deliver,'extract',side_effect=extract),patch.object(deliver,'file_hash',return_value=DIGEST),\
             patch.object(deliver,'tree_hash',return_value='f'*64),patch.object(deliver,'pair',return_value=KEY),\
             patch.object(Path,'is_relative_to',return_value=True),patch.object(deliver,'beta_health'),\
             patch.object(deliver,'public_client',return_value=PACK),patch.object(deliver,'run',side_effect=command),\
             patch.object(deliver,'remote_stage',remote),patch.object(deliver.subprocess,'run',return_value=subprocess.CompletedProcess([],0)),\
             patch.object(a,'load_record',return_value=dict(self.record,results=[])),self.assertRaises(ValueError):
            deliver.deploy('prod',archive,proofpath,acceptance_run='789')
        self.assertEqual(mutations,[])

    def test_missing_authentication_stops_before_remote_staging(self):
        archive=self.root/'release.tar.gz';archive.write_bytes(b'test fixture')
        proofpath=self.root/'proof.json';proofpath.write_text(json.dumps(self.proof))
        def extract(_archive,target):shutil.copytree(self.source,target);return self.manifest
        with patch.dict(os.environ,{'GH_TOKEN':'TEST-FIXTURE','AUTHORIZED_SOURCE_SHA':SHA,'AUTHORIZED_RUN_ID':'123','NH_BETA_ROOT':str(self.beta)},clear=True),\
             patch.object(deliver,'extract',side_effect=extract),patch.object(deliver,'file_hash',return_value=DIGEST),\
             patch.object(deliver,'tree_hash',return_value='f'*64),patch.object(deliver,'pair',return_value=KEY),\
             patch.object(Path,'is_relative_to',return_value=True),patch.object(deliver,'beta_health'),\
             patch.object(deliver,'public_client',return_value=PACK),patch.object(deliver,'remote_stage') as stage,\
             patch.object(a,'load_record',side_effect=ValueError('No authenticated artifact')),self.assertRaisesRegex(ValueError,'authenticated'):
            deliver.deploy('prod',archive,proofpath)
        stage.assert_not_called()

    def simulate_promotion(self, *, rollback=False, ancestry=0):
        archive=self.root/'release.tar.gz';archive.write_bytes(b'test archive fixture')
        proofpath=self.root/'proof.json';proofpath.write_text(json.dumps(self.proof))
        mutations=[]
        @contextmanager
        def remote(*_):
            def invoke(action,proof=None):
                if action=='observe':return self.production
                mutations.append(action)
            yield invoke
        def extract(_archive,target):shutil.copytree(self.source,target);return self.manifest
        def command(*args,**kwargs):
            if any(str(arg).endswith('/prod.sh') for arg in args):mutations.append('prod')
            if any(str(arg).endswith('/require-empty.sh') for arg in args):mutations.append('empty-check')
            return ''
        with patch.dict(os.environ,{'GH_TOKEN':'TEST-FIXTURE','AUTHORIZED_SOURCE_SHA':SHA,'AUTHORIZED_RUN_ID':'123','NH_BETA_ROOT':str(self.beta),'NH_REQUIRE_EMPTY':'1'},clear=True),\
             patch.object(deliver,'extract',side_effect=extract),patch.object(deliver,'file_hash',return_value=DIGEST),\
             patch.object(deliver,'tree_hash',return_value='f'*64),patch.object(deliver,'pair',return_value=KEY),\
             patch.object(Path,'is_relative_to',return_value=True),patch.object(deliver,'beta_health'),\
             patch.object(deliver,'public_client',return_value=PACK),patch.object(deliver,'run',side_effect=command),\
             patch.object(deliver,'remote_stage',remote),patch.object(deliver,'retain_release'),\
             patch.object(deliver.subprocess,'run',return_value=subprocess.CompletedProcess([],ancestry)),\
             patch.object(a,'load_record',return_value=self.record):
            deliver.deploy('prod',archive,proofpath,rollback=rollback,acceptance_run='789')
        return mutations

    def test_valid_fixture_acceptance_reaches_existing_save_safe_path_and_releases_lease(self):
        self.assertEqual(self.simulate_promotion(),['empty-check','prod','record'])
        self.assertFalse((self.beta/a.LEASE_FILE).exists())

    def test_rollback_acknowledgement_is_still_required_even_with_acceptance(self):
        with self.assertRaisesRegex(ValueError,'requires --rollback'):self.simulate_promotion(ancestry=1)
        self.assertTrue((self.beta/a.LEASE_FILE).exists())
        self.assertEqual(self.simulate_promotion(ancestry=1,rollback=True),['empty-check','prod','record'])

    def test_changed_actual_production_baseline_blocks_a_previously_accepted_candidate(self):
        self.production['files']['mods/newhaven-core/src/main/java/FeedbackCommand.java']='7'*64
        with self.assertRaisesRegex(ValueError,'superseded'):self.simulate_promotion()
        self.assertTrue((self.beta/a.LEASE_FILE).exists())

    def test_delivery_and_acceptance_share_a_nonblocking_filesystem_lock(self):
        with a.lease_lock(self.beta):
            with self.assertRaisesRegex(ValueError,'holds the lock'):
                with a.lease_lock(self.beta):self.fail('concurrent lock unexpectedly acquired')
        with a.lease_lock(self.beta):pass

    def test_expired_cleanup_does_not_fail_completed_delivery_or_delete_another_session(self):
        pin=dict(self.pin,expires_at=time.time()-1)
        (self.beta/a.LEASE_FILE).write_text(json.dumps(pin))
        a.clear_pin(self.beta,dict(self.record,pin=pin))
        self.assertFalse((self.beta/a.LEASE_FILE).exists())
        replacement=dict(pin,nonce='replacement')
        (self.beta/a.LEASE_FILE).write_text(json.dumps(replacement))
        a.clear_pin(self.beta,dict(self.record,pin=pin))
        self.assertEqual(json.loads((self.beta/a.LEASE_FILE).read_text()),replacement)

    def test_disabled_automatic_production_reload_remains_a_noop_before_lock_or_artifact_io(self):
        with patch.dict(os.environ,{'NH_AUTO_RELOAD':''},clear=True),patch.object(a,'lease_lock') as lock,\
             patch.object(deliver,'extract') as extract,patch('sys.stdout',new_callable=io.StringIO):
            deliver.deploy('auto',self.root/'absent.tar.gz',self.root/'absent-proof.json')
        lock.assert_not_called();extract.assert_not_called()


class StreamedObserverTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name)/'runtime';self.root.mkdir()
        self.bin=Path(self.temp.name)/'bin';self.bin.mkdir()
        self.image='sha256:'+'a'*64
        docker=self.bin/'docker';docker.write_text('#!/bin/sh\nprintf "%s\\n" "'+self.image+'"\n');docker.chmod(0o700)
        self.data=self.root/'pack/runtime.bin';self.data.parent.mkdir();self.data.write_bytes(b'fixture runtime')
        self.record=dict(schema=1,container='new-haven',image_id=self.image,observed_paths=['pack'],
                         observed={'pack/runtime.bin':a.sha256(self.data)},files={'pack/runtime.bin':a.sha256(self.data)})
        self.receipt=self.root/'.newhaven-runtime.json'

    def observe(self,record=None):
        self.receipt.write_text(json.dumps(record or self.record))
        return subprocess.run([sys.executable,'-B','-',str(self.root)],input=a.observer_source(),
            env=dict(os.environ,PATH=str(self.bin)+os.pathsep+os.environ['PATH']),text=True,capture_output=True)

    def test_observer_runs_without_installed_modules_and_writes_no_target_files(self):
        result=self.observe()
        before={str(p.relative_to(self.root)):p.read_bytes() for p in self.root.rglob('*') if p.is_file()}
        self.assertEqual(result.returncode,0,result.stderr)
        observed=json.loads(result.stdout)
        flags=observed.pop('_consumer_preflight')
        self.assertTrue(all(type(value) is bool for value in flags.values()))
        self.assertEqual(observed,self.record)
        self.assertFalse((self.root/'scripts').exists())
        self.assertEqual(self.observe().returncode,0)
        after={str(p.relative_to(self.root)):p.read_bytes() for p in self.root.rglob('*') if p.is_file()}
        self.assertEqual(before,after)

    def test_negative_drift_image_missing_and_unsafe_path_cases_fail(self):
        wrong=[dict(self.record,observed={'pack/runtime.bin':'0'*64}),
               dict(self.record,image_id='sha256:'+'b'*64),dict(self.record,container='attacker'),
               dict(self.record,observed_paths=['missing']),dict(self.record,observed_paths=['/etc']),
               dict(self.record,observed_paths=['../outside']),dict(self.record,observed_paths=['pack/../pack']),
               dict(self.record,observed_paths=[])]
        for record in wrong:
            with self.subTest(record=record):self.assertNotEqual(self.observe(record).returncode,0)
        self.data.unlink();self.data.symlink_to(self.bin/'docker')
        self.assertNotEqual(self.observe().returncode,0)
        self.data.unlink();self.data.parent.rmdir();self.data.parent.symlink_to(self.bin,target_is_directory=True)
        self.assertNotEqual(self.observe().returncode,0)

    def test_streamed_payload_has_exact_trusted_source_and_ssh_has_no_staging(self):
        import inspect
        import runtime
        from plan import hash_bytes,fingerprint
        payload=a.observer_source()
        for primitive in (runtime.hashes,runtime.observed,hash_bytes,fingerprint):
            self.assertIn(inspect.getsource(primitive),payload)
        env=dict(PROD_HOST='host',PROD_USER='operator',PROD_ROOT='/opt/new-haven',NH_SSH_KEY='/key',NH_KNOWN_HOSTS='/hosts')
        with patch.object(a.subprocess,'run',return_value=subprocess.CompletedProcess([],0,json.dumps(self.record),'')) as run:
            self.assertEqual(a.observed_production(env),self.record)
        args,kwargs=run.call_args
        self.assertEqual(args[0][-1],'python3 -B - /opt/new-haven')
        self.assertEqual(kwargs['input'],payload)
        self.assertTrue(kwargs['check'])
        for forbidden in ('mktemp','tar ','remote-entry.py',' > ','scp '):self.assertNotIn(forbidden,args[0][-1])


class ProvenanceTests(unittest.TestCase):
    def test_trusted_main_workflow_run_and_authenticated_user_are_required(self):
        def api(_):return workflow()
        with patch.object(a,'api',side_effect=api):
            self.assertEqual(a.trusted_run('456',a.WORKFLOW)['id'],456)
        for changes in [dict(path='other.yml'),dict(event='pull_request'),dict(head_branch='feature'),
                        dict(repository={'full_name':'attacker/fork'}),dict(head_repository={'full_name':'attacker/fork'}),
                        dict(conclusion='failure'),dict(status='in_progress'),dict(run_attempt=2)]:
            with self.subTest(changes=changes),patch.object(a,'api',return_value=workflow(**changes)),self.assertRaises(ValueError):
                a.trusted_run('456',a.WORKFLOW)

    def test_bot_forged_trigger_and_read_only_actor_cannot_submit_passes(self):
        for value in [workflow(actor=dict(ACTOR,type='Bot')),workflow(triggering_actor=dict(ACTOR,id=5678))]:
            with self.assertRaises(ValueError):a.actor_for(value)
        for permission in ['read','triage','none']:
            with patch.object(a,'api',return_value=dict(permission=permission,user={'id':ACTOR['id']})),self.assertRaises(ValueError):
                a.actor_for(workflow())
        with patch.object(a,'api',return_value=dict(permission='write',user={'id':999})),self.assertRaises(ValueError):a.actor_for(workflow())

    def test_current_dispatch_uses_authenticated_context_not_submitted_identity(self):
        env=dict(GITHUB_EVENT_NAME='workflow_dispatch',GITHUB_REF='refs/heads/main',GITHUB_RUN_ID='456',GITHUB_ACTOR='test-human',GITHUB_ACTOR_ID='1234',GITHUB_SHA=SHA,GITHUB_RUN_ATTEMPT='1')
        def api(path):return dict(permission='write',user={'id':1234}) if path.endswith('/permission') else workflow()
        with patch.object(a,'api',side_effect=api),patch.dict(os.environ,env,clear=True):self.assertEqual(a.current_dispatch()['actor']['id'],1234)
        for key,value in [('GITHUB_ACTOR','other'),('GITHUB_ACTOR_ID','999'),('GITHUB_REF','refs/heads/pr'),('GITHUB_SHA','0'*40),('GITHUB_RUN_ATTEMPT','2')]:
            with self.subTest(key=key),patch.object(a,'api',side_effect=api),patch.dict(os.environ,{**env,key:value},clear=True),self.assertRaises(ValueError):a.current_dispatch()

    def test_missing_expired_and_ambiguous_artifacts_never_download(self):
        future=time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime(time.time()+1000))
        valid=dict(id=1,name='candidate-acceptance',expired=False,expires_at=future)
        for rows in [[],[dict(valid,expired=True)],[valid,valid],[dict(valid,expires_at='2020-01-01T00:00:00Z')]]:
            with self.subTest(rows=rows),patch.object(a,'api',return_value={'artifacts':rows}),patch.object(a.subprocess,'run') as run,self.assertRaises(ValueError):
                a.download('456','candidate-acceptance',Path('/unused'))
            run.assert_not_called()

    def test_forged_record_actor_and_source_are_rejected_despite_successful_run(self):
        actor=dict(login='test-human',id=1234)
        for change in [{'actor':dict(login='forged',id=999)},{'run_id':'999'},{'head_sha':'0'*40}]:
            provenance=dict(run_id='456',attempt=1,head_sha=SHA,actor=actor);provenance.update(change)
            record=dict(schema=1,kind='acceptance',repository=REPO,provenance=provenance,recorded_at=time.time(),expires_at=time.time()+100)
            def download(_run,_name,path):
                (path/'acceptance.json').write_text(json.dumps(record))
            with self.subTest(change=change),patch.object(a,'trusted_run',return_value=workflow()),patch.object(a,'actor_for',return_value=actor),patch.object(a,'download',side_effect=download),self.assertRaisesRegex(ValueError,'Forged'):
                a.load_record('456','acceptance')

    def test_workflows_keep_production_intent_exact_artifacts_and_two_concurrency_gates(self):
        import yaml
        prod=yaml.safe_load((ROOT/'.github/workflows/promote.yml').read_text())
        human=yaml.safe_load((ROOT/a.WORKFLOW).read_text())
        trigger=human.get('on',human.get(True))
        self.assertEqual(set(trigger),{'workflow_dispatch'})
        self.assertEqual(prod['concurrency']['group'],'production')
        self.assertEqual(prod['jobs']['promote']['concurrency']['group'],human['concurrency']['group'])
        steps=prod['jobs']['promote']['steps']
        self.assertEqual({s['with']['name'] for s in steps if s.get('uses','').startswith('actions/download-artifact')},{'release','beta-proof'})
        command=next(s['run'] for s in steps if '--receipt' in s.get('run',''))
        self.assertIn('--acceptance-run "$NH_ACCEPTANCE_RUN_ID"',command)
        self.assertIn('--rollback',command)
        self.assertIn('NH_REQUIRE_EMPTY',prod['jobs']['promote']['env'])
        self.assertEqual(human['permissions'],{'contents':'read','actions':'read'})


if __name__=='__main__':unittest.main()
