#!/usr/bin/env python3
"""Run reviewed test IDs in an offline, credential-free disposable container."""
import json
import hashlib
import importlib.util
import os
from pathlib import Path
import re
import resource
import subprocess
import tempfile
import time
import tomllib
import uuid

from core import MAX_CONTEXT, catalog, selection, sha
from controller import CONTROL, GitHub, checkout, clean_env, git


def docker_command(image, workspace, test_id, manifest, name, *, base, head):
    if not re.fullmatch(r'sha256:[0-9a-f]{64}', image):
        raise ValueError('NH_PR_TEST_IMAGE must be an owner-provisioned local immutable image ID (sha256:...)')
    base, head = sha(base), sha(head)
    spec = catalog(manifest)[test_id]
    argv = spec['argv'] + (['--base', base, '--head', head] if test_id == 'pack-version' else [])
    return ['docker', 'run', '--name', name, '--pull=never', '--log-driver=none', '--network=none', '--cap-drop=ALL',
            '--security-opt=no-new-privileges', '--pids-limit=512', '--memory=12g', '--cpus=4',
            '--user', f'{os.getuid()}:{os.getgid()}', '--read-only',
            '--tmpfs', '/tmp:rw,exec,nosuid,size=1g,mode=1777',
            '--tmpfs', f'/work:rw,exec,nosuid,size=4g,uid={os.getuid()},gid={os.getgid()}',
            '--tmpfs', f'/home/agent:rw,exec,nosuid,size=6g,uid={os.getuid()},gid={os.getgid()}',
            '--env', 'HOME=/home/agent', '--env', 'CI=true',
            '--env', 'GRADLE_USER_HOME=/home/agent/.gradle',
            '--env', 'NH_MODRINTH_VERSIONS_CACHE=/policy/modrinth-versions.json',
            '--mount', f'type=bind,source={workspace.parent / "modrinth-versions.json"},target=/policy/modrinth-versions.json,readonly',
            '--mount', f'type=bind,source={workspace},target=/source,readonly',
            '--mount', f'type=bind,source={CONTROL / "scripts/pr-agent"},target=/control,readonly',
            '--mount', f'type=bind,source={CONTROL / "scripts/ci/check-pack-version.py"},target=/policy/scripts/ci/check-pack-version.py,readonly',
            '--mount', f'type=bind,source={CONTROL / "mods/manifest.toml"},target=/policy/manifest.toml,readonly',
            '--mount', f'type=bind,source={CONTROL / "mise.toml"},target=/policy/mise.toml,readonly',
            '--workdir', '/work', '--entrypoint', '/bin/sh', image, '/control/test-entry.sh', *argv]


def limit_output():
    resource.setrlimit(resource.RLIMIT_FSIZE, (8_000_000, 8_000_000))


def collect_metadata(workspace):
    # Only trusted code runs on the host. Candidate files are read as Git blobs,
    # not followed through attacker-controlled filesystem symlinks.
    spec = importlib.util.spec_from_file_location('trusted_modlist_metadata', CONTROL/'scripts/gen-modlists.py')
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    inputs = workspace.parent/'metadata-inputs'
    inputs.mkdir()
    module.COMPOSE = inputs/'compose.yml'
    module.CLIENT_PACK_GEN = inputs/'gen-client-pack.sh'
    for path, output in [('server/compose.yml', module.COMPOSE),
                         ('scripts/gen-client-pack.sh', module.CLIENT_PACK_GEN)]:
        content = git(workspace, 'show', 'HEAD:' + path)
        if len(content) > 500_000:
            raise ValueError('Metadata pin source exceeds size bound')
        output.write_text(content)
    ids = set(module.pinned_version_ids().values())
    if len(ids) > 250:
        raise ValueError('Modrinth pin count exceeds reviewed collector bound')
    numbers = module.fetch_version_numbers(ids, use_cache=False)
    if any(not isinstance(numbers.get(key), str) or not numbers[key] for key in ids):
        raise ValueError('Modrinth did not return complete metadata for requested pins')
    target = workspace.parent/'modrinth-versions.json'
    target.write_text(json.dumps({'schema':1, 'versions':numbers}, sort_keys=True))
    return hashlib.sha256(target.read_bytes()).hexdigest()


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
            # Reject missing images/daemon access before an agent repair is spent.
            docker_command(image, workspace, 'repository', manifest, 'preflight', base=state['base'], head=state['head'])
            installed = subprocess.check_output(['docker', 'image', 'inspect', '--format', '{{.Id}}', image],
                                                env=clean_env(), timeout=15, text=True).strip()
            if installed != image:
                raise ValueError('Local image identity does not match planned image')
            evidence['modrinth_metadata_sha256'] = collect_metadata(workspace)
            for index, test in enumerate(state['tests']):
                name = 'nh-pr-check-' + uuid.uuid4().hex[:16]
                command = docker_command(image, workspace, test, manifest, name, base=state['base'], head=state['head'])
                started = time.monotonic()
                log = out/f'{index:02d}.log'
                code = 124
                try:
                    with log.open('wb') as stream:
                        completed = subprocess.run(command, env=clean_env(), stdout=stream, stderr=subprocess.STDOUT,
                                                   timeout=catalog(manifest)[test]['seconds'], preexec_fn=limit_output)
                    code = completed.returncode
                except subprocess.TimeoutExpired:
                    pass
                finally:
                    try:
                        inspected = subprocess.run(['docker', 'inspect', '--format', '{{.State.OOMKilled}}', name],
                                                   env=clean_env(), capture_output=True, timeout=10)
                        if inspected.returncode == 0 and inspected.stdout.strip() == b'true':
                            evidence['error'] = 'Test container exceeded reviewed memory limit; owner resource review required'
                        subprocess.run(['docker', 'rm', '--force', name], env=clean_env(), capture_output=True, timeout=30, check=True)
                    except subprocess.SubprocessError:
                        evidence['error'] = 'Test container cleanup could not be verified; owner must inspect this test run'
                with log.open('rb') as stream:
                    stream.seek(max(0, log.stat().st_size - 1200))
                    tail = stream.read().decode(errors='replace')
                evidence['results'].append(dict(id=test, exit=code, seconds=round(time.monotonic()-started, 2), tail=tail))
                if code in (125, 126, 127):
                    evidence['error'] = 'Container/image prerequisite failed; owner must verify the offline test image'
                # Don't retain unbounded raw test output as workflow artifacts.
                log.unlink()
                if evidence.get('error'):
                    break
            evidence['complete'] = not evidence.get('error') and len(evidence['results']) == len(state['tests'])
    except (ValueError, OSError, RuntimeError, subprocess.SubprocessError) as error:
        evidence['error'] = str(error) if isinstance(error, (ValueError, RuntimeError)) else type(error).__name__
    finally:
        (out/'evidence.json').write_text(json.dumps(evidence, indent=2) + '\n')
    if not evidence['complete'] or any(r['exit'] for r in evidence['results']):
        raise SystemExit(1)


if __name__ == '__main__':
    main()
