#!/usr/bin/env python3
"""Authenticated human acceptance for one immutable release, never production authority.

prepare/record/release run only in the trusted main workflow. Promotion downloads
its immutable result artifact and rechecks live identities; local JSON is not authority.
"""
import argparse
from contextlib import contextmanager
from datetime import datetime, timezone
import hashlib
import html
import inspect
import json
import os
from pathlib import Path
import re
import shlex
import subprocess
import tempfile
import time
import tomllib
import uuid

import machine_acceptance as machine
import acceptance_support as support
from acceptance_client import auth_path
import acceptance_feedback as feedback

from bundle import extract
from client import pair, tree_hash
from evidence import proof_matches
from plan import fingerprint, preview
from runtime import observed, write_atomic

ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = '.github/workflows/acceptance.yml'
LEASE_FILE = '.newhaven-acceptance-session.json'
LIFETIME = 4 * 60 * 60
MAX_JSON = 65536


def run(*args):
    return subprocess.check_output(args, text=True, timeout=120).strip()


def api(path):
    return json.loads(run('gh', 'api', path))


def positive(value):
    if not re.fullmatch(r'[1-9][0-9]*', str(value)):
        raise ValueError('Expected a positive run ID')
    return str(value)


def repo():
    value = os.environ.get('GITHUB_REPOSITORY', 'mzalea/new-haven')
    if not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', value):
        raise ValueError('Invalid repository')
    return value


def sha256(path):
    with Path(path).open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def policy():
    return fingerprint(support.inputs())


def trusted_run(run_id, workflow, *, complete=True):
    value = api(f'repos/{repo()}/actions/runs/{positive(run_id)}')
    if (str(value.get('id')) != str(run_id) or value.get('path') != workflow
            or value.get('head_branch') != 'main'
            or value.get('event') != ('push' if workflow.endswith('/ci.yml') else 'workflow_dispatch')
            or value.get('repository', {}).get('full_name') != repo()
            or value.get('head_repository', {}).get('full_name') != repo()
            or not re.fullmatch(r'[0-9a-f]{40}', value.get('head_sha', ''))
            or complete and (value.get('status') != 'completed' or value.get('conclusion') != 'success')):
        raise ValueError('Untrusted or unsuccessful workflow run')
    # New dispatches, not reruns, are required for acceptance. This prevents
    # silently reusing an older attempt's human input/artifact or actor.
    if workflow == WORKFLOW and value.get('run_attempt') != 1:
        raise ValueError('Acceptance reruns are stale; dispatch a new session/result')
    return value


def actor_for(value):
    actor, trigger = value.get('actor', {}), value.get('triggering_actor', {})
    if (actor.get('type') != 'User' or any(actor.get(k) != trigger.get(k) for k in ('id', 'login', 'type'))
            or type(actor.get('id')) is not int or actor['id'] <= 0
            or not re.fullmatch(r'[A-Za-z0-9-]{1,39}', actor.get('login', ''))):
        raise ValueError('Authenticated human User dispatch required')
    permission = api(f'repos/{repo()}/collaborators/{actor["login"]}/permission')
    if (permission.get('permission') not in ('write', 'maintain', 'admin')
            or permission.get('user', {}).get('id') != actor['id']):
        raise ValueError('Tester must have current repository write access')
    return dict(login=actor['login'], id=actor['id'])


def current_dispatch():
    if os.environ.get('GITHUB_EVENT_NAME') != 'workflow_dispatch' or os.environ.get('GITHUB_REF') != 'refs/heads/main':
        raise ValueError('Only a trusted main workflow dispatch can record acceptance')
    value = trusted_run(os.environ.get('GITHUB_RUN_ID', ''), WORKFLOW, complete=False)
    actor = actor_for(value)
    if (str(actor['id']) != os.environ.get('GITHUB_ACTOR_ID')
            or actor['login'] != os.environ.get('GITHUB_ACTOR')
            or value['head_sha'] != os.environ.get('GITHUB_SHA')
            or os.environ.get('GITHUB_RUN_ATTEMPT') != '1'):
        raise ValueError('Dispatch identity differs from GitHub authenticated provenance')
    return dict(run_id=str(value['id']), attempt=1, head_sha=value['head_sha'], actor=actor)


def download(run_id, name, directory):
    """Download only an unexpired artifact from the already authenticated run."""
    rows = api(f'repos/{repo()}/actions/runs/{positive(run_id)}/artifacts?per_page=100')['artifacts']
    matches = [a for a in rows if a.get('name') == name]
    if len(matches) != 1 or matches[0].get('expired') is not False:
        raise ValueError(f'Missing, ambiguous or expired artifact: {name}')
    item = matches[0]
    expiry = datetime.fromisoformat(item['expires_at'].replace('Z', '+00:00')).timestamp()
    if expiry <= time.time():
        raise ValueError('Artifact expired')
    subprocess.run(['gh', 'run', 'download', positive(run_id), '--repo', repo(), '--name', name,
                    '--dir', str(directory)], check=True, timeout=120)
    return dict(id=item['id'], expires_at=item['expires_at'])


