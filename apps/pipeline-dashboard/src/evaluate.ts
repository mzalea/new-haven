// Pure evaluators: they consume provider output and produce snapshot pieces.
// No I/O, no provider knowledge — every one is a straight function of its inputs,
// which is what makes them cheap to test.
import type {
  CheckRun,
  DesiredRef,
  DockerState,
  Marker,
  PipelineStage,
  RunRecord,
  Runner,
  RuntimeSummary,
  ServerPerformance,
  SparkCpu,
  SparkMetrics,
  SparkTick,
  SparkWindow,
  StageHealth,
  Status,
} from "./types.ts";
import { DEAD_FLOOR_SECONDS, STALE_FLOOR_SECONDS } from "./config.ts";

export function nowUtc(): string {
  return new Date().toISOString().replace(/\.\d{3}Z$/, "Z");
}

export function isoTimestamp(value: string | null | undefined): string | null {
  if (!value) return null;
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return value;
  return parsed.toISOString().replace(/\.\d{3}Z$/, "Z");
}

export function severityRank(status: string): number {
  return { OK: 0, WAITING: 0, WARN: 1, UNKNOWN: 2, BLOCKED: 3, FAIL: 4 }[status] ?? 2;
}

export function evaluateRunnerHealth(runners: Runner[], requiredLabels: string[]): StageHealth {
  const required = new Set(requiredLabels);
  const eligible = runners.filter((r) => [...required].every((label) => (r.labels ?? []).includes(label)));
  const online = eligible.filter((r) => r.status === "online");
  const available = online.filter((r) => !r.busy);
  let status: Status;
  let reason: string;
  if (eligible.length === 0) {
    status = "FAIL";
    reason = "no runner has the required labels";
  } else if (online.length === 0) {
    status = "FAIL";
    reason = "all eligible runners are offline";
  } else if (available.length === 0) {
    status = "WAITING";
    reason = "all eligible runners are busy";
  } else {
    status = "OK";
    reason = `${available.length} of ${eligible.length} eligible runners available`;
  }
  return {
    status,
    reason,
    requiredLabels,
    eligible: eligible.map((r) => r.name),
    online: online.map((r) => r.name),
    available: available.map((r) => r.name),
    active: false,
  };
}

export function stageActive(runStatus: string | undefined, conclusion: string | undefined): boolean {
  return runStatus === "in_progress" && conclusion !== "success";
}

export function summarizeRuntime(
  name: string,
  state: DockerState | null,
  error: string | null,
): RuntimeSummary {
  if (error) return { status: "UNKNOWN", summary: error, startedAt: null, health: null };
  if (!state) return { status: "UNKNOWN", summary: `${name} state unavailable`, startedAt: null, health: null };
  const running = Boolean(state.Running);
  const health = (state.Health?.Status ?? "unknown").toLowerCase();
  const status = String(state.Status ?? "unknown");
  const summary = health !== "unknown" ? `${status} / ${health}` : status;
  return {
    status: running && (health === "healthy" || health === "unknown") ? "OK" : "FAIL",
    summary,
    startedAt: isoTimestamp(state.StartedAt),
    health,
  };
}

export function evaluateServerStatus(
  desired: DesiredRef,
  deployed: Marker | null,
  runtime: RuntimeSummary,
  failure: Marker | null = null,
): [Status, string] {
  if (failure) {
    const detail = failure.failure ?? {};
    return [
      "FAIL",
      `quarantined after handoff failure at ${detail.stage ?? "unknown stage"}: ${detail.action ?? "operator action required"}`,
    ];
  }
  if (runtime.status === "FAIL") return ["FAIL", "runtime unhealthy"];
  if (runtime.status === "UNKNOWN") return ["UNKNOWN", runtime.summary ?? "runtime unknown"];
  if (!deployed) return ["UNKNOWN", "healthy runtime, exact deployed SHA unknown"];
  if (deployed.kind === "component_deployment") {
    if (!completeComponents(deployed)) return ["WARN", "component deployment incomplete or invalid"];
    if (runtime.health !== "healthy") return ["UNKNOWN", "component release needs verified runtime health"];
    if (deployed.evaluated_source?.sha !== desired.sha) return ["WARN", "desired revision has not been evaluated"];
    if (deployed.components?.client?.version !== desired.version) return ["WARN", "applied client version differs from desired"];
    return ["OK", "healthy runtime; all component inputs match the evaluated desired revision"];
  }
  if (deployed.source?.dirty) return ["WARN", "running a dirty deployment"];
  if (deployed.version !== desired.version) return ["WARN", "deployed version differs from desired"];
  if (deployed.source?.sha !== desired.sha) return ["WARN", "deployed SHA differs from desired"];
  return ["OK", "runtime and deployed marker match desired state"];
}

