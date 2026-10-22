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


class FeedbackProofTests(unittest.TestCase):
    def setUp(self):
        self.current=dict(source_sha='a'*40,main_run='100',release_sha256='b'*64,compatibility_key='c'*64,
            core_implementation=dict(jar_sha256='d'*64,classHashes={'fixture.class':'e'*64},input_count=1,inputs_sha256='f'*64))
        event='12345678-1234-1234-1234-123456789abc'
        marker='<!-- newhaven-feedback:'+hashlib.sha256(('beta:'+event).encode()).hexdigest()+' -->'
        self.workflow=dict(id=123,workflow_id=88,head_sha='a'*40,run_attempt=1,
            created_at=time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime(time.time()-60)))
        self.result=dict(schema=1,kind='synthetic-feedback-canary',mode='github',source_sha='a'*40,run_id='123',attempt='1',
            canary_id='fbc-123-1-aabbccdd',candidate_run='100',complete=True,human_acceptance=False,
            results=[dict(id=id,status='passed',assertions=['Fixture measured assertion']) for id in f.CASES],
            implementation_identity=dict(self.current['core_implementation'],basis='archived-release-jar-and-matching-source',source_sha='a'*40,run_id='100'),
            core_runtime=dict(eventId=event,classCount=1,classSource='fixture:class-resources',phase='submitted'),
            synthetic_event_marker=marker,node_version='v22.23.3',issue_number=1,comment_id=2,cleanup_disposition='verified',cleanup_passed=True)
        self.runner=dict(schema=1,kind='synthetic-feedback-canary-runner',source_sha='a'*40,mode='github',exit=0,container_cleanup=True,
            image='sha256:'+'e'*64,candidate={k:self.current[k] for k in ['source_sha','release_sha256','compatibility_key']},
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


if __name__=='__main__':unittest.main()
