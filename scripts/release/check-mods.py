#!/usr/bin/env python3
"""Build changed inputs; reuse only jars and positive evidence from a trusted baseline."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import tarfile
import tomllib

from bundle import extract
from evidence import mod_inputs, reusable

ROOT = Path(__file__).resolve().parents[2]


def main():
    mods = tomllib.loads((ROOT/'mods/manifest.toml').read_text())['mods']
    inputs = mod_inputs(ROOT)
    evidence = {}
    baseline_archive = os.environ.get('NH_BASELINE_ARCHIVE')
    with tempfile.TemporaryDirectory(prefix='nh-build-baseline-') as directory:
        baseline = Path(directory)/'source'
        previous = {}
        if baseline_archive:
            try:
                manifest = extract(Path(baseline_archive), baseline)
                # Workflow obtains this only from the most recent successful trusted main run.
                if manifest['run_id'] != os.environ.get('NH_BASELINE_RUN_ID'):
                    raise ValueError('Baseline run identity mismatch')
                previous = json.loads((baseline/'.release/build-evidence.json').read_text())['mods']
            except (OSError, ValueError, KeyError, tarfile.TarError) as error:
                print(f'Baseline unavailable ({error}); building fresh', flush=True)
        for name in sorted(mods, key=lambda n: (n != 'gooddog', n)):
            entry = mods[name]
            jar = Path(f'mods/{name}/build/libs/{entry["jar"]}')
            oldjar = baseline/jar
            old = previous.get(name)
            if not entry['prebuilt'] and reusable(old, inputs[name], oldjar, entry['gametest']):
                target = ROOT/jar
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(oldjar.read_bytes())
                evidence[name] = old
                print(f'Reused tested {name}', flush=True)
                continue
            subprocess.run([sys.executable, 'scripts/dev/workflow.py', 'mod-check', name], cwd=ROOT, check=True, env=dict(os.environ, NH_GOODDOG_READY='1' if 'gooddog' in evidence else '0'))
            evidence[name] = dict(input_sha256=inputs[name], jar_sha256=hashlib.sha256((ROOT/jar).read_bytes()).hexdigest(),
                                  build='passed', gametest='passed' if entry['gametest'] else 'not-required')
        output = ROOT/'.release/build-evidence.json'
        output.parent.mkdir(exist_ok=True)
        output.write_text(json.dumps(dict(schema=1, mods=evidence), indent=2)+'\n')


if __name__ == '__main__': main()
