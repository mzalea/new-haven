// Holds the latest snapshot, refreshes it on a timer, and lets SSE clients wait
// for the next version. secondsSinceUpdate is monotonic (perf clock) on purpose:
// server-side age (healthz + watchdog) must be immune to NTP steps.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import type { DesiredRef, PerfSample, ServerSnapshot, Snapshot, SparkMetrics, Spec } from "./types.ts";
import type { Provider } from "./providers/index.ts";
import { makeProvider } from "./providers/index.ts";
import { PIPELINE_SPEC } from "./spec.ts";
import { collectSnapshot } from "./collect.ts";
import { evaluateServerPerformance, nowUtc, sparkError } from "./evaluate.ts";
import {
  PERF_HISTORY_APPEND_SECONDS,
  PERF_HISTORY_CAP,
  PERF_HISTORY_DIR,
  PERF_HISTORY_SNAPSHOT_WINDOW,
  SPARK_REFRESH_SECONDS,
} from "./config.ts";

const sleep = (ms: number): Promise<void> => new Promise((resolve) => setTimeout(resolve, ms));
const monotonicSeconds = (): number => performance.now() / 1000;

// Build one persisted trail point, preferring spark's rolling windows (richer, and
// the median/p95 split is the whole point) and falling back to the instant neoforge
// numbers so the trail keeps advancing even before spark's first reply. Returns
// null when neither source has anything worth recording.
export function toSample(perf: ServerSnapshot["performance"], spark: SparkMetrics | null): PerfSample | null {
  if (!perf) return null;
  const tps = spark?.tps.m1 ?? perf.tps;
  const med = spark?.tick10s.med ?? perf.mspt;
  const p95 = spark?.tick10s.p95 ?? null;
  const cpu = spark?.cpuProcess.m1 ?? null;
  if (tps === null && med === null) return null;
  return { t: nowUtc(), tps, med, p95, cpu };
}

function initialSnapshot(spec: Spec): Snapshot {
  const desired: Record<string, DesiredRef> = {};
  const servers: Snapshot["servers"] = {};
  const clients: Snapshot["clients"] = {};
  for (const lane of spec.lanes) {
    desired[lane.desiredKey] = { sha: null, version: null, title: null, committedAt: null };
    servers[lane.id] = {};
    clients[lane.id] = {};
  }
  return {
    schemaVersion: 1,
    generatedAt: nowUtc(),
    overall: { status: "UNKNOWN", reason: "initializing", active: false },
    desired,
    promotion: { behindBy: null, inSync: null },
    pipeline: { stages: [] },
    checks: [],
    pulls: [],
    runners: { items: [], stages: {} },
    controls: { blocks: {} },
    servers,
    clients,
    errors: [],
  };
}

export class SnapshotStore {
  readonly spec: Spec;
  readonly provider: Provider;
  readonly refreshSeconds: number;
  private readonly repoRoot: string;
  private current: Snapshot;
  private version = 0;
  private updatedMonotonic = monotonicSeconds();
  private waiters: Array<() => void> = [];
  private running = false;
  // Recent overall-mspt samples per lane, for the perf-panel sparkline. Ephemeral
  // (no DB) and bounded, matching the dashboard's stateless-snapshot convention.
  private readonly msptHistory = new Map<string, number[]>();
  private static readonly MSPT_HISTORY_CAP = 40;
  // Spark's rolling windows per lane, refreshed on a slow (~25s) background poll so
  // the fast snapshot cycle stays snappy and prod's console isn't flooded.
  private readonly sparkCache = new Map<string, SparkMetrics>();
  private sparkRefreshAt = 0; // monotonic seconds of the last spark poll (0 = never)
  private sparkBusy = false;
  // Persisted per-minute perf trail per lane; survives restarts (loaded in ctor).
  private readonly perfHistory = new Map<string, PerfSample[]>();
  private readonly perfAppendAt = new Map<string, number>(); // monotonic seconds of last append

  constructor(repoRoot: string, refreshSeconds: number, spec: Spec = PIPELINE_SPEC, provider?: Provider) {
    this.repoRoot = repoRoot;
    this.refreshSeconds = refreshSeconds;
    this.spec = spec;
    this.provider = provider ?? makeProvider(spec.provider);
    this.current = initialSnapshot(spec);
    for (const lane of spec.lanes) this.perfHistory.set(lane.id, this.loadHistory(lane.id));
  }

  start(): void {
    if (this.running) return;
    this.running = true;
    void this.loop();
  }

  stop(): void {
    this.running = false;
  }

  snapshot(): Snapshot {
    return structuredClone(this.current);
  }

  secondsSinceUpdate(): number {
    return monotonicSeconds() - this.updatedMonotonic;
  }

  async waitForUpdate(lastVersion: number, timeoutMs = 15_000): Promise<{ version: number; snapshot: Snapshot }> {
    if (this.version !== lastVersion) return { version: this.version, snapshot: this.snapshot() };
    await new Promise<void>((resolve) => {
      const waiter = (): void => {
        clearTimeout(timer);
        resolve();
      };
      const timer = setTimeout(() => {
        this.removeWaiter(waiter);
        resolve();
      }, timeoutMs);
      this.waiters.push(waiter);
    });
    return { version: this.version, snapshot: this.snapshot() };
  }

