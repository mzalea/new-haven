"""Machine fixtures are executable policy tests, never release acceptance."""
import copy
import sys
import time
from pathlib import Path
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]/'release'))
import machine_acceptance as m


class MachineEvidenceTests(unittest.TestCase):
    def setUp(self):
        self.now = time.time()
        self.spec = dict(assertions=['actual-roundtrip', 'private-owner'], inputs={'scripts/tests/journey.py': 'b'*64})
        self.spec['implementation_sha256'] = m.digest(self.spec['inputs'])
        self.contract = {'feedback.roundtrip': dict(paths={'server/discord-bot/src/feedback.ts': 'a'*64}, executions={'feedback.journey': self.spec})}
        self.candidate = dict(test_image=m.QUALIFIED_TEST_IMAGE, id='candidate', source_sha='c'*40, policy_sha256='d'*64,
                              pending_files={'server/discord-bot/src/feedback.ts': 'a'*64},
                              cases=[dict(id='feedback.roundtrip', paths=['server/discord-bot/src/feedback.ts'])])
        self.run = dict(id=123, head_sha='c'*40, run_attempt=1)
        self.document = dict(test_image=m.QUALIFIED_TEST_IMAGE, schema=1, kind='exact-candidate-tests', repository='test/repo', candidate_id='candidate',
                             machine_binding=dict(run_id='123', generation=1, state='passed'), session_run='456', control_sha='c'*40, run_id='123', attempt=1,
                             recorded_at=self.now-10, expires_at=self.now+100, policy_sha256='d'*64,
                             executions=[dict(id='feedback.journey', status='passed', cleanup='passed', **self.spec)])
        self.patcher = patch.object(m, 'CONTRACTS', self.contract); self.patcher.start(); self.addCleanup(self.patcher.stop)

    def validate(self):
        return m.validate(self.document, self.candidate, '456', self.run, 'test/repo', self.now)

    def test_exact_real_execution_contract_covers_case(self):
        self.assertEqual(self.validate(), (['feedback.roundtrip'], {}))

    def test_each_binding_mismatch_rejects(self):
        for key, value in dict(schema=True, kind='human', repository='other/repo', candidate_id='old', session_run='999',
                               control_sha='e'*40, run_id='999', attempt=2, policy_sha256='e'*64).items():
            with self.subTest(key=key):
                old = self.document[key]; self.document[key] = value
                with self.assertRaises(ValueError): self.validate()
                self.document[key] = old

    def test_failed_missing_assertion_mocked_transport_or_cleanup_rejects(self):
        for key, value in dict(status='failed', cleanup='failed', assertions=['mocked-roundtrip'], inputs={}, implementation_sha256='f'*64).items():
            with self.subTest(key=key):
                original = copy.deepcopy(self.document['executions'][0]); self.document['executions'][0][key] = value
                with self.assertRaises(ValueError): self.validate()
                self.document['executions'][0] = original

    def test_missing_execution_leaves_gap_and_duplicates_reject(self):
        self.document['executions'] = []
        covered, gaps = self.validate(); self.assertFalse(covered); self.assertIn('feedback.roundtrip', gaps)
        self.document['executions'] = [dict(id='feedback.journey', status='passed', cleanup='passed', **self.spec)]*2
        with self.assertRaises(ValueError): self.validate()

    def test_changed_deleted_or_unknown_path_stays_manual(self):
        for path, sha in [('server/discord-bot/src/feedback.ts', 'f'*64), ('server/discord-bot/src/feedback.ts', None), ('unknown/runtime', 'a'*64)]:
            with self.subTest(path=path, sha=sha):
                self.candidate['cases'][0]['paths'] = [path]
                self.candidate['pending_files'][path] = sha
                self.assertFalse(self.validate()[0])

    def test_partial_coverage_does_not_close_case(self):
        self.candidate['cases'][0]['paths'].append('unknown/runtime')
        self.candidate['pending_files']['unknown/runtime'] = 'f'*64
        self.assertFalse(self.validate()[0])

    def test_expiry_nan_future_and_long_lifetime_reject(self):
        for start, expiry in [(self.now-20, self.now-1), (self.now+1, self.now+10), (float('nan'), self.now+1), (self.now-10, self.now+15000)]:
            self.document.update(recorded_at=start, expires_at=expiry)
            with self.assertRaises(ValueError): self.validate()

    def test_wrong_pending_or_untyped_machine_generation_rejects(self):
        for binding in [None, {}, dict(run_id='999', generation=1, state='passed'),
                        dict(run_id='123', generation=1, state='pending'),
                        dict(run_id='123', generation=True, state='passed')]:
            self.document['machine_binding'] = binding
            with self.subTest(binding=binding), self.assertRaises(ValueError): self.validate()

    def test_unknown_registry_discharge_nothing(self):
        with patch.object(m, 'CONTRACTS', {}):
            self.document['executions'] = []
            self.assertFalse(self.validate()[0])

    def test_registry_invalid_digest_or_traversal_rejected(self):
        self.spec['implementation_sha256'] = 'f'*64
        with self.assertRaises(ValueError): self.validate()
        self.spec['implementation_sha256'] = m.digest(self.spec['inputs'])
        self.contract['feedback.roundtrip']['paths'] = {'../unsafe': 'a'*64}
        with self.assertRaises(ValueError): self.validate()


    def test_changed_test_container_rejected_on_revalidation(self):
        self.document['test_image'] = 'sha256:'+'f'*64
        with self.assertRaises(ValueError): self.validate()
        self.candidate['test_image'] = self.document['test_image']
        with self.assertRaises(ValueError): self.validate()


    def test_checked_in_literal_registry_matches_actual_source_bytes(self):
        # Exercise the real checked-in contract, independent of setUp's fixture.
        import hashlib,json
        contracts=json.loads(m.COVERAGE.read_text())
        for case_id,contract in contracts.items():
            for kind,paths in [('paths',contract['paths'])]+[(name,spec['inputs']) for name,spec in contract['executions'].items()]:
                for path,expected in paths.items():
                    with self.subTest(case=case_id,kind=kind,path=path):
                        actual=m.ROOT/path
                        if expected is None:
                            self.assertFalse(actual.exists())
                        else:
                            self.assertFalse(actual.is_symlink())
                            self.assertEqual(hashlib.sha256(actual.read_bytes()).hexdigest(),expected)


if __name__ == '__main__':
    unittest.main()