def load_record(run_id, kind):
    value = trusted_run(run_id, WORKFLOW)
    actor = actor_for(value)
    with tempfile.TemporaryDirectory(prefix='nh-acceptance-evidence-') as directory:
        download(run_id, 'candidate-' + kind, Path(directory))
        path = Path(directory)/('session.json' if kind == 'session' else 'acceptance.json')
        if not path.is_file() or path.is_symlink() or path.stat().st_size > 2 * 1024 * 1024:
            raise ValueError('Acceptance artifact missing or oversized')
        record = json.loads(path.read_text())
    provenance = record.get('provenance', {})
    if (record.get('schema') != 1 or record.get('kind') != kind or record.get('repository') != repo()
            or provenance != dict(run_id=str(value['id']), attempt=1, head_sha=value['head_sha'], actor=actor)):
        raise ValueError('Forged acceptance actor/run/repository provenance')
    stamp = datetime.fromisoformat(value['created_at'].replace('Z', '+00:00')).timestamp()
    if (type(record.get('recorded_at')) not in (int, float) or record['recorded_at'] < stamp - 5
            or record['recorded_at'] > time.time() + 5):
        raise ValueError('Forged acceptance timestamp')
    validate_time(record)
    return record


def validate_time(record, now=None):
    now = time.time() if now is None else now
    start, end = record.get('recorded_at'), record.get('expires_at')
    if (type(start) not in (int, float) or type(end) not in (int, float)
            or not start <= now < end or not 0 < end - start <= LIFETIME):
        raise ValueError('Acceptance missing, stale or expired')


def beta_root():
    beta = Path(os.environ.get('NH_BETA_ROOT', '/srv/new-haven/beta')).resolve()
    if beta == ROOT or not beta.is_relative_to('/srv/new-haven'):
        raise ValueError('Beta must be an isolated permanent directory under /srv/new-haven')
    return beta


@contextmanager
def lease_lock(beta):
    # The same runner-side lock covers snapshot/lease publication and delivery,
    # including direct CLI use. An in-flight beta mutation cannot race prepare.
    import fcntl
    fd = os.open(Path(beta)/'.newhaven-acceptance.lock', os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600)
    try:
        try:
            fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError as error:
            raise ValueError('Another beta/acceptance delivery operation holds the lock') from error
        yield
    finally:
        os.close(fd)


def clear_pin(beta, record):
    # Cleanup after a successful handoff must not fail a completed production
    # transaction merely because the acceptance expired during that transaction.
    path = Path(beta)/LEASE_FILE
    if path.is_file() and not path.is_symlink() and pin_identity(json.loads(path.read_text())) == record.get('pin'):
        path.unlink()


def check_pin(beta, *, now=None):
    path = Path(beta)/LEASE_FILE
    if not path.exists():
        return
    pin = json.loads(path.read_text())
    if not isinstance(pin, dict) or type(pin.get('expires_at')) not in (int, float):
        raise ValueError('Invalid acceptance lease; operator inspection required')
    if pin['expires_at'] > (time.time() if now is None else now):
        raise ValueError('Beta candidate pinned for human acceptance; release the session or wait for expiry')


def pin_identity(pin):
    return {k: v for k, v in pin.items() if k not in ('latest_result', 'latest_machine')}


def verify_pin(beta, record, now=None):
    path = Path(beta)/LEASE_FILE
    if not path.is_file() or path.is_symlink():
        raise ValueError('Acceptance session was released or superseded')
    pin = json.loads(path.read_text())
    if pin_identity(pin) != record.get('pin') or pin.get('candidate_id') != record.get('candidate', {}).get('id'):
        raise ValueError('Acceptance session pin differs or was superseded')
    if pin.get('expires_at', 0) <= (time.time() if now is None else now):
        raise ValueError('Acceptance pin expired')
    if record.get('kind') == 'acceptance':
        binding = record.get('result_binding')
        if (not isinstance(binding, dict) or pin.get('latest_result') != binding
                or binding.get('run_id') != record.get('provenance', {}).get('run_id')
                or binding.get('state') != record.get('state')
                or type(binding.get('generation')) is not int or binding['generation'] < 1):
            raise ValueError('Acceptance result superseded or revoked by newer session state')
        if pin.get('latest_machine') is not None:
            verify_machine(beta, (record.get('automated_results') or {}).get('machine_binding'))


