#!/usr/bin/env python3
"""Read-only runner-owner prerequisite checks. No model calls or credential copying."""
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

from controller import clean_env, permission_args


def main():
    failures = []
    binary = os.environ.get('NH_CODEX_BIN') or 'codex'
    for tool in (binary, 'git', 'gh', 'docker', 'python3'):
        if not shutil.which(tool):
            failures.append('Missing executable: ' + tool)
    checks = [('Docker access', ['docker', 'info', '--format', '{{.ServerVersion}}'])]
    if shutil.which(binary):
        checks += [('Codex version', [binary, '--version']),
                   ('current-account Codex authentication', [binary, 'login', 'status'])]
    image = os.environ.get('NH_PR_TEST_IMAGE', '')
    if not re.fullmatch('sha256:[0-9a-f]{64}', image):
        failures.append('Set NH_PR_TEST_IMAGE to the reviewed local immutable image ID')
    else:
        checks.append(('local test image', ['docker', 'image', 'inspect', '--format', '{{.Id}}', image]))
    for label, command in checks:
        try:
            completed = subprocess.run(command, env=clean_env(), capture_output=True, timeout=15, check=True)
            if label == 'Codex version':
                match = re.search(rb'(\d+)\.(\d+)\.(\d+)', completed.stdout)
                if not match or tuple(map(int, match.groups())) < (0, 162, 1):
                    raise ValueError('Codex >=0.162.1 required')
            print('OK: ' + label)
        except (OSError, ValueError, subprocess.SubprocessError):
            failures.append(label + (' missing or expired; runner owner must perform interactive codex login (no auth copying)' if label == 'current-account Codex authentication' else ' unavailable; inspect as the runner service user'))
    if shutil.which(binary):
        with tempfile.TemporaryDirectory(prefix='nh-agent-preflight-') as directory:
            root = Path(directory)
            source = root/'source'
            source.mkdir()
            (source/'allowed').write_text('public canary\n')
            secret = root/'denied'
            secret.write_text('harmless private canary\n')
            base = [binary, 'sandbox', '-P', 'pr_agent', '-C', str(source), *permission_args(binary), '--']
            probes = [
                ('filesystem isolation', ['/bin/sh', '-c',
                    'test -r allowed && test ! -r "$1" && test ! -w allowed', 'probe', str(secret)]),
                ('tool-network isolation', ['/usr/bin/python3', '-c',
                    'import socket,sys\ntry: socket.socket(socket.AF_INET,socket.SOCK_STREAM)\nexcept OSError: sys.exit(0)\nsys.exit(42)']),
            ]
            for label, command in probes:
                try:
                    subprocess.run(base + command, env=clean_env(), capture_output=True, timeout=20, check=True)
                    print('OK: ' + label)
                except (OSError, subprocess.SubprocessError):
                    failures.append(label + ' failed; do not enable agent or bypass sandbox')
    for failure in failures:
        print('BLOCKED: ' + failure)
    return int(bool(failures))


if __name__ == '__main__':
    raise SystemExit(main())
