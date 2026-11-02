"""Exercise publication with archive-normalized mtimes, without GitHub or servers."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]


class ClientByteSyncTests(unittest.TestCase):
    def test_activation_copies_same_size_same_mtime_index_bytes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root/'source'
            (source/'pack').mkdir(parents=True)
            (source/'pack/version.toml').write_text('version = "test"\n')
            pack = root/'published'
            (pack/'.git').mkdir(parents=True)
            stage = pack/'handoff/beta'/('a'*40)
            stage.mkdir(parents=True)
            live = pack/'beta'
            live.mkdir()
            (stage/'status.json').write_text('{}')
            (stage/'pack.toml').write_text('version = "test"\n')
            for target, content in [(stage/'index.toml', 'new-index'), (live/'index.toml', 'old-index')]:
                target.write_text(content)
                os.utime(target, (0, 0))
            tools = root/'tools'
            tools.mkdir()
            for name, script in {'git': '#!/bin/sh\nexit 0\n', 'python3': '#!/bin/sh\nexit 0\n'}.items():
                tool = tools/name
                tool.write_text(script)
                tool.chmod(0o755)
            result = subprocess.run(['bash', str(ROOT/'scripts/promote-client-pack.sh'), 'beta'],
                env={**os.environ, 'PATH': str(tools)+os.pathsep+os.environ['PATH'],
                     'NH_SOURCE_REPO': str(source), 'NH_SOURCE_SHA': 'a'*40, 'PACK_REPO': str(pack)},
                capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertEqual((live/'index.toml').read_text(), 'new-index')


if __name__ == '__main__':
    unittest.main()
