"""Behavioral gates for immutable releases and production authorization."""
import hashlib
import importlib.util
import io
import json
import os
from pathlib import Path
import subprocess
import sys
import tarfile
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/release'))
import bundle
import deliver


class ReleaseIntegrityTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.path = self.root/'release.tar.gz'
        self.files = {'mods/manifest.toml': b'[mods.demo]\njar="demo.jar"\ndeploy_beta=true\ndeploy_prod=true\nclient=true\n',
                      'mods/demo/build/libs/demo.jar': b'jar bytes'}

    def package(self, files=None, mutate=None, extra=None):
        files = self.files if files is None else files
        manifest = {'schema':1, 'source_sha':'a'*40, 'tree_sha':'b'*40, 'run_id':'123', 'version':'1',
                    'files':{n:hashlib.sha256(d).hexdigest() for n,d in files.items()}}
        if mutate: mutate(manifest)
        with tarfile.open(self.path, 'w:gz') as archive:
            for name,data in [*files.items(), ('release.json', json.dumps(manifest).encode())]:
                member=tarfile.TarInfo(name);member.size=len(data);archive.addfile(member,io.BytesIO(data))
            if extra: archive.addfile(extra)
        return manifest

    def test_intact_release_extracts_to_new_directory(self):
        manifest=self.package()
        self.assertEqual(bundle.extract(self.path,self.root/'output')['source_sha'],manifest['source_sha'])
        self.assertEqual((self.root/'output/mods/demo/build/libs/demo.jar').read_bytes(),b'jar bytes')

    def test_changed_jar_is_rejected_before_extraction(self):
        self.package(mutate=lambda m:m['files'].update({'mods/demo/build/libs/demo.jar':'0'*64}))
        with self.assertRaisesRegex(ValueError,'checksum mismatch'): bundle.extract(self.path,self.root/'output')
        self.assertFalse((self.root/'output').exists())

    def test_self_consistent_but_missing_required_jar_is_rejected(self):
        self.package(files={'mods/manifest.toml':self.files['mods/manifest.toml']})
        with self.assertRaisesRegex(ValueError,'missing demo'): bundle.verify(self.path)

    def test_traversal_and_absolute_paths_are_rejected(self):
        for name in ('../escape','/escape'):
            self.package(files={**self.files,name:b'bad'})
            with self.assertRaisesRegex(ValueError,'Unsafe'): bundle.verify(self.path)

    def test_symlink_is_rejected(self):
        link=tarfile.TarInfo('link');link.type=tarfile.SYMTYPE;link.linkname='/etc/passwd'
        self.package(extra=link)
        with self.assertRaisesRegex(ValueError,'Unsafe'): bundle.verify(self.path)

    def test_existing_target_is_preserved(self):
        self.package();target=self.root/'output';target.mkdir();(target/'keep').write_text('keep')
        with self.assertRaisesRegex(ValueError,'new directory'):bundle.extract(self.path,target)
        self.assertEqual((target/'keep').read_text(),'keep')

    def test_proof_requires_exact_artifact_and_successful_join(self):
        manifest=self.package()
        receipt={k:manifest[k] for k in ('source_sha','tree_sha','run_id')}
        receipt.update(schema=1,client_join='passed',pack_sha256='c'*64,
                       release_sha256=hashlib.sha256(self.path.read_bytes()).hexdigest())
        deliver.identity(self.path,manifest,receipt)
        for key,value in (('source_sha','d'*40),('run_id','124'),('release_sha256','0'*64),('client_join','failed')):
            with self.subTest(key=key),self.assertRaises(ValueError):deliver.identity(self.path,manifest,{**receipt,key:value})


