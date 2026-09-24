// Shared types. Two on-disk JSON contracts are external and must not drift: the
// pipeline-block file (read by scripts/check-pipeline-block.py) and the
// deploy/publish marker files (written by scripts/deploy/write-status-marker.py).

export type Status = "OK" | "WAITING" | "DEPLOYING" | "WARN" | "BLOCKED" | "FAIL" | "UNKNOWN";
export type Role = "check" | "server" | "client";
export type StepKind = "source" | "stage" | "server" | "client" | "players";

// ---- command / fetch seams (injectable for tests) -------------------------
export interface CommandResult {
  ok: boolean;
  stdout: string;
  stderr: string;
  error: string | null;
}
export type RunFn = (args: string[], timeoutMs?: number) => Promise<CommandResult>;
export type FetchResult = readonly [ok: boolean, body: string | null, error: string | null];
export type FetchFn = (url: string, timeoutMs?: number) => Promise<FetchResult>;

// ---- pipeline spec ---------------------------------------------------------
export interface RuntimeSpec {
  kind: "local" | "remote";
  container: string;
  markerPath: string;
  failurePath: string;
  progressPath: string;
  sshHost?: string;
}
export interface Step {
  kind: StepKind;
  title: string;
  display?: string;
  control?: string;
  controlLabel?: string;
  role?: Role;
  requiredLabels?: string[];
  workflow?: string;
}
export interface Lane {
  id: string;
  title: string;
  refName: string;
  desiredKey: string;
  desired: { ref: string; branch: string };
  runtime: RuntimeSpec;
  client: { baseUrl: string };
  steps: Step[];
}
export interface Spec {
  repo: string;
  packHost: string;
  lanes: Lane[];
  promotion: { label: string };
  triggerDenylist: string[];
}
export interface ControlConfig {
  label: string;
  requiredLabels: string[];
}
// Trimmed spec served to the page: no infra (ssh hosts, containers, paths, workflows).
export interface ClientStep {
  kind: StepKind;
  title: string;
  display?: string;
  control?: string;
  role?: Role;
}
export interface ClientLane {
  id: string;
  title: string;
  refName: string;
  desiredKey: string;
  ref: string;
  steps: ClientStep[];
}
export interface ClientSpec {
  lanes: ClientLane[];
  promotion: { label: string };
  triggerDenylist: string[];
}

// ---- external marker file shape (read-only) --------------------------------
export interface Marker {
  schema_version?: number;
  source?: { sha?: string; kind?: string; dirty?: boolean };
  version?: string;
  pack_toml_sha256?: string;
  workflow?: { run_id?: number | string; url?: string };
  failure?: { stage?: string; message?: string; action?: string };
  // server_deploy: folded in from the handoff's own progress trail
  duration_seconds?: number;
  // handoff_progress only
  started_at?: string;
  phase?: string;
  phase_at?: string;
  phases?: { name: string; at: string }[];
}

// ---- provider outputs ------------------------------------------------------
export interface RunRecord {
  workflowName?: string;
  displayTitle?: string;
  headBranch?: string;
  headSha?: string;
  event?: string;
  status?: string;
  conclusion?: string;
  createdAt?: string;
  updatedAt?: string;
  url?: string;
}
export interface Runner {
  name: string | null;
  os?: string | null;
  status: string | null;
  busy: boolean;
  labels: string[];
}
export interface DockerState {
  Running?: boolean;
  Status?: string;
  StartedAt?: string;
  Health?: { Status?: string };
}
export interface CommitMeta {
  title: string;
  date: string | null;
  treeSha?: string | null;
}
export interface Comparison {
  status?: string;
  aheadBy?: number | null;
  behindBy?: number | null;
  commits?: StagedCommit[];
}
// A commit staged on the upstream lane (main) but not yet promoted downstream
// (release/prod) — the manifest of what a promote would ship. Newest first.
export interface StagedCommit {
  sha: string;
  pr: number | null;
  title: string;
}
export interface RunHandle {
  runId: string | null;
  url: string | null;
}
export interface RemoteRead {
  marker: Marker | null;
  failure: Marker | null;
  progress: Marker | null;
  state: DockerState | null;
  error: string | null;
}

