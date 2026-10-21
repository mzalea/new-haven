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


def immutable_image(image):
    if not re.fullmatch(r'sha256:[0-9a-f]{64}', image):
        raise ValueError('Explicit immutable local candidate image sha256 ID required')
    actual = subprocess.check_output(['docker', 'image', 'inspect', '--format', '{{.Id}}', image],
                                     env=clean_env(), text=True, timeout=15).strip()
    if actual != image:
        raise ValueError('Local candidate image identity does not match requested immutable ID')


MAX_HISTORY_BUNDLE = 64 * 1024 * 1024


def limit_history_bundle():
    import resource
    resource.setrlimit(resource.RLIMIT_FSIZE, (MAX_HISTORY_BUNDLE, MAX_HISTORY_BUNDLE))


def import_history(commit, workspace):
    """Copy only bounded trusted HEAD objects/refs, never control config/hooks/auth."""
    if git(CONTROL, 'rev-parse', 'HEAD').strip() != commit:
        raise ValueError('Canary history must match the exact trusted source HEAD')
    if git(CONTROL, 'rev-parse', '--is-shallow-repository').strip() != 'false':
        raise ValueError('Complete trusted history required; checkout fetch-depth must be zero')
    estimated = int(git(CONTROL, 'rev-list', '--disk-usage', commit).strip())
    if estimated > MAX_HISTORY_BUNDLE:
        raise ValueError('Trusted history exceeds reviewed 64MiB bundle bound')
    if (workspace/'.git').exists():
        raise ValueError('Canary history destination must not already contain Git configuration')
    with tempfile.TemporaryDirectory(prefix='nh-history-', dir=workspace.parent) as directory:
        bundle = Path(directory)/'trusted.bundle'
        git(CONTROL, 'bundle', 'create', str(bundle), 'HEAD', preexec_fn=limit_history_bundle, timeout=60)
        if bundle.stat().st_size > MAX_HISTORY_BUNDLE:
            raise ValueError('Trusted history bundle exceeds reviewed storage bound')
        heads = git(CONTROL, 'bundle', 'list-heads', str(bundle)).splitlines()
        if heads != [commit+' HEAD']:
            raise ValueError('Bundle exports unexpected trusted history refs')
        size = bundle.stat().st_size
        digest = hashlib.sha256(bundle.read_bytes()).hexdigest()
        # Empty template avoids even sample hooks; no source .git/config, remotes,
        # credential helpers, auth files, alternates or worktree links are copied.
        git(workspace, 'init', '--template=')
        git(workspace, 'bundle', 'verify', str(bundle))
        git(workspace, 'fetch', '--no-tags', '--no-write-fetch-head', str(bundle), 'HEAD:refs/heads/canary')
        git(workspace, 'symbolic-ref', 'HEAD', 'refs/heads/canary')
        git(workspace, 'reset', '--mixed', commit)
    if git(workspace, 'rev-parse', 'HEAD').strip() != commit:
        raise ValueError('Imported canary HEAD differs from trusted source')
    return dict(history_head_sha=commit, history_bundle_sha256=digest,
                history_bundle_bytes=size)


def offline_catalog(image, commit, source, workspace, output, *, operation, image_build_source=None):
    """Shared build/reverification gate. Approval is written after every cleanup."""
    output.unlink(missing_ok=True)
    immutable_image(image)
    history = import_history(commit, workspace)
    canary_head = commit
    metadata_hash = collect_metadata(workspace)
    manifest = tomllib.loads((CONTROL/'mods/manifest.toml').read_text())['mods']
    record = dict(schema=1, complete=False, **history, operation=operation, source_sha=commit, control_sha=commit,
                  source_archive_sha256=hashlib.sha256(source).hexdigest(),
                  image=image, image_build_source_sha=image_build_source,
                  image_build_source_basis='built-in-this-job' if operation == 'build-image' else 'operator-declared-unverified',
                  verification_run_id=os.environ.get('GITHUB_RUN_ID'), canary_base=canary_head, canary_head=canary_head,
                  modrinth_metadata_sha256=metadata_hash, owner=pwd.getpwuid(os.getuid()).pw_name,
                  created_at=int(time.time()), production_enabled=False, activation_enabled=False, offline_results=[])
    progress = output.with_name('image-canary.json')
    progress.write_text(json.dumps(record, indent=2)+'\n')
    for test, spec in catalog(manifest).items():
        name = 'nh-image-canary-' + uuid.uuid4().hex[:16]
        log = workspace.parent/'test.log'
        result = dict(id=test, exit=124, cleanup_passed=False, tail='')
        try:
            with log.open('wb') as stream:
                completed = subprocess.run(docker_command(image, workspace, test, manifest, name,
                    base=canary_head, head=canary_head), env=clean_env(), stdout=stream,
                    stderr=subprocess.STDOUT, timeout=spec['seconds'], preexec_fn=limit_output)
            result['exit'] = completed.returncode
        except (OSError, subprocess.SubprocessError) as error:
            result['error'] = type(error).__name__
        finally:
            if log.exists():
                with log.open('rb') as stream:
                    stream.seek(max(0, log.stat().st_size-1200))
                    result['tail'] = stream.read().decode(errors='replace')
                log.unlink()
            try:
                inspected = subprocess.run(['docker', 'inspect', '--format', '{{.State.OOMKilled}}', name],
                    env=clean_env(), capture_output=True, check=True, timeout=10)
                if inspected.stdout.strip() != b'false':
                    result['error'] = 'Container exceeded memory limit or state was not verifiable'
            except (OSError, subprocess.SubprocessError) as error:
                result['error'] = 'Container state verification failed: ' + type(error).__name__
            try:
                subprocess.run(['docker', 'rm', '--force', name], env=clean_env(), capture_output=True,
                               check=True, timeout=30)
                result['cleanup_passed'] = True
            except (OSError, subprocess.SubprocessError) as error:
                result['error'] = 'Container cleanup could not be verified: ' + type(error).__name__
        record['offline_results'].append(result)
        progress.write_text(json.dumps(record, indent=2)+'\n')
        if result['exit'] != 0 or result.get('error') or not result['cleanup_passed']:
            raise ValueError('Offline image canary failed: ' + test + '; image remains unapproved; see image-canary.json')
    record['complete'] = True
    output.write_text(json.dumps(record, indent=2)+'\n')
    return image


