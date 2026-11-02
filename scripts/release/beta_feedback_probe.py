"""Read-only beta feedback runtime contract; call under the candidate observation lock.

This proves a real FIFO reader and exact staged worker inputs, not player login,
GitHub delivery, or a running consumer. It never reads credentials or DB contents.
"""
import hashlib
import json
import os
from pathlib import Path
import re
import stat
import subprocess


CONTRACT = 'beta-feedback-runtime'
ASSERTIONS = ('exact-worker-context', 'matching-live-beta', 'shared-fifo-reader',
              'matching-owner', 'private-state')
OVERLAY = 'server/beta/compose.feedback.yml'
BUILD_FILES = ('Dockerfile', 'package.json', 'package-lock.json', 'tsconfig.json', 'tsconfig.build.json')


def safe(path):
    path = Path(path).absolute()
    if path.resolve(strict=True) != path:
        raise ValueError('Symlinked runtime contract input')
    return path


def digest(path):
    path = safe(path)
    if not path.is_file():
        raise ValueError('Expected a regular staged input')
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def fifo_reader(path, uid, gid):
    """A nonblocking writer open proves a reader exists, without sending bytes."""
    path = safe(path)
    before = path.stat()
    if not stat.S_ISFIFO(before.st_mode) or (before.st_uid, before.st_gid) != (uid, gid):
        raise ValueError('Shared FIFO type or owner mismatch')
    # O_NOFOLLOW also rejects replacing the checked inode with a symlink.
    fd = os.open(path, os.O_WRONLY | os.O_NONBLOCK | os.O_NOFOLLOW)
    try:
        opened = os.fstat(fd)
        if (not stat.S_ISFIFO(opened.st_mode)
                or (opened.st_dev, opened.st_ino, opened.st_uid, opened.st_gid)
                != (before.st_dev, before.st_ino, uid, gid)):
            raise ValueError('Shared FIFO changed during observation')
    finally:
        os.close(fd)
    return dict(reader_present=True, bytes_written=0, uid=uid, gid=gid)


def staged_context(source, beta, manifest, archive_sha256, proof):
    """Recompute the allowlist; a provenance document alone grants no coverage."""
    expected = {p: h for p, h in manifest['files'].items()
                if p.startswith('server/discord-bot/src/') or p in
                tuple('server/discord-bot/' + name for name in BUILD_FILES)}
    if not all('server/discord-bot/' + name in expected for name in BUILD_FILES):
        raise ValueError('Incomplete candidate worker build context')
    if not any(p.startswith('server/discord-bot/src/') for p in expected):
        raise ValueError('Missing candidate worker source')
    if any(any(part in ('state', 'node_modules', '.git') or part.startswith('.env')
               or part.endswith('.env') for part in Path(p).parts) for p in expected):
        raise ValueError('Private or unsupported candidate worker input')
    expected[OVERLAY] = manifest['files'][OVERLAY]
    stage = safe(beta / '.dev/feedback-builds' / archive_sha256)
    provenance = json.loads(safe(stage / 'provenance.json').read_text())
    if (provenance.get('source') != manifest['source_sha']
            or str(provenance.get('run')) != str(manifest['run_id'])
            or provenance.get('archive_sha256') != archive_sha256
            or provenance.get('proof') != proof or provenance.get('files') != expected):
        raise ValueError('Staged worker provenance differs from candidate')
    context = safe(stage / 'server/discord-bot')
    paths = {}
    for path in context.rglob('*'):
        safe(path)
        if path.is_file():
            paths[str(path.relative_to(stage))] = path
    worker_inputs = {p: h for p, h in expected.items() if p != OVERLAY}
    if paths.keys() != worker_inputs.keys():
        # Reject unexpected private inputs BEFORE reading any of their bytes.
        raise ValueError('Staged worker files are missing or extra')
    actual = {relative: digest(path) for relative, path in paths.items()}
    if actual != worker_inputs:
        raise ValueError('Staged worker files are missing, extra, or drifted')
    for relative, sha256 in expected.items():
        if digest(source / relative) != sha256 or digest(stage / relative) != sha256:
            raise ValueError('Candidate or staged worker bytes changed')
    if digest(beta / OVERLAY) != expected[OVERLAY]:
        raise ValueError('Installed optional overlay differs from candidate')
    override = ('services:\n  feedback-beta:\n    build:\n      context: '
                + json.dumps(str(context)) + '\n      dockerfile: Dockerfile\n')
    if safe(stage / 'compose.build.yml').read_text() != override:
        raise ValueError('Worker build override differs from exact context')
    return dict(files=expected, context=str(context), consumer_started=False)