export function completeComponents(marker: Marker): boolean {
  if (marker.schema_version !== 1 || marker.kind !== "component_deployment"
      || (marker.uncertain !== undefined && (!Array.isArray(marker.uncertain) || marker.uncertain.length > 0))
      || !["beta", "prod"].includes(marker.channel ?? "")
      || marker.evaluated_source?.kind !== "github" || marker.evaluated_source?.dirty !== false
      || !/^[0-9a-f]{40}$/.test(marker.evaluated_source?.sha ?? "")) return false;
  const names = marker.channel === "prod" ? ["server", "data", "client", "bot"] : ["server", "data", "client"];
  return names.every(name => {
    const entry = marker.components?.[name];
    return entry && /^[0-9a-f]{40}$/.test(entry.source_sha) && /^[0-9a-f]{64}$/.test(entry.input_hash)
      && entry.input_hash === marker.inputs_by_channel?.[marker.channel!]?.[name];
  }) && /^[0-9a-f]{64}$/.test(marker.components?.client?.pack_sha256 ?? "");
}

export function evaluateClientStatus(
  desired: DesiredRef,
  published: Marker | null,
  packOk: boolean,
  markerMissing = false,
  packHash: string | null = null,
  deployment: Marker | null = null,
): [Status, string] {
  if (!packOk) return ["FAIL", "pack URL unreachable"];
  if (!published) {
    return markerMissing
      ? ["UNKNOWN", "pack reachable, publication marker not written yet"]
      : ["UNKNOWN", "pack reachable, exact published SHA unknown"];
  }
  if (published.pack_toml_sha256 && published.pack_toml_sha256 !== packHash) {
    return ["WARN", "publication marker does not match the reachable pack"];
  }
  if (deployment?.kind === "component_deployment") {
    if (!completeComponents(deployment) || deployment.evaluated_source?.sha !== desired.sha) {
      return ["WARN", "desired component deployment is incomplete or not evaluated"];
    }
    const client = deployment.components!.client!;
    if (published.source?.sha !== client.source_sha || packHash !== client.pack_sha256 || published.version !== desired.version) {
      return ["WARN", "public client differs from the applied component receipt"];
    }
    return ["OK", "published pack matches the applied client component"];
  }
  if (published.version !== desired.version) return ["WARN", "published version differs from desired"];
  if (published.source?.sha !== desired.sha) return ["WARN", "published SHA differs from desired"];
  return ["OK", "published pack matches desired state"];
}

export function evaluatePipelineStage(
  label: string,
  workflowName: string,
  runs: RunRecord[],
  branch: string,
  desiredSha: string | null,
  runTitle: string | null = null,
): PipelineStage {
  const relevant = runs.filter(
    (run) =>
      run.workflowName === workflowName &&
      (runTitle ? run.displayTitle === runTitle : run.headBranch === branch),
  );
  const stage: PipelineStage = {
    name: label,
    status: "UNKNOWN",
    reason: "no matching runs",
    url: null,
    headSha: null,
    branch,
    commitTitle: null,
    updatedAt: null,
    active: false,
    runId: null,
  };
  if (!desiredSha) {
    stage.reason = "desired SHA unknown";
    return stage;
  }
  for (const run of relevant) {
    const manualChannelRun = Boolean(runTitle && run.event === "workflow_dispatch");
    if (run.headSha === desiredSha || manualChannelRun) {
      stage.url = run.url ?? null;
      stage.headSha = run.headSha ?? null;
      stage.branch = run.headBranch ?? branch;
      stage.commitTitle = run.displayTitle ?? null;
      stage.updatedAt = isoTimestamp(run.updatedAt);
      stage.active = stageActive(run.status, run.conclusion);
      if (run.conclusion === "success") {
        stage.status = "OK";
        stage.reason = manualChannelRun ? "latest manual channel run succeeded" : "latest desired SHA succeeded";
      } else if (run.status && ["queued", "waiting", "pending", "requested"].includes(run.status)) {
        stage.status = "WAITING";
        stage.reason = "waiting for eligible runner";
      } else if (run.status !== "completed") {
        stage.status = "WARN";
        stage.reason = `run is ${run.status}`;
      } else {
        stage.status = "FAIL";
        stage.reason = `run concluded ${run.conclusion}`;
      }
      return stage;
    }
  }
  const [latest] = relevant;
  if (latest) {
    stage.url = latest.url ?? null;
    stage.headSha = latest.headSha ?? null;
    stage.branch = latest.headBranch ?? branch;
    stage.commitTitle = latest.displayTitle ?? null;
    stage.updatedAt = isoTimestamp(latest.updatedAt);
    stage.status = "WAITING";
    stage.reason = "waiting for run for desired SHA";
    stage.active = stageActive(latest.status, latest.conclusion);
  } else {
    stage.status = "WARN";
    stage.reason = runTitle ? "no run found for desired channel" : "no run found for desired branch";
  }
  return stage;
}

