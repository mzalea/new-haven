#!/usr/bin/env python3
"""One artifact, two targets. Preserve the existing save-safe handoff primitives."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shlex
import subprocess
import tempfile
import time

from bundle import extract
from client import pair, tree_hash
from evidence import proof_matches
from plan import preview, fingerprint
from runtime import receipt as runtime_receipt, observed, write_atomic
import acceptance

ROOT = Path(__file__).resolve().parents[2]


def file_hash(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def run(*args, cwd=None, env=None, capture=False):
    started=time.monotonic()
    try:
        return subprocess.check_output(args, cwd=cwd, env=env, text=True) if capture else subprocess.run(args, cwd=cwd, env=env, check=True)
    finally:
        print(f'phase {Path(args[0]).name}: {time.monotonic()-started:.2f}s',flush=True)


def authorize(run_id, confirm):
    if confirm != 'deploy-production' or not re.fullmatch(r'[1-9][0-9]*', run_id):
        raise ValueError('Supply a run ID and the exact confirmation deploy-production')
    repository = os.environ.get('GITHUB_REPOSITORY', 'mzalea/new-haven')
    record = json.loads(run('gh', 'api', f'repos/{repository}/actions/runs/{run_id}', capture=True))
    if (record['path'] != '.github/workflows/ci.yml' or record['event'] != 'push'
            or record['head_branch'] != 'main' or record['conclusion'] != 'success'
            or record['repository']['full_name'] != repository):
        raise ValueError('Only a successful main Build and Beta run may be promoted')
    if 'GITHUB_ENV' in os.environ:
        with open(os.environ['GITHUB_ENV'], 'a') as stream:
            stream.write(f'AUTHORIZED_SOURCE_SHA={record["head_sha"]}\nAUTHORIZED_RUN_ID={run_id}\n')
    return record['head_sha']


def identity(archive, manifest, receipt):
    if receipt.get('schema') != 1 or receipt.get('client_join') != 'passed':
        raise ValueError('Missing successful beta/client-join proof')
    for key in ('source_sha', 'tree_sha', 'run_id'):
        if str(receipt.get(key)) != str(manifest[key]):
            raise ValueError(f'Beta proof differs from release {key}')
    if receipt.get('release_sha256') != file_hash(archive):
        raise ValueError('Beta proof names different artifact bytes')
    if not re.fullmatch(r'[0-9a-f]{64}', receipt.get('pack_sha256', '')):
        raise ValueError('Beta proof lacks exact public client-pack identity')


def public_client(source, manifest, environment, output, channel="beta"):
    run('python3', str(source/'scripts/verify-client-pack.py'), '--base-url', 'https://pack.mzalea.com'+('/beta' if channel == 'beta' else ''),
        '--channel', channel, '--source-sha', manifest['source_sha'], '--version', manifest['version'],
        '--timeout', '300', '--emit-pack-sha', str(output), env=environment)
    return output.read_text().strip()


def wait_beta_health(timeout=90):
    # Minecraft's console can respond before Docker's periodic health probe runs.
    deadline = time.monotonic() + timeout
    while True:
        status = run('docker', 'inspect', '-f', '{{.State.Health.Status}}', 'new-haven-beta', capture=True).strip()
        if status == 'healthy':
            return
        if status != 'starting' or time.monotonic() >= deadline:
            raise ValueError(f'Beta is not healthy: {status}')
        time.sleep(2)


def beta_health(manifest, environment, candidate_source=None):
    beta = Path(environment['NH_BETA_ROOT'])
    data = beta/'server/beta/data'
    if (data/'.newhaven-handoff-failure.json').exists():
        raise ValueError('Beta is quarantined')
    runtime = beta/'.newhaven-runtime.json'
    if candidate_source is not None:
        # The previous receipt intentionally remains unchanged until the new join
        # succeeds. After a handoff, compare live files with the candidate instead.
        runtime_receipt(candidate_source, beta, manifest, 'beta')
    elif runtime.exists():
        record = json.loads(runtime.read_text())
        observed(beta, record)
    else:
        marker = json.loads((data/'.newhaven-deploy.json').read_text())
        if marker['source']['sha'] != manifest['source_sha']:
            raise ValueError('Beta is not running this release; deploy it to beta first')
    wait_beta_health()


def observe_beta_baseline(source, beta, manifest, previous):
    if not previous:
        return
    try:
        observed(beta, previous)
    except ValueError:
        # A prior attempt may have installed the complete candidate and failed
        # before recording its proof. Permit retry only when every managed and
        # live datapack byte already matches this verified incoming artifact.
        # Partial installs, missing/extra files and arbitrary drift still fail.
        runtime_receipt(source, beta, manifest, 'beta')
        print('Beta already contains the exact incoming candidate; repeating the handoff and proof without advancing its receipt')


from contextlib import contextmanager
import shutil


@contextmanager
def remote_stage(source, archive, environment):
    host, user = environment['PROD_HOST'], environment['PROD_USER']
    root = environment.get('PROD_ROOT') or '/opt/new-haven'
    if not re.fullmatch(r'[A-Za-z0-9.-]+',host) or not re.fullmatch(r'[a-z_][a-z0-9_-]*',user) or not re.fullmatch(r'/[A-Za-z0-9/_-]+',root):
        raise ValueError('Unsafe production coordinates')
    ssh = ['ssh','-F','/dev/null','-i',environment['NH_SSH_KEY'],'-o','BatchMode=yes','-o','IdentitiesOnly=yes','-o','StrictHostKeyChecking=yes','-o','UserKnownHostsFile='+environment['NH_KNOWN_HOSTS'],user+'@'+host]
    stage = subprocess.check_output(ssh+['mktemp -d /tmp/nh-release.XXXXXXXX'],text=True).strip()
    if not re.fullmatch(r'/tmp/nh-release\.[A-Za-z0-9]{8}',stage): raise ValueError('Unsafe remote stage')
    try:
        with archive.open('rb') as stream:
            subprocess.run(ssh+[shlex.join(['tar','xzf','-','-C',stage])],stdin=stream,check=True)
        def invoke(action, proof=None):
            command = ['python3',stage+'/scripts/release/remote-entry.py',action,'--root',root,'--target','prod']
            if action == 'reload' and environment.get('NH_AUTO_RELOAD') == 'enabled':
                # Remote also requires its own operator opt-in; do not forward it.
                command.append('--automatic')
            if proof is not None: command.append('--proof')
            output = subprocess.check_output(ssh+[shlex.join(command)],input=json.dumps(proof) if proof is not None else None,text=True)
            return json.loads(output) if action == 'observe' else None
        environment['NH_REMOTE_RELEASE_SOURCE']=stage
        yield invoke
    finally:
        environment.pop('NH_REMOTE_RELEASE_SOURCE',None)
        subprocess.run(ssh+[shlex.join(['rm','-rf','--',stage])],check=True)


def retain_release(archive, proof):
    destination = Path(os.environ.get('NH_RELEASE_STORE','/srv/new-haven/releases/prod'))
    destination.mkdir(parents=True,exist_ok=True)
    for suffix,source in [('tar.gz',archive),('json',proof)]:
        current=destination/('current.'+suffix); previous=destination/('previous.'+suffix)
        if current.exists(): shutil.copyfile(current,previous)
        temporary=destination/('next.'+suffix);shutil.copyfile(source,temporary);temporary.replace(current)


def deploy(channel, archive, receipt_path, rollback=False, acceptance_run=None):
    automatic = channel == 'auto'
    if automatic and os.environ.get('NH_AUTO_RELOAD') != 'enabled':
        print('Automatic production reload disabled; no target writes')
        return
    archive = archive.resolve()
    receipt_path = receipt_path.resolve()
    with acceptance.lease_lock(acceptance.beta_root()), tempfile.TemporaryDirectory(prefix='nh-release-') as directory:
        source = Path(directory)/'source'
        manifest = extract(archive, source)
        environment = dict(os.environ, NH_SOURCE_SHA=manifest['source_sha'], NH_SOURCE_TREE_SHA=manifest['tree_sha'],
                           NH_SOURCE_KIND='github', NH_SOURCE_DIRTY='false', NH_VERSION=manifest['version'],
                           NH_SOURCE_REPO=str(source), NH_BETA_ROOT=os.environ.get('NH_BETA_ROOT', '/srv/new-haven/beta'))
        environment.update(NH_SERVER_UID=str(os.getuid()), NH_SERVER_GID=str(os.getgid()), NH_EXEC_USER=str(os.getuid()))
        environment['NH_WORKFLOW_RUN_ID'] = os.environ.get('GITHUB_RUN_ID', manifest['run_id'])
        environment['NH_WORKFLOW_URL'] = f'https://github.com/mzalea/new-haven/actions/runs/{environment["NH_WORKFLOW_RUN_ID"]}'
        if environment.get('NH_PACK_SSH_KEY'):
            key = Path(environment['NH_PACK_SSH_KEY'])
            hosts = Path(environment['NH_PACK_KNOWN_HOSTS'])
            if not key.is_file() or key.stat().st_mode & 0o077 or not hosts.is_file():
                raise ValueError('Pack deploy key must be private and pinned known_hosts must exist')
            environment['NH_PACK_REMOTE'] = 'git@github.com:mzalea/new-haven-pack.git'
            environment['GIT_SSH_COMMAND'] = shlex.join(['ssh', '-F', '/dev/null', '-i', str(key),
                '-o', 'BatchMode=yes', '-o', 'IdentitiesOnly=yes', '-o', 'StrictHostKeyChecking=yes',
                '-o', 'UserKnownHostsFile='+str(hosts)])
        elif not environment.get('GH_TOKEN'):
            raise ValueError('Configure a repository-scoped pack deploy key or PACK_PUBLISH_TOKEN')
        client_record = json.loads((source/'.release/client-evidence.json').read_text())
        prepared = source/'.release/client'
        if tree_hash(prepared) != client_record['payload_sha256'] or pair(source, client_record['payload_sha256']) != client_record['compatibility_key']:
            raise ValueError('Prepared client or compatibility identity differs')
        environment['NH_PREPARED_CLIENT'] = str(prepared)
        environment['NH_AUTO_RELOAD'] = os.environ.get('NH_AUTO_RELOAD', '')
        beta = Path(environment['NH_BETA_ROOT']).resolve()
        if beta == ROOT or not beta.is_relative_to('/srv/new-haven'):
            raise ValueError('Beta must be an isolated permanent directory under /srv/new-haven')
        if channel == 'beta':
            acceptance.check_pin(beta)
        runtime_path = beta/'.newhaven-runtime.json'
        previous = json.loads(runtime_path.read_text()) if runtime_path.exists() else None
        oldproof = previous.get('compatibility') if previous else None
        current_client = dict(source_sha=manifest['source_sha'], version=manifest['version'])
        if previous and previous.get('client_input_sha256') == client_record['input_sha256']:
            if not previous.get('client_publication'): raise ValueError('Missing existing client identity')
            current_client = previous['client_publication']
            public_manifest = {**manifest, **current_client}
            actual = public_client(source, public_manifest, environment, Path(directory)/'pack.sha256')
            if actual != previous['pack_sha256']: raise ValueError('Existing public client changed')
            environment.update(NH_CLIENT_UNCHANGED='1', NH_EXISTING_CLIENT_VERIFIED='1', NH_CLIENT_UPDATE='0')
        action = preview(source, receipt=runtime_path, target='beta')['action'] if previous else 'restart-manual'
        if channel in ('prod','auto'):
            environment.pop('NH_CLIENT_UNCHANGED',None)
            environment.pop('NH_EXISTING_CLIENT_VERIFIED',None)
            environment['NH_CLIENT_UPDATE']='1'
            if automatic:
                repository = os.environ.get('GITHUB_REPOSITORY','mzalea/new-haven')
                record = json.loads(run('gh','api',f'repos/{repository}/actions/runs/{manifest["run_id"]}',capture=True))
                if (record['path'] != '.github/workflows/ci.yml' or record['event'] != 'push' or record['head_branch'] != 'main' or record['head_sha'] != manifest['source_sha'] or record['repository']['full_name'] != repository or manifest['run_id'] != os.environ.get('GITHUB_RUN_ID')):
                    raise ValueError('Auto reload requires this trusted main workflow run')
            if not automatic and (os.environ.get('AUTHORIZED_SOURCE_SHA') != manifest['source_sha']
                    or os.environ.get('AUTHORIZED_RUN_ID') != manifest['run_id']):
                raise ValueError('Release does not match the authorized successful main run')
            proof = json.loads(receipt_path.read_text())
            identity(archive, manifest, proof)
            if not proof_matches(proof, client_record['compatibility_key']):
                raise ValueError('Missing exact successful compatibility proof')
            beta_health(manifest, environment)
            if any(not p.startswith('server/discord-bot/') for p in preview(source, receipt=runtime_path, target='beta')['shipping']):
                raise ValueError('Beta runtime differs from complete candidate')
            actual = public_client(source, {**manifest, **proof['client_publication']}, environment, Path(directory)/'pack.sha256')
            if actual != proof['pack_sha256']: raise ValueError('Public beta client differs from tested bytes')
            # Authentication/artifact provenance is established before remote staging.
            human = acceptance.load_record(acceptance_run or os.environ.get('NH_ACCEPTANCE_RUN_ID', ''), 'acceptance')
            run('bash',str(source/'scripts/release/require-empty.sh'),cwd=source,env=environment)
            # The production baseline is observed on the production host, not
            # inferred from main or from beta's more recent deployments.
            with remote_stage(source, archive, environment) as remote:
                target_record = remote('observe')
                if target_record:
                    baseline = Path(directory)/'prod-runtime.json';baseline.write_text(json.dumps(target_record))
                    action = preview(source, receipt=baseline, target='prod')['action']
                    current = target_record.get('last_reload_source') or target_record['source_sha']
                    if not rollback and subprocess.run(['git','merge-base','--is-ancestor',current,manifest['source_sha']],cwd=ROOT).returncode:
                        raise ValueError('Older or divergent production release requires --rollback')
                    environment['NH_BOT_UNCHANGED'] = str(not any(p.startswith('server/discord-bot/') for p in preview(source, receipt=baseline, target='prod')['shipping'])).lower().replace('true','1').replace('false','0')
                    if target_record.get('client_input_sha256') == client_record['input_sha256']:
                        publication = target_record.get('client_publication')
                        if not publication: raise ValueError('Production client identity missing')
                        prodpack = public_client(source,{**manifest,**publication},environment,Path(directory)/'prod-pack.sha256',channel='prod')
                        if prodpack != target_record.get('pack_sha256'): raise ValueError('Production client changed')
                        environment.update(NH_CLIENT_UNCHANGED='1',NH_EXISTING_CLIENT_VERIFIED='1',NH_CLIENT_UPDATE='0')
                else:
                    if not automatic and not rollback:
                        raise ValueError('Production baseline missing; inspect it and explicitly acknowledge --rollback before first promotion')
                    action = 'restart-manual'
                # Recompute from the freshly observed FULL production baseline and
                # exact currently installed beta, not latest PR/model suggestions.
                beta_health(manifest, environment, candidate_source=source)
                beta_record = json.loads(runtime_path.read_text())
                current_acceptance = acceptance.candidate(source, manifest, file_hash(archive), proof,
                    beta_record, runtime_path.stat().st_mtime_ns, target_record)
                acceptance.gate(human, current_acceptance, beta)
                if automatic and action != 'reload':
                    print(f'Production pending diff is {action}; manual delivery required; no writes')
                    return
                if action == 'reload':
                    import fcntl
                    lockroot=Path(environment.get('NH_HANDOFF_LOCK_ROOT',environment.get('XDG_RUNTIME_DIR','/tmp')+'/new-haven-handoffs'))
                    lockroot.mkdir(parents=True,exist_ok=True)
                    with (lockroot/'prod.lock').open('a') as lock:
                        fcntl.flock(lock,fcntl.LOCK_EX)
                        remote('reload')
                elif action == 'checks-only':
                    print('No pending production runtime changes')
                    return
                elif action == 'client-manual':
                    environment.pop('NH_CLIENT_UNCHANGED',None)
                    run('bash',str(source/'scripts/client-server-handoff.sh'),'prod','bash',str(source/'scripts/promote-client-pack.sh'),'prod',cwd=source,env=environment)
                elif action == 'bot-manual':
                    remote('bot')
                else:
                    run('bash', str(source/'scripts/release/prod.sh'), cwd=source, env=environment)
                if action != 'reload':
                    publication = target_record['client_publication'] if environment.get('NH_CLIENT_UNCHANGED') == '1' else dict(source_sha=manifest['source_sha'],version=manifest['version'])
                    remote('record', {**proof,'client_input_sha256':client_record['input_sha256'],'client_publication':publication})
            retain_release(archive, receipt_path)
            # Successful delivery ends the beta lease. Failed/quarantined paths
            # never get here and retain their session for explicit inspection.
            acceptance.clear_pin(beta, human)
        else:
            observe_beta_baseline(source, beta, manifest, previous)
            if action == 'reload':
                run('python3',str(source/'scripts/release/reload.py'),'--target','beta','--root',str(beta),cwd=source,env=environment)
            elif action == 'client-manual':
                environment.pop('NH_CLIENT_UNCHANGED',None)
                run('bash',str(source/'scripts/client-server-handoff.sh'),'beta','bash',str(source/'scripts/promote-client-pack.sh'),'beta',cwd=source,env=environment)
            elif action == 'bot-manual':
                print('Bot-only candidate: beta Minecraft stays running; manual bot promotion required')
            elif action != 'checks-only':
                run('bash', str(source/'scripts/client-server-handoff.sh'), 'beta', 'bash', str(source/'scripts/release/beta.sh'), cwd=source, env=environment)
            beta_health(manifest, environment, candidate_source=source)
            actual = public_client(source, {**manifest, **current_client}, environment, Path(directory)/'pack.sha256')
            if not proof_matches(oldproof, client_record['compatibility_key']):
                environment['NH_EXPECTED_PACK_SHA256'] = actual
                run('bash', str(source/'scripts/ci/client-join-smoke.sh'), cwd=source, env=environment)
            proof = {key: manifest[key] for key in ('source_sha', 'tree_sha', 'run_id')}
            proof.update(schema=1, release_sha256=file_hash(archive), pack_sha256=actual, client_join='passed',
                         compatibility_key=client_record['compatibility_key'], trusted_main_run=manifest['run_id'],
                         client_publication=current_client, reused_join_from=oldproof.get('trusted_main_run') if proof_matches(oldproof,client_record['compatibility_key']) else None)
            receipt_path.parent.mkdir(parents=True, exist_ok=True)
            receipt_path.write_text(json.dumps(proof, indent=2)+'\n')
            if action == 'bot-manual': return
            record = runtime_receipt(source,beta,manifest,'beta',proof)
            record.update(client_input_sha256=client_record['input_sha256'],client_publication=current_client,pack_sha256=actual)
            if previous: record['known_reload_errors']=previous.get('known_reload_errors',[])
            write_atomic(runtime_path,record)



if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['authorize', 'beta', 'prod', 'auto'])
    parser.add_argument('input')
    parser.add_argument('--confirm', default='')
    parser.add_argument('--receipt', type=Path)
    parser.add_argument('--rollback', action='store_true')
    parser.add_argument('--acceptance-run', help='Successful authenticated candidate acceptance workflow run')
    args = parser.parse_args()
    if args.action == 'authorize':
        print(authorize(args.input, args.confirm))
    else:
        if args.receipt is None: parser.error('--receipt is required')
        deploy(args.action, Path(args.input), args.receipt, args.rollback, args.acceptance_run)
