"""External proof fixtures are synthetic unit data, never actual GitHub acceptance."""
import copy
import hashlib
import json
from pathlib import Path
import sys
import time
import unittest
from unittest.mock import patch

ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'scripts/release'))
import acceptance_feedback as f
import acceptance as a
import machine_acceptance as m


class FeedbackProofTests(unittest.TestCase):
    def setUp(self):
        self.current=dict(test_image=m.QUALIFIED_TEST_IMAGE,source_sha='a'*40,main_run='100',release_sha256='b'*64,compatibility_key='c'*64,
            core_implementation=dict(jar_sha256='d'*64,classHashes={'fixture.class':'e'*64},input_scope='complete-app-mod-control-source-v2',inputs={'fixture/source':'e'*64},input_count=1,inputs_sha256='f'*64))
        event='12345678-1234-1234-1234-123456789abc'
        marker='<!-- newhaven-feedback:'+hashlib.sha256(('beta:'+event).encode()).hexdigest()+' -->'
        self.workflow=dict(id=123,workflow_id=88,head_sha='a'*40,run_attempt=1,
            created_at=time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime(time.time()-60)))
        self.result=dict(schema=1,kind='synthetic-feedback-canary',mode='github',source_sha='a'*40,run_id='123',attempt='1',
            canary_id='fbc-123-1-aabbccdd',candidate_run='100',complete=True,human_acceptance=False,
            results=[dict(id=id,status='passed',assertions=['Fixture measured assertion']) for id in f.CASES],
            implementation_identity=dict(self.current['core_implementation'],schema=2,basis='archived-release-jar-and-matching-source',source_sha='a'*40,run_id='100'),
            core_runtime=dict(eventId=event,classCount=1,classSource='fixture:class-resources',phase='submitted'),
            synthetic_event_marker=marker,node_version='v22.23.3',issue_number=1,comment_id=2,cleanup_disposition='verified',cleanup_passed=True)
        self.runner=dict(schema=1,kind='synthetic-feedback-canary-runner',source_sha='a'*40,mode='github',exit=0,container_cleanup=True,
            image=m.QUALIFIED_TEST_IMAGE,candidate={k:self.current[k] for k in ['source_sha','release_sha256','compatibility_key']},
            history=dict(history_head_sha='a'*40),production_enabled=False,human_acceptance=False)
        self.runner['candidate']['run']='100'

    def validate(self): f.validate_reports(self.result,self.runner,self.current,self.workflow)

    def test_exact_external_class_resources_and_all_scenarios_are_required(self): self.validate()

    def test_local_http_prose_or_local_build_never_satisfies_real_transport(self):
        for key,value in [('mode','local-http'),('candidate_run',None),('complete',False),('cleanup_passed',False),('run_id','local')]:
            with self.subTest(key=key):
                old=self.result[key];self.result[key]=value
                with self.assertRaises(ValueError):self.validate()
                self.result[key]=old
        self.result['implementation_identity']['basis']='local-clean-build-NOT-released-artifact'
        with self.assertRaises(ValueError): self.validate()

    def test_class_resource_drift_or_missing_scenario_rejected(self):
        self.result['implementation_identity']['classHashes']={'fixture.class':'0'*64}
        with self.assertRaises(ValueError):self.validate()
        self.result['implementation_identity']['classHashes']=self.current['core_implementation']['classHashes']
        self.result['results'].pop()
        with self.assertRaises(ValueError):self.validate()

    def test_package_harness_preload_and_build_identity_cannot_be_omitted(self):
        for path in ['server/discord-bot/package.json','server/discord-bot/test/canary/harness.ts',
                     'server/discord-bot/test/canary/transport.mjs','scripts/feedback-canary/run.py',
                     'mods/newhaven-core/gradlew','mods/gooddog/gradle/wrapper/gradle-wrapper.properties']:
            self.assertIn(path,f.REQUIRED_INPUTS)
            self.assertTrue(f.execution_input(path))
        self.result['implementation_identity']['inputs']={}
        with self.assertRaises(ValueError):self.validate()

    def test_actual_archive_resource_and_full_input_identity_changes_with_harness(self):
        import tempfile,zipfile
        with tempfile.TemporaryDirectory() as temp:
            source=Path(temp);files={}
            for name in f.REQUIRED_INPUTS:
                path=source/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(b'fixture')
                files[name]=hashlib.sha256(path.read_bytes()).hexdigest()
            name='mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar'
            jar=source/name;jar.parent.mkdir(parents=True)
            with zipfile.ZipFile(jar,'w') as archive:
                for cls in ('FeedbackCommand','FeedbackInbox','FeedbackLocalJournal','PackEvents','PlayerEventPublisher','NewHavenCoreConfig','FeedbackJourneyGameTests'):
                    archive.writestr('com/newhaven/core/'+cls+'.class',b'unit fixture resource bytes')
            files[name]=hashlib.sha256(jar.read_bytes()).hexdigest()
            original=f.core_identity(source,dict(files=files))
            # Cross-owner integration: execute the actual reviewed schema2 producer,
            # then pass its identity through the real acceptance adapter.
            import importlib.util,tarfile
            spec=importlib.util.spec_from_file_location('feedback_candidate_producer',ROOT/'scripts/feedback-canary/candidate.py')
            producer=importlib.util.module_from_spec(spec);spec.loader.exec_module(producer)
            manifest=dict(files=files,source_sha=self.current['source_sha'],run_id=self.current['main_run'])
            release=source/'fixture.tar'
            with tarfile.open(release,'w') as archive:
                archive.add(jar,arcname=name)
            actual=producer.identity(release,manifest,source)
            self.current['core_implementation']=original
            self.result['implementation_identity']=actual
            self.result['core_runtime']['classCount']=len(original['classHashes'])
            self.validate()
            for changed_path in ('server/discord-bot/package.json','server/discord-bot/test/canary/harness.ts',
                                 'server/discord-bot/test/canary/transport.mjs','scripts/feedback-canary/run.py'):
                path=source/changed_path;before=path.read_bytes();path.write_bytes(b'changed candidate harness')
                with self.assertRaises(ValueError):producer.identity(release,manifest,source)
                path.write_bytes(before)
            extra=source/'server/discord-bot/test/canary/unreviewed.ts';extra.write_bytes(b'extra')
            with self.assertRaises(ValueError):producer.identity(release,manifest,source)
            extra.unlink()
            missing=source/'server/discord-bot/test/canary/harness.ts'
            previous=missing.read_bytes();missing.unlink()
            with self.assertRaises(ValueError):producer.identity(release,manifest,source)
            missing.write_bytes(previous)

            harness='server/discord-bot/test/canary/transport.mjs'
            (source/harness).write_bytes(b'changed actual preload source')
            files[harness]=hashlib.sha256((source/harness).read_bytes()).hexdigest()
            changed=f.core_identity(source,dict(files=files))
            self.assertNotEqual(original['inputs_sha256'],changed['inputs_sha256'])
            self.assertEqual(original['classHashes'],changed['classHashes'])
            del files[harness]
            with self.assertRaisesRegex(ValueError,'complete candidate'):f.core_identity(source,dict(files=files))

    def test_cleanup_runner_or_candidate_substitution_rejects(self):
        for key,value in [('exit',1),('container_cleanup',False),('candidate',{}),('production_enabled',True)]:
            with self.subTest(key=key):
                old=self.runner[key];self.runner[key]=value
                with self.assertRaises(ValueError):self.validate()
                self.runner[key]=old

    def test_real_artifact_bytes_and_newer_failed_attempt_revocation(self):
        def api(path):
            if '/runs?' in path:return {'workflow_runs':[dict(id=123,run_number=10,head_sha='a'*40)]}
            return dict(id=88,path=f.WORKFLOW)
        def download(run,name,directory):
            (directory/'result.json').write_text(json.dumps(self.result))
            (directory/'runner-evidence.json').write_text(json.dumps(self.runner))
            return dict(id=22,expires_at='2099-01-01T00:00:00Z')
        with patch.object(a,'trusted_run',return_value=self.workflow),patch.object(a,'api',side_effect=api),patch.object(a,'download',side_effect=download):
            proof=f.load('123',self.current)
            self.assertEqual(set(proof['hashes']),{'result.json','runner-evidence.json'})
            def newer(path):
                if '/runs?' in path:return {'workflow_runs':[dict(id=124,run_number=11,head_sha='a'*40,status='completed',conclusion='failure'),dict(id=123,run_number=10,head_sha='a'*40)]}
                return dict(id=88,path=f.WORKFLOW)
            with patch.object(a,'api',side_effect=newer),self.assertRaisesRegex(ValueError,'newer qualification'):
                f.load('123',self.current)


    def test_changed_test_container_rejected_even_with_matching_candidate(self):
        self.runner['image']='sha256:'+'f'*64
        with self.assertRaises(ValueError):self.validate()
        self.current['test_image']=self.runner['image']
        with self.assertRaises(ValueError):self.validate()


if __name__=='__main__':unittest.main()