export function parseMarker(text: string | null | undefined): Marker | null {
  if (!text) return null;
  try {
    return JSON.parse(text) as Marker;
  } catch {
    return null;
  }
}

/** Pull (online, max) out of `mc-monitor status` output, e.g.
 *  `localhost:25565 : version=1.21.1 online=3 max=20 motd='...'`. */
export function parseMcStatus(text: string | null): [number | null, number | null, string | null] {
  let online: number | null = null;
  let max: number | null = null;
  for (const token of (text ?? "").split(/\s+/)) {
    if (token.startsWith("online=")) {
      const value = Number(token.slice("online=".length));
      if (Number.isInteger(value)) online = value;
    } else if (token.startsWith("max=")) {
      const value = Number(token.slice("max=".length));
      if (Number.isInteger(value)) max = value;
    }
  }
  if (online === null) return [null, null, "could not read player count"];
  return [online, max, null];
}

// ---- server performance metrics --------------------------------------------
// Section markers the metrics command emits; parseServerMetrics splits on them.
export const METRIC_MARKERS = {
  tps: "__NHTPS__",
  entities: "__NHENT__",
  stalls: "__NHSTALL__",
  farChunk: "__NHFAR__",
} as const;

const stripAnsi = (text: string): string =>
  // eslint-disable-next-line no-control-regex -- RCON output carries ANSI colour codes
  text.replace(/\[[0-9;]*m/g, "");

const intOrNull = (text: string): number | null => {
  const match = stripAnsi(text).trim().match(/-?\d+/);
  return match ? Number(match[0]) : null;
};

/** `docker stats` line, e.g. `246.12% 9.675GiB / 15.59GiB` -> cpu% + MiB. */
export function parseDockerStats(line: string): {
  cpuPct: number | null;
  memUsedMb: number | null;
  memLimitMb: number | null;
} {
  const clean = stripAnsi(line);
  const cpu = clean.match(/([0-9.]+)\s*%/);
  const mem = clean.match(/([0-9.]+)\s*([KMGT]i?B)\s*\/\s*([0-9.]+)\s*([KMGT]i?B)/i);
  const toMb = (value: string, unit: string): number => {
    const n = Number(value);
    const u = unit.toUpperCase();
    if (u.startsWith("T")) return n * 1024 * 1024;
    if (u.startsWith("G")) return n * 1024;
    if (u.startsWith("K")) return n / 1024;
    return n; // MiB / MB
  };
  return {
    cpuPct: cpu ? Number(cpu[1]) : null,
    memUsedMb: mem ? Math.round(toMb(mem[1]!, mem[2]!)) : null,
    memLimitMb: mem ? Math.round(toMb(mem[3]!, mem[4]!)) : null,
  };
}

/** `neoforge tps` output -> overall mspt/tps + per-dimension mspt. */
export function parseNeoforgeTps(text: string): {
  mspt: number | null;
  tps: number | null;
  msptByDim: Record<string, number>;
} {
  const msptByDim: Record<string, number> = {};
  let mspt: number | null = null;
  let tps: number | null = null;
  for (const raw of text.split("\n")) {
    const line = stripAnsi(raw).trim();
    const match = line.match(/^(.+?):\s*([0-9.]+)\s*TPS\s*\(([0-9.]+)\s*ms\/tick\)/i);
    if (!match) continue;
    const dim = match[1]!.trim();
    const dimTps = Number(match[2]);
    const dimMspt = Number(match[3]);
    if (/^overall$/i.test(dim)) {
      tps = dimTps;
      mspt = dimMspt;
    } else {
      msptByDim[dim] = dimMspt;
    }
  }
  return { mspt, tps, msptByDim };
}

/** `neoforge entity list` output -> total + the top N tickers. */
export function parseEntityList(
  text: string,
  topN = 6,
): { entityCount: number | null; topEntities: Array<{ id: string; count: number }> } {
  let entityCount: number | null = null;
  const topEntities: Array<{ id: string; count: number }> = [];
  for (const raw of text.split("\n")) {
    const line = stripAnsi(raw).trim();
    const total = line.match(/^Total:\s*([0-9]+)/i);
    if (total) {
      entityCount = Number(total[1]);
      continue;
    }
    const entry = line.match(/^([0-9]+):\s*([a-z0-9_.:/-]+)/i);
    if (entry && topEntities.length < topN) topEntities.push({ count: Number(entry[1]), id: entry[2]! });
  }
  return { entityCount, topEntities };
}

/** Panel status from overall tick health. Not fed into overall pipeline severity
 *  — a transient tick spike must not turn the whole dashboard red. */
export function evaluateServerPerformance(mspt: number | null, tps: number | null): [Status, string] {
  const ms = (value: number | null): string => (value === null ? "?" : value.toFixed(1));
  const t = (value: number | null): string => (value === null ? "?" : value.toFixed(1));
  if (mspt === null && tps === null) return ["UNKNOWN", "metrics unavailable"];
  if ((tps !== null && tps < 19) || (mspt !== null && mspt > 50)) {
    return ["FAIL", `overloaded: ${ms(mspt)} ms/tick, ${t(tps)} TPS`];
  }
  if (mspt !== null && mspt > 25) return ["WARN", `elevated tick time: ${ms(mspt)} ms/tick`];
  return ["OK", `${ms(mspt)} ms/tick, ${t(tps)} TPS`];
}

/** Split the metrics command's delimited output into its sections. */
function splitMetrics(raw: string): { cpu: string; tps: string; entities: string; stalls: string; farChunk: string } {
  const [cpu = "", afterCpu = ""] = raw.split(METRIC_MARKERS.tps);
  const [tps = "", afterTps = ""] = afterCpu.split(METRIC_MARKERS.entities);
  const [entities = "", afterEnt = ""] = afterTps.split(METRIC_MARKERS.stalls);
  const [stalls = "", farChunk = ""] = afterEnt.split(METRIC_MARKERS.farChunk);
  return { cpu, tps, entities, stalls, farChunk };
}

/** Assemble a ServerPerformance from the raw delimited metrics output. */
export function parseServerMetrics(raw: string): ServerPerformance {
  const parts = splitMetrics(raw);
  const stats = parseDockerStats(parts.cpu);
  const ticks = parseNeoforgeTps(parts.tps);
  const entities = parseEntityList(parts.entities);
  const [status, reason] = evaluateServerPerformance(ticks.mspt, ticks.tps);
  return {
    status,
    reason,
    mspt: ticks.mspt,
    tps: ticks.tps,
    msptByDim: ticks.msptByDim,
    cpuPct: stats.cpuPct,
    memUsedMb: stats.memUsedMb,
    memLimitMb: stats.memLimitMb,
    entityCount: entities.entityCount,
    topEntities: entities.topEntities,
    stalls: intOrNull(parts.stalls),
    farChunk: intOrNull(parts.farChunk),
    msptHistory: [],
    error: null,
  };
}

export function performanceError(message: string): ServerPerformance {
  return {
    status: "UNKNOWN",
    reason: message,
    mspt: null,
    tps: null,
    msptByDim: {},
    cpuPct: null,
    memUsedMb: null,
    memLimitMb: null,
    entityCount: null,
    topEntities: [],
    stalls: null,
    farChunk: null,
    msptHistory: [],
    spark: null,
    history: [],
    error: message,
  };
}

// ---- spark rolling windows -------------------------------------------------
const EMPTY_WINDOW = { s5: null, s10: null, m1: null, m5: null, m15: null };
const EMPTY_TICK = { min: null, med: null, p95: null, max: null };
const EMPTY_CPU = { s10: null, m1: null, m15: null };

export function sparkError(message: string): SparkMetrics {
  return {
    tps: { ...EMPTY_WINDOW },
    tick10s: { ...EMPTY_TICK },
    tick1m: { ...EMPTY_TICK },
    cpuSystem: { ...EMPTY_CPU },
    cpuProcess: { ...EMPTY_CPU },
    sampledAt: null,
    error: message,
  };
}

// Strip the log envelope so a raw `spark tps` line becomes just its payload.
// Real server lines look like `[16:35:28] [spark-worker.../INFO] [.../...]: [⚡]  19.97, ...`;
// tests pass already-clean payload lines. Both collapse to the text after `[⚡]`.
function cleanSparkLine(line: string): string {
  const noAnsi = stripAnsi(line);
  const zap = noAnsi.indexOf("⚡");
  if (zap >= 0) return noAnsi.slice(zap).replace(/^⚡\]?\s*/, "").trim();
  return noAnsi.replace(/^\[\d{2}:\d{2}:\d{2}\].*?:\s*/, "").trim();
}

