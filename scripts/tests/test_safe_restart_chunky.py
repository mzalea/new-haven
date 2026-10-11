"""Chunky pause, queued save-all and IO settle around the save-safe stop (#368, #372).

Sources scripts/deploy/lib-safe-restart.sh with the container-touching hooks
stubbed: the console records every command and answers like Chunky does, the
log seam returns what the pipe console would have printed, and a fake PSI file
stands in for /proc/pressure/io. `sleep` is stubbed to advance the fake PSI
file one reading at a time, so the IO wait runs instantly.
"""

from __future__ import annotations

import os
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LIB = ROOT / "scripts" / "deploy" / "lib-safe-restart.sh"

STUBS = r"""
set -euo pipefail
source "$LIB"
nh_is_running() { return 0; }
nh_log_cursor() { echo CURSOR; }
nh_container_log_since() { printf '%s\n' "${STUB_LOG:-}"; }
nh_console() {
  printf 'console %s\n' "$1" >> "$EVENTS"
  case "$1" in
    "chunky pause") printf '%s\n' "${STUB_PAUSE_REPLY:-}" ;;
    "chunky continue") [ "${STUB_CONTINUE_OK:-1}" = 1 ] ;;
    "save-all") [ "${STUB_SAVE_OK:-1}" = 1 ] ;;
    "save-all flush") [ "${STUB_FLUSH_OK:-1}" = 1 ] ;;
    *) return 0 ;;
  esac
}
# Each IO poll sleep moves the fake PSI file to its next reading, if any are left.
sleep() {
  printf 'sleep %s\n' "$1" >> "$EVENTS"
  if [ "$1" = "$NH_IO_SETTLE_POLL" ] && [ -s "$PSI_SEQ" ]; then
    head -n 1 "$PSI_SEQ" > "$NH_PSI_IO"
    sed -i 1d "$PSI_SEQ"
  fi
}
"""


def psi(avg10: float) -> str:
    return (
        f"some avg10={avg10:.2f} avg60=19.00 avg300=12.00 total=123456\n"
        "full avg10=0.00 avg60=0.00 avg300=0.00 total=0\n"
    )


