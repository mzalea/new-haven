"""Actual helper→typed producer→consumer binding over real stage/FIFO fixtures."""
import copy
import json
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/release'))
import acceptance_runtime as runtime
import beta_feedback_probe as helper
import machine_acceptance as machine
from plan import fingerprint
import test_beta_feedback_probe as probe_fixture


class RuntimeEvidenceTests(unittest.TestCase):
    def setUp(self):
        f = probe_fixture.BetaFeedbackProbeTests('test_success_observes_reader_and_exact_inputs_without_data_or_credential_access')
        f.setUp(); self.addCleanup(f.doCleanups); self.fixture = f
        self.current = dict(test_image=machine.QUALIFIED_TEST_IMAGE, id='fixture-candidate', source_sha=f.manifest['source_sha'], main_run='123',
            release_sha256=f.archive, beta_generation=f.receipt.stat().st_mtime_ns,
            beta_receipt_sha256=fingerprint(f.record), policy_sha256='f'*64,
            pending_files={helper.OVERLAY:f.manifest['files'][helper.OVERLAY]},
            cases=[dict(id='gameplay.runtime', paths=[helper.OVERLAY])])
        self.spec = dict(inputs=f.manifest['files'], assertions=runtime.ASSERTIONS,
                         implementation_sha256=machine.digest(f.manifest['files']))

    def execute(self):
        f = self.fixture
        with patch.object(helper.subprocess, 'check_output', return_value=json.dumps([f.info])):
            return runtime.execute(f.source, self.current, f.beta, self.spec)

    def test_real_fifo_stage_and_canonical_receipt_reach_typed_consumer(self):
        row = self.execute()
        self.assertEqual(row['evidence']['beta_receipt_sha256'], self.current['beta_receipt_sha256'])
        self.assertNotEqual(row['evidence']['beta_receipt_bytes_sha256'], self.current['beta_receipt_sha256'])
        import time
        now = time.time()
        document = dict(test_image=machine.QUALIFIED_TEST_IMAGE, schema=1, kind='exact-candidate-tests', repository='fixture/repo', candidate_id=self.current['id'],
            session_run='456', control_sha=self.current['source_sha'], run_id='999', attempt=1, recorded_at=now-1,
            expires_at=now+30, policy_sha256='f'*64, executions=[row],
            machine_binding=dict(run_id='999', generation=1, state='passed'))
        registry = {'gameplay.runtime':dict(paths=self.current['pending_files'], executions={runtime.ID:self.spec})}
        with patch.object(machine, 'CONTRACTS', registry):
            covered, gaps = machine.validate(document, self.current, '456', dict(id=999,head_sha=self.current['source_sha'],run_attempt=1), 'fixture/repo')
        self.assertEqual(covered, ['gameplay.runtime']); self.assertEqual(gaps, {})

    def test_stale_archive_generation_receipt_or_input_cannot_be_echoed_as_success(self):
        measured = self.execute()['evidence']
        for key, value in dict(source_sha='0'*40, main_run='999', archive_sha256='0'*64,
                               beta_generation=0, beta_receipt_sha256='0'*64, inputs={}, credentials_read=True).items():
            bad = copy.deepcopy(measured); bad[key] = value
            with self.subTest(key=key), patch.object(runtime, 'probe', return_value=bad), self.assertRaises(ValueError):
                runtime.execute(self.fixture.source, self.current, self.fixture.beta, self.spec)

    def test_missing_reader_does_not_produce_execution(self):
        f = self.fixture
        f.fifo.rename(f.data/'old-reader-inode')
        import os
        os.mkfifo(f.fifo, 0o660)
        with self.assertRaises(OSError): self.execute()

    def test_record_cannot_claim_command_bytes_or_missing_reader(self):
        measured = self.execute()['evidence']
        measured['fifo']['bytes_written'] = 1
        with self.assertRaises(ValueError): runtime.validate_observation(measured, self.current, self.spec['inputs'])
        measured['fifo']['bytes_written'] = 0; measured['fifo']['reader_present'] = False
        with self.assertRaises(ValueError): runtime.validate_observation(measured, self.current, self.spec['inputs'])


if __name__ == '__main__': unittest.main()