def verify_machine(beta, binding):
    live = json.loads((Path(beta)/LEASE_FILE).read_text())
    if (not isinstance(binding, dict) or set(binding) != {'run_id', 'generation', 'state'}
            or binding.get('state') != 'passed' or type(binding.get('generation')) is not int
            or binding['generation'] < 1 or live.get('latest_machine') != binding):
        raise ValueError('Machine evidence superseded, pending, failed or interrupted')


def begin_machine(beta, session, run_id):
    """Under lease lock, invalidate old qualification BEFORE executing any check."""
    verify_pin(beta, session)
    path = Path(beta)/LEASE_FILE
    live = json.loads(path.read_text())
    previous = live.get('latest_machine')
    if previous and previous.get('state') != 'passed':
        raise ValueError('Failed/interrupted machine qualification: release and prepare a NEW session')
    binding = dict(run_id=positive(run_id), generation=previous['generation']+1 if previous else 1, state='pending')
    live['latest_machine'] = binding
    write_atomic(path, live)
    return binding


def finish_machine(beta, session, binding, state):
    if state not in ('passed', 'failed'):
        raise ValueError('Invalid machine completion state')
    path = Path(beta)/LEASE_FILE
    live = json.loads(path.read_text())
    if pin_identity(live) != session['pin'] or live.get('latest_machine') != binding:
        raise ValueError('Machine execution superseded while running')
    completed = dict(binding, state=state)
    live['latest_machine'] = completed
    write_atomic(path, live)
    return completed


@contextmanager
def machine_attempt(beta, session, run_id):
    # Release lock before snapshot acquires it. Durable pending state already
    # rejects old acceptance; workflow concurrency + lease protect the candidate.
    with lease_lock(beta):
        binding = begin_machine(beta, session, run_id)
    try:
        yield binding
    except BaseException:
        with lease_lock(beta):
            finish_machine(beta, session, binding, 'failed')
        raise


def begin_result(beta, session, provenance):
    # Called under the shared lease lock, BEFORE parsing supplied results. Even
    # invalid/interrupted submissions revoke the previous ready artifact.
    verify_pin(beta, session)
    path = beta/LEASE_FILE
    live = json.loads(path.read_text())
    previous = live.get('latest_result')
    if previous and previous.get('state') != 'ready':
        raise ValueError('Failed/interrupted result: release and prepare a NEW session; fully retest every case')
    binding = dict(run_id=provenance['run_id'], generation=previous['generation']+1 if previous else 1,
                   state='human-pending')
    live['latest_result'] = binding
    write_atomic(path, live)
    return binding


def finish_result(beta, session, binding, state):
    path = beta/LEASE_FILE
    live = json.loads(path.read_text())
    if pin_identity(live) != session['pin'] or live.get('latest_result') != binding:
        raise ValueError('Result session superseded while recording')
    result = dict(binding, state=state)
    live['latest_result'] = result
    write_atomic(path, live)
    return result


