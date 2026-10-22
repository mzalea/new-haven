"""Explicit trusted-control support contract, with no self-hash fixedpoint.

These exact paths belong to the policy implementation. Their actual trusted
main bytes are bound by candidate source/policy, and every named test must run.
Other paths require literal reviewed coverage hashes; this is not a wildcard.
"""
import ast
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import uuid

ROOT = Path(__file__).resolve().parents[2]
ID = 'acceptance.policy-regressions'
CASE = 'delivery.policy-support'
FILES = (
    '.github/workflows/acceptance.yml', '.github/workflows/automated-acceptance.yml',
    'scripts/release/acceptance.py', 'scripts/release/machine_acceptance.py',
    'scripts/release/produce_acceptance.py', 'scripts/release/acceptance-coverage.json',
    'scripts/release/acceptance_runtime.py', 'scripts/release/acceptance_client.py', 'scripts/release/acceptance_feedback.py', 'scripts/release/acceptance_support.py',
    'scripts/release/production_consumer_preflight.py', 'scripts/tests/test_production_consumer_preflight.py', 'scripts/release/acceptance_support_tests.py', 'scripts/release/beta_feedback_probe.py',
    'scripts/tests/test_candidate_acceptance.py', 'scripts/tests/test_machine_acceptance.py',
    'scripts/tests/test_acceptance_producer.py', 'scripts/tests/test_acceptance_runtime.py',
    'scripts/tests/test_acceptance_support.py', 'scripts/tests/test_acceptance_client.py', 'scripts/tests/test_acceptance_feedback.py', 'scripts/tests/test_beta_feedback_probe.py',
)
TEST_FILES = ('test_candidate_acceptance.py', 'test_machine_acceptance.py', 'test_acceptance_producer.py',
              'test_acceptance_runtime.py', 'test_acceptance_support.py', 'test_acceptance_client.py', 'test_acceptance_feedback.py', 'test_production_consumer_preflight.py', 'test_beta_feedback_probe.py')
MARKER = 'NH_ACCEPTANCE_NAMED_TESTS '


def inputs():
    return {p: hashlib.sha256((ROOT/p).read_bytes()).hexdigest() for p in FILES}


def spec():
    # Parse only trusted control bytes; never import/execute candidate code on
    # the host to discover tests. These reviewed classes use direct TestCase
    # methods; nontrivial inheritance/dynamic discovery needs a new contract.
    names = []
    for filename in TEST_FILES:
        tree = ast.parse((ROOT/'scripts/tests'/filename).read_text())
        for cls in (node for node in tree.body if isinstance(node, ast.ClassDef)):
            for method in (node for node in cls.body if isinstance(node, ast.FunctionDef) and node.name.startswith('test_')):
                names.append(filename[:-3]+'.'+cls.name+'.'+method.name)
    value = inputs()
    implementation = hashlib.sha256(json.dumps(value, sort_keys=True, separators=(',', ':')).encode()).hexdigest()
    return dict(assertions=sorted(names), inputs=value, implementation_sha256=implementation)


def validate_report(report, expected):
    if (not isinstance(report, dict) or set(report) != {'schema', 'kind', 'results'}
            or type(report['schema']) is not int or report['schema'] != 1 or report['kind'] != 'named-policy-tests'
            or not isinstance(report['results'], list) or len(report['results']) != len(expected['assertions'])):
        raise ValueError('Missing named policy test execution evidence')
    seen = set()
    for row in report['results']:
        if (not isinstance(row, dict) or set(row) != {'id', 'status'} or not isinstance(row.get('id'), str)
                or row['id'] in seen or row['id'] not in expected['assertions'] or row['status'] != 'passed'):
            raise ValueError('Policy test omitted, duplicated, failed or skipped')
        seen.add(row['id'])
    if not seen or seen != set(expected['assertions']):
        raise ValueError('Incomplete named policy execution')


def execute_named(source, current, beta, expected, execution_id):
    sys.path.insert(0, str(ROOT/'scripts/pr-agent'))
    from executor import docker_command, limit_output
    from controller import clean_env
    from core import catalog
    import tomllib
    manifest = tomllib.loads((Path(source)/'mods/manifest.toml').read_text())['mods']
    image = os.environ.get('NH_PR_TEST_IMAGE', '')
    from machine_acceptance import QUALIFIED_TEST_IMAGE
    if image != QUALIFIED_TEST_IMAGE or current.get('test_image') != image:
        raise ValueError('Unqualified or mismatched named-test container image')
    name = 'nh-policy-proof-'+uuid.uuid4().hex[:16]
    command = docker_command(image, Path(source), 'repository', manifest, name,
                             base=current['production_source_sha'], head=current['source_sha'])
    argv = catalog(manifest)['repository']['argv']
    modules = sorted({test.split('.')[0]+'.py' for test in expected['assertions']})
    command = command[:-len(argv)] + ['/work/.dev/venv/bin/python', '/acceptance/support_tests.py']
    for module in modules:
        command += ['--module', module]
    position = command.index(image)
    command[position:position] = ['--mount', 'type=bind,source='+str(ROOT/'scripts/release/acceptance_support_tests.py')+',target=/acceptance/support_tests.py,readonly']
    with tempfile.TemporaryFile() as log:
        try:
            result = subprocess.run(command, env=clean_env(), stdout=log, stderr=subprocess.STDOUT,
                                    timeout=600, preexec_fn=limit_output)
        finally:
            # Unverifiable/OOM state or cleanup failure raises; no row is emitted.
            try:
                state = subprocess.check_output(['docker', 'inspect', '--format', '{{.State.OOMKilled}}', name], env=clean_env(), timeout=10).strip()
                if state != b'false': raise ValueError('Policy proof container state/OOM not verified')
            finally:
                subprocess.run(['docker', 'rm', '--force', name], env=clean_env(), capture_output=True, check=True, timeout=30)
        log.seek(0)
        reports = [line[len(MARKER):] for line in log.read(8_000_001).decode(errors='replace').splitlines() if line.startswith(MARKER)]
        if result.returncode != 0 or len(reports) != 1:
            raise ValueError('Named policy suite failed or report ambiguous')
        report = json.loads(reports[0])
        validate_report(report, expected)
    return dict(id=execution_id, status='passed', assertions=expected['assertions'], inputs=expected['inputs'],
                implementation_sha256=expected['implementation_sha256'], cleanup='passed', evidence=report)


def execute(source, current, beta, expected):
    return execute_named(source, current, beta, expected, ID)


def execute_delivery(source, current, beta, expected):
    return execute_named(source, current, beta, expected, 'release.safety')
