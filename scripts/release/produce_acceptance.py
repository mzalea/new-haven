#!/usr/bin/env python3
"""Trusted exact-archive acceptance producer. Never promotes or records human passes."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import tomllib
import uuid

import acceptance as a
import machine_acceptance as m
from acceptance_runtime import execute as execute_runtime
import acceptance_support as support
from acceptance_client import execute as execute_client
from acceptance_feedback import execute as execute_feedback
from bundle import extract

# Drivers are trusted code, not dispatch command strings. A coverage contract
# without its reviewed execution driver fails closed before emitting evidence.
DRIVERS = {'beta-feedback-runtime': execute_runtime, support.ID: support.execute, 'release.safety': support.execute_delivery, 'client.compatibility-invariants': execute_client, 'feedback.core-worker-journey': execute_feedback}


def offline_catalog(source, candidate, image, output):
    """Reuse bounded no-network/no-token PR executor; retain exact archive files.

    Import clean trusted object history only. Pack version receives the actual
    observed production base, never synthetic base=head qualification semantics.
    """
    if image != m.QUALIFIED_TEST_IMAGE or candidate.get('test_image') != image:
        raise ValueError('Unqualified or mismatched acceptance test image')
    sys.path.insert(0, str(a.ROOT/'scripts/pr-agent'))
    import bootstrap
    from executor import collect_metadata, docker_command, limit_output
    from controller import clean_env
    from core import catalog
    bootstrap.immutable_image(image)
    bootstrap.import_history(candidate['source_sha'], source)
    collect_metadata(source)
    manifest = tomllib.loads((source/'mods/manifest.toml').read_text())['mods']
    results = []
    for test_id, spec in catalog(manifest).items():
        name = 'nh-acceptance-' + uuid.uuid4().hex[:16]
        log = output/'catalog.log'
        row = dict(id=test_id, exit=124, cleanup=False)
        try:
            with log.open('wb') as stream:
                result = subprocess.run(docker_command(image, source, test_id, manifest, name,
                    base=candidate['production_source_sha'], head=candidate['source_sha']),
                    env=clean_env(), stdout=stream, stderr=subprocess.STDOUT,
                    timeout=spec['seconds'], preexec_fn=limit_output)
            row['exit'] = result.returncode
        finally:
            try:
                inspection = subprocess.check_output(['docker', 'inspect', '--format', '{{.State.OOMKilled}}', name],
                    env=clean_env(), timeout=10).strip()
                if inspection != b'false': row['error'] = 'Unverified/OOM container'
            except (OSError, subprocess.SubprocessError):
                row['error'] = 'Container state unavailable'
            try:
                subprocess.run(['docker', 'rm', '--force', name], env=clean_env(), capture_output=True, check=True, timeout=30)
                row['cleanup'] = True
            except (OSError, subprocess.SubprocessError):
                row['error'] = 'Cleanup failed'
            if log.exists():
                with log.open('rb') as stream:
                    stream.seek(max(0, log.stat().st_size-1200))
                    row['tail'] = stream.read().decode(errors='replace')
                log.unlink()
            results.append(row)
            (output/'catalog.json').write_text(json.dumps(dict(image=image, results=results), indent=2)+'\n')
        if row['exit'] or not row['cleanup'] or row.get('error'):
            raise ValueError('Exact-archive catalog failed: '+test_id)
    return results


def verify_inputs(source, inputs):
    """Measure archive bytes centrally; drivers cannot self-attest input maps."""
    source = Path(source)
    if not source.is_dir() or source.resolve(strict=True) != source:
        raise ValueError('Unsafe verified source directory')
    m.path_map(inputs)
    for relative, expected in inputs.items():
        parts = Path(relative).parts
        if any(part in ('.git', '.dev', 'node_modules', '__pycache__', 'state')
               or part.startswith('.env') or part.endswith('.env') for part in parts):
            raise ValueError('Private/unsupported execution input')
        path = source/relative
        try:
            if (expected is None or path.resolve(strict=True) != path
                    or not path.is_file() or a.sha256(path) != expected):
                raise ValueError('Reviewed execution input bytes differ: '+relative)
        except OSError as error:
            raise ValueError('Missing/unsafe reviewed execution input: '+relative) from error


def execute_contracts(source, current, beta):
    tests = m.registry()
    required = set()
    for case in current['cases']:
        contract = m.CONTRACTS.get(case['id'])
        if contract and all(p in contract['paths'] and contract['paths'][p] == current['pending_files'][p]
                            for p in case.get('paths', [])):
            required.update(contract['executions'])
    if any(case['id'] == support.CASE for case in current['cases']):
        required.add(support.ID)
    rows = []
    for test_id in sorted(required):
        spec = tests[test_id]
        if test_id not in DRIVERS:
            raise ValueError('Reviewed execution driver missing: '+test_id)
        verify_inputs(source, spec['inputs'])
        # Driver must return measured structured execution, not an inferred
        # status synthesized merely because an aggregate suite returned zero.
        row = DRIVERS[test_id](source, current, beta, spec)
        verify_inputs(source, spec['inputs'])
        rows.append(row)
    return rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--session', required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    proof_path = args.output/m.FILENAME
    proof_path.unlink(missing_ok=True)
    if os.environ.get('GITHUB_EVENT_NAME') != 'workflow_dispatch' or os.environ.get('GITHUB_REF') != 'refs/heads/main':
        raise ValueError('Only trusted manual main execution is allowed')
    run = a.trusted_run(os.environ['GITHUB_RUN_ID'], m.WORKFLOW, complete=False)
    actor = a.actor_for(run)
    if (run['run_attempt'] != 1 or os.environ.get('GITHUB_RUN_ATTEMPT') != '1'
            or run['head_sha'] != os.environ.get('GITHUB_SHA')
            or str(actor['id']) != os.environ.get('GITHUB_ACTOR_ID') or actor['login'] != os.environ.get('GITHUB_ACTOR')):
        raise ValueError('Producer dispatch identity mismatch')
    session = a.load_record(args.session, 'session')
    if session['candidate']['source_sha'] != run['head_sha']:
        raise ValueError('Producer control must equal exact session source')
    with a.machine_attempt(a.beta_root(), session, str(run['id'])) as binding:
        with a.snapshot(session['candidate']['main_run']) as (current, beta):
            a.match_candidate(session, current); a.verify_pin(beta, session)
            if current['source_sha'] != run['head_sha']:
                raise ValueError('Producer control must equal exact candidate source')
            with tempfile.TemporaryDirectory(prefix='nh-exact-acceptance-', dir=os.environ.get('RUNNER_TEMP')) as directory:
                directory = Path(directory)
                a.download(current['main_run'], 'release', directory/'release')
                archive = directory/'release/release.tar.gz'
                if a.sha256(archive) != current['release_sha256']:
                    raise ValueError('Candidate archive changed')
                source = directory/'source'
                extract(archive, source)
                offline_catalog(source, current, os.environ.get('NH_PR_TEST_IMAGE', ''), args.output)
                rows = execute_contracts(source, current, beta)
                document = dict(test_image=os.environ.get('NH_PR_TEST_IMAGE', ''), schema=1, kind='exact-candidate-tests', repository=a.repo(), candidate_id=current['id'],
                    session_run=a.positive(args.session), control_sha=run['head_sha'], run_id=str(run['id']), attempt=1,
                    recorded_at=time.time(), expires_at=session['expires_at'], policy_sha256=current['policy_sha256'], executions=rows, machine_binding=dict(binding, state='passed'))
                covered, gaps = m.validate(document, current, args.session, run, a.repo())
                a.verify_pin(beta, session)
                proof_path.write_text(json.dumps(document, indent=2)+'\n')
                (args.output/'coverage.json').write_text(json.dumps(dict(machine_covered=covered, manual_gaps=gaps), indent=2)+'\n')
                a.finish_machine(beta, session, binding, 'passed')


if __name__ == '__main__':
    main()
