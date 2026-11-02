"""Exact official Mise/Adoptium mapping; fixtures reproduce actual java -version."""
import importlib.util
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('java_identity_guard', ROOT/'scripts/pr-agent/verify_tools.py')
guard = importlib.util.module_from_spec(spec)
spec.loader.exec_module(guard)

# Captured from the built image and local mise-pinned runtime; independently
# corroborated by the official Adoptium asset metadata, not synthetic pin text.
JAVA = '''openjdk version "21.0.12.1" 2026-08-18 LTS
OpenJDK Runtime Environment Temurin-21.0.12.1+1 (build 21.0.12.1+1-LTS)
OpenJDK 64-Bit Server VM Temurin-21.0.12.1+1 (build 21.0.12.1+1-LTS, mixed mode, sharing)
'''
TOOLS = {'java':'temurin-21.0.12+101.0.LTS', 'node':'22.23.3', 'python':'3.12.15'}


class JavaRuntimeIdentityTests(unittest.TestCase):
    def verify(self, java=JAVA, tools=None, node='v22.23.3', python='Python 3.12.15'):
        guard.verify(TOOLS if tools is None else tools, java, node, python)

    def test_exact_real_output_accepts_verified_normalized_mise_pin(self):
        self.verify()
        self.verify(JAVA.replace('\n', '\r\n'))
        self.assertEqual(TOOLS['java'], 'temurin-21.0.12+101.0.LTS')

    def test_adjacent_build_patch_and_security_versions_fail(self):
        for wrong in [JAVA.replace('+1', '+2'), JAVA.replace('+1', '+10'),
                      JAVA.replace('21.0.12.1', '21.0.12.2'), JAVA.replace('21.0.12.1', '21.0.12'),
                      JAVA.replace('21.0.12.1', '21.0.13.1'), JAVA.replace('+1', '+101')]:
            with self.subTest(java=wrong), self.assertRaises(ValueError): self.verify(wrong)

    def test_vendor_vm_build_date_and_lts_must_all_match(self):
        for wrong in [JAVA.replace('Temurin', 'Corretto'), JAVA.replace('Temurin', 'FakeTemurin'),
                      JAVA.replace('Server VM Temurin', 'Server VM OpenJ9'), JAVA.replace('-LTS','-ea'),
                      JAVA.replace('2026-08-18','2026-08-19'), JAVA.replace(' LTS\n','\n'),
                      JAVA.replace('21.0.12.1+1-LTS,','21.0.12.1+2-LTS,')]:
            with self.subTest(java=wrong), self.assertRaises(ValueError): self.verify(wrong)

    def test_truncated_extra_or_forged_substring_output_fails(self):
        wrong = ['', '\n'.join(JAVA.splitlines()[:2]), JAVA+'extra diagnostic\n',
                 'openjdk 21.0.12+101 Temurin', 'untrusted '+JAVA,
                 JAVA.replace('Temurin-', 'Temurin-21.0.12+101 ')]
        for value in wrong:
            with self.subTest(java=value), self.assertRaises(ValueError): self.verify(value)

    def test_changed_or_unreviewed_pins_fail_even_if_runtime_is_unchanged(self):
        for pin in ['temurin-21.0.12+8.0.LTS','temurin-21.0.12+102.0.LTS',
                    'temurin-21.0.12.1+1','corretto-21.0.12+101.0.LTS','temurin-21']:
            with self.subTest(pin=pin), self.assertRaises(ValueError):self.verify(tools=dict(TOOLS,java=pin))

    def test_other_exact_tool_guards_remain_required(self):
        for node,python in [('v22.23.4','Python 3.12.15'), ('v22.23.3','Python 3.12.16')]:
            with self.subTest(node=node,python=python), self.assertRaises(ValueError):self.verify(node=node,python=python)


if __name__ == '__main__':
    unittest.main()
