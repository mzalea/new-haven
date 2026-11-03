"""Development startup must fail before Docker can create bogus jar directories."""
import importlib.util
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

SCRIPT = Path(__file__).resolve().parents[1] / 'dev/workflow.py'
spec = importlib.util.spec_from_file_location('dev_workflow', SCRIPT)
dev = importlib.util.module_from_spec(spec)
spec.loader.exec_module(dev)


class DevWorkflowTests(unittest.TestCase):
    def test_missing_jar_has_actionable_error(self):
        with tempfile.TemporaryDirectory() as directory:
            config = {'services': {'minecraft': {'volumes': [
                {'type': 'bind', 'source': f'{directory}/missing.jar', 'target': '/data/mods/test.jar'}]}}}
            with self.assertRaisesRegex(RuntimeError, 'Missing mount.*Build required jars'):
                dev.mounts(config)

    def test_unavailable_docker_has_actionable_error(self):
        with patch.object(dev, 'require'), patch.object(dev, 'run', side_effect=[None, subprocess.CalledProcessError(1, 'docker')]):
            with self.assertRaisesRegex(RuntimeError, 'Docker unavailable'):
                dev.docker()

    def test_occupied_port_has_actionable_error(self):
        with patch.object(dev.socket, 'socket') as socket:
            socket.return_value.__enter__.return_value.bind.side_effect = OSError('Address in use')
            with self.assertRaisesRegex(RuntimeError, 'Port 25567 unavailable'):
                dev.ports_free()

    def test_unknown_mod_is_rejected_before_subprocess(self):
        with patch.object(dev, 'run') as run:
            with self.assertRaisesRegex(RuntimeError, 'Unknown mod'):
                dev.build('../other')
            run.assert_not_called()

    def test_core_builds_gooddog_first(self):
        with patch.object(dev, 'require'), patch.object(dev, 'run') as run:
            dev.build('newhaven-core', test=True)
        self.assertEqual([call.kwargs['cwd'].name for call in run.call_args_list],
                         ['gooddog', 'newhaven-core', 'newhaven-core', 'newhaven-core'])
        self.assertIn('runGameTestServer', run.call_args_list[-2].args)
        self.assertIn('runGeneratorTestServer', run.call_args_list[-1].args)
        self.assertIn('-PgeneratorTests', run.call_args_list[-1].args)

    def test_shell_password_cannot_override_development_password(self):
        with patch.dict(dev.os.environ, {"RCON_PASSWORD": "shared-password"}), patch.object(dev, 'run') as run:
            dev.compose('ps')
        self.assertNotIn('RCON_PASSWORD', run.call_args.kwargs['env'])