def prepare_image(commit, output, *, candidate=None, image_build_source=None):
    output.unlink(missing_ok=True)
    if candidate is not None:
        immutable_image(candidate)  # Reject tags/missing local IDs before archive work; never pull.
        if image_build_source is not None and not re.fullmatch('[0-9a-f]{40}', image_build_source):
            raise ValueError('Declared image build source must be an exact SHA')
    source = reviewed_source(commit)
    try:
        with tempfile.TemporaryDirectory(prefix='nh-reviewed-image-', dir=os.environ.get('RUNNER_TEMP')) as directory:
            root = Path(directory)
            extract_source(source, root/'source')
            image = candidate
            if image is None:
                iid = root/'image-id'
                subprocess.run(['docker', 'build', '--pull=false', '--iidfile', str(iid),
                                '--file', str(root/'source/scripts/pr-agent/image/Dockerfile'),
                                str(root/'source')], env=clean_env(), check=True, timeout=7200)
                image = iid.read_text().strip()
            return offline_catalog(image, commit, source, root/'source', output,
                operation='verify-image' if candidate is not None else 'build-image',
                image_build_source=image_build_source if candidate is not None else commit)
    except BaseException:
        output.unlink(missing_ok=True)
        raise


def build_image(commit, output):
    return prepare_image(commit, output)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--operation', choices=['diagnose', 'install-codex', 'build-image', 'verify-image'], default='diagnose')
    parser.add_argument('--source', required=True)
    parser.add_argument('--candidate-image', default='')
    parser.add_argument('--image-build-source', default='')
    parser.add_argument('--output', required=True, type=Path)
    args = parser.parse_args()
    owner = pwd.getpwuid(os.getuid()).pw_name
    if owner != 'newhaven' or os.getuid() == 0:
        raise ValueError('Run directly as existing newhaven runner owner; no sudo or impersonation')
    args.output.mkdir(parents=True, exist_ok=True)
    if args.operation in ('build-image', 'verify-image'):
        for name in ('image.json', 'image-canary.json', 'image-failure.json'):
            (args.output/name).unlink(missing_ok=True)
    reviewed_source(args.source)
    if args.operation == 'install-codex':
        # Installs only the pinned binary into this owner's mise tree; never authenticates.
        subprocess.run(['mise', 'install', 'codex@0.162.1'], env=clean_env(), check=True, timeout=600)
        location = subprocess.check_output(['mise', 'where', 'codex@0.162.1'], env=clean_env(), text=True, timeout=30).strip()
        os.environ['NH_CODEX_BIN'] = str(Path(location)/'bin/codex')
        (args.output/'codex-install.json').write_text(json.dumps(dict(
            owner=owner, version='0.162.1', binary=os.environ['NH_CODEX_BIN'], authentication_changed=False), indent=2)+'\n')
    image = os.environ.get('NH_PR_TEST_IMAGE', '')
    if args.operation in ('build-image', 'verify-image'):
        try:
            image = (prepare_image(args.source, args.output/'image.json', candidate=args.candidate_image,
                                   image_build_source=args.image_build_source or None)
                     if args.operation == 'verify-image' else build_image(args.source, args.output/'image.json'))
        except (ValueError, OSError, subprocess.SubprocessError) as error:
            (args.output/'image-failure.json').write_text(json.dumps(dict(
                source_sha=args.source, owner=owner, candidate_image=args.candidate_image,
                error=str(error)[:1500], activation_enabled=False), indent=2)+'\n')
            if os.environ.get('GITHUB_STEP_SUMMARY'):
                progress = args.output/'image-canary.json'
                details = json.loads(progress.read_text()) if progress.exists() else {}
                last = details.get('offline_results', [{}])[-1] if details.get('offline_results') else {}
                Path(os.environ['GITHUB_STEP_SUMMARY']).write_text(
                    'Image remains unapproved. See retained image-failure/image-canary artifacts.\n\n```text\n'
                    + last.get('tail', '')[-1200:] + '\n```\n')
            raise
    if args.operation == 'verify-image':
        if os.environ.get('GITHUB_STEP_SUMMARY'):
            Path(os.environ['GITHUB_STEP_SUMMARY']).write_text(
                f'Offline image catalog and cleanup passed for `{image}` against `{args.source}`.\n\n'
                'Approval artifact: image.json. No image variable, authentication, activation or production change.\n')
        return 0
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
