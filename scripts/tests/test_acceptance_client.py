"""Client compatibility/invariance fixtures never claim Microsoft authentication."""
import hashlib
import json
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/release'))
import acceptance_client as client
import beta_feedback_probe as helper
from plan import fingerprint
import test_beta_feedback_probe as probe_fixture


class ClientInvariantTests(unittest.TestCase):
    def setUp(self):
        f = probe_fixture.BetaFeedbackProbeTests('test_success_observes_reader_and_exact_inputs_without_data_or_credential_access')
        f.setUp(); self.addCleanup(f.doCleanups); self.fixture=f
        worker = dict(f.manifest['files'])
        config = f.source/'server/compose.yml'; config.write_text('ONLINE_MODE: "true"\n')
        sha = hashlib.sha256(config.read_bytes()).hexdigest(); f.manifest['files']['server/compose.yml']=sha
        f.proof.update(schema=1,client_join='passed',compatibility_key='e'*64,pack_sha256='d'*64,trusted_main_run='123')
        f.receipt.write_text(json.dumps(f.record)); f.provenance['files']=worker
        (f.stage/'provenance.json').write_text(json.dumps(f.provenance))
        (f.source/'release.json').write_text(json.dumps(f.manifest))
        self.current=dict(source_sha=f.manifest['source_sha'],main_run='123',release_sha256=f.archive,
            beta_generation=f.receipt.stat().st_mtime_ns,beta_receipt_sha256=fingerprint(f.record),
            compatibility_key='e'*64,pack_sha256='d'*64,auth_config_files={'server/compose.yml':sha})
        self.spec=dict(inputs=f.manifest['files'],assertions=client.ASSERTIONS,implementation_sha256='f'*64)

    def execute(self):
        f=self.fixture
        with patch.object(helper.subprocess,'check_output',return_value=json.dumps([f.info])):
            return client.execute(f.source,self.current,f.beta,self.spec)

    def test_actual_tracked_config_and_required_join_are_distinct_from_microsoft_auth(self):
        row=self.execute()
        self.assertEqual(row['evidence']['client_join'],'passed')
        self.assertFalse(row['evidence']['microsoft_auth_tested'])
        self.assertEqual(row['evidence']['auth_config_files'],self.current['auth_config_files'])

    def test_changed_added_or_removed_auth_config_does_not_become_invariant(self):
        f=self.fixture; config=f.source/'server/compose.yml'
        config.write_text('ONLINE_MODE: "false"\n')
        with self.assertRaisesRegex(ValueError,'config changed'): self.execute()
        config.write_text('ONLINE_MODE: "true"\n')
        extra=f.source/'client/config/auth.json'; extra.parent.mkdir(parents=True); extra.write_text('{}')
        f.manifest['files']['client/config/auth.json']=hashlib.sha256(extra.read_bytes()).hexdigest()
        (f.source/'release.json').write_text(json.dumps(f.manifest))
        with self.assertRaisesRegex(ValueError,'config changed'): self.execute()
        del f.manifest['files']['server/compose.yml']
        (f.source/'release.json').write_text(json.dumps(f.manifest))
        with self.assertRaisesRegex(ValueError,'config changed'): self.execute()

    def test_missing_required_join_or_wrong_compatibility_is_not_accepted(self):
        f=self.fixture
        for key,value in [('client_join','failed'),('compatibility_key','0'*64)]:
            old=f.proof[key]; f.proof[key]=value
            f.receipt.write_text(json.dumps(f.record)); self.current['beta_receipt_sha256']=fingerprint(f.record)
            with self.subTest(key=key),self.assertRaisesRegex(ValueError,'join proof differs'): self.execute()
            f.proof[key]=old

    def test_missing_live_online_mode_cannot_be_replaced_by_invariant_text(self):
        f=self.fixture; f.info['Config']['Env'][3]='ONLINE_MODE=false'
        with self.assertRaisesRegex(ValueError,'online-mode'): self.execute()


if __name__ == '__main__': unittest.main()
