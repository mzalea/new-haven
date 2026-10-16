"""Content identities for build reuse and exact client compatibility proof reuse."""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import tomllib

from plan import fingerprint, inventory


def mod_inputs(root):
    files = inventory(root)
    mods = tomllib.loads((root/'mods/manifest.toml').read_text())['mods']
    shared = {p: h for p, h in files.items() if p == 'mise.toml' or p.startswith(('scripts/release/', 'scripts/ci/', 'scripts/dev/', '.github/', 'mods-vendored/'))}
    result = {}
    for name, entry in mods.items():
        inputs = {p: h for p, h in files.items() if p.startswith(f'mods/{name}/') and '/build/' not in p}
        result[name] = fingerprint(dict(shared=shared, inputs=inputs, manifest=entry))
    if 'newhaven-core' in result:
        result['newhaven-core'] = fingerprint(dict(core=result['newhaven-core'], gooddog=result['gooddog']))
    return result


def reusable(entry, input_hash, jar, gametest):
    if not entry or entry.get('input_sha256') != input_hash or entry.get('build') != 'passed': return False
    if gametest and entry.get('gametest') != 'passed': return False
    return jar.is_file() and hashlib.sha256(jar.read_bytes()).hexdigest() == entry.get('jar_sha256')


def compatibility(server, client, loader, image, verifier):
    if not re.fullmatch(r'[^\s]+@sha256:[0-9a-f]{64}', image):
        raise ValueError('A validated immutable container image digest is required')
    return fingerprint(dict(server=server, client=client, loader=loader, image=image, verifier=verifier))


def proof_matches(proof, key):
    return bool(proof and proof.get('schema') == 1 and proof.get('client_join') == 'passed'
                and proof.get('compatibility_key') == key and re.fullmatch(r'[1-9][0-9]*', str(proof.get('trusted_main_run',''))))
