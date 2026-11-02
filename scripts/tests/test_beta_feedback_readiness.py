"""Render actual optional Compose: private beta state, owner identity and fail-closed credential."""
import json
import os
import select
import stat
import tempfile
from pathlib import Path
import subprocess
import unittest

ROOT = Path(__file__).resolve().parents[2]


class BetaFeedbackReadinessTests(unittest.TestCase):
    def render(self, project_dir=None, **overrides):
        env = dict(os.environ)
        for key in ('GITHUB_TOKEN','NH_SERVER_UID','NH_SERVER_GID'):
            env.pop(key, None)
        env.update(overrides)
        command=['docker','compose','--env-file','/dev/null']
        if project_dir is not None:command += ['--project-directory',str(project_dir)]
        return subprocess.run([*command,
            '-f',str(ROOT/'server/beta/compose.yml'),'-f',str(ROOT/'server/beta/compose.feedback.yml'),
            '--profile','feedback-beta','config','--format','json'],env=env,text=True,capture_output=True,timeout=30)

    def test_shared_fifo_and_state_match_actual_server_owner_without_prod_mounts(self):
        for uid,gid in [('960','960'),('1000','1000')]:
            with self.subTest(uid=uid):
                result=self.render(GITHUB_TOKEN='test-fixture-not-a-credential',NH_SERVER_UID=uid,NH_SERVER_GID=gid)
                self.assertEqual(result.returncode,0,result.stderr)
                services=json.loads(result.stdout)['services']
                server,worker=services['minecraft'],services['feedback-beta']
                self.assertEqual(worker['user'],f'{server["environment"]["UID"]}:{server["environment"]["GID"]}')
                fifo=server['environment']['CONSOLE_IN_NAMED_PIPE']
                self.assertEqual(worker['environment']['CONSOLE_PIPE'],fifo.replace('/data/','/mcdata/'))
                mounts={m['target']:m['source'] for m in worker['volumes']}
                server_data=next(m['source'] for m in server['volumes'] if m['target']=='/data')
                self.assertEqual(mounts,{'/mcdata':server_data,'/state':str(ROOT/'server/beta/feedback-state')})
                self.assertEqual(worker['command'],['node','dist/feedback-worker.js'])
                self.assertEqual(worker['environment']['FEEDBACK_ENVIRONMENT'],'beta')
                self.assertNotIn('DISCORD_TOKEN',worker['environment'])
                self.assertNotIn('ports',worker)

    def test_real_console_writer_reaches_shared_fifo_as_configured_owner(self):
        # Real POSIX FIFO and actual TS implementation; no Docker socket, game,
        # credential, synthetic player event, external message or runtime mount.
        with tempfile.TemporaryDirectory() as directory:
            result=self.render(project_dir=directory,GITHUB_TOKEN='test-fixture-not-a-credential',
                NH_SERVER_UID=str(os.getuid()),NH_SERVER_GID=str(os.getgid()))
            self.assertEqual(result.returncode,0,result.stderr)
            services=json.loads(result.stdout)['services']
            server,worker=services['minecraft'],services['feedback-beta']
            def host_fifo(service,target):
                for mount in service['volumes']:
                    if target.startswith(mount['target']+'/'):
                        return Path(mount['source'])/target.removeprefix(mount['target']+'/')
                self.fail('FIFO not on a shared volume')
            reader_path=host_fifo(server,server['environment']['CONSOLE_IN_NAMED_PIPE'])
            writer_path=host_fifo(worker,worker['environment']['CONSOLE_PIPE'])
            self.assertEqual(reader_path,writer_path)
            self.assertTrue(reader_path.is_relative_to(directory))
            reader_path.parent.mkdir(parents=True,exist_ok=True)
            os.mkfifo(reader_path,0o660)
            self.assertTrue(stat.S_ISFIFO(reader_path.stat().st_mode))
            self.assertEqual(worker['user'],f'{reader_path.stat().st_uid}:{reader_path.stat().st_gid}')
            # Without a reader the ACTUAL nonblocking writer must fail closed.
            script = """import {pathToFileURL} from 'node:url';
const m = await import(pathToFileURL(process.argv[1]).href);
try { m.createConsolePipe(process.argv[2]).writeLine('beta FIFO regression fixture'); }
catch(e) { if(process.argv[3]==='down' && e instanceof m.ServerDownError) process.exit(42); throw e; }
"""
            command=['node','--experimental-strip-types','--input-type=module','--eval',script,
                     str(ROOT/'server/discord-bot/src/console-pipe.ts'),str(writer_path)]
            absent=subprocess.run([*command,'down'],text=True,capture_output=True,timeout=10)
            self.assertEqual(absent.returncode,42,absent.stderr)
            fd=os.open(reader_path,os.O_RDONLY|os.O_NONBLOCK)
            try:
                sent=subprocess.run(command,text=True,capture_output=True,timeout=10)
                self.assertEqual(sent.returncode,0,sent.stderr)
                self.assertEqual(select.select([fd],[],[],3)[0],[fd])
                self.assertEqual(os.read(fd,4096),b'beta FIFO regression fixture\n')
            finally:os.close(fd)

    def test_private_beta_credential_and_database_are_excluded_from_git(self):
        paths=['server/beta/.env.feedback','server/beta/feedback-state/bot.sqlite']
        result=subprocess.run(['git','check-ignore','--no-index',*paths],cwd=ROOT,text=True,capture_output=True,timeout=10)
        self.assertEqual(result.returncode,0,result.stderr)
        self.assertEqual(set(result.stdout.splitlines()),set(paths))

    def test_absent_beta_credential_fails_before_any_container_operation(self):
        result=self.render()
        self.assertNotEqual(result.returncode,0)
        self.assertIn('Provide a repo-scoped Issues read/write credential',result.stderr)


if __name__ == '__main__':
    unittest.main()