// "19.97, 19.99, 20.0, 20.0, *20.0" -> [19.97, 19.99, 20, 20, 20]. The leading
// `*` spark prints for a not-yet-full window is dropped; blanks become null.
function numberList(line: string): Array<number | null> {
  return line
    .split(",")
    .map((cell) => cell.replace(/[*]/g, "").trim())
    .map((cell) => (/-?\d/.test(cell) ? Number(cell.match(/-?\d+(\.\d+)?/)![0]) : null));
}

function toWindow(values: Array<number | null>): SparkWindow {
  return { s5: values[0] ?? null, s10: values[1] ?? null, m1: values[2] ?? null, m5: values[3] ?? null, m15: values[4] ?? null };
}

// "0.1/1.2/49.9/50.1" -> {min,med,p95,max}. Missing fields stay null.
function toTick(group: string): SparkTick {
  const nums = group.split("/").map((cell) => {
    const m = cell.trim().match(/-?\d+(\.\d+)?/);
    return m ? Number(m[0]) : null;
  });
  return { min: nums[0] ?? null, med: nums[1] ?? null, p95: nums[2] ?? null, max: nums[3] ?? null };
}

function toCpu(values: Array<number | null>): SparkCpu {
  return { s10: values[0] ?? null, m1: values[1] ?? null, m15: values[2] ?? null };
}

