import importlib.util
from pathlib import Path
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location('sync_packs', ROOT / 'scripts/deploy/sync-managed-datapacks.py')
module = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(module)


class ManagedPackSyncTest(unittest.TestCase):
    def test_stale_files_retained_outside_world_and_operator_pack_preserved(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / 'pack/datapacks/authored'
            source.mkdir(parents=True)
            (source / 'current.json').write_text('candidate')
            data = root / 'data'
            live = data / 'world/datapacks/authored'
            live.mkdir(parents=True)
            (live / 'retired.mcfunction').write_text('old')
            operator = data / 'world/datapacks/operator.txt'
            operator.write_text('operator')
            level = data / 'world/level.dat'
            level.write_bytes(b'world identity')
            compose = root / 'compose.yml'
            compose.write_text('  /datapacks-src/authored\n  - ./authored:/datapacks-src/authored:ro\n')
            module.sync(root, compose, data)
            self.assertEqual([p.name for p in live.iterdir()], ['current.json'])
            self.assertEqual((live / 'current.json').read_text(), 'candidate')
            self.assertEqual(operator.read_text(), 'operator')
            self.assertEqual(level.read_bytes(), b'world identity')
            saved = list((data / '.newhaven-managed-pack-backups').rglob('retired.mcfunction'))
            self.assertEqual(len(saved), 1)
            self.assertEqual(saved[0].read_text(), 'old')

    def test_symlinked_live_pack_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / 'pack/datapacks/authored').mkdir(parents=True)
            data = root / 'data'
            live = data / 'world/datapacks'
            live.mkdir(parents=True)
            outside = root / 'outside'
            outside.mkdir()
            (live / 'authored').symlink_to(outside, target_is_directory=True)
            compose = root / 'compose.yml'
            compose.write_text('  /datapacks-src/authored\n')
            with self.assertRaisesRegex(ValueError, 'Symlinked datapack'):
                module.sync(root, compose, data)
