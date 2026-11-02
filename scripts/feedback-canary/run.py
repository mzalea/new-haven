#!/usr/bin/env python3
"""Bounded fixture runner; no beta/prod mounts, permanent token, or activation."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import tomllib
import uuid

ROOT=Path(__file__).resolve().parents[2]
sys.path[:0]=[str(ROOT/'scripts/pr-agent'),str(ROOT/'scripts/release')]
import bootstrap
import executor
import acceptance
import bundle
import deliver
from candidate import identity
from controller import clean_env,git


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--mode',choices=['local-http','github'],required=True)
    parser.add_argument('--candidate-run')
    parser.add_argument('--output',type=Path,required=True)
    args=parser.parse_args()
    source=git(ROOT,'rev-parse','HEAD').strip()
    if git(ROOT,'status','--porcelain','--untracked-files=no').strip():
        raise ValueError('Commit tracked source before fixture export')
    image=os.environ.get('NH_PR_TEST_IMAGE','')
    bootstrap.immutable_image(image)
    args.output.mkdir(parents=True,exist_ok=True)
    if args.output.resolve().is_relative_to('/srv') or args.output.resolve().is_relative_to('/opt'):
        raise ValueError('Output cannot be live runtime storage')
    hostenv=clean_env()
    container_env=dict(hostenv)
    if args.mode=='github':
        if (os.environ.get('GITHUB_EVENT_NAME')!='workflow_dispatch' or os.environ.get('GITHUB_REF')!='refs/heads/main'
                or os.environ.get('GITHUB_REPOSITORY')!='mzalea/new-haven' or os.environ.get('GITHUB_SHA')!=source
                or not os.environ.get('GITHUB_TOKEN') or os.environ.get('FEEDBACK_CANARY_CONFIRM')!='synthetic-feedback-canary' or not args.candidate_run):
            raise ValueError('Actual transport requires trusted main dispatch, job token and candidate run')
        os.environ['GH_TOKEN']=os.environ['GITHUB_TOKEN']
        control=acceptance.trusted_run(os.environ['GITHUB_RUN_ID'],'.github/workflows/feedback-transport.yml',complete=False)
        candidate=acceptance.trusted_run(args.candidate_run,'.github/workflows/ci.yml')
        if control['head_sha']!=source or candidate['head_sha']!=source:
            raise ValueError('Control/candidate source changed; dispatch exact successful main')
    name='nh-feedback-canary-'+uuid.uuid4().hex[:16]
    code=1;cleanup=False
    with tempfile.TemporaryDirectory(prefix='nh-feedback-canary-',dir=os.environ.get('RUNNER_TEMP')) as temp:
        workspace=Path(temp)/'checkout'
        bootstrap.extract_source(bootstrap.reviewed_source(source),workspace)
        history=bootstrap.import_history(source,workspace)
        (workspace.parent/'modrinth-versions.json').write_text('{"schema":1,"versions":{}}')
        candidate_identity=None
        if args.mode=='github':
            acceptance.download(args.candidate_run,'release',Path(temp)/'release')
            acceptance.download(args.candidate_run,'beta-proof',Path(temp)/'proof')
            archive=Path(temp)/'release/release.tar.gz'
            manifest=bundle.verify(archive)
            proof=json.loads((Path(temp)/'proof/beta-proof.json').read_text())
            deliver.identity(archive,manifest,proof)
            if manifest['source_sha']!=source or str(manifest['run_id'])!=args.candidate_run:
                raise ValueError('Candidate artifact differs from current trusted source')
            implementation=identity(archive,manifest,workspace)
            (workspace.parent/'candidate-identity.json').write_text(json.dumps(implementation))
            candidate_identity=dict(source_sha=source,run=args.candidate_run,
                release_sha256=hashlib.sha256(archive.read_bytes()).hexdigest(),compatibility_key=proof['compatibility_key'])
        manifest=tomllib.loads((ROOT/'mods/manifest.toml').read_text())['mods']
        command=executor.docker_command(image,workspace,'repository',manifest,name,base=source,head=source)
        # Preserve the reviewed resource/read-only/no-capability boundary. Actual
        # transport explicitly needs outbound HTTPS; local mode keeps network none.
        if args.mode=='github':command[command.index('--network=none')]='--network=bridge'
        position=command.index('--workdir')
        if args.mode=='github':
            command[position:position]=['--mount',f'type=bind,source={workspace.parent / "candidate-identity.json"},target=/policy/feedback-candidate.json,readonly','--env','NH_FEEDBACK_CANDIDATE_IDENTITY=/policy/feedback-candidate.json']
            position=command.index('--workdir')
        command[position:position]=['--mount',f'type=bind,source={args.output.resolve()},target=/evidence']
        safe_keys=('GITHUB_EVENT_NAME','GITHUB_REF','GITHUB_REPOSITORY','GITHUB_RUN_ID','GITHUB_RUN_ATTEMPT','GITHUB_SHA')
        if args.mode=='github':
            envargs=[]
            for key in (*safe_keys,'GITHUB_TOKEN','FEEDBACK_CANARY_CONFIRM'):
                envargs+=['--env',key]
                container_env[key]=os.environ[key]
            envargs+=['--env','FEEDBACK_CANDIDATE_RUN='+args.candidate_run]
            command[position:position]=envargs
        # No dynamic shell fragments from workflow/user inputs. Mode is a closed
        # enum, source is an immutable clean archive; no socket/host credentials.
        script="""set -eu
cd /work/server/discord-bot
env -u GITHUB_TOKEN -u GH_TOKEN npm ci --offline
env -u GITHUB_TOKEN -u GH_TOKEN npm run typecheck
env -u GITHUB_TOKEN -u GH_TOKEN npm run test -- --run test/feedback-canary-policy.test.ts test/feedback-canary-transport.test.ts
env -u GITHUB_TOKEN -u GH_TOKEN npm run build
cd /work/mods/gooddog
env -u GITHUB_TOKEN -u GH_TOKEN ./gradlew --offline build
cd /work/mods/newhaven-core
env -u GITHUB_TOKEN -u GH_TOKEN ./gradlew --offline build
cd /work/server/discord-bot
exec node --import tsx test/canary/harness.ts --mode MODE --output /evidence/result.json
""".replace('MODE',args.mode)
        command[-3:]=['/bin/sh','-c',script]
        try:
            with (args.output/'runner.log').open('wb') as log:
                code=subprocess.run(command,env=container_env,stdout=log,stderr=subprocess.STDOUT,
                                    timeout=900,preexec_fn=executor.limit_output).returncode
        except subprocess.TimeoutExpired:code=124
        finally:
            subprocess.run(['docker','stop','--time','90',name],env=hostenv,capture_output=True,timeout=105)
            removed=subprocess.run(['docker','rm','--force',name],env=hostenv,capture_output=True,timeout=30)
            cleanup=removed.returncode==0
            (args.output/'runner-evidence.json').write_text(json.dumps(dict(schema=1,kind='synthetic-feedback-canary-runner',
                source_sha=source,image=image,mode=args.mode,exit=code,container_cleanup=cleanup,
                candidate=candidate_identity,history=history,production_enabled=False,human_acceptance=False),indent=2)+'\n')
    if code or not cleanup:raise SystemExit(code or 1)


if __name__=='__main__':main()
