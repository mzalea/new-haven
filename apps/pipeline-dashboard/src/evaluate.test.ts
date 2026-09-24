import { test } from "node:test";
import assert from "node:assert/strict";
import type { CheckRun, DesiredRef, Marker, RunRecord, Runner } from "./types.ts";
import {
  classifyFreshness,
  evaluateClientStatus,
  evaluatePipelineStage,
  evaluateRunnerHealth,
  evaluateServerStatus,
  failingCheckCandidates,
  freshnessThresholds,
  healthzPayload,
  parseMcStatus,
  parseRunId,
  parseSparkTps,
  selectChecks,
  summarizeRuntime,
} from "./evaluate.ts";

const desired = (sha: string, version: string): DesiredRef => ({ sha, version, title: null, committedAt: null });
const runner = (name: string, labels: string[], status = "online", busy = false): Runner => ({
  name, labels, status, busy, os: "linux",
});

// ---- runner health ---------------------------------------------------------
test("runner health reports available matching runners", () => {
  const health = evaluateRunnerHealth([runner("a", ["self-hosted", "nh-beta"])], ["self-hosted", "nh-beta"]);
  assert.equal(health.status, "OK");
  assert.equal(health.reason, "1 of 1 eligible runners available");
});

test("runner health fails without a matching runner", () => {
  const health = evaluateRunnerHealth([runner("a", ["self-hosted", "nh-build"])], ["self-hosted", "nh-prod"]);
  assert.equal(health.status, "FAIL");
  assert.equal(health.reason, "no runner has the required labels");
});

test("runner health treats busy runners as waiting", () => {
  const health = evaluateRunnerHealth([runner("a", ["self-hosted", "nh-beta"], "online", true)], ["self-hosted", "nh-beta"]);
  assert.equal(health.status, "WAITING");
  assert.equal(health.reason, "all eligible runners are busy");
});

// ---- server ----------------------------------------------------------------
const healthyRuntime = summarizeRuntime("beta", { Running: true, Status: "running", Health: { Status: "healthy" } }, null);

test("server is OK when the marker matches desired", () => {
  const marker: Marker = { source: { sha: "abc" }, version: "1.0" };
  assert.deepEqual(evaluateServerStatus(desired("abc", "1.0"), marker, healthyRuntime), ["OK", "runtime and deployed marker match desired state"]);
});

test("server warns for a dirty deploy", () => {
  const marker: Marker = { source: { sha: "abc", dirty: true }, version: "1.0" };
  assert.deepEqual(evaluateServerStatus(desired("abc", "1.0"), marker, healthyRuntime), ["WARN", "running a dirty deployment"]);
});

test("server is unknown without a marker", () => {
  assert.deepEqual(evaluateServerStatus(desired("abc", "1.0"), null, healthyRuntime), ["UNKNOWN", "healthy runtime, exact deployed SHA unknown"]);
});

test("server fails when the runtime is unhealthy", () => {
  const downRuntime = summarizeRuntime("beta", { Running: false, Status: "exited" }, null);
  assert.deepEqual(evaluateServerStatus(desired("abc", "1.0"), { source: { sha: "abc" }, version: "1.0" }, downRuntime), ["FAIL", "runtime unhealthy"]);
});

test("server surfaces an actionable quarantine state", () => {
  const failure: Marker = { failure: { stage: "client publish", action: "re-run the publish" } };
  const [status, reason] = evaluateServerStatus(desired("abc", "1.0"), null, healthyRuntime, failure);
  assert.equal(status, "FAIL");
  assert.equal(reason, "quarantined after handoff failure at client publish: re-run the publish");
});


// ---- deploy progress -------------------------------------------------------
// The normal stopped window writes a handoff_failure marker (it doubles as the
// baton activate needs), so without a progress marker beside it the dashboard
// called every healthy deploy FAILED.
const progressAt = (secondsAgo: number, sha = "abc", phase = "runtime-swap"): Marker => ({
  source: { sha },
  started_at: new Date(Date.now() - secondsAgo * 1000).toISOString(),
  phase,
});

test("a deploy in flight reads as deploying, not as a quarantine", () => {
  const failure: Marker = { source: { sha: "abc" }, failure: { stage: "client-activation", action: "rerun" } };
  const [status, reason] = evaluateServerStatus(
    desired("abc", "1.0"), null, healthyRuntime, failure, progressAt(30));
  assert.equal(status, "DEPLOYING");
  assert.match(reason, /deploying: runtime-swap, 30s elapsed/);
});

test("a stale progress marker stops hiding the quarantine", () => {
  const failure: Marker = { source: { sha: "abc" }, failure: { stage: "target-startup", action: "rerun" } };
  const [status] = evaluateServerStatus(
    desired("abc", "1.0"), null, healthyRuntime, failure, progressAt(99_999));
  assert.equal(status, "FAIL");
});

