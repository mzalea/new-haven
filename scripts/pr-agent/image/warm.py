"""Build-time only: warm reviewed lockfiles and manifest in a credential-free image."""
import subprocess
import tomllib
from pathlib import Path


def main():
    for app in ('apps/pipeline-dashboard', 'server/discord-bot'):
        subprocess.run(['npm', 'ci'], cwd=app, check=True, timeout=900)
    mods = tomllib.loads(Path('mods/manifest.toml').read_text())['mods']
    for name in sorted(mods, key=lambda name: (name != 'gooddog', name)):
        if mods[name]['ci'] and not mods[name]['prebuilt']:
            subprocess.run(['python', 'scripts/dev/workflow.py', 'mod-check', name], check=True, timeout=1200)
    # Do not retain daemons, project outputs or account configuration in final image.
    for wrapper in Path('mods').glob('*/gradlew'):
        subprocess.run(['bash', './gradlew', '--stop'], cwd=wrapper.parent, check=True, timeout=60)


if __name__ == '__main__':
    main()
