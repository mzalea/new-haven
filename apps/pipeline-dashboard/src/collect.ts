// Snapshot assembly: walk the spec through the provider, run the pure evaluators,
// and emit one Snapshot. Overall status is the highest-severity candidate, with
// ties broken by candidate order (servers, clients, stages, runners, blocks) so
// the reported reason is stable.
import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { join } from "node:path";
import type {
  BlockEntry,
  ClientSnapshot,
  DesiredRef,
  DockerState,
  Lane,
  Marker,
  PipelineStage,
  Promotion,
  PullRequest,
  RemoteRead,
  RunRecord,
  Runner,
  RuntimeSummary,
  ServerSnapshot,
  Snapshot,
  Spec,
  StageHealth,
  Status,
} from "./types.ts";
import type { Provider } from "./github.ts";
import { GitHubActionsProvider } from "./github.ts";
import { loadPipelineBlocks } from "./blocks.ts";
import { PIPELINE_SPEC, controlBearingSteps, deriveControls } from "./spec.ts";
import {
  evaluateClientStatus,
  evaluatePipelineStage,
  evaluateRunnerHealth,
  evaluateServerStatus,
  failingCheckCandidates,
  nowUtc,
  parseMarker,
  parseRunId,
  performanceError,
  selectChecks,
  severityRank,
  summarizeRuntime,
} from "./evaluate.ts";

function readLocalMarker(path: string): Marker | null {
  if (!existsSync(path)) return null;
  return parseMarker(readFileSync(path, "utf-8"));
}

function packVersionOf(packBody: string): string | null {
  for (const line of packBody.split("\n")) {
    const stripped = line.trim();
    if (stripped.startsWith("version") && stripped.includes('"')) {
      const parts = stripped.split('"');
      if (parts[1] !== undefined) return parts[1];
    }
  }
  return null;
}

export async function collectDesiredAndPipeline(
  spec: Spec,
  provider: Provider,
): Promise<[Record<string, DesiredRef>, RunRecord[], string[]]> {
  const errors: string[] = [];
  const desired: Record<string, DesiredRef> = {};
  for (const lane of spec.lanes) {
    desired[lane.desiredKey] = { sha: null, version: null, title: null, committedAt: null };
  }
  let runs: RunRecord[] = [];
  try {
    for (const lane of spec.lanes) {
      const entry = desired[lane.desiredKey]!;
      entry.sha = await provider.refSha(lane.desired.ref);
      entry.version = await provider.packVersion(lane.desired.ref);
      const meta = await provider.commitMeta(entry.sha);
      entry.title = meta.title;
      entry.committedAt = meta.date;
      entry.treeSha = meta.treeSha ?? null;
    }
    runs = await provider.listRuns(40);
  } catch (err) {
    errors.push(`${provider.label}: ${err instanceof Error ? err.message : String(err)}`);
  }
  return [desired, runs, errors];
}

// Source equality, not commit ancestry, determines whether anything is pending.
// Squash promotion changes commit IDs without changing the deployed files.
export async function collectPromotion(
  upstream: DesiredRef,
  downstream: DesiredRef,
  provider: Pick<Provider, "compare">,
): Promise<Promotion> {
  const unknown: Promotion = { behindBy: null, inSync: null, error: null };
  if (!upstream.sha || !downstream.sha) return unknown;
  if (upstream.sha === downstream.sha || (upstream.treeSha && upstream.treeSha === downstream.treeSha)) {
    return { behindBy: 0, inSync: true, status: "identical", error: null, staged: [] };
  }
  try {
    const comparison = await provider.compare(downstream.sha, upstream.sha);
    const promotion: Promotion = {
      behindBy: comparison.aheadBy ?? null,
      inSync: false,
      error: null,
      // Divergent history can list already-shipped commits; don't call them pending.
      staged: comparison.status === "ahead" ? comparison.commits ?? [] : [],
    };
    if (comparison.status !== undefined) promotion.status = comparison.status;
    return promotion;
  } catch (err) {
    return { ...unknown, error: err instanceof Error ? err.message : String(err) };
  }
}

