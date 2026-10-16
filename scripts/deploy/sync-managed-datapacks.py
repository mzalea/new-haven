#!/usr/bin/env python3
"""Mirror configured authored directory packs during the stopped handoff window."""
from pathlib import Path
import re
import subprocess
import sys
import tempfile


def configured_names(text):
    content = '\n'.join(line.split('#', 1)[0] for line in text.splitlines())
    return sorted(set(re.findall(r'/datapacks-src/([^/\s:"]+)', content)))


def sync(source_root, compose, data):
    source_root, compose, data = map(Path, (source_root, compose, data))
    names = configured_names(compose.read_text())
    targets = []
    for name in names:
        if not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9_.-]*', name):
            raise ValueError(f'Unsafe configured datapack name: {name}')
        source = source_root / 'pack/datapacks' / name
        # Vendored archives/worldgen retain their existing container copy behavior.
        if not source.is_dir():
            continue
        destination = data / 'world/datapacks' / name
        for path in (source, destination):
            if path.absolute() != path.resolve():
                raise ValueError(f'Symlinked datapack path: {path}')
            if path.exists() and any(p.is_symlink() for p in path.rglob('*')):
                raise ValueError(f'Symlink inside managed datapack: {path}')
        targets.append((name, source, destination))
    backups = data / '.newhaven-managed-pack-backups'
    backups.mkdir(exist_ok=True)
    if backups.absolute() != backups.resolve():
        raise ValueError('Symlinked datapack backup directory')
    retained = Path(tempfile.mkdtemp(prefix='handoff-', dir=backups))
    for name, source, destination in targets:
        destination.mkdir(parents=True, exist_ok=True)
        subprocess.run(['rsync', '-a', '--delete', '--backup', '--backup-dir=' + str(retained / name), str(source) + '/', str(destination) + '/'], check=True)
        print(f'Mirrored managed datapack: {name}', flush=True)
    print(f'Replaced/removed pack files retained under {retained}', flush=True)


if __name__ == '__main__':
    if len(sys.argv) != 4:
        sys.exit('usage: sync-managed-datapacks.py SOURCE_ROOT COMPOSE DATA')
    sync(*sys.argv[1:])
