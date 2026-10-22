"""Consume actual trusted synthetic GitHub/Core/worker execution, never local mocks."""
from datetime import datetime
import hashlib
import json
from pathlib import Path
import re
import tempfile
import time
import zipfile

WORKFLOW = '.github/workflows/feedback-transport.yml'
ARTIFACT = 'synthetic-feedback-canary'
ID = 'feedback.core-worker-journey'
CASES = ['FBC-01-native-submit', 'FBC-02-worker-transport', 'FBC-03-disconnect-reconnect', 'FBC-04-ownership-pages',
         'FBC-05-native-reply', 'FBC-06-worker-restart', 'FBC-07-core-restart', 'FBC-08-cleanup']

# Proposed v2 scope from candidate.py at feedback73ae8a8 (review/CI pending). Final
# coverage stays disabled until independent review/CI and merge are cleared.
PREFIXES = ('mods/newhaven-core/','mods/gooddog/','server/discord-bot/','scripts/feedback-canary/',
            'scripts/pr-agent/','scripts/release/','scripts/deploy/')
CONTROL_FILES = {'.github/workflows/feedback-transport.yml','mise.toml','mods/manifest.toml','pack/version.toml'}
REQUIRED_INPUTS = CONTROL_FILES | {'server/discord-bot/'+name for name in
    ('package.json','package-lock.json','tsconfig.json','tsconfig.build.json','test/canary/harness.ts',
     'test/canary/transport.mjs','test/canary/policy.ts')} | {'scripts/feedback-canary/run.py','scripts/feedback-canary/candidate.py'} | {
    'mods/'+mod+'/'+name for mod in ('newhaven-core','gooddog') for name in
    ('build.gradle','settings.gradle','gradle.properties','gradlew','gradle/wrapper/gradle-wrapper.jar','gradle/wrapper/gradle-wrapper.properties')}


def execution_input(name):
    return (name in CONTROL_FILES or name.startswith(PREFIXES)) and not (
        set(name.split('/')) & {'build','.gradle','runs','node_modules','dist','__pycache__'} or name.endswith('.pyc'))


def core_identity(source, manifest):
    """Actual archived jar resources and all reviewed fixture implementation inputs."""
    name = 'mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar'
    jar = Path(source)/name
    if name not in manifest['files']:
        return None  # Incomplete unit fixture; real snapshot build_evidence rejects missing jars.
    with jar.open('rb') as stream:
        jar_sha = hashlib.file_digest(stream, 'sha256').hexdigest()
    if jar_sha != manifest['files'][name]:
        raise ValueError('Core jar differs from exact archive')
    with zipfile.ZipFile(jar) as archive:
        names = [p for p in archive.namelist() if p.startswith('com/newhaven/core/') and p.endswith('.class')]
        required = {'com/newhaven/core/'+name+'.class' for name in ('FeedbackCommand','FeedbackInbox',
            'FeedbackLocalJournal','PackEvents','PlayerEventPublisher','NewHavenCoreConfig','FeedbackJourneyGameTests')}
        if not required <= set(names) or len(names) != len(set(names)):
            raise ValueError('Missing/duplicate Core class resources')
        classes = {p:hashlib.sha256(archive.read(p)).hexdigest() for p in sorted(names)}
    inputs = {p:h for p,h in manifest['files'].items() if execution_input(p)}
    if not REQUIRED_INPUTS <= inputs.keys():
        raise ValueError('Missing complete candidate app/harness/control/build inputs')
    return dict(jar_sha256=jar_sha,classHashes=classes,input_scope='complete-app-mod-control-source-v2',inputs=inputs,
                input_count=len(inputs),inputs_sha256=hashlib.sha256(json.dumps(inputs,sort_keys=True).encode()).hexdigest())



