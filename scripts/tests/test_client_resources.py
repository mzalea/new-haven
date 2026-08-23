import subprocess
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


class ClientResourceTests(unittest.TestCase):
    def test_pack_owned_resource_overrides(self):
        result = subprocess.run(
            ["python3", "scripts/ci/validate-client-resources.py"],
            cwd=ROOT,
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(result.returncode, 0, result.stderr)


if __name__ == "__main__":
    unittest.main()
