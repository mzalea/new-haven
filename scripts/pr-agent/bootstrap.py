#!/usr/bin/env python3
"""Owner-run diagnosis or reviewed image build. Never logs in, enables, or deploys."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import pwd
import re
import subprocess
import tarfile
import tempfile
import time
import tomllib
import uuid

from controller import CONTROL, clean_env, git
from core import catalog
from executor import collect_metadata, docker_command, limit_output


def reviewed_source(commit):
    if not re.fullmatch(r'[0-9a-f]{40}', commit):
        raise ValueError('Source must be an exact reviewed default-branch SHA')
    if commit != git(CONTROL, 'rev-parse', 'HEAD').strip():
        raise ValueError('Build source must equal trusted checked-out workflow revision')
    # Git archive excludes ignored dependencies, .git, credentials and host caches.
    content = subprocess.check_output(['git', '-C', str(CONTROL), 'archive', commit], env=clean_env(), timeout=60)
    if len(content) > 150_000_000:
        raise ValueError('Reviewed source exceeds archive size limit')
    return content


def extract_source(content, target):
    with tarfile.open(fileobj=io.BytesIO(content)) as archive:
        # No tracked symlink may lead outside context. Python's data filter rejects it.
        archive.extractall(target, filter='data')
    # BuildKit must never transmit tracked secret/configuration directories either.
    (target/'.dockerignore').write_text('.git\n.dev\n.env\n**/.env\n.codex\n.agents\n**/node_modules\n**/.gradle\n')


def build_image(commit, output):
    source = reviewed_source(commit)
    with tempfile.TemporaryDirectory(prefix='nh-reviewed-image-', dir=os.environ.get('RUNNER_TEMP')) as directory:
        root = Path(directory)
        extract_source(source, root/'source')
        iid = root/'image-id'
        # No secrets, SSH forwarding, host binds, socket or privileged build flags.
        subprocess.run(['docker', 'build', '--pull=false', '--iidfile', str(iid),
                        '--file', str(root/'source/scripts/pr-agent/image/Dockerfile'),
                        str(root/'source')], env=clean_env(), check=True, timeout=7200)
        image = iid.read_text().strip()
        if not re.fullmatch('sha256:[0-9a-f]{64}', image):
            raise ValueError('Build did not produce an immutable image ID')
        # Re-run the whole trusted catalog offline with the same storage/network
        # boundaries as PR execution. A successful online warm-up alone is insufficient.
        workspace = root/'source'
        git(workspace, 'init')
        git(workspace, 'add', '--force', '.')
        git(workspace, '-c', 'user.name=New Haven', '-c', 'user.email=new-haven@localhost', 'commit', '-m', 'Reviewed image canary')
        canary_head = git(workspace, 'rev-parse', 'HEAD').strip()
        metadata_hash = collect_metadata(workspace)
        manifest = tomllib.loads((CONTROL/'mods/manifest.toml').read_text())['mods']
        results = []
        progress = output.with_name('image-canary.json')
        progress.write_text(json.dumps(dict(image=image, source_sha=commit, complete=False, results=[]), indent=2)+'\n')
        for test, spec in catalog(manifest).items():
            name = 'nh-image-canary-' + uuid.uuid4().hex[:16]
            try:
                with (root/'test.log').open('wb') as log:
                    completed = subprocess.run(docker_command(image, workspace, test, manifest, name, base=canary_head, head=canary_head),
                        env=clean_env(), stdout=log, stderr=subprocess.STDOUT, timeout=spec['seconds'], preexec_fn=limit_output)
                with (root/'test.log').open('rb') as log:
                    log.seek(max(0, (root/'test.log').stat().st_size-1200))
                    tail = log.read().decode(errors='replace')
                results.append(dict(id=test, exit=completed.returncode, tail=tail))
                progress.write_text(json.dumps(dict(image=image, source_sha=commit, complete=False, results=results), indent=2)+'\n')
                if completed.returncode:
                    raise ValueError('Offline image canary failed: ' + test + '; image is not approved for activation')
            finally:
                subprocess.run(['docker', 'rm', '--force', name], env=clean_env(), capture_output=True, check=True, timeout=30)
        record = dict(schema=1, complete=True, offline_results=results, modrinth_metadata_sha256=metadata_hash, source_sha=commit, source_archive_sha256=hashlib.sha256(source).hexdigest(),
                      image=image, owner=pwd.getpwuid(os.getuid()).pw_name, created_at=int(time.time()),
                      production_enabled=False, activation_enabled=False)
        output.write_text(json.dumps(record, indent=2)+'\n')
        return image


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--operation', choices=['diagnose', 'install-codex', 'build-image'], default='diagnose')
    parser.add_argument('--source', required=True)
    parser.add_argument('--output', required=True, type=Path)
    args = parser.parse_args()
    owner = pwd.getpwuid(os.getuid()).pw_name
    if owner != 'newhaven' or os.getuid() == 0:
        raise ValueError('Run directly as existing newhaven runner owner; no sudo or impersonation')
    args.output.mkdir(parents=True, exist_ok=True)
    reviewed_source(args.source)
    if args.operation == 'install-codex':
        # Installs only the pinned binary into this owner's mise tree; never authenticates.
        subprocess.run(['mise', 'install', 'codex@0.162.1'], env=clean_env(), check=True, timeout=600)
        location = subprocess.check_output(['mise', 'where', 'codex@0.162.1'], env=clean_env(), text=True, timeout=30).strip()
        os.environ['NH_CODEX_BIN'] = str(Path(location)/'bin/codex')
        (args.output/'codex-install.json').write_text(json.dumps(dict(
            owner=owner, version='0.162.1', binary=os.environ['NH_CODEX_BIN'], authentication_changed=False), indent=2)+'\n')
    image = os.environ.get('NH_PR_TEST_IMAGE', '')
    if args.operation == 'build-image':
        try:
            image = build_image(args.source, args.output/'image.json')
        except (ValueError, OSError, subprocess.SubprocessError) as error:
            (args.output/'image-failure.json').write_text(json.dumps(dict(
                source_sha=args.source, owner=owner, error=str(error), activation_enabled=False), indent=2)+'\n')
            raise
    env = clean_env()
    env['NH_CODEX_BIN'] = os.environ.get('NH_CODEX_BIN') or 'codex'
    env['NH_PR_TEST_IMAGE'] = image
    result = subprocess.run(['python3', str(CONTROL/'scripts/pr-agent/preflight.py')],
                            env=env, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=180)
    # preflight emits only labels, never login tokens or Docker configuration.
    report = dict(schema=1, owner=owner, uid=os.getuid(), source_sha=args.source, codex_binary=env['NH_CODEX_BIN'],
                  image=image, preflight_exit=result.returncode, diagnostics=result.stdout,
                  activation_enabled=False, production_enabled=False)
    (args.output/'preflight.json').write_text(json.dumps(report, indent=2)+'\n')
    print(result.stdout)
    if os.environ.get('GITHUB_STEP_SUMMARY'):
        Path(os.environ['GITHUB_STEP_SUMMARY']).write_text(
            f'Runner owner: `{owner}`; reviewed source: `{args.source}`; image: `{image or "missing"}`\n\n'
            '```text\n'+result.stdout+'\n```\n\nNo activation or production action performed.\n')
    return result.returncode


if __name__ == '__main__':
    raise SystemExit(main())
