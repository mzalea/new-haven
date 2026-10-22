"""Real-file runtime qualification, with Docker metadata as the external boundary."""
import copy
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import select
import tempfile
import unittest
from unittest.mock import patch


ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location('beta_feedback_probe', ROOT / 'scripts/release/beta_feedback_probe.py')
probe = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(probe)


class BetaFeedbackProbeTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.source, self.beta = self.root / 'source', self.root / 'beta'
        self.source.mkdir(); self.beta.mkdir()
        self.archive = 'a' * 64
        self.manifest = dict(schema=1, source_sha='b' * 40, tree_sha='c' * 40, run_id='123', files={})
        self.proof = dict(source_sha=self.manifest['source_sha'], run_id='123', release_sha256=self.archive)
        self.stage = self.beta / '.dev/feedback-builds' / self.archive
        paths = [*('server/discord-bot/' + name for name in probe.BUILD_FILES),
                 'server/discord-bot/src/feedback-worker.ts', probe.OVERLAY]
        for relative in paths:
            data = ('fixture ' + relative).encode()
            for base in (self.source, self.stage):
                target = base / relative
                target.parent.mkdir(parents=True, exist_ok=True); target.write_bytes(data)
            self.manifest['files'][relative] = hashlib.sha256(data).hexdigest()
        (self.source / 'release.json').write_text(json.dumps(self.manifest))
        overlay = self.beta / probe.OVERLAY
        overlay.parent.mkdir(parents=True, exist_ok=True)
        overlay.write_bytes((self.source / probe.OVERLAY).read_bytes())
        self.provenance = dict(source=self.manifest['source_sha'], run='123', archive_sha256=self.archive,
                               proof=self.proof, files=self.manifest['files'])
        (self.stage / 'provenance.json').write_text(json.dumps(self.provenance))
        self.context = self.stage / 'server/discord-bot'
        self.override = ('services:\n  feedback-beta:\n    build:\n      context: '
                         + json.dumps(str(self.context)) + '\n      dockerfile: Dockerfile\n')
        (self.stage / 'compose.build.yml').write_text(self.override)
        self.record = dict(container='new-haven-beta', image_id='sha256:image',
                           source_sha=self.manifest['source_sha'], run_id='123', compatibility=self.proof)
        self.receipt = self.beta / '.newhaven-runtime.json'
        self.receipt.write_text(json.dumps(self.record))
        self.data = self.beta / 'server/beta/data'; self.data.mkdir()
        self.state = self.beta / 'server/beta/feedback-state'; self.state.mkdir(mode=0o700)
        self.fifo = self.data / '.console.in'; os.mkfifo(self.fifo, 0o660)
        self.reader = os.open(self.fifo, os.O_RDONLY | os.O_NONBLOCK)
        self.addCleanup(os.close, self.reader)
        self.info = dict(Image='sha256:image', State=dict(Running=True, Health=dict(Status='healthy')),
                         Config=dict(Env=['UID=' + str(os.getuid()), 'GID=' + str(os.getgid()),
                                          'CONSOLE_IN_NAMED_PIPE=/data/.console.in', 'ONLINE_MODE=true',
                                          'DO_NOT_READ_SECRET=not-an-actual-credential']),
                         Mounts=[dict(Destination='/data', Source=str(self.data))])

    def run_probe(self, inspect=None):
        with patch.object(probe.subprocess, 'check_output', return_value=json.dumps([inspect or self.info])):
            return probe.probe(self.source, self.beta, self.archive)

    def test_success_observes_reader_and_exact_inputs_without_data_or_credential_access(self):
        secret = self.beta / 'server/beta/.env.feedback'; secret.write_text('DO NOT READ')
        db = self.state / 'bot.sqlite'; db.write_bytes(b'preserved private state')
        before = {p: p.read_bytes() for p in (secret, db, self.receipt)}
        real_read = Path.read_text
        def reject_private(path, *args, **kwargs):
            if path in (secret, db):
                self.fail('Private credential/database content was read')
            return real_read(path, *args, **kwargs)
        with patch.object(Path, 'read_text', reject_private), patch.object(probe.os, 'write', side_effect=AssertionError('No pipe writes')):
            result = self.run_probe()
        self.assertTrue(result['fifo']['reader_present'])
        self.assertEqual(result['fifo']['bytes_written'], 0)
        self.assertFalse(result['credentials_read']); self.assertFalse(result['consumer_started'])
        self.assertEqual(result['inputs'], self.manifest['files'])
        self.assertEqual(result['beta_receipt_sha256'], hashlib.sha256(json.dumps(
            self.record, sort_keys=True, separators=(',', ':')).encode()).hexdigest())
        self.assertEqual(result['beta_receipt_bytes_sha256'], hashlib.sha256(before[self.receipt]).hexdigest())
        self.assertNotIn('DO_NOT_READ_SECRET', json.dumps(result))
        for path, value in before.items(): self.assertEqual(path.read_bytes(), value)
        # Opening and closing a writer may signal EOF, but there are no command bytes.
        if select.select([self.reader], [], [], 0)[0]: self.assertEqual(os.read(self.reader, 4096), b'')

    def test_inode_without_a_reader_is_not_runtime_success(self):
        other = self.data / 'unconsumed'; os.mkfifo(other)
        with self.assertRaises(OSError): probe.fifo_reader(other, os.getuid(), os.getgid())
        regular = self.data / 'regular'; regular.write_text('not a reader')
        with self.assertRaises(ValueError): probe.fifo_reader(regular, os.getuid(), os.getgid())
        with self.assertRaises(ValueError): probe.fifo_reader(self.fifo, os.getuid() + 1, os.getgid())

    def test_context_drift_extras_and_redirected_override_are_rejected(self):
        target = self.context / 'src/feedback-worker.ts'
        original = target.read_bytes(); target.write_bytes(b'drift')
        with self.assertRaises(ValueError): self.run_probe()
        target.write_bytes(original)
        extra = self.context / '.env'; extra.write_text('unexpected private input')
        original_digest = probe.digest
        def no_private_read(path):
            if path == extra: self.fail('Unexpected private input was read')
            return original_digest(path)
        with patch.object(probe, 'digest', side_effect=no_private_read), self.assertRaises(ValueError): self.run_probe()
        extra.unlink()
        (self.stage / 'compose.build.yml').write_text(self.override.replace(str(self.context), '/production'))
        with self.assertRaises(ValueError): self.run_probe()

    def test_symlinked_input_and_parent_are_rejected(self):
        target = self.context / 'src/feedback-worker.ts'; target.unlink()
        target.symlink_to(self.source / 'server/discord-bot/src/feedback-worker.ts')
        with self.assertRaises(ValueError): self.run_probe()
        alias = self.root / 'alias'; alias.symlink_to(self.data, target_is_directory=True)
        with self.assertRaises(ValueError): probe.fifo_reader(alias / '.console.in', os.getuid(), os.getgid())

    def test_live_image_owner_mode_mount_and_candidate_cannot_be_substituted(self):
        variants = []
        for change in ('image', 'health', 'mount', 'fifo', 'auth', 'owner'):
            info = copy.deepcopy(self.info)
            if change == 'image': info['Image'] = 'other'
            if change == 'health': info['State']['Health']['Status'] = 'unhealthy'
            if change == 'mount': info['Mounts'][0]['Source'] = str(self.state)
            if change == 'fifo': info['Config']['Env'][2] = 'CONSOLE_IN_NAMED_PIPE=/tmp/private'
            if change == 'auth': info['Config']['Env'][3] = 'ONLINE_MODE=false'
            if change == 'owner': info['Config']['Env'][0] = 'UID=' + str(os.getuid() + 1)
            variants.append(info)
        for info in variants:
            with self.subTest(info=info), self.assertRaises(ValueError): self.run_probe(info)
        self.state.chmod(0o755)
        with self.assertRaises(ValueError): self.run_probe()
        self.state.chmod(0o700)
        changed = dict(self.record, run_id='999'); self.receipt.write_text(json.dumps(changed))
        with self.assertRaises(ValueError): self.run_probe()

    def test_receipt_change_during_observation_invalidates_result(self):
        original = probe.fifo_reader
        def change(*args):
            result = original(*args)
            self.receipt.write_text(json.dumps(dict(self.record, run_id='456')))
            return result
        with patch.object(probe, 'fifo_reader', side_effect=change), self.assertRaises(ValueError): self.run_probe()


if __name__ == '__main__': unittest.main()
