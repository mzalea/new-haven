"""Explicit policy-support scope and actual named-result regressions."""
import copy
from pathlib import Path
import sys
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/release'))
import acceptance_support as support
import acceptance_support_tests as measured


class SupportContractTests(unittest.TestCase):
    def test_exact_trusted_control_inputs_include_registry_without_fixedpoint(self):
        spec = support.spec()
        self.assertIn('scripts/release/acceptance-coverage.json', spec['inputs'])
        self.assertIn('scripts/release/acceptance_support.py', spec['inputs'])
        self.assertEqual(len(spec['implementation_sha256']), 64)
        self.assertIn('test_acceptance_support.SupportContractTests.test_exact_trusted_control_inputs_include_registry_without_fixedpoint', spec['assertions'])

    def test_missing_failed_skipped_duplicate_or_unknown_test_is_not_support_proof(self):
        spec = dict(assertions=['fixture.one', 'fixture.two'])
        good = dict(schema=1, kind='named-policy-tests', results=[dict(id=i, status='passed') for i in spec['assertions']])
        support.validate_report(good, spec)
        variants = [dict(good, results=good['results'][:1]), dict(good, results=good['results'][:1]*2)]
        for status in ('failed', 'skipped', 'expected-failure', 'started'):
            bad = copy.deepcopy(good); bad['results'][0]['status'] = status; variants.append(bad)
        bad = copy.deepcopy(good); bad['results'][0]['id'] = 'unknown'; variants.append(bad)
        for bad in variants:
            with self.subTest(bad=bad), self.assertRaises(ValueError): support.validate_report(bad, spec)

    def test_typed_support_contract_cannot_cover_unknown_or_different_control_bytes(self):
        import time
        import machine_acceptance as machine
        spec = support.spec(); now = time.time()
        path = 'scripts/release/acceptance-coverage.json'
        candidate = dict(test_image=machine.QUALIFIED_TEST_IMAGE, id='fixture', source_sha='a'*40, policy_sha256='b'*64, support_files=spec['inputs'],
            pending_files={path:spec['inputs'][path]}, cases=[dict(id=support.CASE, paths=[path])])
        report = dict(schema=1, kind='named-policy-tests', results=[dict(id=name,status='passed') for name in spec['assertions']])
        row = dict(id=support.ID,status='passed',cleanup='passed',evidence=report,**spec)
        document = dict(test_image=machine.QUALIFIED_TEST_IMAGE, schema=1,kind='exact-candidate-tests',repository='fixture/repo',candidate_id='fixture',session_run='456',
            control_sha='a'*40,run_id='123',attempt=1,recorded_at=now-1,expires_at=now+30,policy_sha256='b'*64,
            executions=[row],machine_binding=dict(run_id='123',generation=1,state='passed'))
        run = dict(id=123,head_sha='a'*40,run_attempt=1)
        self.assertEqual(machine.validate(document,candidate,'456',run,'fixture/repo')[0],[support.CASE])
        candidate['cases'][0]['paths'].append('scripts/arbitrary-new-delivery.py')
        candidate['pending_files']['scripts/arbitrary-new-delivery.py'] = 'c'*64
        self.assertEqual(machine.validate(document,candidate,'456',run,'fixture/repo')[0],[])
        candidate['support_files'] = dict(spec['inputs'], **{path:'c'*64})
        with self.assertRaisesRegex(ValueError,'differs from exact trusted control'):
            machine.validate(document,candidate,'456',run,'fixture/repo')

    def test_measurement_retains_subtest_failure_and_skip(self):
        import io
        class Synthetic(unittest.TestCase):
            def test_fail(self):
                with self.subTest('negative'): self.fail('intentional fixture failure')
            @unittest.skip('intentional fixture skip')
            def test_skip(self): pass
        class Captured(measured.Result): rows = {}
        result = unittest.TextTestRunner(stream=io.StringIO(), resultclass=Captured).run(unittest.defaultTestLoader.loadTestsFromTestCase(Synthetic))
        self.assertFalse(result.wasSuccessful())
        self.assertEqual(sorted(result.rows.values()), ['failed', 'skipped'])

    def test_support_paths_are_explicit_and_not_arbitrary_delivery_scope(self):
        self.assertNotIn('scripts/arbitrary-new-delivery.py', support.FILES)
        self.assertNotIn('server/discord-bot/src/feedback.ts', support.FILES)
        self.assertEqual(len(support.FILES), len(set(support.FILES)))


if __name__ == '__main__': unittest.main()
