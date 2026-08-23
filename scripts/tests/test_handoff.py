from __future__ import annotations

import json
import os
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


class ClientServerHandoffTests(unittest.TestCase):
    def test_publication_failure_never_runs_server_command(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            gate = temp / "gate.sh"
            command = temp / "server.sh"
            touched = temp / "server-touched"
            gate.write_text("#!/usr/bin/env bash\nexit 42\n", encoding="utf-8")
            command.write_text(f"#!/usr/bin/env bash\ntouch {touched}\n", encoding="utf-8")
            gate.chmod(0o755)
            command.chmod(0o755)

            result = subprocess.run(
                ["bash", str(ROOT / "scripts" / "client-server-handoff.sh"), "beta", str(command)],
                env={**os.environ, "NH_PUBLISH_GATE": str(gate), "NH_HANDOFF_LOCK_ROOT": str(temp / "locks")},
                check=False,
            )

            self.assertEqual(result.returncode, 42)
            self.assertFalse(touched.exists())

    def test_failed_armed_handoff_stops_server_and_writes_actionable_state(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            temp = Path(tempdir)
            marker = temp / "failure.json"
            stop_log = temp / "stop.log"
            harness = f"""
set -euo pipefail
source '{ROOT / 'scripts' / 'deploy' / 'lib-safe-restart.sh'}'
_compose() {{ printf '%s\\n' "$*" >> '{stop_log}'; }}
export NH_STATUS_WRITER='{ROOT / 'scripts' / 'deploy' / 'write-status-marker.py'}'
export NH_STOP_GRACE=30 NH_SERVICE=minecraft NH_CONTAINER=test
export NH_VERSION=1.2.3 NH_SOURCE_SHA={'a' * 40} NH_SOURCE_KIND=github NH_SOURCE_DIRTY=false
export NH_CLIENT_PUBLICATION_VERIFIED=1
nh_arm_quarantine '{marker}' beta
nh_handoff_phase target-startup
false
"""
            result = subprocess.run(["bash", "-c", harness], check=False)

            self.assertEqual(result.returncode, 1)
            payload = json.loads(marker.read_text(encoding="utf-8"))
            self.assertEqual(payload["kind"], "handoff_failure")
            self.assertEqual(payload["channel"], "beta")
            self.assertEqual(payload["failure"]["stage"], "target-startup")
            self.assertIn("do not restart the previous server", payload["failure"]["action"])
            self.assertIn("stop -t 30 minecraft", stop_log.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