test("progress from a different deploy never masks a quarantine", () => {
  const failure: Marker = { source: { sha: "abc" }, failure: { stage: "target-startup", action: "rerun" } };
  const [status] = evaluateServerStatus(
    desired("abc", "1.0"), null, healthyRuntime, failure, progressAt(10, "different"));
  assert.equal(status, "FAIL");
});

test("deploying outranks an unhealthy runtime while the server is down", () => {
  const downRuntime = summarizeRuntime("beta", { Running: false, Status: "exited" }, null);
  const [status] = evaluateServerStatus(
    desired("abc", "1.0"), null, downRuntime, null, progressAt(15));
  assert.equal(status, "DEPLOYING");
});

test("deploying never outranks anything once the progress marker is gone", () => {
  const downRuntime = summarizeRuntime("beta", { Running: false, Status: "exited" }, null);
  const [status] = evaluateServerStatus(desired("abc", "1.0"), null, downRuntime, null, null);
  assert.equal(status, "FAIL");
});

// ---- client ----------------------------------------------------------------
test("client is OK when published matches desired", () => {
  const marker: Marker = { source: { sha: "abc" }, version: "1.0" };
  assert.deepEqual(evaluateClientStatus(desired("abc", "1.0"), marker, true), ["OK", "published pack matches desired state"]);
});

test("client is unknown without a marker", () => {
  assert.deepEqual(evaluateClientStatus(desired("abc", "1.0"), null, true), ["UNKNOWN", "pack reachable, exact published SHA unknown"]);
});

test("missing marker is an expected unknown", () => {
  assert.deepEqual(evaluateClientStatus(desired("abc", "1.0"), null, true, true), ["UNKNOWN", "pack reachable, publication marker not written yet"]);
});

test("client warns when the marker hash does not match the pack", () => {
  const marker: Marker = { source: { sha: "abc" }, version: "1.0", pack_toml_sha256: "expected" };
  assert.deepEqual(evaluateClientStatus(desired("abc", "1.0"), marker, true, false, "actual"), ["WARN", "publication marker does not match the reachable pack"]);
});

// ---- pipeline stage --------------------------------------------------------
test("stage waits when the desired run has not started", () => {
  const runs: RunRecord[] = [{ workflowName: "CI", headBranch: "main", headSha: "old", status: "completed", conclusion: "success", url: "u" }];
  const stage = evaluatePipelineStage("CI", "CI", runs, "main", "new");
  assert.equal(stage.status, "WAITING");
  assert.equal(stage.reason, "waiting for run for desired SHA");
});

test("stage matches a publish workflow by run title", () => {
  const runs: RunRecord[] = [
    { workflowName: "Deploy Prod", displayTitle: "Publish Prod Client", event: "workflow_dispatch", headSha: "zzz", status: "completed", conclusion: "success", url: "https://x/runs/9" },
  ];
  const stage = evaluatePipelineStage("Publish Prod Client", "Deploy Prod", runs, "release/prod", "abc", "Publish Prod Client");
  assert.equal(stage.status, "OK");
  assert.equal(stage.name, "Publish Prod Client");
});

test("stage marks in-progress runs active but queued runs waiting", () => {
  const inProgress: RunRecord[] = [{ workflowName: "Deploy Beta", headBranch: "main", headSha: "abc", status: "in_progress", url: "u" }];
  assert.equal(evaluatePipelineStage("Beta Handoff: Server", "Deploy Beta", inProgress, "main", "abc").active, true);
  const queued: RunRecord[] = [{ workflowName: "Deploy Beta", headBranch: "main", headSha: "abc", status: "queued", url: "u" }];
  const stage = evaluatePipelineStage("Beta Handoff: Server", "Deploy Beta", queued, "main", "abc");
  assert.equal(stage.status, "WAITING");
  assert.equal(stage.active, false);
});

// ---- parsers + freshness ---------------------------------------------------
test("parseMcStatus reads online and max", () => {
  assert.deepEqual(parseMcStatus("localhost:25565 : version=1.21.1 online=3 max=20 motd='New Haven'"), [3, 20, null]);
  const [online, , error] = parseMcStatus("server offline");
  assert.equal(online, null);
  assert.notEqual(error, null);
});

test("parseRunId extracts a numeric run id", () => {
  assert.equal(parseRunId("https://github.com/mzalea/new-haven/actions/runs/98765"), "98765");
  assert.equal(parseRunId("https://example.test/not-a-run"), null);
  assert.equal(parseRunId(null), null);
});

