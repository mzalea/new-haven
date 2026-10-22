"""Trusted container entrypoint: retain every actual named policy test outcome."""
import argparse
import json
import re
from pathlib import Path
import sys
import unittest

FILES = ('test_candidate_acceptance.py', 'test_machine_acceptance.py', 'test_acceptance_producer.py',
         'test_acceptance_runtime.py', 'test_acceptance_support.py', 'test_acceptance_client.py', 'test_acceptance_feedback.py', 'test_production_consumer_preflight.py', 'test_beta_feedback_probe.py')
MARKER = 'NH_ACCEPTANCE_NAMED_TESTS '


class Result(unittest.TextTestResult):
    def startTest(self, test):
        super().startTest(test)
        self.rows[test.id()] = 'started'

    def addSuccess(self, test):
        super().addSuccess(test); self.rows[test.id()] = 'passed'

    def addFailure(self, test, err):
        super().addFailure(test, err); self.rows[test.id()] = 'failed'

    def addError(self, test, err):
        super().addError(test, err); self.rows[test.id()] = 'error'

    def addSkip(self, test, reason):
        super().addSkip(test, reason); self.rows[test.id()] = 'skipped'

    def addExpectedFailure(self, test, err):
        super().addExpectedFailure(test, err); self.rows[test.id()] = 'expected-failure'

    def addUnexpectedSuccess(self, test):
        super().addUnexpectedSuccess(test); self.rows[test.id()] = 'unexpected-success'

    def addSubTest(self, test, subtest, err):
        super().addSubTest(test, subtest, err)
        if err is not None: self.rows[test.id()] = 'failed'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--module', action='append')
    modules = parser.parse_args().module or FILES
    if not modules or len(modules) != len(set(modules)) or any(not re.fullmatch(r'test_[a-z0-9_]+\.py', name) for name in modules):
        raise ValueError('Only exact reviewed test module filenames are allowed')
    loader = unittest.TestLoader()
    directory = Path.cwd()/'scripts/tests'
    suite = unittest.TestSuite(loader.discover(str(directory), pattern=name) for name in modules)
    class MeasuredResult(Result):
        rows = {}
    result = unittest.TextTestRunner(resultclass=MeasuredResult).run(suite)
    report = dict(schema=1, kind='named-policy-tests', results=[dict(id=k, status=v) for k, v in sorted(result.rows.items())])
    print(MARKER+json.dumps(report, separators=(',', ':')))
    return 0 if result.wasSuccessful() and result.rows and all(v == 'passed' for v in result.rows.values()) else 1


if __name__ == '__main__': sys.exit(main())