export async function collectRunnerHealth(
  spec: Spec,
  provider: Provider,
): Promise<[{ items: Runner[]; stages: Record<string, StageHealth> }, string[]]> {
  const errors: string[] = [];
  let runners: Runner[] = [];
  try {
    runners = await provider.listRunners();
  } catch (err) {
    errors.push(`runners: ${err instanceof Error ? err.message : String(err)}`);
  }
  const stages: Record<string, StageHealth> = {};
  for (const [control, cfg] of Object.entries(deriveControls(spec))) {
    stages[control] = evaluateRunnerHealth(runners, cfg.requiredLabels);
  }
  return [{ items: runners, stages }, errors];
}

export function collectServer(
  name: string,
  desired: DesiredRef,
  marker: Marker | null,
  failure: Marker | null,
  state: DockerState | null,
  error: string | null,
  progress: Marker | null = null,
): ServerSnapshot {
  const runtime: RuntimeSummary = summarizeRuntime(name, state, error);
  const [status, reason] = evaluateServerStatus(desired, marker, runtime, failure, progress);
  return {
    status,
    reason,
    active: false,
    desired,
    deployed: {
      sha: marker?.source?.sha ?? null,
      version: marker?.version ?? null,
      durationSeconds: typeof marker?.duration_seconds === "number" ? marker.duration_seconds : null,
      dirty: marker?.source?.dirty ?? null,
    },
    runtime,
    handoffFailure: failure,
    progress,
    observedAt: nowUtc(),
    players: { online: null, max: null, error: null },
  };
}

export async function collectClient(
  channel: string,
  desired: DesiredRef,
  baseUrl: string,
  fetch: Provider["fetch"],
): Promise<[ClientSnapshot, string[]]> {
  const errors: string[] = [];
  const markerUrl = `${baseUrl}/status.json`;
  const packUrl = `${baseUrl}/pack.toml`;
  const [markerOk, markerBody, markerError] = await fetch(markerUrl);
  const [packOk, packBody, packError] = await fetch(packUrl);
  const marker = markerOk ? parseMarker(markerBody) : null;
  const markerMissing = Boolean(markerError && markerError.includes("404"));
  const packHash = packBody != null ? createHash("sha256").update(packBody, "utf-8").digest("hex") : null;
  const packVersion = packBody ? packVersionOf(packBody) : null;
  const [status, reason] = evaluateClientStatus(desired, marker, packOk, markerMissing, packHash);
  if (markerError && !markerMissing) errors.push(`${channel} marker: ${markerError}`);
  if (packError) errors.push(`${channel} pack: ${packError}`);
  return [
    {
      status,
      reason,
      active: false,
      desired,
      published: {
        sha: marker?.source?.sha ?? null,
        version: packVersion ?? marker?.version ?? null,
        packTomlSha256: marker?.pack_toml_sha256 ?? null,
      },
      packUrl: { url: packUrl, ok: packOk, error: packError },
      markerUrl: {
        url: markerUrl,
        ok: markerOk,
        error: markerError,
        summary: markerMissing ? "not published yet" : null,
      },
    },
    errors,
  ];
}

async function collectLaneRuntime(
  repoRoot: string,
  lane: Lane,
  provider: Provider,
): Promise<RemoteRead> {
  const runtime = lane.runtime;
  if (runtime.kind === "local") {
    const marker = readLocalMarker(join(repoRoot, runtime.markerPath));
    const failure = readLocalMarker(join(repoRoot, runtime.failurePath));
    const progress = readLocalMarker(join(repoRoot, runtime.progressPath));
    const [state, error] = await provider.runtimeLocal(runtime.container);
    return { marker, failure, progress, state, error };
  }
  return provider.runtimeRemote(runtime.markerPath, runtime.failurePath, runtime.progressPath,
                                runtime.container, runtime.sshHost ?? "");
}

