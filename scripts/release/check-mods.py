#!/usr/bin/env python3
"""PRs check affected mods; main builds every release jar once, with GameTests."""
import os
from pathlib import Path
import subprocess
import sys
import tomllib

root = Path(__file__).resolve().parents[2]
mods = tomllib.loads((root/'mods/manifest.toml').read_text())['mods']
base = os.environ.get('PR_BASE_SHA')
diff_base = base or os.environ.get('MAIN_BASE_SHA')
if diff_base == '0'*40:
    diff_base = None
changed = subprocess.check_output(['git', 'diff', '--name-only', diff_base, 'HEAD'], cwd=root, text=True).splitlines() if diff_base else []
if diff_base and changed:
    subprocess.run([sys.executable, str(root/'scripts/ci/check-pack-version.py'), '--base', diff_base],
                   cwd=root, input='\n'.join(changed)+'\n', text=True, check=True)
shared = not base or any(p.startswith(('scripts/', '.github/', 'mise.toml', 'mods/manifest.toml', 'mods-vendored/')) for p in changed)
selected = [name for name, entry in mods.items() if entry['ci'] and (shared or any(p.startswith(f'mods/{name}/') for p in changed))]
if 'gooddog' in selected and 'newhaven-core' not in selected:
    selected.append('newhaven-core')
# Core's helper builds Good Dog first. Avoid repeating that build when both run.
selected.sort(key=lambda name: name != 'gooddog')
for name in selected:
    subprocess.run([sys.executable, str(root/'scripts/dev/workflow.py'), 'mod-check', name], cwd=root, check=True)
print('Checked mods:', ', '.join(selected) or '(no affected mod sources)')
