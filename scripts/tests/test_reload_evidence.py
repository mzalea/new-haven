import importlib.util
from pathlib import Path
import sys
import unittest

ROOT=Path(__file__).resolve().parents[2]
spec=importlib.util.spec_from_file_location('reload_errors',ROOT/'scripts/release/reload-errors.py')
errors=importlib.util.module_from_spec(spec);spec.loader.exec_module(errors)


class ReloadEvidenceTests(unittest.TestCase):
    def test_exact_namespace_not_shared_leaf(self):
        changes='pack/data/minecraft/loot_table/blocks/bookshelf.json'
        existing="Couldn't parse data file optional:blocks/bookshelf"
        self.assertEqual(errors.failures(existing,changes,[existing]),[])
        changed="Couldn't parse data file minecraft:blocks/bookshelf"
        self.assertEqual(errors.failures(changed,changes,[changed]),[changed])

    def test_registry_qualified_changed_id_cannot_be_waived(self):
        changes='pack/data/minecraft/recipe/cake.json'
        line="Couldn't parse data file minecraft:recipe/cake.json"
        self.assertEqual(errors.failures(line,changes,[line]),[line])

    def test_new_and_generic_errors_rejected(self):
        changes='pack/data/minecraft/recipe/cake.json'
        for line in ("Couldn't parse data file optional:unknown",'Failed to reload datapacks'):
            self.assertEqual(errors.failures(line,changes,[]),[line])
        self.assertEqual(errors.failures('Failed to reload datapacks',changes,['Failed to reload datapacks']),['Failed to reload datapacks'])

    def test_old_timestamps_do_not_change_known_resource_identity(self):
        message="Couldn't load optional:blocks/shelf"
        self.assertEqual(errors.failures('[12:00:01] [Server thread/ERROR]: '+message,'pack/data/minecraft/recipe/cake.json',[message]),[])