/** Parse a scraped `spark tps` block into rolling TPS/tick/CPU windows. */
export function parseSparkTps(raw: string): SparkMetrics {
  const lines = raw.split("\n").map(cleanSparkLine);
  const out = sparkError("no spark data in output");
  let parsedAny = false;
  const nextData = (from: number): string => {
    for (let j = from; j < lines.length; j++) if (/\d/.test(lines[j]!)) return lines[j]!;
    return "";
  };
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i]!;
    if (/TPS from last/i.test(line)) {
      out.tps = toWindow(numberList(nextData(i + 1)));
      parsedAny = true;
    } else if (/Tick durations/i.test(line)) {
      const [g10 = "", g1 = ""] = nextData(i + 1).split(";");
      out.tick10s = toTick(g10);
      out.tick1m = toTick(g1);
      parsedAny = true;
    } else if (/\(system\)/i.test(line)) {
      out.cpuSystem = toCpu(numberList(line.replace(/\(system\)/i, "")));
      parsedAny = true;
    } else if (/\(process\)/i.test(line)) {
      out.cpuProcess = toCpu(numberList(line.replace(/\(process\)/i, "")));
      parsedAny = true;
    }
  }
  if (!parsedAny) return out;
  out.error = null;
  return out;
}

// ---- pull requests ---------------------------------------------------------
/** Collapse GitHub's per-check statusCheckRollup array to one Status:
 *  any failure -> FAIL, any still-running -> WAITING, all green -> OK. */
