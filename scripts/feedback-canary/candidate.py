"""Candidate implementation identities; no runtime or API side effects."""
import hashlib
import io
import json
import tarfile
import zipfile


def jar_classes(data):
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        names=[name for name in jar.namelist() if name.startswith('com/newhaven/core/') and name.endswith('.class')]
        required={'com/newhaven/core/'+name+'.class' for name in ('FeedbackCommand','FeedbackInbox','FeedbackLocalJournal','PackEvents','PlayerEventPublisher','NewHavenCoreConfig','FeedbackJourneyGameTests')}
        if not required.issubset(names) or len(names)!=len(set(names)):
            raise ValueError('Missing/duplicate Core class inventory')
        return {name:hashlib.sha256(jar.read(name)).hexdigest() for name in sorted(names)}


PREFIXES=('mods/newhaven-core/','mods/gooddog/','server/discord-bot/','scripts/feedback-canary/',
          'scripts/pr-agent/','scripts/release/','scripts/deploy/')
CONTROL_FILES={'.github/workflows/feedback-transport.yml','mise.toml','mods/manifest.toml','pack/version.toml'}
REQUIRED_INPUTS=CONTROL_FILES|{
    'server/discord-bot/'+name for name in ('package.json','package-lock.json','tsconfig.json','tsconfig.build.json',
        'test/canary/harness.ts','test/canary/transport.mjs','test/canary/policy.ts')
}|{'scripts/feedback-canary/run.py','scripts/feedback-canary/candidate.py'}|{
    'mods/'+mod+'/'+name for mod in ('newhaven-core','gooddog') for name in (
        'build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat',
        'gradle/wrapper/gradle-wrapper.jar','gradle/wrapper/gradle-wrapper.properties')}


def execution_input(name):
    # Generated Gradle/npm/runtime outputs are absent from the clean source export.
    parts=name.split('/')
    return (name in CONTROL_FILES or name.startswith(PREFIXES)) and not (
        set(parts)&{'build','.gradle','runs','node_modules','dist','__pycache__'} or name.endswith('.pyc'))


def identity(archive,manifest,workspace):
    with tarfile.open(archive) as release:
        jar_path='mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar'
        data=release.extractfile(jar_path).read()
        if hashlib.sha256(data).hexdigest()!=manifest['files'][jar_path]:raise ValueError('Candidate jar hash differs')
        inputs={name:digest for name,digest in manifest['files'].items() if execution_input(name)}
        if not REQUIRED_INPUTS.issubset(inputs):raise ValueError('Missing required candidate execution inputs')
        # Check the complete selected workspace inventory too: an extra executable
        # or config absent from the archive is not covered by matching source SHA.
        actual={name for name in CONTROL_FILES if (workspace/name).exists()}
        for prefix in PREFIXES:
            directory=workspace/prefix
            if directory.is_dir():
                actual.update(str(path.relative_to(workspace)) for path in directory.rglob('*')
                              if (path.is_file() or path.is_symlink()) and execution_input(str(path.relative_to(workspace))))
        if actual!=set(inputs):raise ValueError('Candidate/workspace execution input inventory differs')
        for name,digest in inputs.items():
            path=workspace/name
            if path.is_symlink() or not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest()!=digest:
                raise ValueError('Fixture build/source input differs from candidate: '+name)
        return dict(schema=2,basis='archived-release-jar-and-matching-source',source_sha=manifest['source_sha'],
            run_id=str(manifest['run_id']),jar_sha256=hashlib.sha256(data).hexdigest(),classHashes=jar_classes(data),
            input_scope='complete-app-mod-control-source-v2',inputs=inputs,
            input_count=len(inputs),inputs_sha256=hashlib.sha256(json.dumps(inputs,sort_keys=True).encode()).hexdigest(),
            runtime='ModDev development runtime; class RESOURCE bytes must match candidate before assertions; engine transformations still apply')
