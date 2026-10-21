"""Mandatory exact-diff version policy; only trusted code runs inside the executor.

Candidate policy/helpers are never imported or executed. Candidate manifest,
version and Compose files are read as Git blobs, not followed as symlinks.
"""
import argparse
import importlib.util
import io
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import tomllib


def git(root, *args):
    return subprocess.check_output(
        ['git', '-c', 'core.hooksPath=/dev/null', '-c', 'core.fsmonitor=false', '-C', str(root), *args],
        text=True, timeout=10)


def check(base, head, root=Path('/work'), policy=Path('/policy/scripts/ci/check-pack-version.py'),
          manifest=Path('/policy/manifest.toml')):
    if any(not re.fullmatch('[a-f0-9]{40}', ref) for ref in (base, head)):
        raise ValueError('Exact validated base/head commit SHAs required')
    if git(root, 'rev-parse', 'HEAD').strip() != head:
        raise ValueError('Workspace HEAD differs from validated test head')
    for ref in (base, head):
        if git(root, 'rev-parse', ref+'^{commit}').strip() != ref:
            raise ValueError('Test identity does not resolve to exact commit')
    subprocess.run(['git', '-C', str(root), 'merge-base', '--is-ancestor', base, head], check=True, timeout=10)
    paths = git(root, 'diff', '--name-only', '--no-renames', base, head).splitlines()
    spec = importlib.util.spec_from_file_location('trusted_pack_version_policy', policy)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    # Include both trusted-base and candidate declarations: removing a client flag
    # must not erase the requirement for an existing shipped client mod.
    clients = set()
    for data in (tomllib.loads(manifest.read_text()),
                 tomllib.loads(git(root, 'show', head+':mods/manifest.toml'))):
        clients.update(name for name, entry in data['mods'].items() if entry.get('client'))
    with tempfile.TemporaryDirectory(prefix='nh-version-policy-') as directory:
        snapshot = Path(directory)
        # Policy's existing `git show --base` calls use the validated object DB.
        (snapshot/'.git').symlink_to((root/'.git').resolve())
        for path in ('pack/version.toml', 'server/compose.yml', 'server/beta/compose.yml'):
            content = git(root, 'show', head+':'+path)
            target = snapshot/path
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(content)
        module.REPO_ROOT = snapshot
        module.manifest_client_mods = lambda: sorted(clients)
        old_argv, old_stdin = sys.argv, sys.stdin
        try:
            sys.argv = [str(policy), '--base', base]
            sys.stdin = io.StringIO('\n'.join(paths)+'\n')
            return module.main()
        finally:
            sys.argv, sys.stdin = old_argv, old_stdin


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--base', required=True)
    parser.add_argument('--head', required=True)
    args = parser.parse_args()
    return check(args.base, args.head)


if __name__ == '__main__':
    raise SystemExit(main())
