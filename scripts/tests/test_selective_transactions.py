"""Real filesystem and shell transaction faults, with container calls stubbed."""
import importlib.util
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'scripts/release'))
import evidence
import runtime
from plan import preview
import test_silent_reload as primitive
import test_silent_reload_publish as publication


class StrictReloadTests(unittest.TestCase):
    _run=primitive.SilentReloadTests._run

    def test_unrecorded_other_namespace_error_compensates(self):
        rc,out,err,commands,applied=self._run(live={'z_pack/data/minecraft/recipe/cake.json':'{}'},
            repo={'z_pack/data/minecraft/recipe/cake.json':'{"new":true}'},NH_RELOAD_STRICT='1',
            NH_RELOAD_ERROR_CHECKER=ROOT/'scripts/release/reload-errors.py',
            STUB_RELOAD_LOG="Couldn't parse data file other:cake")
        self.assertNotEqual(rc,0)
        self.assertEqual(commands.count('reload'),2)
        self.assertEqual(applied['z_pack/data/minecraft/recipe/cake.json'],'{}')

    def test_reviewed_unchanged_error_does_not_mask_changed_namespace(self):
        line="Couldn't parse data file minecraft:cake"
        with tempfile.TemporaryDirectory() as directory:
            known=Path(directory)/'known.json';known.write_text(json.dumps([line]))
            rc,out,err,commands,applied=self._run(live={'z_pack/data/minecraft/recipe/cake.json':'{}'},
                repo={'z_pack/data/minecraft/recipe/cake.json':'{"new":true}'},NH_RELOAD_STRICT='1',
                NH_RELOAD_ERROR_CHECKER=ROOT/'scripts/release/reload-errors.py',NH_RELOAD_BASELINE_ERRORS=known,STUB_RELOAD_LOG=line)
            self.assertNotEqual(rc,0)
            self.assertEqual(applied['z_pack/data/minecraft/recipe/cake.json'],'{}')

    def test_cursor_has_nanosecond_precision(self):
        result=subprocess.check_output(['bash','-c','source "$1"; nh_log_cursor','cursor',str(primitive.LIB)],text=True)
        self.assertRegex(result,r'^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d\.\d{9}Z\n$')


class MirrorTransactionTests(unittest.TestCase):
    setUp=publication.SilentReloadPublishTests.setUp
    run_reload=publication.SilentReloadPublishTests.run_reload

    def test_mirror_failure_compensates_both_copies_and_keeps_operator_pack(self):
        operator=self.root/'pack/datapacks/operator-owned';operator.mkdir();(operator/'keep').write_text('operator')
        failure=self.tmp/'failed-once'
        wrapper=self.bindir/'rsync'
        wrapper.write_text('#!/bin/bash\n'+f'if [[ "$*" == *"--delete"* && "${{@: -1}}" == "{self.root}/pack/datapacks/zz_newhaven_test/" && ! -f "{failure}" ]]; then touch "{failure}"; /usr/bin/rsync "$@"; exit 1; fi\nexec /usr/bin/rsync "$@"\n')
        wrapper.chmod(0o755)
        result=self.run_reload()
        self.assertNotEqual(result.returncode,0,result.stdout+result.stderr)
        self.assertEqual((self.world/'data/m/recipe/a.json').read_text(),'{"old": true}')
        self.assertEqual((self.mirror/'a.json').read_text(),'{"old": true}')
        self.assertEqual((operator/'keep').read_text(),'operator')
        self.assertIn('compensating reload',result.stdout)


class RuntimeEvidenceTests(unittest.TestCase):
    def test_actual_runtime_drift_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);(root/'managed').mkdir();(root/'managed/file').write_text('old')
            record=dict(observed_paths=['managed'],observed=runtime.hashes(root,['managed']))
            runtime.observed(root,record)
            (root/'managed/file').write_text('changed')
            with self.assertRaisesRegex(ValueError,'drifted'):runtime.observed(root,record)

    def test_missing_runtime_receipt_blocks_planning(self):
        result=preview(ROOT,target='prod')
        self.assertEqual(result['action'],'blocked');self.assertFalse(result['automatic'])

    def test_gooddog_dependency_and_shared_toolchain_invalidation(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);(root/'mods').mkdir()
            (root/'mods/manifest.toml').write_text('[mods.gooddog]\nci=true\n[mods.newhaven-core]\nci=true\n[mods.tempo]\nci=true\n')
            files={'mods/gooddog/src/X.java':'a','mods/newhaven-core/src/Y.java':'b','mods/tempo/src/Z.java':'c','mise.toml':'toolchain'}
            with patch.object(evidence,'inventory',return_value=files): before=evidence.mod_inputs(root)
            with patch.object(evidence,'inventory',return_value={**files,'mods/gooddog/src/X.java':'new'}): after=evidence.mod_inputs(root)
            self.assertNotEqual(before['gooddog'],after['gooddog']);self.assertNotEqual(before['newhaven-core'],after['newhaven-core'])
            self.assertEqual(before['tempo'],after['tempo'])
            with patch.object(evidence,'inventory',return_value={**files,'mise.toml':'new-java'}): shared=evidence.mod_inputs(root)
            self.assertTrue(all(before[n]!=shared[n] for n in before))


