#!/usr/bin/env python3
"""Create and verify a self-contained, hash-locked release. Never builds on deploy."""
import argparse
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import subprocess
import tarfile
import tomllib

ROOT = Path(__file__).resolve().parents[2]


def digest(data):
    return hashlib.sha256(data).hexdigest()


def create(output, run_id):
    if subprocess.check_output(['git', 'status', '--porcelain', '--untracked-files=no'], cwd=ROOT):
        raise ValueError('Commit tracked changes before packaging a release')
    sha = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    tree = subprocess.check_output(['git', 'rev-parse', 'HEAD^{tree}'], cwd=ROOT, text=True).strip()
    names = subprocess.check_output(['git', 'ls-files', '-z'], cwd=ROOT).decode().split('\0')[:-1]
    mods = tomllib.loads((ROOT/'mods/manifest.toml').read_text())['mods']
    for mod, entry in mods.items():
        if entry['deploy_beta'] or entry['deploy_prod'] or entry['client']:
            name = f'mods/{mod}/build/libs/{entry["jar"]}'
            if name not in names:
                names.append(name)
    evidence = ROOT/'.release/build-evidence.json'
    if evidence.is_file():
        names.append('.release/build-evidence.json')
    client = ROOT/'.release/client'
    if client.is_dir():
        names.extend(str(p.relative_to(ROOT)) for p in client.rglob('*') if p.is_file())
        names.append('.release/client-evidence.json')
    files = {}
    output.parent.mkdir(parents=True, exist_ok=True)
    with tarfile.open(output, 'x:gz') as archive:
        for name in sorted(names):
            path = ROOT/name
            if path.is_symlink() or not path.is_file():
                raise ValueError(f'Missing or unsupported release input: {name}')
            data = path.read_bytes()
            files[name] = digest(data)
            info = tarfile.TarInfo(name)
            info.size = len(data)
            info.mode = path.stat().st_mode & 0o777
            archive.addfile(info, io.BytesIO(data))
        manifest = {'schema': 1, 'source_sha': sha, 'tree_sha': tree, 'run_id': str(run_id),
                    'version': tomllib.loads((ROOT/'pack/version.toml').read_text())['version'], 'files': files}
        data = json.dumps(manifest, sort_keys=True).encode()
        info = tarfile.TarInfo('release.json'); info.size = len(data)
        archive.addfile(info, io.BytesIO(data))
    verify(output)
    print(f'Release {sha}: {len(files)} inputs, sha256 {digest(output.read_bytes())}')


def verify(path):
    with tarfile.open(path) as archive:
        members = archive.getmembers()
        names = set()
        for member in members:
            name = PurePosixPath(member.name)
            if not member.isfile() or name.is_absolute() or '..' in name.parts or str(name) != member.name or member.name in names:
                raise ValueError(f'Unsafe or duplicate release entry: {member.name}')
            names.add(member.name)
        manifest = json.load(archive.extractfile('release.json'))
        if manifest.get('schema') != 1 or not all(re.fullmatch(r'[0-9a-f]{40}', manifest[k]) for k in ('source_sha', 'tree_sha')):
            raise ValueError('Invalid release identity')
        if set(manifest['files']) != names - {'release.json'}:
            raise ValueError('Release inventory differs from archive')
        for name, expected in manifest['files'].items():
            if hashlib.file_digest(archive.extractfile(name), 'sha256').hexdigest() != expected:
                raise ValueError(f'Release checksum mismatch: {name}')
        mods = tomllib.loads(archive.extractfile('mods/manifest.toml').read().decode())['mods']
        for mod, entry in mods.items():
            if entry['deploy_beta'] or entry['deploy_prod'] or entry['client']:
                if f'mods/{mod}/build/libs/{entry["jar"]}' not in names:
                    raise ValueError(f'Release is missing {mod}')
        return manifest


def extract(path, target):
    manifest = verify(path)
    if target.exists() or target.is_symlink():
        raise ValueError('Release extraction requires a new directory')
    target.mkdir(parents=True, mode=0o700)
    with tarfile.open(path) as archive:
        archive.extractall(target, filter='data')
    return manifest


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['create', 'verify', 'extract'])
    parser.add_argument('archive', type=Path)
    parser.add_argument('--run-id', default='local')
    parser.add_argument('--target', type=Path)
    args = parser.parse_args()
    if args.action == 'create':
        create(args.archive, args.run_id)
    elif args.action == 'extract':
        if args.target is None: parser.error('--target is required')
        print(json.dumps(extract(args.archive, args.target)))
    else:
        print(json.dumps({k:v for k,v in verify(args.archive).items() if k != 'files'}))
