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

from bundle import extract

ROOT = Path(__file__).resolve().parents[2]


def file_hash(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def run(*args, cwd=None, env=None, capture=False):
    return subprocess.check_output(args, cwd=cwd, env=env, text=True) if capture else subprocess.run(args, cwd=cwd, env=env, check=True)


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


def public_client(source, manifest, environment, output):
    run('python3', str(source/'scripts/verify-client-pack.py'), '--base-url', 'https://pack.mzalea.com/beta',
        '--channel', 'beta', '--source-sha', manifest['source_sha'], '--version', manifest['version'],
        '--timeout', '300', '--emit-pack-sha', str(output), env=environment)
    return output.read_text().strip()


def beta_health(manifest, environment):
    beta = Path(environment['NH_BETA_ROOT'])
    data = beta/'server/beta/data'
    if (data/'.newhaven-handoff-failure.json').exists():
        raise ValueError('Beta is quarantined')
    marker = json.loads((data/'.newhaven-deploy.json').read_text())
    if marker['source']['sha'] != manifest['source_sha']:
        raise ValueError('Beta is not running this release; deploy it to beta first')
    if run('docker', 'inspect', '-f', '{{.State.Health.Status}}', 'new-haven-beta', capture=True).strip() != 'healthy':
        raise ValueError('Beta is not healthy')


def deploy(channel, archive, receipt_path):
    archive = archive.resolve()
    receipt_path = receipt_path.resolve()
    with tempfile.TemporaryDirectory(prefix='nh-release-') as directory:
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
        if channel == 'prod':
            if (os.environ.get('AUTHORIZED_SOURCE_SHA') != manifest['source_sha']
                    or os.environ.get('AUTHORIZED_RUN_ID') != manifest['run_id']):
                raise ValueError('Release does not match the authorized successful main run')
            receipt = json.loads(receipt_path.read_text())
            identity(archive, manifest, receipt)
            beta_health(manifest, environment)
            actual = public_client(source, manifest, environment, Path(directory)/'pack.sha256')
            if actual != receipt['pack_sha256']:
                raise ValueError('Public beta client differs from beta-tested client')
            # Always rerun the join gate with the downloaded jars. Never rebuild.
            environment['NH_EXPECTED_PACK_SHA256'] = actual
            run('bash', str(source/'scripts/ci/client-join-smoke.sh'), cwd=source, env=environment)
            run('bash', str(source/'scripts/release/prod.sh'), cwd=source, env=environment)
        else:
            beta = Path(environment['NH_BETA_ROOT']).resolve()
            if beta == ROOT or not beta.is_relative_to('/srv/new-haven'):
                raise ValueError('Beta must be an isolated permanent directory under /srv/new-haven')
            run('bash', str(source/'scripts/client-server-handoff.sh'), 'beta', 'bash', str(source/'scripts/release/beta.sh'), cwd=source, env=environment)
            beta_health(manifest, environment)
            actual = public_client(source, manifest, environment, Path(directory)/'pack.sha256')
            environment['NH_EXPECTED_PACK_SHA256'] = actual
            run('bash', str(source/'scripts/ci/client-join-smoke.sh'), cwd=source, env=environment)
            receipt = {key: manifest[key] for key in ('source_sha', 'tree_sha', 'run_id')}
            receipt.update(schema=1, release_sha256=file_hash(archive),
                           pack_sha256=actual, client_join='passed')
            receipt_path.parent.mkdir(parents=True, exist_ok=True)
            receipt_path.write_text(json.dumps(receipt, indent=2)+'\n')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['authorize', 'beta', 'prod'])
    parser.add_argument('input')
    parser.add_argument('--confirm', default='')
    parser.add_argument('--receipt', type=Path)
    args = parser.parse_args()
    if args.action == 'authorize':
        print(authorize(args.input, args.confirm))
    else:
        if args.receipt is None: parser.error('--receipt is required')
        deploy(args.action, Path(args.input), args.receipt)