class PromotionAuthorizationTests(unittest.TestCase):
    def record(self):
        return {'path':'.github/workflows/ci.yml','event':'push','head_branch':'main','conclusion':'success',
                'repository':{'full_name':'mzalea/new-haven'},'head_sha':'a'*40}

    def test_successful_main_run_is_authorized(self):
        with patch.object(deliver,'run',return_value=json.dumps(self.record())),patch.dict(os.environ,{'GITHUB_REPOSITORY':'mzalea/new-haven'}):
            self.assertEqual(deliver.authorize('123','deploy-production'),'a'*40)

    def test_pr_failed_foreign_and_wrong_workflow_runs_are_rejected(self):
        for key,value in (('event','pull_request'),('head_branch','work/test'),('conclusion','failure'),('path','other.yml'),('repository',{'full_name':'other/repo'})):
            record={**self.record(),key:value}
            with self.subTest(key=key),patch.object(deliver,'run',return_value=json.dumps(record)),self.assertRaises(ValueError):
                deliver.authorize('123','deploy-production')

    def test_confirmation_and_run_id_are_checked_before_api(self):
        with patch.object(deliver,'run') as run:
            for run_id,confirm in (('123','yes'),('../123','deploy-production')):
                with self.assertRaises(ValueError):deliver.authorize(run_id,confirm)
            run.assert_not_called()


