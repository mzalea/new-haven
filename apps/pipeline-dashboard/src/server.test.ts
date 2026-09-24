import { test } from "node:test";
import assert from "node:assert/strict";
import { request as httpRequest, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import { tmpdir } from "node:os";
import { randomUUID } from "node:crypto";
import type { Provider } from "./github.ts";
import type { FetchFn, PullRequest, RemoteRead, RunHandle, ServerPerformance, SparkMetrics } from "./types.ts";
import { SnapshotStore } from "./store.ts";
import { createDashboardServer } from "./server.ts";
import { performanceError, sparkError } from "./evaluate.ts";
import { PIPELINE_SPEC } from "./spec.ts";

class FakeProvider implements Provider {
  readonly label = "fake";
  players = 0;
  compareStatus = "ahead";
  treeShas: Record<string, string | null> = {};
  updateRefCalls: Array<[string, string, boolean]> = [];
  fetch: FetchFn = async () => [false, null, "HTTP 404"];
  async refSha(ref: string): Promise<string> { return ref === "main" ? "mainsha" : "prodsha"; }
  async packVersion(): Promise<string> { return "1.0"; }
  async commitMeta(sha: string): Promise<{ title: string; date: null; treeSha: string | null }> {
    return { title: "t", date: null, treeSha: this.treeShas[sha] ?? null };
  }
  async listRuns(): Promise<[]> { return []; }
  async listRunners(): Promise<[]> { return []; }
  async runtimeLocal(): Promise<[null, string]> { return [null, "no docker"]; }
  async runtimeRemote(): Promise<RemoteRead> {
    return { marker: null, failure: null, progress: null, state: null, error: "no ssh" };
  }
  async playerCount(): Promise<[number, number, null]> { return [this.players, 20, null]; }
  async serverLog(): Promise<[boolean, string]> { return [true, "server log line"]; }
  async runLogs(): Promise<[boolean, string]> { return [true, "run log line"]; }
  async rerun(runId: string): Promise<RunHandle> { return { runId, url: null }; }
  async dispatch(): Promise<RunHandle> { return { runId: null, url: null }; }
  async compare(): Promise<{ status: string; aheadBy: number; behindBy: number }> {
    return { status: this.compareStatus, aheadBy: 5, behindBy: 0 };
  }
  async updateRef(branch: string, sha: string, force = false): Promise<void> {
    this.updateRefCalls.push([branch, sha, force]);
  }
  async serverMetrics(): Promise<ServerPerformance> { return performanceError("no runtime"); }
  async sparkMetrics(): Promise<SparkMetrics> { return sparkError("no runtime"); }
  async listOpenPrs(): Promise<PullRequest[]> { return []; }
  async approvePr(): Promise<void> {}
  async mergePr(): Promise<void> {}
}

const webDir = join(dirname(fileURLToPath(import.meta.url)), "..", "web");

interface Response {
  status: number;
  text: string;
  headers: Record<string, string | string[] | undefined>;
}

function hit(url: string, opts: { method?: string; headers?: Record<string, string>; body?: string } = {}): Promise<Response> {
  return new Promise((resolve, reject) => {
    const parsed = new URL(url);
    const headers = { ...opts.headers };
    if (opts.body !== undefined) headers["Content-Length"] = String(Buffer.byteLength(opts.body));
    const req = httpRequest(
      { hostname: parsed.hostname, port: parsed.port, path: parsed.pathname, method: opts.method ?? "GET", headers },
      (res) => {
        let text = "";
        res.on("data", (chunk) => (text += chunk));
        res.on("end", () => resolve({ status: res.statusCode ?? 0, text, headers: res.headers }));
      },
    );
    req.on("error", reject);
    if (opts.body !== undefined) req.write(opts.body);
    req.end();
  });
}

async function boot(
  overrides: Partial<Pick<FakeProvider, "players" | "compareStatus" | "treeShas">> = {},
  serverOverrides: { contractCommand?: string[] } = {},
): Promise<{ store: SnapshotStore; server: Server; base: string; provider: FakeProvider }> {
  const provider = new FakeProvider();
  Object.assign(provider, overrides);
  const store = new SnapshotStore(tmpdir(), 1, PIPELINE_SPEC, provider);
  store.start();
  // Isolate pipeline block state from the operator's live machine: point at a
  // fresh temp path that does not exist, so loadPipelineBlocks() returns {} and
  // the promote guard is not swayed by whatever deploy-prod block is set on the
  // box running the tests (that ambient state used to fail this suite in CI).
  const blocksPath = join(tmpdir(), `nh-dashboard-blocks-${randomUUID()}.json`);
  const server = createDashboardServer(store, { webDir, blocksPath, ...serverOverrides });
  await new Promise<void>((ready) => server.listen(0, "127.0.0.1", ready));
  const port = (server.address() as AddressInfo).port;
  return { store, server, base: `http://127.0.0.1:${port}`, provider };
}

async function stop(store: SnapshotStore, server: Server): Promise<void> {
  store.stop();
  await new Promise<void>((closed) => server.close(() => closed()));
}

test("serves config with the client spec view and no infra", async () => {
  const { store, server, base } = await boot();
  try {
    const res = await hit(`${base}/api/config`);
    const body = JSON.parse(res.text) as { refreshSeconds: number; spec: { lanes: Array<{ id: string }> } };
    assert.equal(body.refreshSeconds, 1);
    assert.deepEqual(body.spec.lanes.map((lane) => lane.id), ["beta", "prod"]);
    assert.equal(res.text.includes("sshHost"), false);
  } finally {
    await stop(store, server);
  }
});

test("serves a populated snapshot with five stages and player count", async () => {
  const { store, server, base } = await boot();
  try {
    type StatusBody = {
      overall: { status: string };
      pipeline: { stages: unknown[] };
      servers: Record<string, { players?: { online: number } }>;
    };
    let data: StatusBody | null = null;
    for (let attempt = 0; attempt < 50 && !data; attempt++) {
      const res = await hit(`${base}/api/status`);
      const parsed = JSON.parse(res.text) as StatusBody;
      if (parsed.overall.status !== "UNKNOWN") data = parsed;
      else await new Promise((r) => setTimeout(r, 40));
    }
    assert.ok(data, "snapshot populated");
    assert.equal(data.pipeline.stages.length, 5);
    assert.equal(data.servers["beta"]?.players?.online, 0);
  } finally {
    await stop(store, server);
  }
});

test("trigger route gates prod, checks origin, and reruns beta", async () => {
  const { store, server, base } = await boot();
  const good = { "Content-Type": "application/json", Origin: base };
  const body = JSON.stringify({ action: "rerun", run_id: "42" });
  try {
    assert.equal((await hit(`${base}/api/trigger/deploy-prod`, { method: "POST", headers: good, body })).status, 403);
    assert.equal((await hit(`${base}/api/trigger/nonsense`, { method: "POST", headers: good, body })).status, 404);
    const badOrigin = { "Content-Type": "application/json", Origin: "http://evil.test" };
    assert.equal((await hit(`${base}/api/trigger/deploy-beta`, { method: "POST", headers: badOrigin, body })).status, 403);
    const okRes = await hit(`${base}/api/trigger/deploy-beta`, { method: "POST", headers: good, body });
    assert.equal(okRes.status, 200);
    const parsed = JSON.parse(okRes.text) as { ok: boolean; run_id: string };
    assert.equal(parsed.ok, true);
    assert.equal(parsed.run_id, "42");
  } finally {
    await stop(store, server);
  }
});

test("promote guards: confirm, empty, and fast-forward", async () => {
  // wrong confirmation -> 400, no ref update
  {
    const { store, server, base, provider } = await boot();
    const headers = { "Content-Type": "application/json", Origin: base };
    try {
      const res = await hit(`${base}/api/promote`, { method: "POST", headers, body: JSON.stringify({ confirm: "nope" }) });
      assert.equal(res.status, 400);
      assert.equal(provider.updateRefCalls.length, 0);
    } finally {
      await stop(store, server);
    }
  }
  // prod not empty -> 409, no ref update
  {
    const { store, server, base, provider } = await boot({ players: 3 });
    const headers = { "Content-Type": "application/json", Origin: base };
    try {
      const res = await hit(`${base}/api/promote`, { method: "POST", headers, body: JSON.stringify({ confirm: "PROMOTE PROD" }) });
      assert.equal(res.status, 409);
      assert.equal(provider.updateRefCalls.length, 0);
    } finally {
      await stop(store, server);
    }
  }
  // squash promotion left identical trees under different SHAs -> 409 "already
  // in sync", not a confusing fast-forward refusal, and no ref update
  {
    const tree = "a".repeat(40);
    const { store, server, base, provider } = await boot({
      compareStatus: "diverged",
      treeShas: { mainsha: tree, prodsha: tree },
    });
    const headers = { "Content-Type": "application/json", Origin: base };
    try {
      const res = await hit(`${base}/api/promote`, { method: "POST", headers, body: JSON.stringify({ confirm: "PROMOTE PROD" }) });
      assert.equal(res.status, 409);
      assert.match(JSON.parse(res.text).error, /already in sync/);
      assert.equal(provider.updateRefCalls.length, 0);
    } finally {
      await stop(store, server);
    }
  }
  // not a fast-forward -> 409, no ref update
  {
    const { store, server, base, provider } = await boot({ compareStatus: "diverged" });
    const headers = { "Content-Type": "application/json", Origin: base };
    try {
      const res = await hit(`${base}/api/promote`, { method: "POST", headers, body: JSON.stringify({ confirm: "PROMOTE PROD" }) });
      assert.equal(res.status, 409);
      assert.equal(provider.updateRefCalls.length, 0);
    } finally {
      await stop(store, server);
    }
  }
  // empty + fast-forward + confirmed -> 200, fast-forwards release/prod
  {
    const { store, server, base, provider } = await boot();
    const headers = { "Content-Type": "application/json", Origin: base };
    try {
      const res = await hit(`${base}/api/promote`, { method: "POST", headers, body: JSON.stringify({ confirm: "PROMOTE PROD" }) });
      assert.equal(res.status, 200);
      assert.deepEqual(provider.updateRefCalls, [["release/prod", "mainsha", false]]);
    } finally {
      await stop(store, server);
    }
  }
});

test("promote enforces the delivery contract when configured", async () => {
  const headersFor = (base: string): Record<string, string> =>
    ({ "Content-Type": "application/json", Origin: base });
  const body = JSON.stringify({ confirm: "PROMOTE PROD" });
  const stub = (payload: unknown): string[] =>
    ["node", "-e", `console.log(JSON.stringify(${JSON.stringify(payload)}))`, "--"];

  // failing contract -> 409 with the failing check named, no ref update
  {
    const failing = { pass: false, checks: [
      { check: "beta_drift_clean", pass: false, evidence: "1 unexplained finding" },
      { check: "join_gate_armed", pass: true, evidence: "on" },
    ] };
    const { store, server, base, provider } = await boot({}, { contractCommand: stub(failing) });
    try {
      const res = await hit(`${base}/api/promote`, { method: "POST", headers: headersFor(base), body });
      assert.equal(res.status, 409);
      const parsed = JSON.parse(res.text) as { error: string; checks: unknown[] };
      assert.match(parsed.error, /beta_drift_clean/);
      assert.equal(parsed.checks.length, 2);
      assert.equal(provider.updateRefCalls.length, 0);
    } finally {
      await stop(store, server);
    }
  }
  // passing contract -> promotion proceeds
  {
    const passing = { pass: true, checks: [{ check: "join_gate_armed", pass: true, evidence: "on" }] };
    const { store, server, base, provider } = await boot({}, { contractCommand: stub(passing) });
    try {
      const res = await hit(`${base}/api/promote`, { method: "POST", headers: headersFor(base), body });
      assert.equal(res.status, 200);
      assert.deepEqual(provider.updateRefCalls, [["release/prod", "mainsha", false]]);
    } finally {
      await stop(store, server);
    }
  }
  // garbage output from the contract command -> refuse, never promote
  {
    const { store, server, base, provider } = await boot({}, { contractCommand: ["node", "-e", "console.log('not json')", "--"] });
    try {
      const res = await hit(`${base}/api/promote`, { method: "POST", headers: headersFor(base), body });
      assert.equal(res.status, 409);
      assert.match(JSON.parse(res.text).error, /contract failed/);
      assert.equal(provider.updateRefCalls.length, 0);
    } finally {
      await stop(store, server);
    }
  }
});

test("serves the static page under a strict CSP", async () => {
  const { store, server, base } = await boot();
  try {
    const res = await hit(`${base}/`);
    assert.equal(res.status, 200);
    const csp = String(res.headers["content-security-policy"] ?? "");
    assert.ok(csp.includes("default-src 'self'"));
    assert.equal(csp.includes("unsafe-inline"), false);
  } finally {
    await stop(store, server);
  }
});