class ChunkyRestartTests(unittest.TestCase):
    def setUp(self) -> None:
        self._tmp = tempfile.TemporaryDirectory()
        self.temp = Path(self._tmp.name)
        self.events = self.temp / "events"
        self.marker = self.temp / "data" / ".newhaven-chunky-resume"
        self.marker.parent.mkdir()
        self.psi_file = self.temp / "pressure-io"
        self.psi_seq = self.temp / "psi-seq"
        self.psi_seq.write_text("", encoding="utf-8")

    def tearDown(self) -> None:
        self._tmp.cleanup()

    def run_lib(self, body: str, **env: str) -> subprocess.CompletedProcess[str]:
        full_env = {
            **os.environ,
            "LIB": str(LIB),
            "EVENTS": str(self.events),
            "PSI_SEQ": str(self.psi_seq),
            "NH_PSI_IO": str(self.psi_file),
            "NH_CHUNKY_RESUME_MARKER": str(self.marker),
            "NH_CONTAINER": "test",
            "NH_COUNTDOWN": "1",
            "NH_CHUNKY_CONFIRM_TIMEOUT": "0",
            "NH_IO_SETTLE_POLL": "5",
            **env,
        }
        return subprocess.run(
            ["bash", "-c", STUBS + body], env=full_env, capture_output=True, text=True, check=False
        )

    def event_lines(self) -> list[str]:
        if not self.events.exists():
            return []
        return self.events.read_text(encoding="utf-8").splitlines()

    def set_psi(self, *readings: float) -> None:
        self.psi_file.write_text(psi(readings[0]), encoding="utf-8")
        self.psi_seq.write_text("".join(psi(r).splitlines(keepends=True)[0] for r in readings[1:]), encoding="utf-8")

    def test_running_task_is_paused_saved_flushed_after_io_settles_and_continued_after_start(self) -> None:
        self.set_psi(19.0, 8.5, 1.4)
        stop = self.run_lib(
            "nh_pre_stop_save",
            STUB_PAUSE_REPLY="[Chunky] Task paused for minecraft:overworld.",
        )
        self.assertEqual(stop.returncode, 0, stop.stderr)
        events = self.event_lines()
        self.assertEqual(events[0], "console chunky pause")
        flush = events.index("console save-all flush")
        # The plain save-all queues the writes first; the first PSI reading waits one
        # poll (19.0 is the idle disk from before the save, never read), 8.5 is still
        # busy, 1.4 is settled; only then the flush.
        self.assertEqual(events[flush - 3 : flush], ["console save-all", "sleep 5", "sleep 5"])
        self.assertIn("IO pressure settled (some avg10=1.40)", stop.stdout)
        self.assertNotIn("avg10=19.00", stop.stdout)
        self.assertTrue(self.marker.exists())

        # activate is a separate process: the marker is the only state it gets.
        self.events.unlink()
        start = self.run_lib("nh_post_start_save_on")
        self.assertEqual(start.returncode, 0, start.stderr)
        self.assertEqual(self.event_lines(), ["console save-on", "console chunky continue"])
        self.assertFalse(self.marker.exists())

    def test_pipe_console_reads_pause_reply_from_server_log(self) -> None:
        self.set_psi(0.5)
        result = self.run_lib(
            "nh_pre_stop_save",
            STUB_PAUSE_REPLY="",
            STUB_LOG="[19:08:01] [Server thread/INFO] [Chunky/]: [Chunky] Task paused for minecraft:overworld.",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertTrue(self.marker.exists())
        self.assertIn("console save-all flush", self.event_lines())

    def test_idle_chunky_still_queues_save_and_waits_but_is_not_continued(self) -> None:
        # Players alone can leave a dirty set worth waiting for, so the queued save
        # and the IO wait do not depend on Chunky having run.
        self.set_psi(40.0, 1.0)
        stop = self.run_lib("nh_pre_stop_save", STUB_PAUSE_REPLY="[Chunky] No tasks to pause.")
        self.assertEqual(stop.returncode, 0, stop.stderr)
        events = self.event_lines()
        flush = events.index("console save-all flush")
        self.assertEqual(events[flush - 2 : flush], ["console save-all", "sleep 5"])
        self.assertIn("IO pressure settled (some avg10=1.00)", stop.stdout)
        self.assertFalse(self.marker.exists())

        start = self.run_lib("nh_post_start_save_on")
        self.assertNotIn("console chunky continue", self.event_lines())
        self.assertEqual(start.returncode, 0, start.stderr)

    def test_server_without_chunky_stops_normally(self) -> None:
        self.set_psi(40.0, 1.0)
        result = self.run_lib(
            "nh_pre_stop_save",
            STUB_PAUSE_REPLY="Unknown or incomplete command, see below for error",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("Chunky is not installed", result.stdout)
        self.assertFalse(self.marker.exists())
        self.assertIn("console save-off", self.event_lines())

    def test_missing_psi_file_skips_wait(self) -> None:
        result = self.run_lib(
            "nh_pre_stop_save",
            STUB_PAUSE_REPLY="[Chunky] Task paused for minecraft:overworld.",
            NH_PSI_IO=str(self.temp / "no-such-file"),
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("skipping the IO settle wait", result.stdout)
        self.assertIn("console save-all flush", self.event_lines())
        self.assertTrue(self.marker.exists())

    def test_io_wait_is_bounded_and_flush_still_runs(self) -> None:
        self.set_psi(30.0, 30.0, 30.0)
        result = self.run_lib(
            "nh_pre_stop_save",
            STUB_PAUSE_REPLY="[Chunky] Task paused for minecraft:overworld.",
            NH_IO_SETTLE_TIMEOUT="0",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("still some avg10=30.00 after 0s; saving anyway", result.stdout)
        self.assertIn("console save-all flush", self.event_lines())

    def test_no_pause_reply_still_waits_for_io(self) -> None:
        self.set_psi(9.0, 1.0)
        result = self.run_lib("nh_pre_stop_save", STUB_PAUSE_REPLY="")
        self.assertEqual(result.returncode, 0, result.stderr)
        events = self.event_lines()
        flush = events.index("console save-all flush")
        self.assertEqual(events[flush - 1], "sleep 5")
        self.assertFalse(self.marker.exists())

    def test_failed_pre_stop_continues_chunky_on_the_live_server(self) -> None:
        self.set_psi(0.5)
        result = self.run_lib(
            "nh_arm_live_preservation; nh_pre_stop_save",
            STUB_PAUSE_REPLY="[Chunky] Task paused for minecraft:overworld.",
            STUB_FLUSH_OK="0",
        )
        self.assertEqual(result.returncode, 1)
        events = self.event_lines()
        self.assertEqual(events[-2:], ["console save-on", "console chunky continue"])
        self.assertNotIn("console save-off", events)
        self.assertFalse(self.marker.exists())

    def test_failed_queued_save_aborts_before_flush_and_restores_the_live_server(self) -> None:
        self.set_psi(0.5)
        result = self.run_lib(
            "nh_arm_live_preservation; nh_pre_stop_save",
            STUB_PAUSE_REPLY="[Chunky] Task paused for minecraft:overworld.",
            STUB_SAVE_OK="0",
        )
        self.assertEqual(result.returncode, 1)
        self.assertIn("save-all failed", result.stderr)
        events = self.event_lines()
        self.assertNotIn("console save-all flush", events)
        self.assertNotIn("console save-off", events)
        self.assertEqual(events[-2:], ["console save-on", "console chunky continue"])
        self.assertFalse(self.marker.exists())

    def test_failed_continue_keeps_marker_for_next_start(self) -> None:
        self.marker.touch()
        result = self.run_lib("nh_post_start_save_on", STUB_CONTINUE_OK="0")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("chunky continue failed", result.stdout)
        self.assertTrue(self.marker.exists())


if __name__ == "__main__":
    unittest.main()