export function rollupPrChecks(rollup: unknown): Status {
  if (!Array.isArray(rollup) || rollup.length === 0) return "UNKNOWN";
  let pending = false;
  let failed = false;
  let success = false;
  for (const raw of rollup) {
    const item = raw as { status?: string; conclusion?: string; state?: string };
    if (item.state) {
      // Legacy commit-status context: SUCCESS / PENDING / FAILURE / ERROR.
      const state = item.state.toUpperCase();
      if (state === "SUCCESS") success = true;
      else if (state === "PENDING" || state === "EXPECTED") pending = true;
      else failed = true;
      continue;
    }
    const status = (item.status ?? "").toUpperCase();
    if (status !== "COMPLETED") {
      pending = true;
      continue;
    }
    const conclusion = (item.conclusion ?? "").toUpperCase();
    if (["SUCCESS", "NEUTRAL", "SKIPPED"].includes(conclusion)) success = true;
    else failed = true;
  }
  if (failed) return "FAIL";
  if (pending) return "WAITING";
  return success ? "OK" : "UNKNOWN";
}

// ---- freshness --------------------------------------------------------------
export function freshnessThresholds(refreshSeconds: number): [number, number] {
  return [Math.max(STALE_FLOOR_SECONDS, refreshSeconds * 8), Math.max(DEAD_FLOOR_SECONDS, refreshSeconds * 25)];
}

export function classifyFreshness(ageSeconds: number, refreshSeconds: number): "live" | "stale" | "dead" {
  const [stale, dead] = freshnessThresholds(refreshSeconds);
  if (ageSeconds >= dead) return "dead";
  if (ageSeconds >= stale) return "stale";
  return "live";
}

export function healthzPayload(
  ageSeconds: number,
  refreshSeconds: number,
  generatedAt: string,
): [Record<string, unknown>, number] {
  const [staleAfter] = freshnessThresholds(refreshSeconds);
  const state = classifyFreshness(ageSeconds, refreshSeconds);
  const ok = state === "live";
  return [
    {
      ok,
      freshness: state,
      generated_at: generatedAt,
      age_seconds: Math.round(ageSeconds * 10) / 10,
      stale_after_seconds: staleAfter,
    },
    ok ? 200 : 503,
  ];
}

export function parseRunId(url: string | null | undefined): string | null {
  if (!url) return null;
  const tail = url.replace(/\/+$/, "").split("/").pop() ?? "";
  return /^\d+$/.test(tail) ? tail : null;
}

const QUEUED_STATUSES = new Set(["queued", "waiting", "pending", "requested"]);
export const isQueuedStatus = (status: string | undefined): boolean => QUEUED_STATUSES.has(status ?? "");

const checkRank = (run: RunRecord): number => {
  if (run.status === "in_progress") return 0;
  if (isQueuedStatus(run.status)) return 1;
  if (run.status === "completed" && run.conclusion !== "success") return 2; // failed / cancelled
  return 3; // passed
};
const recencyMs = (run: RunRecord): number => Date.parse(run.updatedAt ?? "") || 0;

/** The current CI state of each open branch that is NOT a delivery branch — the
 *  pull-request / feature-branch checks. Deduped to the latest run per branch,
 *  ordered running -> queued -> failed -> passed, capped at `limit`. All states
 *  are included; the view decides what to render vs summarize. */
export function selectChecks(runs: RunRecord[], deliveryBranches: Set<string>, limit = 20): CheckRun[] {
  const latestByBranch = new Map<string, RunRecord>();
  for (const run of runs) {
    const branch = run.headBranch;
    if (!branch || deliveryBranches.has(branch)) continue;
    const existing = latestByBranch.get(branch);
    if (!existing || recencyMs(run) > recencyMs(existing)) latestByBranch.set(branch, run);
  }
  return [...latestByBranch.values()]
    .sort((a, b) => checkRank(a) - checkRank(b) || recencyMs(b) - recencyMs(a))
    .slice(0, limit)
    .map((run) => ({
      runId: parseRunId(run.url),
      workflow: run.workflowName ?? "",
      branch: run.headBranch ?? "",
      headSha: run.headSha ?? null,
      status: run.status ?? "",
      conclusion: run.conclusion ?? null,
      event: run.event ?? "",
      updatedAt: isoTimestamp(run.updatedAt),
      url: run.url ?? null,
    }));
}

// A completed PR check that didn't pass is attention-worthy (WARN) — not a prod
// FAIL, but enough to keep the overall banner from claiming all-clear.
export function failingCheckCandidates(checks: CheckRun[]): [Status, string][] {
  return checks
    .filter((c) => c.status === "completed" && c.conclusion !== null &&
      !["success", "skipped", "cancelled", "neutral"].includes(c.conclusion))
    .map((c): [Status, string] => ["WARN", `${c.branch}: CI ${c.conclusion}`]);
}
