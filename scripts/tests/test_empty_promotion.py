"""The operator's empty-only condition is checked at publication and stop boundaries."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT=Path(__file__).resolve().parents[2]
LIB=ROOT/'scripts/deploy/lib-safe-restart.sh'


class EmptyPromotionTests(unittest.TestCase):
    def test_remote_empty_check_rejects_players_unknown_and_ssh_failure(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);ssh=root/'ssh'
            ssh.write_text('#!/bin/bash\nprintf "%s\\n" "$RESPONSE"\nexit "${SSH_STATUS:-0}"\n');ssh.chmod(0o755)
            for response,status,expected in [('There are 0 of a max of 20 players online:',0,0),('There are 1 of a max of 20 players online: player',0,1),('',0,1),('There are 0 of a max of 20 players online:',1,1)]:
                result=subprocess.run(['bash',str(ROOT/'scripts/release/require-empty.sh')],env=dict(os.environ,PATH=str(root)+':'+os.environ['PATH'],NH_REQUIRE_EMPTY='1',PROD_HOST='example.com',PROD_USER='deploy',NH_SSH_KEY='/unused/key',NH_KNOWN_HOSTS='/unused/hosts',RESPONSE=response,SSH_STATUS=str(status)),capture_output=True,text=True)
                self.assertEqual(result.returncode,expected,result.stderr)

    def test_stopped_handoff_requires_actual_stopped_container(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);ssh=root/'ssh'
            ssh.write_text('#!/bin/bash\nprintf "%s\\n" "$RESPONSE"\n');ssh.chmod(0o755)
            for response,expected in [('false',0),('true',1),('',1)]:
                result=subprocess.run(['bash',str(ROOT/'scripts/release/require-empty.sh')],env=dict(os.environ,PATH=str(root)+':'+os.environ['PATH'],NH_REQUIRE_EMPTY='1',NH_HANDOFF_SERVER_STOPPED='1',PROD_HOST='example.com',PROD_USER='deploy',NH_SSH_KEY='/unused/key',NH_KNOWN_HOSTS='/unused/hosts',RESPONSE=response),capture_output=True,text=True)
                self.assertEqual(result.returncode,expected,result.stderr)

    def invoke(self,response,join_during_io=False):
        harness=r'''
source "$1"
nh_is_running() { return 0; }
nh_pause_chunky() { echo PAUSE; }
nh_resume_chunky_if_paused() { :; }
nh_wait_io_settled() { if [[ "$JOIN_DURING_IO" == 1 ]]; then touch "$JOINED"; fi; }
nh_console() {
  if [[ "$1" == list ]]; then
    if [[ -f "$JOINED" ]]; then echo 'There are 1 of a max of 20 players online: new_player'; else echo "$RESPONSE"; fi
  else echo "COMMAND $1"; fi
}
sleep() { echo "SLEEP $1"; }
nh_arm_live_preservation
nh_pre_stop_save
'''
        with tempfile.TemporaryDirectory() as directory:
            return subprocess.run(['bash','-euo','pipefail','-c',harness,'test',str(LIB)],env=dict(os.environ,NH_REQUIRE_EMPTY='1',RESPONSE=response,JOIN_DURING_IO=str(int(join_during_io)),JOINED=directory+'/joined'),capture_output=True,text=True)

    def test_occupied_or_unknown_server_never_pauses_kicks_or_stops(self):
        for response in ('There are 2 of a max of 20 players online: players',''):
            result=self.invoke(response)
            self.assertNotEqual(result.returncode,0)
            self.assertNotIn('PAUSE',result.stdout)
            self.assertNotIn('COMMAND kick',result.stdout)

    def test_join_during_save_aborts_and_restores_autosave_without_kicking(self):
        result=self.invoke('There are 0 of a max of 20 players online:',True)
        self.assertNotEqual(result.returncode,0)
        self.assertIn('COMMAND save-on',result.stdout)
        self.assertNotIn('COMMAND kick',result.stdout)
        self.assertNotIn('SLEEP',result.stdout)

    def test_confirmed_empty_server_saves_without_countdown_or_kick(self):
        result=self.invoke('There are 0 of a max of 20 players online:')
        self.assertEqual(result.returncode,0,result.stderr)
        self.assertIn('COMMAND save-all flush',result.stdout)
        self.assertNotIn('COMMAND kick',result.stdout)
        self.assertNotIn('SLEEP',result.stdout)
