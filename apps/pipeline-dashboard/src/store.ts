// Holds the latest snapshot, refreshes it on a timer, and lets SSE clients wait
// for the next version. secondsSinceUpdate is monotonic (perf clock) on purpose:
// server-side age (healthz + watchdog) must be immune to NTP steps.
import type { DesiredRef, ServerSnapshot, Snapshot, Spec } from "./types.ts";
import type { Provider } from "./providers/index.ts";
import { makeProvider } from "./providers/index.ts";
import { PIPELINE_SPEC } from "./spec.ts";
import { collectSnapshot } from "./collect.ts";
import { nowUtc } from "./evaluate.ts";

const sleep = (ms: number): Promise<void> => new Promise((resolve) => setTimeout(resolve, ms));
const monotonicSeconds = (): number => performance.now() / 1000;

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

  constructor(repoRoot: string, refreshSeconds: number, spec: Spec = PIPELINE_SPEC, provider?: Provider) {
    this.repoRoot = repoRoot;
    this.refreshSeconds = refreshSeconds;
    this.spec = spec;
    this.provider = provider ?? makeProvider(spec.provider);
    this.current = initialSnapshot(spec);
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
      this.current = snapshot;
      this.version += 1;
      this.updatedMonotonic = monotonicSeconds();
      this.notify();
      await sleep(this.refreshSeconds * 1_000);
    }
  }
}