def human_cases(pending):
    """Trusted deterministic cases over the WHOLE production pending classification."""
    shipping = pending['shipping']
    groups = {}
    def add(case_id, paths, scenario, expected):
        if paths:
            groups[case_id] = dict(id=case_id, paths=sorted(paths), scenario=scenario, expected=expected)
    gameplay = [p for p in shipping if p.startswith(('mods/', 'mods-vendored/', 'pack/datapacks/', 'pack/worldgen/', 'server/config-overrides/', 'client/')) or p in ('server/compose.yml', 'server/beta/compose.yml', 'pack/version.toml')]
    add('client.compatibility', gameplay,
        'Verify the exact required beta client compatibility/join proof and live online-mode/auth configuration.',
        'Exact client join remains mandatory; unchanged external authentication may use reviewed invariant evidence. Machine execution does not claim Microsoft authentication or human interaction.')
    feedback = [p for p in shipping if ('feedback' in p.lower() or 'Feedback' in p or p.endswith('/PlayerEventPublisher.java'))]
    add('feedback.roundtrip', feedback,
        'Submit feedback, disconnect, receive a trusted update, reconnect, read, reply; check two-player ownership, paging and restart recovery on beta.',
        'Real issue/reply delivery and personal history work; no other player data leaks; proposals remain pending human review.')
    for mod in sorted({p.split('/')[1] for p in shipping if p.startswith('mods/') and len(p.split('/')) > 2}):
        add('gameplay.mod-' + mod, [p for p in shipping if p.startswith(f'mods/{mod}/')],
            f'Exercise the changed player-facing behavior of {mod} in the pinned beta, using the complete listed changes.',
            'Changed behaviors match the reviewed intent; existing player state and normal interactions remain usable.')
    add('gameplay.data', [p for p in shipping if p.startswith('pack/datapacks/')],
        'Exercise the changed recipes/loot/data interactions in a prepared beta scene; use JEI inventory autofill where affected.',
        'Each affected interaction has the intended input consumption/output; explicitly deferred worldgen remains absent.')
    add('worldgen.transition', [p for p in shipping if p.startswith(('pack/worldgen/', 'mods/newhaven-trees/'))],
        'Inspect changed generation on a disposable beta scene and transitions to existing terrain; inspect preserved player work.',
        'Transitions, tree/world behavior and preservation match the reviewed plan; no live production-world experiment.')
    runtime = [p for p in shipping if p.startswith(('mods-vendored/', 'server/config-overrides/', 'client/')) or p in ('server/compose.yml', 'server/beta/compose.yml', 'server/beta/compose.feedback.yml')]
    add('gameplay.runtime', runtime,
        'Check the changed mod pins, client presentation and runtime/config behavior on the pinned beta.',
        'The reviewed changes work together with the exact published client, without new visible regressions.')
    add('bot.behavior', [p for p in shipping if p.startswith('server/discord-bot/')],
        'Check the changed bot flows on isolated beta with its own state/approved consumer, including feedback when affected.',
        'Actual consumer behavior is verified; private config/state survive and no unsolicited production messages are sent.')
    controls = [p for p in shipping if p.startswith(('scripts/', '.github/', 'systemd/')) or p == 'mise.toml']
    add(support.CASE, [p for p in controls if p in support.FILES],
        'Execute every named policy/runtime-probe regression against exact trusted-control support bytes.',
        'All required tests actually run and pass without skips; exact source/policy and generation remain bound. Final operator approval is separate.')
    add('delivery.execution', [p for p in controls if p not in support.FILES],
        'Execute required checks over the exact archive and full production-pending scope, including recovery/interruption refusal paths.',
        'Exact build/client/beta identities, complete pending classification and delivery safety regressions pass; final operator approval remains separate.')
    covered = {p for case in groups.values() for p in case['paths']}
    add('runtime.other', [p for p in shipping if p not in covered],
        'Review and exercise the remaining listed shipping changes on the pinned beta.',
        'The complete pending runtime scope has evidence; unknown paths are not silently treated as documentation.')
    return list(groups.values())


def candidate(source, manifest, archive_hash, proof, beta_record, generation, production):
    if not isinstance(production, dict) or not production.get('files'):
        raise ValueError('Observed production baseline missing; cannot classify complete pending changes')
    with tempfile.TemporaryDirectory() as directory:
        baseline = Path(directory)/'prod.json'; baseline.write_text(json.dumps(production))
        pending = preview(source, receipt=baseline, target='prod')
    p = beta_record.get('compatibility')
    if (beta_record.get('source_sha') != manifest['source_sha'] or str(beta_record.get('run_id')) != str(manifest['run_id'])
            or p != proof or beta_record.get('container') != 'new-haven-beta'):
        raise ValueError('Installed beta does not match exact candidate proof')
    client = json.loads((source/'.release/client-evidence.json').read_text())
    if (not proof_matches(proof, client['compatibility_key']) or proof.get('release_sha256') != archive_hash
            or proof.get('source_sha') != manifest['source_sha'] or proof.get('tree_sha') != manifest['tree_sha']
            or str(proof.get('run_id')) != str(manifest['run_id'])
            or not re.fullmatch(r'[a-f0-9]{64}', proof.get('pack_sha256', ''))):
        raise ValueError('Candidate archive/client/beta proof mismatch')
    value = dict(test_image=machine.QUALIFIED_TEST_IMAGE, source_sha=manifest['source_sha'], tree_sha=manifest['tree_sha'], main_run=str(manifest['run_id']),
                 release_sha256=archive_hash, version=manifest['version'], pack_sha256=proof['pack_sha256'],
                 client_payload_sha256=client['payload_sha256'], compatibility_key=client['compatibility_key'],
                 beta_receipt_sha256=fingerprint(beta_record), beta_generation=generation,
                 production_baseline_sha256=fingerprint(production), production_source_sha=production['source_sha'], pending=pending,
                 core_implementation=feedback.core_identity(source, manifest), auth_config_files={p:h for p,h in production['files'].items() if auth_path(p)}, support_files={p: manifest['files'].get(p) for p in support.FILES}, cases=human_cases(pending), pending_files={p: manifest['files'].get(p) for p in pending['shipping']}, policy_sha256=policy(),
                 observer_sha256=hashlib.sha256(observer_source().encode()).hexdigest())
    value['id'] = fingerprint(value)
    return value