def validate_reports(result, runner, current, workflow):
    """Prose assertions are diagnostics; constant scenario IDs and real mode are required."""
    fields = {'schema','kind','mode','source_sha','run_id','attempt','canary_id','candidate_run','complete',
              'human_acceptance','results','implementation_identity','node_version','synthetic_event_marker','core_runtime',
              'issue_number','comment_id','cleanup_disposition','cleanup_passed'}
    if (not isinstance(result,dict) or set(result) != fields or type(result.get('schema')) is not int or result['schema'] != 1 or result.get('kind') != 'synthetic-feedback-canary'
            or result.get('mode') != 'github' or result.get('source_sha') != current['source_sha']
            or result.get('run_id') != str(workflow['id']) or result.get('attempt') != '1'
            or result.get('candidate_run') != current['main_run'] or result.get('complete') is not True
            or result.get('human_acceptance') is not False or result.get('cleanup_passed') is not True
            or result.get('cleanup_disposition') != 'verified'
            or any(type(result.get(k)) is not int or result[k] <= 0 for k in ('issue_number','comment_id'))
            or not isinstance(result.get('canary_id'),str) or not re.fullmatch(r'fbc-'+str(workflow['id'])+r'-1-[a-f0-9]{8}',result['canary_id'])
            or not re.fullmatch(r'<!-- newhaven-feedback:[a-f0-9]{64} -->',result.get('synthetic_event_marker',''))):
        raise ValueError('Missing actual exact-candidate GitHub/Core/worker execution or cleanup')
    expected = current.get('core_implementation')
    implementation = result.get('implementation_identity',{})
    if (not expected or not isinstance(implementation,dict) or type(implementation.get('schema')) is not int or implementation['schema'] != 2
            or implementation.get('basis') != 'archived-release-jar-and-matching-source'
            or implementation.get('source_sha') != current['source_sha'] or implementation.get('run_id') != current['main_run']
            or any(implementation.get(k) != v for k,v in expected.items())):
        raise ValueError('Actual Core class-resource/jar/source identity differs')
    runtime = result.get('core_runtime',{})
    if (not isinstance(runtime,dict) or type(runtime.get('classCount')) is not int or runtime['classCount'] != len(expected['classHashes']) or not isinstance(runtime.get('classSource'),str)
            or not runtime['classSource']):
        raise ValueError('Native Core runtime resource observation missing')
    event = runtime.get('eventId','')
    if not isinstance(event,str):
        raise ValueError('Missing synthetic event identity')
    marker = '<!-- newhaven-feedback:'+hashlib.sha256(('beta:'+event).encode()).hexdigest()+' -->'
    if (not re.fullmatch(r'[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}',event)
            or result['synthetic_event_marker'] != marker or runtime.get('phase') != 'submitted'):
        raise ValueError('Synthetic event/runtime identity differs')
    rows = result.get('results')
    if not isinstance(rows,list) or len(rows) != len(CASES):
        raise ValueError('Missing complete FBC execution set')
    seen = set()
    for row in rows:
        if (not isinstance(row,dict) or set(row) != {'id','status','assertions'} or row.get('id') not in CASES
                or row['id'] in seen or row.get('status') != 'passed' or not isinstance(row.get('assertions'),list)
                or not row['assertions'] or any(not isinstance(a,str) or not a or len(a)>2000 for a in row['assertions'])):
            raise ValueError('Missing/failed/duplicate FBC scenario execution')
        seen.add(row['id'])
    candidate = dict(source_sha=current['source_sha'],run=current['main_run'],
                     release_sha256=current['release_sha256'],compatibility_key=current['compatibility_key'])
    if (not isinstance(runner,dict) or type(runner.get('schema')) is not int or runner['schema'] != 1 or runner.get('kind') != 'synthetic-feedback-canary-runner'
            or runner.get('source_sha') != current['source_sha'] or runner.get('mode') != 'github'
            or type(runner.get('exit')) is not int or runner['exit'] != 0 or runner.get('container_cleanup') is not True
            or runner.get('candidate') != candidate or runner.get('production_enabled') is not False
            or runner.get('human_acceptance') is not False
            or runner.get('image') != __import__('machine_acceptance').QUALIFIED_TEST_IMAGE
            or current.get('test_image') != runner.get('image')
            or not isinstance(runner.get('history'),dict) or runner['history'].get('history_head_sha') != current['source_sha']):
        raise ValueError('Unsuccessful/unbound actual transport runner')


def load(run_id, current):
    import acceptance as a
    workflow = a.trusted_run(run_id, WORKFLOW)
    identity = a.api(f'repos/{a.repo()}/actions/workflows/feedback-transport.yml')
    if (type(identity.get('id')) is not int or identity['id'] <= 0 or workflow.get('workflow_id') != identity.get('id') or identity.get('path') != WORKFLOW
            or workflow.get('run_attempt') != 1 or workflow['head_sha'] != current['source_sha']):
        raise ValueError('Untrusted feedback producer workflow/source/attempt')
    stamp = datetime.fromisoformat(workflow['created_at'].replace('Z','+00:00')).timestamp()
    if not stamp <= time.time() < stamp + a.LIFETIME:
        raise ValueError('Feedback execution proof expired')
    # A newer same-source qualification attempt (including failed/pending) must
    # not silently fall back to an older success. Bound search fails closed.
    rows = a.api(f'repos/{a.repo()}/actions/workflows/feedback-transport.yml/runs?branch=main&event=workflow_dispatch&per_page=100')['workflow_runs']
    same = [r for r in rows if r.get('head_sha') == current['source_sha']]
    if not same or str(max(same,key=lambda r: int(r['run_number']))['id']) != str(run_id):
        raise ValueError('Feedback proof superseded by newer qualification attempt')
    with tempfile.TemporaryDirectory(prefix='nh-feedback-proof-') as directory:
        directory = Path(directory)
        artifact = a.download(run_id,ARTIFACT,directory)
        contents = {}
        for name in ('result.json','runner-evidence.json'):
            path = directory/name
            if not path.is_file() or path.is_symlink() or path.stat().st_size > 2*1024*1024:
                raise ValueError('Missing/oversize feedback proof')
            contents[name] = (json.loads(path.read_text()),a.sha256(path))
        result, runner = contents['result.json'][0], contents['runner-evidence.json'][0]
        validate_reports(result,runner,current,workflow)
        return dict(run_id=a.positive(run_id),artifact=artifact,
                    hashes={name:row[1] for name,row in contents.items()},result=result,runner=runner)


def execute(source,current,beta,spec):
    import os
    reference = load(os.environ.get('FEEDBACK_RUN_ID',''),current)
    return dict(id=ID,status='passed',assertions=CASES,inputs=spec['inputs'],
                implementation_sha256=spec['implementation_sha256'],cleanup='passed',evidence=reference)