  // Append each lane's current overall mspt to its bounded ring and write the
  // trail back onto the snapshot, so the page can draw a sparkline without state.
  private applyMsptHistory(snapshot: Snapshot): void {
    for (const [laneId, server] of Object.entries(snapshot.servers)) {
      const perf = (server as ServerSnapshot).performance;
      if (!perf) continue;
      const history = this.msptHistory.get(laneId) ?? [];
      if (typeof perf.mspt === "number") {
        history.push(perf.mspt);
        while (history.length > SnapshotStore.MSPT_HISTORY_CAP) history.shift();
        this.msptHistory.set(laneId, history);
      }
      perf.msptHistory = [...history];
    }
  }

  // Kick off a spark poll if the cadence has elapsed and one isn't already running.
  // Non-blocking on purpose: spark's console round-trip (~2-4s) must not stall the
  // fast snapshot loop, and overlapping polls would double the console log spam.
  private maybeRefreshSpark(): void {
    if (this.sparkBusy) return;
    const now = monotonicSeconds();
    if (this.sparkRefreshAt !== 0 && now - this.sparkRefreshAt < SPARK_REFRESH_SECONDS) return;
    this.sparkRefreshAt = now;
    this.sparkBusy = true;
    void this.refreshSpark().finally(() => {
      this.sparkBusy = false;
    });
  }

  private async refreshSpark(): Promise<void> {
    for (const lane of this.spec.lanes) {
      try {
        this.sparkCache.set(lane.id, await this.provider.sparkMetrics(lane.runtime));
      } catch (err) {
        this.sparkCache.set(lane.id, sparkError(err instanceof Error ? err.message : String(err)));
      }
    }
  }

  // Attach the cached spark windows to the snapshot, then append one persisted
  // trail sample per lane (throttled to one/min) and hand back the recent window.
  private applySparkAndHistory(snapshot: Snapshot): void {
    const now = monotonicSeconds();
    for (const [laneId, server] of Object.entries(snapshot.servers)) {
      const perf = (server as ServerSnapshot).performance;
      if (!perf) continue;
      const spark = this.sparkCache.get(laneId) ?? null;
      perf.spark = spark;
      // Where the instant RCON read is unavailable (e.g. beta, whose rcon-cli can't
      // reach the server), let spark stand in for the headline/status so the card
      // reports verified tick health instead of "metrics unavailable".
      if (perf.mspt === null && spark && !spark.error && spark.tick10s.med !== null) {
        perf.mspt = spark.tick10s.med;
        perf.tps = spark.tps.m1;
        const [status, reason] = evaluateServerPerformance(perf.mspt, perf.tps);
        perf.status = status;
        perf.reason = reason;
      }
      const history = this.perfHistory.get(laneId) ?? [];
      const lastAppend = this.perfAppendAt.get(laneId) ?? 0;
      const sample = toSample(perf, spark);
      if (sample && (lastAppend === 0 || now - lastAppend >= PERF_HISTORY_APPEND_SECONDS)) {
        history.push(sample);
        while (history.length > PERF_HISTORY_CAP) history.shift();
        this.perfHistory.set(laneId, history);
        this.perfAppendAt.set(laneId, now);
        this.persistHistory(laneId, history);
      }
      perf.history = history.slice(-PERF_HISTORY_SNAPSHOT_WINDOW);
    }
  }

  private historyPath(laneId: string): string {
    return join(PERF_HISTORY_DIR, `${laneId}.json`);
  }

  private loadHistory(laneId: string): PerfSample[] {
    try {
      const path = this.historyPath(laneId);
      if (!existsSync(path)) return [];
      const parsed = JSON.parse(readFileSync(path, "utf-8"));
      if (!Array.isArray(parsed)) return [];
      return parsed.slice(-PERF_HISTORY_CAP) as PerfSample[];
    } catch {
      return []; // a corrupt/unreadable trail must never block startup
    }
  }

  private persistHistory(laneId: string, history: PerfSample[]): void {
    try {
      mkdirSync(PERF_HISTORY_DIR, { recursive: true });
      writeFileSync(this.historyPath(laneId), JSON.stringify(history));
    } catch {
      // best-effort: losing a trail write is preferable to crashing the loop
    }
  }

  private removeWaiter(waiter: () => void): void {
    const index = this.waiters.indexOf(waiter);
    if (index >= 0) this.waiters.splice(index, 1);
  }

  private notify(): void {
    const pending = this.waiters;
    this.waiters = [];
    for (const waiter of pending) waiter();
  }

  private async loop(): Promise<void> {
    while (this.running) {
      let snapshot: Snapshot;
      try {
        snapshot = await collectSnapshot(this.repoRoot, this.provider, this.spec);
      } catch (err) {
        const message = err instanceof Error ? err.message : String(err);
        snapshot = initialSnapshot(this.spec);
        snapshot.overall = { status: "UNKNOWN", reason: `collector crashed: ${message}`, active: false };
        snapshot.errors = [`collector crashed: ${message}`];
      }
      this.applyMsptHistory(snapshot);
      this.maybeRefreshSpark(); // fire-and-forget; updates sparkCache on its own cadence
      this.applySparkAndHistory(snapshot);
      this.current = snapshot;
      this.version += 1;
      this.updatedMonotonic = monotonicSeconds();
      this.notify();
      await sleep(this.refreshSeconds * 1_000);
    }
  }
}