def observer_source():
    """Stream exact trusted local primitives; no target modules or disk staging.

    inspect resolves imported functions from this trusted main checkout, never
    from candidate input or target code. The complete payload hash is part of
    candidate identity and the readiness summary.
    """
    from production_consumer_preflight import consumer_preflight
    from runtime import hashes, observed
    from plan import hash_bytes, fingerprint
    primitives = '\n'.join(inspect.getsource(f) for f in (hash_bytes, fingerprint, hashes, observed, consumer_preflight))
    return ('import hashlib, json, re, subprocess, sys\nfrom pathlib import Path, PurePosixPath\n' + primitives + r'''
root = Path(sys.argv[1])
if not root.is_absolute() or root.resolve() != root or not root.is_dir():
    raise ValueError('Unsafe production root')
path = root/'.newhaven-runtime.json'
if path.is_symlink():
    raise ValueError('Symlinked runtime receipt')
if not path.exists():
    print('null')
else:
    before = path.read_bytes()
    record = json.loads(before)
    if (record.get('schema') != 1 or record.get('container') != 'new-haven'
            or not re.fullmatch(r'sha256:[0-9a-f]{64}', record.get('image_id', ''))
            or not isinstance(record.get('observed_paths'), list) or not record['observed_paths']
            or not isinstance(record.get('observed'), dict) or not record['observed']
            or not isinstance(record.get('files'), dict) or not record['files']):
        raise ValueError('Missing exact production observation identity')
    paths = record['observed_paths'] + list(record['observed']) + list(record['files'])
    for relative in paths:
        if (not isinstance(relative, str) or not relative or not PurePosixPath(relative).parts or PurePosixPath(relative).is_absolute()
                or '..' in PurePosixPath(relative).parts or str(PurePosixPath(relative)) != relative):
            raise ValueError('Unsafe receipt path')
        current = root
        for part in PurePosixPath(relative).parts:
            current = current/part
            if current.is_symlink():
                raise ValueError('Symlinked receipt path')
    for digest in record['observed'].values():
        if not isinstance(digest, str) or not re.fullmatch(r'[0-9a-f]{64}', digest):
            raise ValueError('Invalid observed digest')
    observed(root, record)
    if path.is_symlink() or path.read_bytes() != before:
        raise ValueError('Runtime receipt changed during observation')
    record['_consumer_preflight'] = consumer_preflight(root)
    print(json.dumps(record))
''')


def observed_production(environment):
    """Read only: Python source travels on stdin; nothing is installed/staged."""
    host, user = environment.get('PROD_HOST', ''), environment.get('PROD_USER', '')
    root = environment.get('PROD_ROOT') or '/opt/new-haven'
    if not re.fullmatch(r'[A-Za-z0-9.-]+', host) or not re.fullmatch(r'[a-z_][a-z0-9_-]*', user) or not re.fullmatch(r'/[A-Za-z0-9/_-]+', root):
        raise ValueError('Trusted production observation configuration required')
    command = shlex.join(['python3', '-B', '-', root])
    result = subprocess.run(['ssh', '-F', '/dev/null', '-i', environment['NH_SSH_KEY'], '-o', 'BatchMode=yes',
        '-o', 'IdentitiesOnly=yes', '-o', 'StrictHostKeyChecking=yes', '-o', 'UserKnownHostsFile='+environment['NH_KNOWN_HOSTS'],
        user+'@'+host, command], input=observer_source(), text=True, capture_output=True, check=True, timeout=120)
    return json.loads(result.stdout)


def build_evidence(source):
    """Require positive evidence for the complete manifest, including exact jar bytes."""
    build = json.loads((source/'.release/build-evidence.json').read_text())
    mods = tomllib.loads((source/'mods/manifest.toml').read_text())['mods']
    entries = build.get('mods')
    if build.get('schema') != 1 or not mods or not isinstance(entries, dict) or set(entries) != set(mods):
        raise ValueError('Missing complete selected build/GameTest evidence')
    for name, mod in mods.items():
        entry = entries[name]
        jar = source/f'mods/{name}/build/libs/{mod["jar"]}'
        if (not isinstance(entry, dict) or entry.get('build') != 'passed'
                or entry.get('gametest') != ('passed' if mod['gametest'] else 'not-required')
                or not jar.is_file() or jar.is_symlink() or entry.get('jar_sha256') != sha256(jar)):
            raise ValueError('Missing successful exact-jar build/GameTest evidence: ' + name)
    return build


