"""Catalog-owned app check bundle, run only inside the disposable test container."""
import subprocess
import sys
from pathlib import Path

app = sys.argv[1]
if app not in ('apps/pipeline-dashboard', 'server/discord-bot'):
    raise SystemExit('Unknown application')
subprocess.run(['npm', 'ci', '--offline'], cwd=Path('/work')/app, check=True)
for task in ('typecheck', 'test', 'build'):
    subprocess.run(['npm', 'run', task], cwd=Path('/work')/app, check=True)
