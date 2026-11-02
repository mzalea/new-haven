"""Typed exact-candidate execution evidence. No prose or blanket suite waiver.

Only trusted orchestration writes this artifact. Registry entries are reviewed
control data, never workflow inputs. Each actual driver and its exact coverage
contract must be reviewed; unregistered scope always remains a gap.
"""
import hashlib
import json
import math
from pathlib import Path, PurePosixPath
import re
import time

import acceptance_support as support

# Reviewed qualified test container; distinct from production server images.
QUALIFIED_TEST_IMAGE = 'sha256:abf5d01ccc6d38cec89c3bc13b08bb07ae1371b4e3a4191db26c46f576a08a21'

WORKFLOW = '.github/workflows/automated-acceptance.yml'
ARTIFACT = 'automated-acceptance'
FILENAME = ARTIFACT + '.json'
# Exact reviewed runtime-only contract. Other integration owners supply their
# actual complete behavior drivers; aggregate green suites grant no coverage.
ROOT = Path(__file__).resolve().parents[2]
COVERAGE = ROOT/'scripts/release/acceptance-coverage.json'
CONTRACTS = json.loads(COVERAGE.read_text())


def digest(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(',', ':')).encode()).hexdigest()


def policy_digest():
    return digest({p: hashlib.sha256((ROOT/p).read_bytes()).hexdigest() for p in
        ('scripts/release/machine_acceptance.py', 'scripts/release/acceptance-coverage.json', 'scripts/release/acceptance_runtime.py')})


def path_map(value):
    if not isinstance(value, dict):
        raise ValueError('Expected reviewed exact path map')
    for path, sha in value.items():
        if not isinstance(path, str):
            raise ValueError('Invalid reviewed path type')
        p = PurePosixPath(path)
        if (not p.parts or p.is_absolute() or '..' in p.parts
                or str(p) != path or sha is not None and (not isinstance(sha, str) or not re.fullmatch('[a-f0-9]{64}', sha))):
            raise ValueError('Invalid reviewed path/hash')
    return value


def registry():
    """Fail closed even on an accidentally malformed reviewed registry."""
    tests = {}
    for case, contract in CONTRACTS.items():
        if (not isinstance(case, str) or set(contract) != {'paths', 'executions'}
                or not path_map(contract['paths']) or not contract['executions']):
            raise ValueError('Invalid reviewed case contract')
        for test_id, spec in contract['executions'].items():
            if (not re.fullmatch('[a-z0-9][a-z0-9.-]{0,100}', test_id)
                    or set(spec) != {'assertions', 'inputs', 'implementation_sha256'}
                    or not spec['assertions'] or not isinstance(spec['assertions'], list)
                    or any(not isinstance(a, str) or not a for a in spec['assertions'])
                    or len(set(spec['assertions'])) != len(spec['assertions'])
                    or not path_map(spec['inputs']) or None in spec['inputs'].values()
                    or spec['implementation_sha256'] != digest(spec['inputs'])):
                raise ValueError('Invalid reviewed execution contract')
            if test_id in tests and tests[test_id] != spec:
                raise ValueError('Conflicting execution contract')
            tests[test_id] = spec
    spec = support.spec()
    if support.ID in tests:
        raise ValueError('Support execution ID cannot be overridden')
    tests[support.ID] = spec
    return tests