def probe(source, beta, archive_sha256):
    """Observe fixed beta only; trusted producer supplies its verified extraction."""
    source, beta = safe(source), safe(beta)
    if not re.fullmatch(r'[a-f0-9]{64}', archive_sha256):
        raise ValueError('Invalid candidate archive digest')
    manifest = json.loads(safe(source / 'release.json').read_text())
    receipt = safe(beta / '.newhaven-runtime.json')
    before = receipt.read_bytes()
    generation = receipt.stat().st_mtime_ns
    record = json.loads(before)
    proof = record.get('compatibility', {})
    if (record.get('container') != 'new-haven-beta'
            or record.get('source_sha') != manifest['source_sha']
            or str(record.get('run_id')) != str(manifest['run_id'])
            or proof.get('release_sha256') != archive_sha256
            or proof.get('source_sha') != manifest['source_sha']
            or str(proof.get('run_id')) != str(manifest['run_id'])):
        raise ValueError('Beta receipt is not the exact candidate')
    info = json.loads(subprocess.check_output(
        ['docker', 'inspect', 'new-haven-beta'], text=True, timeout=30))[0]
    if (info.get('Image') != record.get('image_id')
            or not info.get('State', {}).get('Running')
            or info['State'].get('Health', {}).get('Status') != 'healthy'):
        raise ValueError('Live beta image or health differs')
    env = dict(row.split('=', 1) for row in info['Config']['Env'] if '=' in row)
    if (env.get('CONSOLE_IN_NAMED_PIPE') != '/data/.console.in'
            or env.get('ONLINE_MODE', '').lower() != 'true'):
        raise ValueError('Live beta FIFO or online-mode invariant differs')
    try:
        uid, gid = int(env['UID']), int(env['GID'])
    except (KeyError, ValueError) as error:
        raise ValueError('Missing numeric server owner') from error
    data = safe(beta / 'server/beta/data')
    mounts = [m for m in info['Mounts'] if m.get('Destination') == '/data']
    if len(mounts) != 1 or safe(mounts[0]['Source']) != data:
        raise ValueError('Live beta data mount differs')
    state = safe(beta / 'server/beta/feedback-state')
    metadata = state.stat()
    if (not state.is_dir() or (metadata.st_uid, metadata.st_gid) != (uid, gid)
            or stat.S_IMODE(metadata.st_mode) != 0o700):
        raise ValueError('Beta state must be private and owned by server identity')
    inputs = staged_context(source, beta, manifest, archive_sha256, proof)
    fifo = fifo_reader(data / '.console.in', uid, gid)
    if receipt.read_bytes() != before or receipt.stat().st_mtime_ns != generation:
        raise ValueError('Beta changed during runtime probe')
    return dict(contract=CONTRACT, assertions=list(ASSERTIONS),
                source_sha=manifest['source_sha'], main_run=str(manifest['run_id']),
                archive_sha256=archive_sha256, beta_generation=generation,
                # Match acceptance.candidate's canonical receipt fingerprint;
                # keep the physical-byte digest separately for observation races.
                beta_receipt_sha256=hashlib.sha256(json.dumps(record, sort_keys=True,
                    separators=(',', ':')).encode()).hexdigest(),
                beta_receipt_bytes_sha256=hashlib.sha256(before).hexdigest(),
                inputs=inputs['files'], fifo=fifo, private_state_mode='0700',
                consumer_started=False, credentials_read=False)