class StoppedWindowTests(unittest.TestCase):
    def test_prod_syncs_only_after_stop_and_promotes_before_activation(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            (root/'scripts/release').mkdir(parents=True)
            (root/'scripts/deploy').mkdir()
            (root/'scripts/ci').mkdir()
            for filename in ('prod.sh','prod-handoff.sh','snapshot-runtime.sh','require-empty.sh'):
                (root/'scripts/release'/filename).write_text((ROOT/'scripts/release'/filename).read_text())
            (root/'scripts/ci/mod-manifest.py').write_text("print('demo')\n")
            (root/'scripts/check-pipeline-block.py').write_text('')
            (root/'scripts/client-server-handoff.sh').write_text('shift\nexport NH_CLIENT_STAGED_VERIFIED=1\n"$@"\n')
            (root/'scripts/promote-client-pack.sh').write_text('echo CLIENT-ACTIVATE >> "$EVENTS"\n')
            tools=root/'bin';tools.mkdir()
            ssh=tools/'ssh';ssh.write_text('#!/bin/bash\necho "SSH $*" >> "$EVENTS"\nif [[ "$*" == *"test -f"*"handoff-failure"* ]]; then exit 1; fi\ncat >/dev/null\n')
            rsync=tools/'rsync';rsync.write_text('#!/bin/bash\necho "RSYNC $*" >> "$EVENTS"\n')
            ssh.chmod(0o755);rsync.chmod(0o755)
            events=root/'events'
            env=dict(os.environ,PATH=str(tools)+':'+os.environ['PATH'],EVENTS=str(events),PROD_HOST='example.com',PROD_USER='deploy',
                     PROD_ROOT='/opt/new-haven',NH_SSH_KEY='/tmp/key',NH_KNOWN_HOSTS='/tmp/known',NH_SOURCE_SHA='a'*40,
                     NH_SOURCE_TREE_SHA='b'*40,NH_VERSION='1',NH_WORKFLOW_RUN_ID='123',NH_WORKFLOW_URL='https://example.com/123')
            result=subprocess.run(['bash','scripts/release/prod.sh'],cwd=root,env=env,capture_output=True,text=True)
            self.assertEqual(result.returncode,0,result.stderr)
            lines=events.read_text().splitlines()
            def index(token): return next(i for i,line in enumerate(lines) if token in line)
            self.assertLess(index('-- snapshot'),index("prod-deploy.sh' prepare"))
            self.assertLess(index("prod-deploy.sh' prepare"),index('RSYNC'))
            self.assertLess(index('RSYNC'),index('CLIENT-ACTIVATE'))
            self.assertLess(index('CLIENT-ACTIVATE'),index("prod-deploy.sh' activate"))
            writes=[line for line in lines if line.startswith('RSYNC')]
            self.assertFalse(any('server/data/' in line or '--inplace' in line for line in writes))
            bot=next(line for line in writes if 'server/discord-bot/' in line)
            self.assertIn('--exclude=.env',bot);self.assertIn('--exclude=state/',bot)


class SkeletonWorkflowTests(unittest.TestCase):
    def setUp(self):
        import yaml
        self.workflow_root=ROOT/'.github/workflows'
        self.ci=yaml.safe_load((self.workflow_root/'ci.yml').read_text())
        self.prod=yaml.safe_load((self.workflow_root/'promote.yml').read_text())

    def test_one_runner_and_no_push_trigger_for_production(self):
        for workflow in (self.ci,self.prod):
            self.assertTrue(all(job['runs-on']==['self-hosted','nh-runner'] for job in workflow['jobs'].values()))
        trigger=self.prod.get('on',self.prod.get(True))
        self.assertEqual(set(trigger),{'workflow_dispatch'})
        self.assertEqual(self.prod['jobs']['promote']['if'],"github.ref == 'refs/heads/main'")

    def test_beta_waits_for_checks_and_prod_downloads_both_exact_artifacts(self):
        self.assertEqual(set(self.ci['jobs']),{'check'})
        ci_steps=self.ci['jobs']['check']['steps']
        beta_index=next(i for i,s in enumerate(ci_steps) if 'deliver.py beta' in s.get('run',''))
        self.assertTrue(any(s.get('with',{}).get('name')=='release' for s in ci_steps[:beta_index]))
        steps=self.prod['jobs']['promote']['steps']
        downloads=[step for step in steps if step.get('uses','').startswith('actions/download-artifact@')]
        self.assertEqual({s['with']['name'] for s in downloads},{'release','beta-proof'})
        self.assertTrue(all(s['with']['run-id']=='${{ inputs.run_id }}' for s in downloads))
        self.assertLess(next(i for i,s in enumerate(steps) if 'authorize' in s.get('run','')),
                        next(i for i,s in enumerate(steps) if 'prod .dev/' in s.get('run','')))

    def test_every_new_shell_entrypoint_parses_without_nested_workflow_quoting(self):
        for path in (ROOT/'scripts/release').glob('*.sh'):
            result=subprocess.run(['bash','-n',str(path)],capture_output=True,text=True)
            self.assertEqual(result.returncode,0,result.stderr)

    def test_deployment_has_no_build_or_disable_join_escape_hatch(self):
        text=(ROOT/'scripts/release/deliver.py').read_text()
        self.assertNotIn('gradlew',text)
        self.assertNotIn('NH_CLIENT_JOIN_SMOKE',text)
        self.assertIn('client-join-smoke.sh',text)


class SnapshotScopeTests(unittest.TestCase):
    def test_extended_snapshot_captures_worldgen_and_bot_source_without_private_state(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)/'prod';root.mkdir()
            files={'pack/worldgen/base.zip':'worldgen','server/server-icon.png':'icon',
                   'scripts/deploy/prod-deploy.sh':'old deploy','server/discord-bot/src/index.ts':'old bot',
                   'server/discord-bot/.env':'PRIVATE','server/discord-bot/state/bot.sqlite':'PRIVATE STATE',
                   'server/data/world/level.dat':'PLAYER WORLD'}
            for name,data in files.items():
                path=root/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_text(data)
            env=dict(os.environ,NH_PROD_ROOT=str(root))
            result=subprocess.run(['bash',str(ROOT/'scripts/release/snapshot-runtime.sh'),'snapshot'],env=env,capture_output=True,text=True)
            self.assertEqual(result.returncode,0,result.stderr)
            snapshot=root/'.newhaven-rollback'
            for name in ('pack/worldgen/base.zip','server/server-icon.png','scripts/deploy/prod-deploy.sh','server/discord-bot/src/index.ts'):
                self.assertEqual((snapshot/name).read_text(),files[name])
            for name in ('server/discord-bot/.env','server/discord-bot/state','server/data'):
                self.assertFalse((snapshot/name).exists())