@contextmanager
def snapshot(run_id):
    import deliver
    workflow = trusted_run(run_id, '.github/workflows/ci.yml')
    beta = beta_root()
    with lease_lock(beta), tempfile.TemporaryDirectory(prefix='nh-acceptance-candidate-') as directory:
        directory = Path(directory)
        release_meta = download(run_id, 'release', directory/'release')
        proof_meta = download(run_id, 'beta-proof', directory/'proof')
        archive = directory/'release/release.tar.gz'
        source = directory/'source'
        manifest = extract(archive, source)
        proof = json.loads((directory/'proof/beta-proof.json').read_text())
        if manifest['source_sha'] != workflow['head_sha'] or str(manifest['run_id']) != str(run_id):
            raise ValueError('Release identity differs from trusted main run')
        deliver.identity(archive, manifest, proof)
        client = json.loads((source/'.release/client-evidence.json').read_text())
        if tree_hash(source/'.release/client') != client['payload_sha256'] or pair(source, client['payload_sha256']) != client['compatibility_key']:
            raise ValueError('Prepared client identity differs')
        runtime = beta/'.newhaven-runtime.json'
        before = runtime.read_bytes(); generation = runtime.stat().st_mtime_ns
        record = json.loads(before)
        deliver.beta_health(manifest, dict(os.environ, NH_BETA_ROOT=str(beta)), candidate_source=source)
        if runtime.read_bytes() != before or runtime.stat().st_mtime_ns != generation:
            raise ValueError('Beta changed during candidate observation')
        actual = deliver.public_client(source, {**manifest, **proof['client_publication']}, dict(os.environ), directory/'pack.sha256')
        if actual != proof['pack_sha256']:
            raise ValueError('Public beta client differs')
        production = observed_production(os.environ)
        consumer_preflight = production.pop('_consumer_preflight', None) if production else None
        value = candidate(source, manifest, sha256(archive), proof, record, generation, production)
        build = build_evidence(source)
        try:
            logs = run('gh', 'run', 'view', positive(run_id), '--repo', repo(), '--log')
            reused = set(re.findall(r'Reused tested ([A-Za-z0-9_-]+)', logs))
            builds = {name: dict(build=entry['build'], gametest=entry['gametest'],
                                origin='reused verified evidence' if name in reused else 'executed/structurally verified in this main run')
                      for name, entry in build['mods'].items()}
        except (subprocess.SubprocessError, OSError):
            builds = {name: dict(build=entry['build'], gametest=entry['gametest'], origin='execution/reuse detail unavailable; consult main logs')
                      for name, entry in build['mods'].items()}
        value['evidence'] = dict(production_consumer_preflight=consumer_preflight, builds=builds, join_reused_from=proof.get('reused_join_from'), main_run_url=f'https://github.com/{repo()}/actions/runs/{run_id}',
                                 release_artifact=release_meta, beta_proof_artifact=proof_meta)
        yield value, beta


def validate_results(cases, raw):
    if not isinstance(raw, list) or len(raw) != len(cases):
        raise ValueError('Every required human case needs an actual result')
    expected = {c['id'] for c in cases}
    seen = set()
    for row in raw:
        if (not isinstance(row, dict) or set(row) != {'id', 'status', 'actual'}
                or row.get('id') not in expected or row['id'] in seen
                or row.get('status') not in ('passed', 'failed')
                or not isinstance(row.get('actual'), str) or not row['actual'].strip() or len(row['actual']) > 2000):
            raise ValueError('Invalid/missing/duplicate human result; identity and waivers are not input fields')
        seen.add(row['id'])
    return sorted(raw, key=lambda r: r['id'])


def match_candidate(record, current):
    # Link/expiry metadata is not part of semantic identity, all other fields are.
    left = {k: v for k, v in record['candidate'].items() if k != 'evidence'}
    right = {k: v for k, v in current.items() if k != 'evidence'}
    if left != right or left.get('id') != fingerprint({k: v for k, v in left.items() if k != 'id'}):
        raise ValueError('Candidate superseded: source/archive/client/runtime/production pending diff/policy changed')


