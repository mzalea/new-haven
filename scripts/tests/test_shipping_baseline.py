import json
from pathlib import Path
import sys
import unittest
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'scripts/release'))
import prepare


def record(run_id, **changes):
    return dict(id=run_id, path='.github/workflows/ci.yml', head_branch='main', event='push', conclusion='success', repository={'full_name':'owner/repo'}, **changes)


class ShippingBaselineTest(unittest.TestCase):
    def test_skips_docs_and_expired_release_to_find_latest_shipping_run(self):
        responses = [{'workflow_runs':[record(3),record(2),record(1)]}, {'artifacts':[]}, {'artifacts':[{'name':'release','expired':True}]}, {'artifacts':[{'name':'release','expired':False}]}]
        with mock.patch.object(prepare.subprocess, 'check_output', side_effect=[json.dumps(item) for item in responses]) as api:
            self.assertEqual(prepare.latest_shipping_run('owner/repo')['id'], 1)
            self.assertEqual(api.call_count, 4)

    def test_does_not_search_other_runs_after_latest_valid_release(self):
        responses = [{'workflow_runs':[record(2),record(1)]}, {'artifacts':[{'name':'release','expired':False}]}]
        with mock.patch.object(prepare.subprocess, 'check_output', side_effect=[json.dumps(item) for item in responses]) as api:
            self.assertEqual(prepare.latest_shipping_run('owner/repo')['id'], 2)
            self.assertEqual(api.call_count, 2)

    def test_no_available_release_falls_back_to_fresh_build(self):
        with mock.patch.object(prepare.subprocess, 'check_output', return_value=json.dumps({'workflow_runs':[]})):
            self.assertIsNone(prepare.latest_shipping_run('owner/repo'))

    def test_untrusted_run_is_rejected_before_artifact_lookup(self):
        candidate = record(1)
        candidate['head_branch'] = 'feature'
        with mock.patch.object(prepare.subprocess, 'check_output', return_value=json.dumps({'workflow_runs':[candidate]})) as api:
            with self.assertRaisesRegex(ValueError, 'Untrusted baseline'):
                prepare.latest_shipping_run('owner/repo')
            api.assert_called_once()