test("selectChecks dedups by branch, excludes delivery, in-progress first", () => {
  const runs: RunRecord[] = [
    { workflowName: "CI", headBranch: "main", headSha: "m", status: "completed", conclusion: "success", event: "push", url: "https://x/runs/1", updatedAt: "2026-08-24T02:00:00Z" },
    { workflowName: "CI", headBranch: "feat-a", headSha: "a2", status: "completed", conclusion: "success", event: "pull_request", url: "https://x/runs/5", updatedAt: "2026-08-24T03:00:00Z" },
    { workflowName: "CI", headBranch: "feat-a", headSha: "a1", status: "completed", conclusion: "failure", event: "pull_request", url: "https://x/runs/2", updatedAt: "2026-08-24T01:00:00Z" },
    { workflowName: "CI", headBranch: "feat-b", headSha: "b", status: "in_progress", event: "pull_request", url: "https://x/runs/3", updatedAt: "2026-08-24T00:30:00Z" },
  ];
  const checks = selectChecks(runs, new Set(["main", "release/prod"]));
  assert.equal(checks.length, 2); // main excluded; feat-a collapsed to one
  assert.equal(checks[0]!.branch, "feat-b"); // in_progress ranks first despite being oldest
  assert.equal(checks[0]!.runId, "3");
  assert.equal(checks[1]!.branch, "feat-a");
  assert.equal(checks[1]!.runId, "5"); // the latest feat-a run (passed), not the older failed one
});

test("freshness thresholds respect floors and bands", () => {
  assert.deepEqual(freshnessThresholds(3), [30, 180]);
  assert.deepEqual(freshnessThresholds(30), [240, 750]);
  assert.equal(classifyFreshness(5, 3), "live");
  assert.equal(classifyFreshness(60, 3), "stale");
  assert.equal(classifyFreshness(300, 3), "dead");
});

test("healthz is 200 while live and 503 once stale", () => {
  const [livePayload, liveStatus] = healthzPayload(5, 3, "t");
  assert.equal(liveStatus, 200);
  assert.equal(livePayload.ok, true);
  const [, staleStatus] = healthzPayload(60, 3, "t");
  assert.equal(staleStatus, 503);
});

test("failingCheckCandidates flags only completed, non-passing checks as WARN", () => {
  const mk = (branch: string, status: string, conclusion: string | null): CheckRun => ({
    runId: null, workflow: "CI", branch, headSha: null, status, conclusion,
    event: "pull_request", updatedAt: null, url: null,
  });
  const checks: CheckRun[] = [
    mk("feat/a", "completed", "failure"),
    mk("feat/b", "completed", "success"),   // passing -> ignored
    mk("feat/c", "in_progress", null),       // running -> ignored
    mk("feat/d", "completed", "cancelled"),  // cancelled -> ignored
    mk("feat/e", "completed", "timed_out"),  // non-passing -> flagged
  ];
  assert.deepEqual(failingCheckCandidates(checks), [
    ["WARN", "feat/a: CI failure"],
    ["WARN", "feat/e: CI timed_out"],
  ]);
});

// ---- spark ------------------------------------------------------------------
// Clean payload form (what tests feed); the leading `*` on a not-yet-full window
// must be dropped and the tick percentiles split on ';' into two windows.
const SPARK_TPS = `TPS from last 5s, 10s, 1m, 5m, 15m:
 19.97, 19.99, 20.0, 20.0, *20.0

Tick durations (min/med/95%ile/max ms) from last 10s, 1m:
 0.1/1.2/49.9/50.1;  0.1/1.1/1.6/50.1

CPU usage from last 10s, 1m, 15m:
 32%, 40%, 38%  (system)
 30%, 40%, 37%  (process)`;

test("parseSparkTps reads TPS windows, tick percentiles, and CPU", () => {
  const m = parseSparkTps(SPARK_TPS);
  assert.equal(m.error, null);
  assert.deepEqual(m.tps, { s5: 19.97, s10: 19.99, m1: 20, m5: 20, m15: 20 });
  assert.deepEqual(m.tick10s, { min: 0.1, med: 1.2, p95: 49.9, max: 50.1 });
  assert.deepEqual(m.tick1m, { min: 0.1, med: 1.1, p95: 1.6, max: 50.1 });
  assert.deepEqual(m.cpuSystem, { s10: 32, m1: 40, m15: 38 });
  assert.deepEqual(m.cpuProcess, { s10: 30, m1: 40, m15: 37 });
});

test("parseSparkTps strips the real server log envelope (timestamp/thread/[zap])", () => {
  const logged = SPARK_TPS.split("\n")
    .map((l) => (l.trim() ? `[16:35:28] [spark-worker-pool-1-thread-2/INFO] [minecraft/MinecraftServer]: [⚡] ${l}` : ""))
    .join("\n");
  const m = parseSparkTps(logged);
  assert.equal(m.error, null);
  assert.deepEqual(m.tps, { s5: 19.97, s10: 19.99, m1: 20, m5: 20, m15: 20 });
  assert.equal(m.cpuProcess.m1, 40);
});

test("parseSparkTps returns an error when nothing parses", () => {
  const m = parseSparkTps("server offline\nno spark here");
  assert.notEqual(m.error, null);
  assert.equal(m.tps.m1, null);
});