def machine_proof(run_id, current, session_run, expires_at):
    """Reauthenticate immutable proof at recording AND at promotion, never trust cached passes."""
    workflow = trusted_run(run_id, machine.WORKFLOW)
    identity = api(f'repos/{repo()}/actions/workflows/automated-acceptance.yml')
    if (type(identity.get('id')) is not int or identity['id'] <= 0 or identity.get('path') != machine.WORKFLOW or workflow.get('workflow_id') != identity.get('id')
            or workflow.get('run_attempt') != 1):
        raise ValueError('Wrong machine workflow identity/attempt')
    with tempfile.TemporaryDirectory(prefix='nh-machine-evidence-') as directory:
        metadata = download(run_id, machine.ARTIFACT, Path(directory))
        path = Path(directory)/machine.FILENAME
        if not path.is_file() or path.is_symlink() or path.stat().st_size > 2 * 1024 * 1024:
            raise ValueError('Missing or oversized machine evidence')
        document = json.loads(path.read_text())
        covered, gaps = machine.validate(document, current, session_run, workflow, repo())
        for row in document['executions']:
            if row['id'] == feedback.ID:
                refreshed = feedback.load(row['evidence']['run_id'], current)
                if refreshed != row['evidence']:
                    raise ValueError('Feedback dependency expired, revoked or changed')
        stamp = datetime.fromisoformat(workflow['created_at'].replace('Z', '+00:00')).timestamp()
        if document['recorded_at'] < stamp - 5 or document['expires_at'] > expires_at:
            raise ValueError('Machine proof outside workflow/session interval')
        reference = dict(run_id=positive(run_id), artifact=metadata, sha256=sha256(path), covered=covered, gaps=gaps, machine_binding=document['machine_binding'])
    return reference


def remaining_cases(current, proof):
    covered = set(proof['covered']) if proof else set()
    return [case for case in current['cases'] if case['id'] not in covered]


def gate(record, current, beta, now=None):
    validate_time(record, now)
    match_candidate(record, current)
    verify_pin(beta, record, now)
    proof = None
    if record.get('automated_results') is not None:
        saved = record['automated_results']
        proof = machine_proof(saved['run_id'], current, record['session_run'], record['expires_at'])
        if proof != saved:
            raise ValueError('Machine evidence superseded, revoked or changed')
    results = validate_results(remaining_cases(current, proof), record.get('results'))
    if record.get('state') != 'ready' or any(r['status'] != 'passed' for r in results):
        raise ValueError('Acceptance missing, pending or failed')


