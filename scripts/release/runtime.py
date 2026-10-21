"""Observe managed runtime bytes. A receipt never substitutes for live observation."""
import hashlib
import json
import re
import subprocess
from pathlib import Path

from plan import configured, fingerprint

TREES = ('mods-vendored', 'pack/datapacks', 'pack/worldgen', 'server/config-overrides')


def hashes(root, paths):
    files = {}
    for relative in paths:
        path = root/relative
        if path.is_symlink(): raise ValueError(f'Symlinked runtime input: {relative}')
        if not path.exists(): raise ValueError(f'Missing runtime input: {relative}')
        for file in sorted(path.rglob('*')) if path.is_dir() else [path]:
            if file.is_symlink(): raise ValueError(f'Symlinked runtime input: {file.relative_to(root)}')
            if file.is_file(): files[str(file.relative_to(root))] = hashlib.sha256(file.read_bytes()).hexdigest()
    return files


def observed(root, record):
    actual = hashes(root, record['observed_paths'])
    if actual != record['observed']:
        raise ValueError('Target runtime drifted from receipt; reconcile before delivery')
    if record.get('container'):
        image=subprocess.check_output(['docker','inspect','-f','{{.Image}}',record['container']],text=True).strip()
        if image != record['image_id']: raise ValueError('Running container image differs from runtime receipt')
    return fingerprint(actual)


def write_atomic(path, value):
    temporary = path.with_name(path.name+'.next')
    with temporary.open('x') as stream:
        json.dump(value, stream, indent=2);stream.write('\n')
        stream.flush()
        import os
        os.fsync(stream.fileno())
    temporary.replace(path)


def receipt(source, root, manifest, channel, compatibility_proof=None):
    import tomllib
    mods = tomllib.loads((source/'mods/manifest.toml').read_text())['mods']
    compose = 'server/beta/compose.yml' if channel == 'beta' else 'server/compose.yml'
    paths = [*TREES, compose, 'server/server-icon.png']
    paths += [f'mods/{name}/build/libs/{entry["jar"]}' for name,entry in mods.items() if entry['deploy_'+channel]]
    if channel == 'prod':
        paths += [p for p in manifest['files'] if p.startswith('server/discord-bot/') and not any(part in ('.env','state','node_modules') for part in Path(p).parts)]
    actual = hashes(root, paths)
    # Compare the complete set as well as each byte: a missing candidate file is
    # drift too. This is also the gate for resuming an already-installed beta.
    expected = {name: digest for name, digest in manifest['files'].items()
                if any(name == path or name.startswith(path+'/') for path in paths)}
    if actual != expected:
        changed = sorted(name for name in actual.keys() | expected.keys()
                         if actual.get(name) != expected.get(name))
        raise ValueError(f'Candidate was not installed exactly: {changed[:5]}')
    packs = configured(source, channel=channel)
    live = f'{Path(compose).parent}/data/world/datapacks'
    live_paths = [f'{live}/{name}' for name in packs if (source/'pack/datapacks'/name).is_dir()]
    live_hashes = hashes(root, live_paths)
    expected_live = {live+'/'+name.removeprefix('pack/datapacks/'): digest
                     for name, digest in manifest['files'].items()
                     if any(name.startswith('pack/datapacks/'+pack+'/') for pack in packs)}
    if live_hashes != expected_live:
        changed = sorted(name for name in live_hashes.keys() | expected_live.keys()
                         if live_hashes.get(name) != expected_live.get(name))
        raise ValueError(f'Live datapack differs: {changed[:5]}')
    paths += live_paths
    files = {p:h for p,h in manifest['files'].items() if not p.startswith('.release/') and not '/build/' in p or p.startswith('mods/newhaven-trees/build/')}
    metadata = {p:(source/p).read_text() for p in files if p.startswith('pack/datapacks/') and p.endswith('.json') or p.endswith('/pack.mcmeta')}
    container='new-haven-beta' if channel=='beta' else 'new-haven'
    image_id=subprocess.check_output(['docker','inspect','-f','{{.Image}}',container],text=True).strip()
    expected=re.search(r'^\s+image:\s*\S+@(?P<digest>sha256:[0-9a-f]{64})\s*$',(source/compose).read_text(),re.M)
    if not expected or image_id != expected['digest']: raise ValueError('Target is not running the validated pinned image')
    return dict(schema=1, container=container,image_id=image_id, files=files, configured_packs=sorted(packs), metadata=metadata,
                observed_paths=paths, observed=hashes(root,paths), source_sha=manifest['source_sha'],
                run_id=manifest['run_id'], compatibility=compatibility_proof)
