"""Verify the owner-provisioned image against the trusted tool pins, not PR pins."""
import re
import subprocess
import sys
import tomllib
from pathlib import Path


def verify(tools, java, node, python):
    if node.strip().removeprefix('v') != tools['node']:
        raise ValueError('Test image Node does not match trusted mise pin')
    if python.strip().removeprefix('Python ') != tools['python']:
        raise ValueError('Test image Python does not match trusted mise pin')
    match = re.fullmatch(r'temurin-(\d+\.\d+\.\d+\+\d+)\.0\.LTS', tools['java'])
    if not match or match[1] not in java or 'Temurin' not in java:
        raise ValueError('Test image Java does not match trusted Temurin pin')


def main():
    tools = tomllib.loads(Path('/policy/mise.toml').read_text())['tools']
    def version(*args):
        return subprocess.check_output(args, stderr=subprocess.STDOUT, text=True)
    verify(tools, version('java', '-version'), version('node', '--version'), version('python', '--version'))
    print('Test image tools match trusted mise pins')


if __name__ == '__main__':
    main()