def summary(record):
    c = record['candidate']
    escape = lambda s: html.escape(str(s)).replace('|', '\\|').replace('\n', ' ')
    lines = ['# Candidate acceptance — ' + record['state'], '',
        '**Not production authorization.** Existing archive/client/beta/rollback/empty/save-safe/recovery gates still run at promotion.', '',
        f"Candidate `{c['id']}` · version `{escape(c['version'])}`", f"Source `{c['source_sha']}` · main run `{c['main_run']}`",
        f"Archive `{c['release_sha256']}`", f"Client pack `{c['pack_sha256']}` · payload `{c['client_payload_sha256']}`",
        f"Compatibility `{c['compatibility_key']}`", f"Installed beta receipt `{c['beta_receipt_sha256']}` · generation `{c['beta_generation']}`",
        f"Trusted streamed observer `{c['observer_sha256']}`",
        f"Production baseline `{c['production_baseline_sha256']}` · full pending action **{c['pending']['action']}**",
        f"Authenticated dispatch: {escape(record['provenance']['actor']['login'])} · {datetime.fromtimestamp(record['recorded_at'],timezone.utc).isoformat()}",
        f"Session expires {datetime.fromtimestamp(record['expires_at'],timezone.utc).isoformat()}", '',
        '## Required acceptance cases (machine proof and manual gaps)', '', '| Case | Scenario / expected | Actual result |', '| --- | --- | --- |']
    results = {r['id']: r for r in record.get('results', [])}
    for case in c['cases']:
        r = results.get(case['id'])
        proof = record.get('automated_results') or {}
        if case['id'] in proof.get('covered', []):
            r = dict(status='MACHINE VERIFIED', actual='Exact execution evidence in run '+proof['run_id']+'; not a human observation')
        lines.append(f"| {escape(case['id'])} | {escape(case['scenario'])} Expected: {escape(case['expected'])} | {escape(r['status']+': '+r['actual']) if r else 'PENDING — no human result'} |")
    lines += ['', '## Complete production-pending changes', ''] + ['- `'+escape(p)+'`' for p in c['pending']['shipping']]
    lines += ['', '## Automated evidence and operator decision', '',
        f"[Exact successful main checks/build and executed/reused evidence]({c['evidence']['main_run_url']}) · beta-proof artifact ID {c['evidence']['beta_proof_artifact']['id']}.",
        'Client join proof may be reused only under the existing exact compatibility rules; human results are never inferred from it.',
        'Restart delivery retains the existing occupied-player warning and save/drain/flush/health/recovery gates; require_empty remains a separate promotion choice.',
        'Recovery availability and current player counts are not attested by this human record; existing promotion checks must establish them.',
        f"Actions → Record candidate acceptance → Run workflow on main: action=record, run_id={c['main_run']}, session_run_id={record.get('session_run',record['provenance']['run_id'])}. Supply only id/status/actual for uncovered cases after actual testing; no tester identity or waiver fields.",
        'Each recording supersedes previous results. Failed or interrupted recording requires release, a NEW prepare session, and a complete fresh retest; earlier passes cannot be reused. Release or expiry invalidates acceptance.']
    lines += ['', '### Selected automated checks', '', '| Mod | Build / GameTests | Evidence origin |', '| --- | --- | --- |']
    for name, entry in c['evidence'].get('builds', {}).items():
        lines.append(f"| {escape(name)} | {escape(entry['build'])} / {escape(entry['gametest'])} | {escape(entry['origin'])} |")
    operational = c['evidence'].get('production_consumer_preflight')
    lines += ['', '### Production consumer read-only observation', '',
        'Diagnostic booleans only; metadata read does not prove Issues-write permission or production transport. Unknown observation does not imply missing credentials.']
    if operational is None:
        lines.append('Observation unavailable; no token-presence conclusion.')
    else:
        lines += ['| Observation | Value |', '| --- | --- |']
        lines += ['| '+escape(key)+' | '+str(value).lower()+' |' for key,value in sorted(operational.items())]
    reused_join = c['evidence'].get('join_reused_from')
    lines += ['', f"Client join: {'reused exact compatibility proof from main run '+str(reused_join) if reused_join else 'executed for this candidate'}." ]
    if record['state'] == 'ready':
        lines += ['', f"Acceptance is ready for the existing **Promote tested release** decision: main run `{c['main_run']}`, acceptance run `{record['provenance']['run_id']}`, confirmation `deploy-production`. No production action has run."]
    return '\n'.join(lines)+'\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['prepare', 'record', 'release'])
    parser.add_argument('--run', required=True)
    parser.add_argument('--session')
    parser.add_argument('--output', type=Path, default=Path('.dev/acceptance'))
    args = parser.parse_args()
    if args.action != 'prepare' and not args.session:
        parser.error('--session is required for record/release')
    provenance = current_dispatch()
    if args.action == 'release':
        session = load_record(args.session, 'session')
        if str(session['candidate']['main_run']) != positive(args.run): raise ValueError('Session run mismatch')
        beta = beta_root()
        with lease_lock(beta):
            verify_pin(beta, session)
            clear_pin(beta, session)
        print('Beta acceptance lease released; prior acceptance is invalid.')
        return
    with snapshot(positive(args.run)) as (current, beta):
        now = time.time()
        if args.action == 'prepare':
            check_pin(beta)
            pin = dict(candidate_id=current['id'], session_run=provenance['run_id'], nonce=uuid.uuid4().hex, expires_at=now+LIFETIME)
            write_atomic(beta/LEASE_FILE, pin)
            record = dict(schema=1, kind='session', repository=repo(), provenance=provenance, candidate=current,
                          pin=pin, recorded_at=now, expires_at=pin['expires_at'], state='human-pending', results=[])
        else:
            session = load_record(args.session, 'session')
            match_candidate(session, current); verify_pin(beta, session)
            binding = begin_result(beta, session, provenance)
            raw = os.environ.get('HUMAN_RESULTS', '')
            if len(raw) > MAX_JSON: raise ValueError('Human result input too large')
            machine_run = os.environ.get('AUTOMATED_RUN_ID', '')
            proof = machine_proof(machine_run, current, args.session, session['expires_at']) if machine_run else None
            if json.loads((beta/LEASE_FILE).read_text()).get('latest_machine') is not None:
                verify_machine(beta, proof['machine_binding'] if proof else None)
            results = validate_results(remaining_cases(current, proof), json.loads(raw))
            state = 'ready' if all(r['status']=='passed' for r in results) else 'human-failed'
            binding = finish_result(beta, session, binding, state)
            record = dict(schema=1, kind='acceptance', repository=repo(), provenance=provenance, candidate=current,
                          session_run=positive(args.session), pin=session['pin'], recorded_at=now,
                          expires_at=session['expires_at'], state=state, result_binding=binding, results=results)
            if proof is not None:
                record['automated_results'] = proof
        args.output.mkdir(parents=True, exist_ok=True)
        (args.output/('session.json' if args.action=='prepare' else 'acceptance.json')).write_text(json.dumps(record, indent=2)+'\n')
        text = summary(record)
        (args.output/'summary.md').write_text(text)
        if os.environ.get('GITHUB_STEP_SUMMARY'):
            with open(os.environ['GITHUB_STEP_SUMMARY'], 'a') as stream: stream.write(text)
        print(text)
        if record['state'] == 'human-failed': raise ValueError('Failed human cases block acceptance')


if __name__ == '__main__':
    main()
