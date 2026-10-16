#!/usr/bin/env python3
"""Select cheap checks and retrieve the sole trusted main baseline. No target writes."""
import json
import os
from pathlib import Path
import subprocess
import sys
import time
import shutil

from plan import ROOT, preview


def run(*args, cwd=ROOT, **kwargs):
    started = time.monotonic()
    subprocess.run(args, cwd=cwd, check=True, **kwargs)
    print(f'phase {args[0]} {time.monotonic()-started:.2f}s', flush=True)


def latest_shipping_run(repository):
    """Docs-only successes have no release; keep searching trusted main runs."""
    endpoint = f'repos/{repository}/actions/workflows/ci.yml/runs?branch=main&event=push&status=success&per_page=100'
    records = json.loads(subprocess.check_output(['gh', 'api', endpoint], text=True))['workflow_runs']
    for record in records:
        if (record['path'] != '.github/workflows/ci.yml' or record['head_branch'] != 'main'
                or record['event'] != 'push' or record['conclusion'] != 'success'
                or record['repository']['full_name'] != repository):
            raise ValueError('Untrusted baseline run')
        artifacts = json.loads(subprocess.check_output([
            'gh', 'api', f'repos/{repository}/actions/runs/{record["id"]}/artifacts?per_page=100'
        ], text=True))['artifacts']
        if any(item['name'] == 'release' and not item['expired'] for item in artifacts):
            return record
    return None


def main():
    output = ROOT/'.dev'; output.mkdir(exist_ok=True)
    shutil.rmtree(ROOT/'.release',ignore_errors=True)
    (output/'release.tar.gz').unlink(missing_ok=True)
    (output/'beta-proof.json').unlink(missing_ok=True)
    os.environ.pop('NH_BASELINE_ARCHIVE',None)
    os.environ.pop('NH_BASELINE_RUN_ID',None)
    base = os.environ.get('PR_BASE_SHA') or os.environ.get('MAIN_BASE_SHA')
    if base == '0'*40: base = None
    plan = preview(ROOT, baseline_ref=base) if base else {'action':'restart-manual', 'checks':['repository','apps/pipeline-dashboard','server/discord-bot']}
    (output/'source-plan.json').write_text(json.dumps(plan, indent=2)+'\n')
    if base:
        subprocess.run([sys.executable,'scripts/ci/check-pack-version.py','--base',base],cwd=ROOT,input='\n'.join(plan['changed'])+'\n',text=True,check=True)
    run(sys.executable, '-m', 'venv', str(output/'venv'))
    run(str(output/'venv/bin/python'), '-m', 'pip', 'install', '-r', 'scripts/dev/requirements.txt')
    for app in plan['checks'][1:]:
        run('npm','ci',cwd=ROOT/app)
        for task in ('typecheck','test','build'):
            run('npm','run',task,cwd=ROOT/app)
    run(sys.executable, 'scripts/dev/workflow.py', 'check-repository')
    shipping = plan['action'] != 'checks-only'
    with open(os.environ.get('GITHUB_OUTPUT', output/'outputs'), 'a') as stream:
        stream.write(f'shipping={str(shipping).lower()}\n')
    if not shipping: return
    repository = os.environ.get('GITHUB_REPOSITORY', 'mzalea/new-haven')
    try:
        record = latest_shipping_run(repository)
    except subprocess.CalledProcessError:
        print('Baseline API unavailable; building fresh')
        record = None
    if record:
        destination = output/'baseline'
        # Download failure is a fresh build, never stale local files.
        if destination.exists(): shutil.rmtree(destination)
        result = subprocess.run(['gh','run','download',str(record['id']),'--repo',repository,'--name','release','--dir',str(destination)])
        if result.returncode == 0 and (destination/'release.tar.gz').is_file():
            os.environ.update(NH_BASELINE_ARCHIVE=str(destination/'release.tar.gz'), NH_BASELINE_RUN_ID=str(record['id']))
    run(sys.executable, 'scripts/release/check-mods.py', env=os.environ)
    if os.environ.get('GITHUB_EVENT_NAME') == 'push':
        from client import prepare
        prepare(ROOT)


if __name__ == '__main__': main()
