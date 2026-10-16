#!/usr/bin/env python3
"""Guarded local-on-target data transaction. Never falls back to a restart."""
import argparse
import fcntl
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile

from plan import preview
from runtime import observed, hashes, write_atomic

ROOT = Path(__file__).resolve().parents[2]


def apply(root, channel, automatic=False):
    root = root.resolve()
    if root == ROOT: raise ValueError('Target must be isolated from release source')
    if automatic and not (root/'.newhaven-auto-enabled').is_file():
        raise ValueError('Automatic reload disabled; validated canary and operator opt-in required')
    lockroot = Path(os.environ.get('NH_HANDOFF_LOCK_ROOT', os.environ.get('XDG_RUNTIME_DIR','/tmp')+'/new-haven-handoffs'))
    lockroot.mkdir(parents=True,exist_ok=True)
    with (lockroot/f'{channel}.lock').open('a') as lock:
        fcntl.flock(lock,fcntl.LOCK_EX)
        if (root/'.newhaven-auto-paused').exists(): raise ValueError('Operator pause is set')
        if (root/'.newhaven-reload-blocked').exists(): raise ValueError('Unverified prior transaction requires intervention')
        receipt_path=root/'.newhaven-runtime.json'
        record=json.loads(receipt_path.read_text())
        observed(root,record)
        plan=preview(ROOT,receipt=receipt_path,target=channel)
        if plan['action'] != 'reload': raise ValueError(f'Complete pending diff is {plan["action"]}, not reload')
        compose=root/('server/beta/compose.yml' if channel=='beta' else 'server/compose.yml')
        data=compose.parent/'data'
        if (data/'.newhaven-handoff-failure.json').exists(): raise ValueError('Target is quarantined')
        container='new-haven-beta' if channel=='beta' else 'new-haven'
        health=subprocess.check_output(['docker','inspect','-f','{{.State.Health.Status}}',container],text=True).strip()
        if health != 'healthy': raise ValueError('Target is not healthy')
        environment=dict(os.environ,NH_COMPOSE_FILE=str(compose),NH_SERVICE='minecraft',NH_CONTAINER=container,
                         NH_CONSOLE='pipe' if channel=='beta' else 'rcon',NH_EXEC_USER=os.environ.get('NH_EXEC_USER','1000'),
                         NH_DATAPACKS_SRC=str(ROOT/'pack/datapacks'),NH_WORLD_DATAPACKS=str(data/'world/datapacks'),
                         NH_DATAPACK_MIRROR=str(root/'pack/datapacks'),NH_RELOAD_LOCK='',NH_RELOAD_STRICT='1',
                         NH_RELOAD_ERROR_CHECKER=str(ROOT/'scripts/release/reload-errors.py'))
        # Recorded baseline errors are operator-reviewed evidence, not collected
        # from the failing forward reload and then silently accepted.
        with tempfile.TemporaryDirectory(prefix='nh-reload-evidence-') as directory:
            baseline=Path(directory)/'errors.json';baseline.write_text(json.dumps(record.get('known_reload_errors',[])))
            environment['NH_RELOAD_BASELINE_ERRORS']=str(baseline)
            script='source "$1"; nh_silent_reload'
            result=subprocess.run(['bash','-euo','pipefail','-c',script,'reload',str(ROOT/'scripts/deploy/lib-safe-restart.sh')],env=environment)
            if result.returncode:
                # Conservatively require operator review even if compensation
                # succeeded; never attempt an automatic full restart.
                write_atomic(root/'.newhaven-reload-blocked',dict(reason='Reload failed; inspect retained evidence and compensation logs'))
                raise ValueError('Reload failed; automatic delivery blocked pending review')
        # Update only data identities. Other runtime/component source identities
        # remain exactly as before, even when source commits have moved forward.
        for path in plan['shipping']:
            current=ROOT/path
            if current.exists():
                import hashlib
                record['files'][path]=hashlib.sha256(current.read_bytes()).hexdigest()
                if path.endswith(('.json','pack.mcmeta')): record['metadata'][path]=current.read_text()
            else:
                record['files'].pop(path,None);record['metadata'].pop(path,None)
        record['observed']=hashes(root,record['observed_paths'])
        record['last_reload_source']=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip() if (ROOT/'.git').exists() else json.loads((ROOT/'release.json').read_text())['source_sha']
        write_atomic(receipt_path,record)
        print(json.dumps(dict(action='reload',files=plan['shipping'],target=channel)))


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target',choices=['beta','prod'],required=True)
    parser.add_argument('--root',type=Path,required=True)
    parser.add_argument('--automatic',action='store_true')
    args=parser.parse_args()
    try: apply(args.root,args.target,args.automatic)
    except (OSError,ValueError,subprocess.CalledProcessError) as error:
        print(f'ERROR: {error}',file=sys.stderr);sys.exit(1)
