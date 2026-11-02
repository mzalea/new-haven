"""Verify the owner-provisioned image against the trusted tool pins, not PR pins."""
import subprocess
import tomllib
from pathlib import Path


# Explicit reviewed catalog identity, NOT a generic semver-to-Java conversion.
# Mise v2026.10.12 src/plugins/core/java.rs consumes this official catalog:
# https://mise-java.jdx.dev/jvm/ga/linux/x86_64.json
# The matching Adoptium asset metadata gives BOTH version.semver and
# version.version, and its checksum agrees with the catalog:
# https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.12.1%2B1/OpenJDK21U-jdk_x64_linux_hotspot_21.0.12.1_1.tar.gz.json
# Linux x64 JDK archive SHA256:
# ce79869e1307ed8ee1e2baa86a412b1eb5b75d10a01006d788a6f968bcfaee94
# This is provenance for the mapping, not a binary checksum attestation by -version.
# New pins/runtime variants require a reviewed mapping; fail closed otherwise.
JAVA_IDENTITIES = {
    'temurin-21.0.12+101.0.LTS': (
        'openjdk version "21.0.12.1" 2026-08-18 LTS',
        'OpenJDK Runtime Environment Temurin-21.0.12.1+1 (build 21.0.12.1+1-LTS)',
        'OpenJDK 64-Bit Server VM Temurin-21.0.12.1+1 (build 21.0.12.1+1-LTS, mixed mode, sharing)',
    ),
}


def verify(tools, java, node, python):
    if node.strip().removeprefix('v') != tools['node']:
        raise ValueError('Test image Node does not match trusted mise pin')
    if python.strip().removeprefix('Python ') != tools['python']:
        raise ValueError('Test image Python does not match trusted mise pin')
    expected = JAVA_IDENTITIES.get(tools['java'])
    if expected is None or tuple(java.strip().splitlines()) != expected:
        raise ValueError('Test image Java does not match trusted Temurin pin')


def main():
    tools = tomllib.loads(Path('/policy/mise.toml').read_text())['tools']
    def version(*args):
        return subprocess.check_output(args, stderr=subprocess.STDOUT, text=True)
    verify(tools, version('java', '-version'), version('node', '--version'), version('python', '--version'))
    print('Test image tools match trusted mise pins')


if __name__ == '__main__':
    main()
