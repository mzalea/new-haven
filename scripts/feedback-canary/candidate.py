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


def identity(archive,manifest,workspace):
    with tarfile.open(archive) as release:
        jar_path='mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar'
        data=release.extractfile(jar_path).read()
        if hashlib.sha256(data).hexdigest()!=manifest['files'][jar_path]:raise ValueError('Candidate jar hash differs')
        inputs={name:digest for name,digest in manifest['files'].items() if name.startswith(('mods/newhaven-core/src/',
                'mods/newhaven-core/gradle/','mods/gooddog/src/','server/discord-bot/src/'))
                or name in ('mise.toml','mods/manifest.toml','mods/newhaven-core/build.gradle','mods/newhaven-core/settings.gradle',
                'mods/newhaven-core/gradle.properties','mods/gooddog/build.gradle','server/discord-bot/package-lock.json',
                'server/discord-bot/tsconfig.json','server/discord-bot/tsconfig.build.json')}
        for name,digest in inputs.items():
            path=workspace/name
            if path.is_symlink() or not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest()!=digest:
                raise ValueError('Fixture build/source input differs from candidate: '+name)
        return dict(schema=1,basis='archived-release-jar-and-matching-source',source_sha=manifest['source_sha'],
            run_id=str(manifest['run_id']),jar_sha256=hashlib.sha256(data).hexdigest(),classHashes=jar_classes(data),
            input_count=len(inputs),inputs_sha256=hashlib.sha256(json.dumps(inputs,sort_keys=True).encode()).hexdigest(),
            runtime='ModDev development runtime; class RESOURCE bytes must match candidate before assertions; engine transformations still apply')
