from __future__ import annotations

import importlib.util
import json
import sys
import tempfile
import time
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def load_module(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


dashboard = load_module("dashboard_module", ROOT / "scripts" / "dashboard.py")
marker_writer = load_module("marker_writer_module", ROOT / "scripts" / "deploy" / "write-status-marker.py")
block_checker = load_module("block_checker_module", ROOT / "scripts" / "check-pipeline-block.py")


class DashboardPageTests(unittest.TestCase):
    def test_page_prioritizes_release_lanes_and_collapses_diagnostics(self) -> None:
        self.assertIn('id="attention"', dashboard.HTML)
        self.assertIn('id="beta-lane"', dashboard.HTML)
        self.assertIn('id="prod-lane"', dashboard.HTML)
        self.assertIn('<details class="diagnostics">', dashboard.HTML)
        self.assertIn('Stop prevents future runs', dashboard.HTML)
        self.assertIn('START PROD', dashboard.HTML)
        self.assertIn('restart in progress', dashboard.HTML)
        self.assertNotIn('id="desired"', dashboard.HTML)
        self.assertNotIn('id="pipeline"', dashboard.HTML)

    def test_client_publish_keeps_marker_out_of_packwiz_index(self) -> None:
        publish_script = (ROOT / "scripts" / "publish-client-pack.sh").read_text(encoding="utf-8")
        self.assertEqual(publish_script.count("--exclude='status.json'"), 2)


class DashboardStatusTests(unittest.TestCase):
    def test_runner_health_reports_available_matching_runners(self) -> None:
        health = dashboard.evaluate_runner_health(
            [
                {"name": "one", "status": "online", "busy": False, "labels": ["self-hosted", "build"]},
                {"name": "two", "status": "online", "busy": True, "labels": ["self-hosted", "build"]},
            ],
            ["self-hosted", "build"],
        )
        self.assertEqual(health["status"], "OK")
        self.assertEqual(health["available"], ["one"])

    def test_runner_health_fails_without_matching_runner(self) -> None:
        health = dashboard.evaluate_runner_health(
            [{"name": "build", "status": "online", "busy": False, "labels": ["self-hosted", "build"]}],
            ["self-hosted", "beta"],
        )
        self.assertEqual(health["status"], "FAIL")

    def test_runner_health_treats_busy_runners_as_waiting(self) -> None:
        health = dashboard.evaluate_runner_health(
            [{"name": "build", "status": "online", "busy": True, "labels": ["self-hosted", "build"]}],
            ["self-hosted", "build"],
        )
        self.assertEqual(health["status"], "WAITING")

    def test_server_ok_when_marker_matches_desired(self) -> None:
        status, reason = dashboard.evaluate_server_status(
            {"sha": "abc", "version": "1.0.0"},
            {"version": "1.0.0", "source": {"sha": "abc", "dirty": False}},
            {"status": "OK", "summary": "running / healthy"},
        )
        self.assertEqual((status, reason), ("OK", "runtime and deployed marker match desired state"))

    def test_server_warns_for_dirty_deploy(self) -> None:
        status, reason = dashboard.evaluate_server_status(
            {"sha": "abc", "version": "1.0.0"},
            {"version": "1.0.0", "source": {"sha": "abc", "dirty": True}},
            {"status": "OK", "summary": "running / healthy"},
        )
        self.assertEqual((status, reason), ("WARN", "running a dirty deployment"))

    def test_server_unknown_without_marker(self) -> None:
        status, reason = dashboard.evaluate_server_status(
            {"sha": "abc", "version": "1.0.0"},
            None,
            {"status": "OK", "summary": "running / healthy"},
        )
        self.assertEqual((status, reason), ("UNKNOWN", "healthy runtime, exact deployed SHA unknown"))

    def test_server_fail_when_runtime_unhealthy(self) -> None:
        status, reason = dashboard.evaluate_server_status(
            {"sha": "abc", "version": "1.0.0"},
            {"version": "1.0.0", "source": {"sha": "abc", "dirty": False}},
            {"status": "FAIL", "summary": "exited / unhealthy"},
        )
        self.assertEqual((status, reason), ("FAIL", "runtime unhealthy"))

    def test_server_fails_with_actionable_quarantine_state(self) -> None:
        status, reason = dashboard.evaluate_server_status(
            {"sha": "abc", "version": "1.0.0"},
            {"version": "1.0.0", "source": {"sha": "abc", "dirty": False}},
            {"status": "FAIL", "summary": "exited"},
            {"failure": {"stage": "target-startup", "action": "repair target and rerun"}},
        )
        self.assertEqual(status, "FAIL")
        self.assertIn("target-startup", reason)
        self.assertIn("repair target and rerun", reason)

    def test_client_ok_when_published_matches_desired(self) -> None:
        status, reason = dashboard.evaluate_client_status(
            {"sha": "abc", "version": "1.0.0"},
            {"version": "1.0.0", "source": {"sha": "abc"}},
            True,
        )
        self.assertEqual((status, reason), ("OK", "published pack matches desired state"))

    def test_client_unknown_without_marker(self) -> None:
        status, reason = dashboard.evaluate_client_status(
            {"sha": "abc", "version": "1.0.0"},
            None,
            True,
        )
        self.assertEqual((status, reason), ("UNKNOWN", "pack reachable, exact published SHA unknown"))

    def test_client_missing_marker_is_expected_unknown(self) -> None:
        status, reason = dashboard.evaluate_client_status(
            {"sha": "abc", "version": "1.0.0"},
            None,
            True,
            marker_missing=True,
        )
        self.assertEqual((status, reason), ("UNKNOWN", "pack reachable, publication marker not written yet"))

    def test_client_warns_when_marker_hash_does_not_match_pack(self) -> None:
        status, reason = dashboard.evaluate_client_status(
            {"sha": "abc", "version": "1.0.0"},
            {"version": "1.0.0", "source": {"sha": "abc"}, "pack_toml_sha256": "old"},
            True,
            pack_hash="new",
        )
        self.assertEqual((status, reason), ("WARN", "publication marker does not match the reachable pack"))

    def test_pipeline_stage_waits_when_desired_run_has_not_started(self) -> None:
        stage = dashboard.evaluate_pipeline_stage(
            "Deploy Beta",
            "Deploy Beta",
            [{"workflowName": "Deploy Beta", "headBranch": "main", "headSha": "old", "url": "u", "status": "completed", "conclusion": "success"}],
            "main",
            "new",
        )
        self.assertEqual(stage["status"], "WAITING")
        self.assertEqual(stage["reason"], "waiting for run for desired SHA")

    def test_pipeline_stage_matches_publish_workflow_by_run_title(self) -> None:
        stage = dashboard.evaluate_pipeline_stage(
            "Publish Prod Client",
            "Publish Client Pack",
            [{"workflowName": "Publish Client Pack", "displayTitle": "Publish Prod Client Pack", "headBranch": "main", "headSha": "new", "url": "u", "status": "completed", "conclusion": "success"}],
            "release/prod",
            "new",
            "Publish Prod Client Pack",
        )
        self.assertEqual(stage["status"], "OK")
        self.assertEqual(stage["name"], "Publish Prod Client")

    def test_pipeline_stage_accepts_manual_channel_run_with_dispatch_ref_sha(self) -> None:
        stage = dashboard.evaluate_pipeline_stage(
            "Publish Prod Client",
            "Publish Client Pack",
            [{"workflowName": "Publish Client Pack", "displayTitle": "Publish Prod Client Pack", "event": "workflow_dispatch", "headBranch": "main", "headSha": "main-sha", "url": "u", "status": "completed", "conclusion": "success"}],
            "release/prod",
            "prod-sha",
            "Publish Prod Client Pack",
        )
        self.assertEqual(stage["status"], "OK")
        self.assertEqual(stage["reason"], "latest manual channel run succeeded")

    def test_pipeline_stage_marks_in_progress_runs_active(self) -> None:
        stage = dashboard.evaluate_pipeline_stage(
            "Deploy Beta",
            "Deploy Beta",
            [{"workflowName": "Deploy Beta", "headBranch": "main", "headSha": "new", "url": "u", "status": "in_progress", "conclusion": None}],
            "main",
            "new",
        )
        self.assertTrue(stage["active"])
        self.assertEqual(stage["status"], "WARN")

    def test_pipeline_stage_marks_queued_run_waiting_not_active(self) -> None:
        stage = dashboard.evaluate_pipeline_stage(
            "Publish Beta Client",
            "Publish Client Pack",
            [{"workflowName": "Publish Client Pack", "displayTitle": "Publish Beta Client Pack", "headBranch": "main", "headSha": "new", "url": "u", "status": "queued", "conclusion": None}],
            "main",
            "new",
            "Publish Beta Client Pack",
        )
        self.assertFalse(stage["active"])
        self.assertEqual(stage["status"], "WAITING")
        self.assertEqual(stage["reason"], "waiting for eligible runner")


class FreshnessTests(unittest.TestCase):
    def test_thresholds_respect_floors_for_fast_refresh(self) -> None:
        self.assertEqual(dashboard.freshness_thresholds(3), (30, 180))

    def test_dead_floor_clears_worst_case_collection_cycle(self) -> None:
        # DEAD must exceed one full worst-case collection cycle (~100s of
        # sequential external timeouts) or a slow-but-healthy cycle restart-loops.
        _stale, dead = dashboard.freshness_thresholds(3)
        self.assertGreater(dead, 100)

    def test_thresholds_scale_with_slow_refresh(self) -> None:
        self.assertEqual(dashboard.freshness_thresholds(10), (80, 250))

    def test_classify_freshness_bands(self) -> None:
        self.assertEqual(dashboard.classify_freshness(5, 3), "live")
        self.assertEqual(dashboard.classify_freshness(45, 3), "stale")
        self.assertEqual(dashboard.classify_freshness(200, 3), "dead")

    def test_healthz_ok_while_live(self) -> None:
        payload, status = dashboard.healthz_payload(5, 3, "2026-08-23T00:00:00Z")
        self.assertEqual(status, 200)
        self.assertTrue(payload["ok"])
        self.assertEqual(payload["freshness"], "live")
        self.assertEqual(payload["stale_after_seconds"], 30)

    def test_healthz_503_when_stale(self) -> None:
        payload, status = dashboard.healthz_payload(45, 3, "2026-08-23T00:00:00Z")
        self.assertEqual(status, 503)
        self.assertFalse(payload["ok"])
        self.assertEqual(payload["freshness"], "stale")

    def test_healthz_503_when_dead(self) -> None:
        payload, status = dashboard.healthz_payload(200, 3, "2026-08-23T00:00:00Z")
        self.assertEqual(status, 503)
        self.assertEqual(payload["freshness"], "dead")

    def test_store_reports_age_since_last_update(self) -> None:
        store = dashboard.SnapshotStore(ROOT, 3)
        store._updated_monotonic = time.monotonic() - 200
        self.assertGreaterEqual(store.seconds_since_update(), 199)
        self.assertEqual(
            dashboard.classify_freshness(store.seconds_since_update(), store.refresh_seconds),
            "dead",
        )

    def test_page_shows_freshness_controls_without_hardcoded_interval(self) -> None:
        self.assertIn('id="staleness"', dashboard.HTML)
        self.assertIn("__REFRESH_SECONDS__", dashboard.HTML)
        self.assertIn("renderFreshness", dashboard.HTML)
        self.assertNotIn("Live refresh every 3s", dashboard.HTML)


class MarkerWriterTests(unittest.TestCase):
    def test_atomic_write_json_writes_expected_payload(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            target = Path(tempdir) / "marker.json"
            marker_writer.atomic_write_json(target, {"hello": "world"})
            self.assertEqual(json.loads(target.read_text(encoding="utf-8")), {"hello": "world"})

    def test_build_payload_hashes_pack_toml_for_client_publish(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            repo = Path(tempdir) / "repo"
            (repo / "pack").mkdir(parents=True)
            (repo / "pack" / "version.toml").write_text('version = "1.2.3"\n', encoding="utf-8")
            pack_toml = repo / "pack.toml"
            pack_toml.write_text('version = "1.2.3"\n', encoding="utf-8")

            payload = marker_writer.build_payload(
                type(
                    "Args",
                    (),
                    {
                        "kind": "client_publish",
                        "channel": "beta",
                        "repo": str(repo),
                        "version": None,
                        "source_sha": "abc",
                        "source_kind": "github",
                        "source_dirty": "false",
                        "workflow_run_id": "123",
                        "workflow_url": "https://example.test/run/123",
                        "pack_toml": str(pack_toml),
                    },
                )(),
            )
            self.assertEqual(payload["version"], "1.2.3")
            self.assertEqual(payload["source"]["sha"], "abc")
            self.assertFalse(payload["source"]["dirty"])
            self.assertIsNotNone(payload["pack_toml_sha256"])

    def test_build_payload_records_handoff_failure_action(self) -> None:
        payload = marker_writer.build_payload(
            type(
                "Args",
                (),
                {
                    "kind": "handoff_failure",
                    "channel": "prod",
                    "repo": None,
                    "version": "1.2.3",
                    "source_sha": "abc",
                    "source_kind": "github",
                    "source_dirty": "false",
                    "workflow_run_id": None,
                    "workflow_url": None,
                    "pack_toml": None,
                    "failure_stage": "target-startup",
                    "failure_message": "startup failed",
                    "failure_action": "repair target and rerun",
                },
            )(),
        )
        self.assertEqual(payload["kind"], "handoff_failure")
        self.assertEqual(payload["failure"]["stage"], "target-startup")
        self.assertEqual(payload["failure"]["action"], "repair target and rerun")


class PipelineBlockTests(unittest.TestCase):
    def test_dashboard_writes_block_state_consumed_by_workflow_gate(self) -> None:
        with tempfile.TemporaryDirectory() as tempdir:
            path = Path(tempdir) / "blocks.json"
            dashboard.set_pipeline_block("deploy-prod", True, "hold for review", path)
            self.assertEqual(block_checker.load_block("deploy-prod", path)["reason"], "hold for review")
            dashboard.set_pipeline_block("deploy-prod", False, "", path)
            self.assertFalse(block_checker.load_block("deploy-prod", path)["blocked"])


if __name__ == "__main__":
    unittest.main()