class SemanticComposeVersionTests(unittest.TestCase):
    def test_server_only_compose_fields_do_not_change_client_spec(self):
        spec=importlib.util.spec_from_file_location('pack_version',ROOT/'scripts/ci/check-pack-version.py')
        module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
        original=(ROOT/'server/compose.yml').read_text()
        changed=original.replace('UID: "${NH_SERVER_UID:-1000}"','UID: "2000"').replace('/datapacks-src/newhaven-cooking-v1','/datapacks-src/another-pack')
        self.assertEqual(module.compose_client_spec(original),module.compose_client_spec(changed))
        changed=original.replace('create-power-loader:3Y4r0ItR','create-power-loader:changed')
        self.assertNotEqual(module.compose_client_spec(original),module.compose_client_spec(changed))


class CountdownTests(unittest.TestCase):
    def invoke(self, response):
        harness=r'''
source "$1"
nh_is_running() { return 0; }
nh_pause_chunky() { :; }
nh_wait_io_settled() { :; }
nh_console() { if [[ "$1" == list ]]; then echo "$RESPONSE"; else echo "COMMAND $1"; fi; }
sleep() { echo "SLEEP $1"; }
nh_pre_stop_save
'''
        return subprocess.check_output(['bash','-euo','pipefail','-c',harness,'test',str(primitive.LIB)],env=dict(os.environ,RESPONSE=response),text=True)

    def test_empty_server_skips_delay_but_still_saves(self):
        text=self.invoke('There are 0 of a max of 20 players online:')
        self.assertNotIn('SLEEP',text)
        self.assertIn('COMMAND save-all flush',text)
        self.assertIn('COMMAND save-off',text)

    def test_players_or_unknown_count_keep_full_warning(self):
        for response in ('There are 2 of a max of 20 players online:',''):
            text=self.invoke(response)
            self.assertIn('update in 60s',text)
            self.assertEqual(sum(int(line.split()[1]) for line in text.splitlines() if line.startswith('SLEEP ')),60)


class CoordinatorPreflightTests(unittest.TestCase):
    def test_default_off_does_not_even_extract_archive(self):
        import deliver
        with patch.dict(os.environ,{'NH_AUTO_RELOAD':''}),patch.object(deliver,'extract') as extract:
            deliver.deploy('auto',Path('/does-not-exist'),Path('/does-not-exist'))
            extract.assert_not_called()

    def test_pause_and_unverified_prior_transaction_stop_before_docker(self):
        spec=importlib.util.spec_from_file_location('reload_transaction',ROOT/'scripts/release/reload.py')
        module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            with patch.dict(os.environ,{'NH_HANDOFF_LOCK_ROOT':str(root/'locks')}),patch.object(module.subprocess,'check_output') as docker:
                for name in ('.newhaven-auto-paused','.newhaven-reload-blocked'):
                    (root/name).touch()
                    with self.assertRaises(ValueError): module.apply(root,'prod')
                    (root/name).unlink()
                docker.assert_not_called()


class PreparedPublicationTests(unittest.TestCase):
    def test_both_channels_consume_same_prepared_game_files_without_publishing(self):
        import shutil
        import client
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);source=root/'source';pack=root/'pack';prepared=root/'prepared'
            (source/'scripts').mkdir(parents=True);(source/'pack').mkdir()
            (source/'pack/version.toml').write_text('version = "test.1"\n')
            shutil.copy(ROOT/'scripts/publish-client-pack.sh',source/'scripts/publish-client-pack.sh')
            prepared.mkdir();(prepared/'config').mkdir()
            (prepared/'pack.toml').write_text('name = "Prepared"\nversion = "test.1"\n')
            (prepared/'index.toml').write_text('hash-format = "sha256"\n')
            (prepared/'config/game.toml').write_text('exact_game_input = true\n')
            pack.mkdir();(pack/'beta').mkdir();(pack/'CNAME').write_text('pack.example')
            subprocess.run(['git','init','-q',str(pack)],check=True)
            before=client.tree_hash(prepared)
            for channel,folder in [('beta','modpack-beta'),('prod','modpack')]:
                result=subprocess.run(['bash',str(source/'scripts/publish-client-pack.sh'),'--channel',channel,'--dry-run'],
                    env=dict(os.environ,PACK_REPO=str(pack),NH_PREPARED_CLIENT=str(prepared)),text=True,capture_output=True)
                self.assertEqual(result.returncode,0,result.stderr)
                self.assertEqual(client.tree_hash(source/'client'/folder),before)
            self.assertEqual(client.tree_hash(prepared),before)
            self.assertFalse((pack/'pack.toml').exists());self.assertFalse((pack/'beta/pack.toml').exists())
            self.assertEqual((pack/'CNAME').read_text(),'pack.example')