export async function collectSnapshot(
  repoRoot: string,
  provider?: Provider,
  spec: Spec = PIPELINE_SPEC,
): Promise<Snapshot> {
  const activeProvider = provider ?? new GitHubActionsProvider();
  const controls = deriveControls(spec);
  const [desired, runs, errors] = await collectDesiredAndPipeline(spec, activeProvider);

  const stages: PipelineStage[] = [];
  for (const lane of spec.lanes) {
    const desiredSha = desired[lane.desiredKey]!.sha;
    for (const step of controlBearingSteps(lane)) {
      stages.push(evaluatePipelineStage(step.display!, step.workflow!, runs, lane.desired.branch, desiredSha));
    }
  }
  for (const stage of stages) stage.runId = parseRunId(stage.url);

  const deliveryBranches = new Set(spec.lanes.map((lane) => lane.desired.branch));
  let pulls: PullRequest[] = [];
  try {
    pulls = await activeProvider.listOpenPrs();
  } catch (err) {
    errors.push(`pulls: ${err instanceof Error ? err.message : String(err)}`);
  }
  // Only surface checks for branches that still have an open PR. A merged/closed
  // branch's last (often failing) run lingers in the recent-runs window otherwise,
  // leaving a stale check "stuck" on the board.
  const openBranches = new Set(pulls.map((pr) => pr.headRef));
  const checks = selectChecks(runs, deliveryBranches).filter((check) => openBranches.has(check.branch));

  const servers: Record<string, ServerSnapshot> = {};
  const clients: Record<string, ClientSnapshot> = {};
  for (const lane of spec.lanes) {
    const desiredLane = desired[lane.desiredKey]!;
    const { marker, failure, progress, state, error } =
      await collectLaneRuntime(repoRoot, lane, activeProvider);
    const server = collectServer(lane.id, desiredLane, marker, failure, state, error, progress);
    try {
      const [online, max, playerError] = await activeProvider.playerCount(lane.runtime);
      server.players = { online, max, error: playerError };
    } catch (err) {
      server.players = { online: null, max: null, error: err instanceof Error ? err.message : String(err) };
    }
    try {
      server.performance = await activeProvider.serverMetrics(lane.runtime);
    } catch (err) {
      server.performance = performanceError(err instanceof Error ? err.message : String(err));
    }
    servers[lane.id] = server;
    if (error) errors.push(`${lane.id}: ${error}`);
    const [client, clientErrors] = await collectClient(lane.id, desiredLane, lane.client.baseUrl, activeProvider.fetch);
    clients[lane.id] = client;
    errors.push(...clientErrors);
  }

  // Metadata already contains tree identities, so squash equality needs no extra
  // API calls. Runtime/deploy health is still evaluated separately above.
  let promotion: Promotion = { behindBy: null, inSync: null, error: null };
  const [upstream, downstream] = spec.lanes;
  if (upstream && downstream) {
    promotion = await collectPromotion(desired[upstream.desiredKey]!, desired[downstream.desiredKey]!, activeProvider);
  }

  const [runnerHealth, runnerErrors] = await collectRunnerHealth(spec, activeProvider);
  errors.push(...runnerErrors);
  let blocks: Record<string, BlockEntry> = {};
  try {
    blocks = loadPipelineBlocks();
  } catch (err) {
    errors.push(`controls: ${err instanceof Error ? err.message : String(err)}`);
  }
  const candidates: [Status, string][] = [];
  for (const lane of spec.lanes) candidates.push([servers[lane.id]!.status, `${lane.id}: ${servers[lane.id]!.reason}`]);
  for (const lane of spec.lanes) candidates.push([clients[lane.id]!.status, `${lane.id} client: ${clients[lane.id]!.reason}`]);
  for (const stage of stages) candidates.push([stage.status, `${stage.name}: ${stage.reason}`]);
  for (const [control, health] of Object.entries(runnerHealth.stages)) {
    candidates.push([health.status, `${controls[control]!.label} runner: ${health.reason}`]);
  }
  for (const [control, entry] of Object.entries(blocks)) {
    if (control in controls && entry.blocked) {
      candidates.push(["BLOCKED", `${controls[control]!.label}: ${entry.reason || "manually blocked"}`]);
    }
  }
  // A failing PR check is attention-worthy so the banner can't claim "all clear".
  candidates.push(...failingCheckCandidates(checks));

  let overallStatus: Status = "OK";
  let overallReason = "all clear";
  for (const [status, reason] of candidates) {
    if (severityRank(status) > severityRank(overallStatus)) {
      overallStatus = status;
      overallReason = reason;
    }
  }

  return {
    schemaVersion: 1,
    generatedAt: nowUtc(),
    overall: { status: overallStatus, reason: overallReason, active: stages.some((s) => s.active) },
    desired,
    promotion,
    pipeline: { stages },
    checks,
    pulls,
    runners: runnerHealth,
    controls: { blocks },
    servers,
    clients,
    errors,
  };
}
