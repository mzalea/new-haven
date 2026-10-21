#!/usr/bin/env python3
"""Run reviewed test IDs in an offline, credential-free disposable container."""
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time
import tomllib
import uuid

from core import MAX_CONTEXT, catalog, selection, sha
from controller import CONTROL, GitHub, checkout, clean_env, git


def docker_command(image, workspace, test_id, manifest, name):
    if not re.fullmatch(r'sha256:[0-9a-f]{64}', image):
        raise ValueError('NH_PR_TEST_IMAGE must be an owner-provisioned local immutable image ID (sha256:...)')
    spec = catalog(manifest)[test_id]
    return ['docker', 'run', '--name', name, '--pull=never', '--network=none', '--cap-drop=ALL',
            '--security-opt=no-new-privileges', '--pids-limit=512', '--memory=12g', '--cpus=4',
            '--user', f'{os.getuid()}:{os.getgid()}', '--read-only',
            '--tmpfs', '/tmp:rw,exec,nosuid,size=2g,mode=1777',
            '--env', 'HOME=/home/agent', '--env', 'CI=true',
            '--env', 'GRADLE_USER_HOME=/home/agent/.gradle',
            '--mount', f'type=bind,source={workspace.parent / "home"},target=/home/agent',
            '--mount', f'type=bind,source={workspace},target=/work',
            '--mount', f'type=bind,source={CONTROL / "scripts/pr-agent"},target=/control,readonly',
            '--mount', f'type=bind,source={CONTROL / "mise.toml"},target=/policy/mise.toml,readonly',
            '--workdir', '/work', '--entrypoint', '/bin/sh', image, '/control/test-entry.sh', *spec['argv']]


def main():
    api = GitHub(os.environ['GITHUB_REPOSITORY'])
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text())
    inputs = event['inputs']
    number = int(inputs['pr'])
    state = dict(pr=number, head=sha(inputs['head']), base=sha(inputs['base']), ticket=inputs['ticket'])
    if not re.fullmatch('[a-f0-9]{32}', state['ticket']):
        raise ValueError('Invalid dispatch ticket')
    if os.environ['GITHUB_REF_NAME'] != api.default_branch():
        raise ValueError('Executor must run trusted default-branch orchestration')
    api.authorized(event['sender']['login']) if event['sender']['login'] != 'github-actions[bot]' else None
    _, saved = api.previous(number)
    if not saved or any(saved.get(k) != v for k, v in state.items()) or not api.current(state):
        raise ValueError('Stale or unsolicited test dispatch')
    state['tests'] = saved['tests']
    state['image'] = saved.get('image', '')
    out = Path(os.environ.get('NH_AGENT_OUTPUT', os.environ.get('RUNNER_TEMP', '/tmp'))) / 'pr-agent-evidence'
    out.mkdir(parents=True, exist_ok=True)
    evidence = dict(state, control=git(CONTROL, 'rev-parse', 'HEAD').strip(),
                    run_id=os.environ['GITHUB_RUN_ID'], complete=False, results=[])
    manifest = tomllib.loads((CONTROL/'mods/manifest.toml').read_text())['mods']
    try:
        if evidence['control'] != state['base']:
            raise ValueError('Default branch changed after planning; restart against current base')
        with tempfile.TemporaryDirectory(prefix='nh-pr-tests-', dir=os.environ.get('RUNNER_TEMP')) as temp:
            workspace = Path(temp)/'checkout'
            (Path(temp)/'home').mkdir()
            checkout(api, state, workspace)
            paths = git(workspace, 'diff', '--name-only', state['base'], state['head']).splitlines()
            if selection(paths, manifest, saved['tests']) != saved['tests']:
                raise ValueError('Test plan omits mandatory catalog checks')
            image = os.environ.get('NH_PR_TEST_IMAGE', '')
            if image != state['image']:
                raise ValueError('Owner test image changed after planning; retry for new evidence')
            for index, test in enumerate(state['tests']):
                name = 'nh-pr-check-' + uuid.uuid4().hex[:16]
                command = docker_command(image, workspace, test, manifest, name)
                started = time.monotonic()
                log = out/f'{index:02d}.log'
                code = 124
                try:
                    with log.open('wb') as stream:
                        completed = subprocess.run(command, env=clean_env(), stdout=stream, stderr=subprocess.STDOUT,
                                                   timeout=catalog(manifest)[test]['seconds'])
                    code = completed.returncode
                except subprocess.TimeoutExpired:
                    pass
                finally:
                    subprocess.run(['docker', 'rm', '--force', name], env=clean_env(), capture_output=True)
                with log.open('rb') as stream:
                    stream.seek(max(0, log.stat().st_size - 1200))
                    tail = stream.read().decode(errors='replace')
                evidence['results'].append(dict(id=test, exit=code, seconds=round(time.monotonic()-started, 2), tail=tail))
                # Don't retain unbounded raw test output as workflow artifacts.
                log.unlink()
            evidence['complete'] = True
    except (ValueError, OSError, subprocess.SubprocessError) as error:
        evidence['error'] = str(error) if isinstance(error, ValueError) else type(error).__name__
    finally:
        (out/'evidence.json').write_text(json.dumps(evidence, indent=2) + '\n')
    if not evidence['complete'] or any(r['exit'] for r in evidence['results']):
        raise SystemExit(1)


if __name__ == '__main__':
    main()
