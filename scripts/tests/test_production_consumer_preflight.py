import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch, MagicMock
import urllib.error

sys.path.insert(0,str(Path(__file__).resolve().parents[2]/'scripts/release'))
from production_consumer_preflight import consumer_preflight


class ConsumerPreflightTests(unittest.TestCase):
    def fixture(self, root):
        return dict(Name='/new-haven-discord-bot', State=dict(Running=True), Config=dict(Env=[
            'GITHUB_TOKEN=SECRET_NEVER_OUTPUT','GITHUB_REPO=mzalea/new-haven','EVENTS_OUTBOX=/mcdata/events.jsonl',
            'CONSOLE_PIPE=/mcdata/.console.in','SQLITE_PATH=/state/bot.sqlite']),
            Mounts=[dict(Source=str(root/'server/data'),Destination='/mcdata',RW=True),
                    dict(Source=str(root/'server/discord-bot/state'),Destination='/state',RW=True)])

    def test_sanitized_boolean_only_remote_metadata_no_response_body_or_redirect(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);state=root/'server/discord-bot/state';state.mkdir(parents=True,mode=0o700)
            env=state.parent/'.env';env.touch(mode=0o600)
            response=MagicMock();response.__enter__.return_value.status=200
            opener=MagicMock();opener.open.return_value=response
            with patch('subprocess.run',return_value=subprocess.CompletedProcess([],0,json.dumps([self.fixture(root)]))),patch('urllib.request.build_opener',return_value=opener) as build:
                result=consumer_preflight(root)
            self.assertTrue(all(type(value) is bool for value in result.values()))
            self.assertNotIn('SECRET',json.dumps(result));self.assertTrue(result['metadata_read_ok'])
            self.assertTrue(result['mounts_match']);self.assertTrue(result['env_private']);self.assertTrue(result['state_private'])
            response.read.assert_not_called();response.__enter__.return_value.read.assert_not_called()
            self.assertIsNone(build.call_args.args[0]().redirect_request(None,None,302,'',{},'https://evil.invalid'))
            self.assertFalse(result['issues_write_tested']);self.assertFalse(result['production_transport_tested'])

    def test_absent_observation_is_unknown_not_missing_token(self):
        with patch('subprocess.run',side_effect=subprocess.CalledProcessError(1,[],stderr='SECRET')):
            result=consumer_preflight(Path('/absent'))
        self.assertFalse(result['token_observed']);self.assertFalse(result['metadata_attempted'])
        self.assertNotIn('SECRET',json.dumps(result))

    def test_missing_token_and_bad_wiring_are_distinct(self):
        root=Path('/fixed');record=self.fixture(root);record['Config']['Env'][0]='GITHUB_TOKEN='
        record['Config']['Env'][1]='GITHUB_REPO=wrong/repo';record['Mounts'][0]['RW']=False
        with patch('subprocess.run',return_value=subprocess.CompletedProcess([],0,json.dumps([record]))),patch('urllib.request.build_opener') as network:
            result=consumer_preflight(root)
        self.assertTrue(result['token_observed']);self.assertFalse(result['token_present'])
        self.assertFalse(result['wiring_matches']);self.assertFalse(result['mounts_match']);network.assert_not_called()

    def test_http_failure_cannot_claim_validity_or_write_access(self):
        root=Path('/fixed')
        for error in [urllib.error.HTTPError('fixed',401,'SECRET',{},None),OSError('SECRET')]:
            with self.subTest(error=type(error).__name__),patch('subprocess.run',return_value=subprocess.CompletedProcess([],0,json.dumps([self.fixture(root)]))),patch('urllib.request.build_opener') as network:
                network.return_value.open.side_effect=error
                result=consumer_preflight(root)
            self.assertFalse(result['metadata_read_ok']);self.assertTrue(result['metadata_request_failed'])
            self.assertNotIn('SECRET',json.dumps(result));self.assertFalse(result['issues_write_tested'])
