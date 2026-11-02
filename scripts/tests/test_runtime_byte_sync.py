"""Run the real stopped-window transfer script against local remote stand-ins."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]


class RuntimeByteSyncTests(unittest.TestCase):
    def test_stopped_window_copies_equal_size_epoch_mtime_runtime_bytes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source, target, tools = root/'source', root/'target', root/'tools'
            tools.mkdir()
            for name in ['mods-vendored/x.jar', 'pack/datapacks/p/data.json', 'pack/worldgen/w.json',
                         'server/config-overrides/c.toml', 'mods/core/build/libs/core.jar',
                         'scripts/deploy/entry.sh', 'server/server-icon.png', 'server/compose.yml']:
                for base, content in [(source, 'new-bytes'), (target, 'old-bytes')]:
                    path = base/name
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text(content)
                    os.utime(path, (0, 0))
            (source/'scripts/release').mkdir()
            (source/'scripts/release/snapshot-runtime.sh').write_text('')
            (source/'scripts/ci').mkdir()
            (source/'scripts/ci/mod-manifest.py').write_text('print("core")\n')
            ssh = tools/'ssh'
            ssh.write_text('#!/bin/sh\ncase "$*" in *"test -f"*) exit 1;; esac\nexit 0\n')
            ssh.chmod(0o755)
            wrapper = tools/'rsync'
            wrapper.write_text('#!/usr/bin/env python3\nimport subprocess,sys\na=sys.argv[1:]\n'
                'while "-e" in a:\n i=a.index("-e");del a[i:i+2]\n'
                'a[-1]=a[-1].split(":",1)[1]\n'
                f'raise SystemExit(subprocess.call([{shutil.which("rsync")!r},*a]))\n')
            wrapper.chmod(0o755)
            result = subprocess.run(['bash', str(ROOT/'scripts/release/prod-handoff.sh')], cwd=source,
                env={**os.environ, 'PATH':str(tools)+os.pathsep+os.environ['PATH'],
                     'NH_SSH_KEY':'unused', 'NH_KNOWN_HOSTS':'unused', 'PROD_USER':'test', 'PROD_HOST':'fixture',
                     'PROD_ROOT':str(target), 'NH_SSH_TRANSPORT':'unused', 'NH_SOURCE_SHA':'a'*40,
                     'NH_SOURCE_TREE_SHA':'b'*40, 'NH_VERSION':'test', 'NH_WORKFLOW_RUN_ID':'123',
                     'NH_WORKFLOW_URL':'https://example.invalid', 'NH_CLIENT_UNCHANGED':'1', 'NH_BOT_UNCHANGED':'1'},
                capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)
            for name in ['mods-vendored/x.jar', 'pack/datapacks/p/data.json', 'pack/worldgen/w.json',
                         'server/config-overrides/c.toml', 'mods/core/build/libs/core.jar', 'scripts/deploy/entry.sh']:
                self.assertEqual((target/name).read_text(), 'new-bytes', name)


if __name__ == '__main__':
    unittest.main()