// ---- snapshot (internal /api/status shape) ---------------------------------
export interface DesiredRef {
  sha: string | null;
  version: string | null;
  title: string | null;
  committedAt: string | null;
  treeSha?: string | null;
}
export interface StageHealth {
  status: Status;
  reason: string;
  requiredLabels: string[];
  eligible: (string | null)[];
  online: (string | null)[];
  available: (string | null)[];
  active: boolean;
}
export interface RunnerHealth {
  items: Runner[];
  stages: Record<string, StageHealth>;
}
export interface RuntimeSummary {
  status: Status;
  summary: string;
  startedAt: string | null;
  health: string | null;
}
export interface PipelineStage {
  name: string;
  status: Status;
  reason: string;
  url: string | null;
  headSha: string | null;
  branch: string;
  commitTitle: string | null;
  updatedAt: string | null;
  active: boolean;
  runId: string | null;
}
export interface PlayerCount {
  online: number | null;
  max: number | null;
  error: string | null;
}
// Spark's rolling windows, scraped from `spark tps`. Each field is null when
// spark hasn't reported it yet (fresh boot, insufficient data, or unreachable).
// These carry native history (5s..15m) so the panel is meaningful without storage.
export interface SparkWindow {
  s5: number | null;
  s10: number | null;
  m1: number | null;
  m5: number | null;
  m15: number | null;
}
export interface SparkTick {
  // ms/tick percentiles over one window
  min: number | null;
  med: number | null;
  p95: number | null;
  max: number | null;
}
export interface SparkCpu {
  s10: number | null;
  m1: number | null;
  m15: number | null;
}
export interface SparkMetrics {
  tps: SparkWindow;
  tick10s: SparkTick;
  tick1m: SparkTick;
  cpuSystem: SparkCpu;
  cpuProcess: SparkCpu;
  sampledAt: string | null; // when the store last got a spark reply
  error: string | null; // set when the scrape failed; other fields null
}
// One persisted trail point. Compact on purpose: this is the 24h on-disk history.
export interface PerfSample {
  t: string; // ISO timestamp
  tps: number | null; // 1m TPS (spark) or instant tps fallback
  med: number | null; // median ms/tick (spark 10s) or instant mspt fallback
  p95: number | null; // 95%ile ms/tick (spark 10s)
  cpu: number | null; // process CPU % (spark 1m)
}
// Live server-health metrics. All numeric fields are null when their source
// (RCON for tps/entities, docker for cpu/mem, the log tail for stalls/far-chunk,
// spark console for the rolling windows) is unreachable, so a partially-available
// server still renders what it can.
export interface ServerPerformance {
  status: Status;
  reason: string;
  mspt: number | null; // overall ms/tick
  tps: number | null; // overall ticks/sec (~20 when healthy)
  msptByDim: Record<string, number>; // e.g. { Overworld: 25.1, "The Nether": 0.03 }
  cpuPct: number | null; // container CPU percent (can exceed 100 = multiple cores)
  memUsedMb: number | null;
  memLimitMb: number | null;
  entityCount: number | null;
  topEntities: Array<{ id: string; count: number }>;
  stalls: number | null; // "Can't keep up" lines in the sampled log window
  farChunk: number | null; // far-chunk worldgen errors in the sampled log window
  msptHistory: number[]; // recent overall-mspt samples (filled by the store)
  spark?: SparkMetrics | null; // spark rolling windows (filled by the store's slow poll)
  history?: PerfSample[]; // persisted long-run trail (filled by the store)
  error: string | null;
}
export interface ServerSnapshot {
  status: Status;
  reason: string;
  active: boolean;
  desired: DesiredRef;
  deployed: { sha: string | null; version: string | null; dirty: boolean | null;
              durationSeconds: number | null };
  runtime: RuntimeSummary;
  handoffFailure: Marker | null;
  progress: Marker | null;
  observedAt: string;
  players: PlayerCount;
  performance?: ServerPerformance;
}
export interface ClientSnapshot {
  status: Status;
  reason: string;
  active: boolean;
  desired: DesiredRef;
  published: { sha: string | null; version: string | null; packTomlSha256: string | null };
  packUrl: { url: string; ok: boolean; error: string | null };
  markerUrl: { url: string; ok: boolean; error: string | null; summary: string | null };
}
export interface BlockEntry {
  blocked: boolean;
  reason: string;
  updated_at: string;
}
export interface Promotion {
  behindBy: number | null;
  inSync: boolean | null;
  status?: string;
  error?: string | null;
  staged?: StagedCommit[];
}
// A CI run on a non-delivery branch (a pull-request check).
export interface CheckRun {
  runId: string | null;
  workflow: string;
  branch: string;
  headSha: string | null;
  status: string;
  conclusion: string | null;
  event: string;
  updatedAt: string | null;
  url: string | null;
}
// An open pull request with its rolled-up CI state, for the review panel.
// `ciRollup` collapses GitHub's per-check statusCheckRollup to one Status;
// `mergeable` mirrors GitHub's MERGEABLE / CONFLICTING / UNKNOWN.
export interface PullRequest {
  number: number;
  title: string;
  author: string;
  headRef: string;
  baseRef: string;
  mergeable: string;
  reviewDecision: string;
  ciRollup: Status;
  changedFiles: number;
  additions: number;
  deletions: number;
  isDraft: boolean;
  url: string;
}
export interface Snapshot {
  schemaVersion: number;
  generatedAt: string;
  overall: { status: Status; reason: string; active: boolean };
  desired: Record<string, DesiredRef>;
  promotion: Promotion;
  pipeline: { stages: PipelineStage[] };
  checks: CheckRun[];
  pulls: PullRequest[];
  runners: RunnerHealth;
  controls: { blocks: Record<string, BlockEntry> };
  servers: Record<string, ServerSnapshot | Record<string, never>>;
  clients: Record<string, ClientSnapshot | Record<string, never>>;
  errors: string[];
}