def validate(document, candidate, session_run, run, repository, now=None):
    now = time.time() if now is None else now
    fields = {'schema', 'kind', 'repository', 'candidate_id', 'session_run', 'control_sha',
              'run_id', 'attempt', 'recorded_at', 'expires_at', 'policy_sha256', 'executions', 'machine_binding', 'test_image'}
    if (not isinstance(document, dict) or set(document) != fields or type(document['schema']) is not int
            or document['schema'] != 1 or document['kind'] != 'exact-candidate-tests'
            or document['repository'] != repository or document['candidate_id'] != candidate['id']
            or document['session_run'] != str(session_run) or document['control_sha'] != candidate['source_sha']
            or document['control_sha'] != run['head_sha'] or document['run_id'] != str(run['id'])
            or type(document['attempt']) is not int or document['attempt'] != 1 or run['run_attempt'] != 1
            or document['policy_sha256'] != candidate['policy_sha256']
            or document['test_image'] != QUALIFIED_TEST_IMAGE
            or candidate.get('test_image') != document['test_image']):
        raise ValueError('Machine proof identity/schema/policy mismatch')
    binding = document['machine_binding']
    if (not isinstance(binding, dict) or set(binding) != {'run_id', 'generation', 'state'}
            or binding.get('run_id') != str(run['id']) or binding.get('state') != 'passed'
            or type(binding.get('generation')) is not int or binding['generation'] < 1):
        raise ValueError('Invalid machine evidence generation')
    start, expiry = document['recorded_at'], document['expires_at']
    if (any(type(t) not in (int, float) or not math.isfinite(t) for t in (start, expiry))
            or not start <= now < expiry or expiry - start > 4 * 60 * 60):
        raise ValueError('Machine proof expired or invalid timestamp')
    tests = registry()
    rows = document['executions']
    if not isinstance(rows, list) or len(rows) > 1000:
        raise ValueError('Invalid machine executions')
    seen = set()
    for row in rows:
        if (not isinstance(row, dict) or set(row) != ({'id', 'status', 'assertions', 'inputs', 'implementation_sha256', 'cleanup'} | ({'evidence'} if row.get('id') in ('beta-feedback-runtime', support.ID, 'release.safety', 'client.compatibility-invariants', 'feedback.core-worker-journey') else set()))
                or not isinstance(row.get('id'), str) or row['id'] in seen or row['id'] not in tests):
            raise ValueError('Unknown/duplicate machine execution')
        spec = tests[row['id']]
        if (row['status'] != 'passed' or row['cleanup'] != 'passed'
                or any(row[key] != spec[key] for key in ('assertions', 'inputs', 'implementation_sha256'))):
            raise ValueError('Missing/failed execution assertions, reviewed inputs or cleanup')
        if row['id'] == 'beta-feedback-runtime':
            from acceptance_runtime import validate_observation
            validate_observation(row['evidence'], candidate, spec['inputs'])
        if row['id'] == 'feedback.core-worker-journey':
            from acceptance_feedback import validate_reports
            evidence = row['evidence']
            validate_reports(evidence['result'], evidence['runner'], candidate, {'id':evidence['run_id']})
        if row['id'] == 'client.compatibility-invariants':
            from acceptance_client import validate_evidence
            validate_evidence(row['evidence'], candidate, spec['inputs'])
        if row['id'] in (support.ID, 'release.safety'):
            support.validate_report(row['evidence'], spec)
        if row['id'] == support.ID:
            if candidate.get('support_files') != spec['inputs']:
                raise ValueError('Policy support differs from exact trusted control')
        seen.add(row['id'])
    covered, gaps = [], {}
    inventory = candidate['pending_files']
    for case in candidate['cases']:
        if case['id'] == support.CASE:
            spec = tests[support.ID]
            if (not all(p in support.FILES and inventory[p] == spec['inputs'][p] for p in case['paths'])
                    or candidate.get('support_files') != spec['inputs']):
                gaps[case['id']] = 'Unknown or changed trusted-control support scope'
            elif support.ID not in seen:
                gaps[case['id']] = 'Named support executions missing'
            else:
                covered.append(case['id'])
            continue
        contract = CONTRACTS.get(case['id'])
        if not contract:
            gaps[case['id']] = 'No reviewed deterministic execution contract'
        elif any(p not in contract['paths'] or contract['paths'][p] != inventory[p] for p in case['paths']):
            gaps[case['id']] = 'Unreviewed pending path, deletion or implementation digest'
        elif not set(contract['executions']) <= seen:
            gaps[case['id']] = 'Required execution missing'
        else:
            covered.append(case['id'])
    return sorted(covered), gaps
