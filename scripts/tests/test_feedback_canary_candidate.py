"""Candidate source/jar linkage; synthetic class bytes are never execution evidence."""
import hashlib
import importlib.util
import io
from pathlib import Path
import tarfile
import tempfile
import unittest
import warnings
import zipfile

ROOT=Path(__file__).resolve().parents[2]
spec=importlib.util.spec_from_file_location('feedback_candidate_identity',ROOT/'scripts/feedback-canary/candidate.py')
identity=importlib.util.module_from_spec(spec);spec.loader.exec_module(identity)
CLASSES=('FeedbackCommand','FeedbackInbox','FeedbackLocalJournal','PackEvents','PlayerEventPublisher','NewHavenCoreConfig','FeedbackJourneyGameTests')


def jar_bytes(names=CLASSES):
    out=io.BytesIO()
    with warnings.catch_warnings():
        warnings.simplefilter('ignore',UserWarning)
        with zipfile.ZipFile(out,'w') as jar:
            for name in names:jar.writestr('com/newhaven/core/'+name+'.class',b'SYNTHETIC CLASS FIXTURE')
    return out.getvalue()


class FeedbackCandidateIdentityTests(unittest.TestCase):
    def test_class_inventory_requires_released_implementation_and_no_duplicates(self):
        self.assertEqual(len(identity.jar_classes(jar_bytes())),7)
        for names in [CLASSES[:-1],(*CLASSES,'FeedbackCommand')]:
            with self.subTest(names=names),self.assertRaises(ValueError):identity.jar_classes(jar_bytes(names))

    def test_candidate_jar_and_every_selected_source_input_are_hash_bound(self):
        with tempfile.TemporaryDirectory() as temporary:
            root=Path(temporary);source=root/'workspace';source.mkdir()
            java='mods/newhaven-core/src/main/java/com/newhaven/core/FeedbackCommand.java'
            path=source/java;path.parent.mkdir(parents=True);path.write_bytes(b'fixture source')
            jar='mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar';data=jar_bytes()
            files={java:hashlib.sha256(path.read_bytes()).hexdigest(),jar:hashlib.sha256(data).hexdigest()}
            manifest=dict(source_sha='a'*40,run_id='123',files=files)
            archive=root/'release.tar.gz'
            with tarfile.open(archive,'w:gz') as tar:
                member=tarfile.TarInfo(jar);member.size=len(data);tar.addfile(member,io.BytesIO(data))
            result=identity.identity(archive,manifest,source)
            self.assertEqual(result['jar_sha256'],files[jar]);self.assertEqual(result['input_count'],1)
            path.write_bytes(b'changed after artifact')
            with self.assertRaisesRegex(ValueError,'differs from candidate'):identity.identity(archive,manifest,source)
            path.write_bytes(b'fixture source');manifest['files'][jar]='0'*64
            with self.assertRaisesRegex(ValueError,'jar hash differs'):identity.identity(archive,manifest,source)
