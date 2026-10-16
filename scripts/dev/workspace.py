#!/usr/bin/env python3
"""Create the project workspace from inside Omarchy's standard Herdr session."""
import json
import os
from pathlib import Path
import subprocess

root = Path(__file__).resolve().parents[2]
if os.environ.get('HERDR_ENV') != '1':
    raise SystemExit('Open Herdr with Super+Ctrl+Enter, then run: cd '+str(root)+' && mise run workspace')
state = root/'.dev/herdr-workspace.json'

def call(*args):
    return json.loads(subprocess.check_output(['herdr', *args], text=True))

if state.exists():
    saved = json.loads(state.read_text())
    result = subprocess.run(['herdr', 'workspace', 'get', saved['workspace_id']], capture_output=True)
    if result.returncode == 0:
        call('workspace', 'focus', saved['workspace_id'])
        print('New Haven workspace already exists:', saved['workspace_id'])
        raise SystemExit(0)
created = call('workspace', 'create', '--cwd', str(root), '--label', 'New Haven', '--focus')['result']
workspace_id = created['workspace'].get('workspace_id', created['workspace'].get('id'))
if not workspace_id:
    raise SystemExit('Herdr returned no workspace ID; inspect its creation response before retrying.')
agent_pane = created['root_pane']['pane_id']
call('pane', 'rename', agent_pane, 'Agent')
logs = call('pane', 'split', '--pane', agent_pane, '--direction', 'right', '--cwd', str(root), '--no-focus')['result']['pane']['pane_id']
call('pane', 'rename', logs, 'Shell / logs')
state.parent.mkdir(exist_ok=True)
state.write_text(json.dumps({'workspace_id':workspace_id, 'agent_pane':agent_pane, 'shell_pane':logs}, indent=2)+'\n')
call('agent', 'start', 'new-haven', '--kind', 'codex', '--pane', agent_pane)
print('Workspace ready: Codex in Agent, mise commands in Shell / logs.')
