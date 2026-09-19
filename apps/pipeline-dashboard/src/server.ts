// Loopback HTTP + SSE server. The page and its assets are static files; config
// (refresh interval + client spec view) is a JSON endpoint the page fetches, so
// no HTML string injection and no inline scripts — the CSP can stay strict.
import { createServer, type IncomingMessage, type Server, type ServerResponse } from "node:http";
import { readFile } from "node:fs/promises";
import { join } from "node:path";
import type { SnapshotStore } from "./store.ts";
import { clientSpecView, controlBranch, controlWorkflow, triggerDecision } from "./spec.ts";
import { loadPipelineBlocks, setPipelineBlock } from "./blocks.ts";
import { healthzPayload } from "./evaluate.ts";
import { runCommand } from "./command.ts";
import { LOG_POLL_MS, LOG_STREAM_MAX_MS } from "./config.ts";

// The contract does SSH + gh round trips; well beyond the default CMD timeout.
const CONTRACT_TIMEOUT_MS = 120_000;

interface ContractResult {
  pass: boolean;
  checks: Array<{ check: string; pass: boolean; evidence: string }>;
}

// Evaluate the machine-checkable promotion contract for a candidate SHA.
// Returns null when no contract command is configured (bare test boots).
async function evaluateContract(
  options: ServerOptions, candidate: string,
): Promise<ContractResult | null> {
  const argv = options.contractCommand
    ? [...options.contractCommand, candidate]
    : options.repoRoot
      ? ["python3", join(options.repoRoot, "scripts", "verify-delivery.py"),
         "contract", "--json", "--repo", options.repoRoot, "--candidate", candidate]
      : null;
  if (!argv) return null;
  const result = await runCommand(argv, CONTRACT_TIMEOUT_MS);
  // Exit 1 = contract evaluated and failed (stdout still carries the JSON);
  // anything unparseable is reported as a failing contract, never a pass.
  try {
    const parsed = JSON.parse(result.stdout) as ContractResult;
    if (typeof parsed.pass === "boolean" && Array.isArray(parsed.checks)) return parsed;
  } catch {
    // fall through
  }
  return {
    pass: false,
    checks: [{ check: "contract_evaluation", pass: false,
               evidence: (result.error ?? result.stderr ?? "no output").slice(0, 300) }],
  };
}

const CSP = "default-src 'self'; connect-src 'self'; img-src 'self' data:; base-uri 'none'; form-action 'none'";
const STATIC: Record<string, { file: string; type: string }> = {
  "/": { file: "index.html", type: "text/html; charset=utf-8" },
  "/app.js": { file: "app.js", type: "text/javascript; charset=utf-8" },
  "/styles.css": { file: "styles.css", type: "text/css; charset=utf-8" },
};

const sleep = (ms: number): Promise<void> => new Promise((resolve) => setTimeout(resolve, ms));

export interface ServerOptions {
  webDir: string;
  // Where pipeline block state lives on disk. Defaults to the real user-state
  // path (config.BLOCKS_PATH, used when undefined). Tests point it at a temp
  // file so the promote guard reads a known state instead of the operator's
  // live machine state.
  blocksPath?: string;
  // Repo root for the promotion-contract evaluation (scripts/verify-delivery.py).
  // Used to build the default contract command; ignored when contractCommand is set.
  repoRoot?: string;
  // Test seam: full argv evaluating the contract for a candidate SHA appended
  // as the final argument. Must print the contract JSON on stdout. When neither
  // this nor repoRoot is provided, the contract check is skipped (bare test boots).
  contractCommand?: string[];
}

export function createDashboardServer(store: SnapshotStore, options: ServerOptions): Server {
  const blocksPath = options.blocksPath;
  function sendJson(res: ServerResponse, payload: unknown, status = 200): void {
    res.writeHead(status, {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "Content-Security-Policy": CSP,
    });
    res.end(JSON.stringify(payload));
  }

  function sendError(res: ServerResponse, status: number, message: string): void {
    res.writeHead(status, { "Content-Type": "text/plain; charset=utf-8", "Cache-Control": "no-store" });
    res.end(message);
  }

  function sseHead(res: ServerResponse): void {
    res.writeHead(200, {
      "Content-Type": "text/event-stream; charset=utf-8",
      "Cache-Control": "no-store",
      Connection: "keep-alive",
    });
  }

  async function serveStatic(res: ServerResponse, entry: { file: string; type: string }): Promise<void> {
    try {
      const body = await readFile(join(options.webDir, entry.file));
      res.writeHead(200, { "Content-Type": entry.type, "Cache-Control": "no-store", "Content-Security-Policy": CSP });
      res.end(body);
    } catch {
      sendError(res, 404, "not found");
    }
  }

  async function streamSnapshots(req: IncomingMessage, res: ServerResponse): Promise<void> {
    sseHead(res);
    let closed = false;
    req.on("close", () => (closed = true));
    let version = -1;
    while (!closed) {
      const update = await store.waitForUpdate(version, 15_000);
      version = update.version;
      if (closed) break;
      res.write(`data: ${JSON.stringify(update.snapshot)}\n\n`);
    }
    res.end();
  }

  async function streamRunLogs(req: IncomingMessage, res: ServerResponse, runId: string): Promise<void> {
    if (!/^\d+$/.test(runId)) {
      sendError(res, 400, "invalid run id");
      return;
    }
    sseHead(res);
    let closed = false;
    req.on("close", () => (closed = true));
    const deadline = performance.now() + LOG_STREAM_MAX_MS;
    while (!closed && performance.now() < deadline) {
      let complete: boolean;
      let text: string;
      try {
        [complete, text] = await store.provider.runLogs(runId);
      } catch (err) {
        complete = true;
        text = `log fetch failed: ${err instanceof Error ? err.message : String(err)}`;
      }
      if (closed) break;
      res.write(`data: ${JSON.stringify({ text, complete })}\n\n`);
      if (complete) {
        res.end();
        return;
      }
      await sleep(LOG_POLL_MS);
    }
    res.end();
  }

  async function streamServerLog(req: IncomingMessage, res: ServerResponse, laneId: string): Promise<void> {
    // laneId is validated against the spec's lane ids, so no infra (container /
    // ssh host) is ever accepted from the client.
    const lane = store.spec.lanes.find((one) => one.id === laneId);
    if (!lane) {
      sendError(res, 404, "unknown lane");
      return;
    }
    sseHead(res);
    let closed = false;
    req.on("close", () => (closed = true));
    const deadline = performance.now() + LOG_STREAM_MAX_MS;
    let text = "";
    while (!closed && performance.now() < deadline) {
      try {
        [, text] = await store.provider.serverLog(lane.runtime, 400);
      } catch (err) {
        text = `server log failed: ${err instanceof Error ? err.message : String(err)}`;
      }
      if (closed) break;
      res.write(`data: ${JSON.stringify({ text, complete: false })}\n\n`);
      await sleep(LOG_POLL_MS);
    }
    if (!closed) res.write(`data: ${JSON.stringify({ text, complete: true })}\n\n`);
    res.end();
  }

  // Shared guards for the two local write routes: same-origin only, JSON only,
  // small bounded body. Returns the parsed body, or null after sending an error.
  async function readBody(req: IncomingMessage, res: ServerResponse): Promise<Record<string, unknown> | null> {
    // Same-origin only: the request must originate from the page this server
    // itself served (Origin === http(s)://<our host:port>). Blocks cross-site POSTs.
    const host = req.headers.host;
    const origin = req.headers.origin;
    if (!host || !origin || (origin !== `http://${host}` && origin !== `https://${host}`)) {
      sendError(res, 403, "invalid origin");
      return null;
    }
    if (!(req.headers["content-type"] ?? "").startsWith("application/json")) {
      sendError(res, 415, "application/json required");
      return null;
    }
    const length = Number(req.headers["content-length"] ?? "0");
    if (!Number.isFinite(length) || length < 1 || length > 4096) {
      sendError(res, 400, "invalid request size");
      return null;
    }
    const chunks: Buffer[] = [];
    let size = 0;
    for await (const chunk of req) {
      const buffer = chunk as Buffer;
      size += buffer.length;
      if (size > 4096) {
        sendError(res, 400, "body too large");
        return null;
      }
      chunks.push(buffer);
    }
    try {
      const parsed: unknown = JSON.parse(Buffer.concat(chunks).toString("utf-8"));
      if (!parsed || typeof parsed !== "object") throw new Error("body must be an object");
      return parsed as Record<string, unknown>;
    } catch (err) {
      sendError(res, 400, err instanceof Error ? err.message : "invalid json");
      return null;
    }
  }

  async function handleBlock(req: IncomingMessage, res: ServerResponse, stage: string): Promise<void> {
    const body = await readBody(req, res);
    if (body === null) return;
    try {
      const blocked = body.blocked;
      if (typeof blocked !== "boolean") throw new Error("blocked must be a boolean");
      const reason = String(body.reason ?? "").slice(0, 240);
      sendJson(res, setPipelineBlock(stage, blocked, reason, blocksPath, store.spec));
    } catch (err) {
      sendError(res, 400, err instanceof Error ? err.message : String(err));
    }
  }

  async function handleTrigger(req: IncomingMessage, res: ServerResponse, control: string): Promise<void> {
    const body = await readBody(req, res);
    if (body === null) return;
    // Prod stays on the reviewed promote-PR + empty-window path; the denylist is
    // enforced here regardless of what the client sends.
    const decision = triggerDecision(store.spec, control);
    if (!decision.allowed) {
      if (decision.status === 404) sendError(res, 404, decision.error ?? "unknown control");
      else sendJson(res, { ok: false, error: decision.error }, decision.status);
      return;
    }
    try {
      const action = body.action;
      let handle;
      if (action === "rerun") {
        const runId = String(body.run_id ?? "");
        if (!/^\d+$/.test(runId)) throw new Error("rerun requires a numeric run_id");
        handle = await store.provider.rerun(runId);
      } else if (action === "dispatch") {
        const workflow = controlWorkflow(store.spec, control);
        if (!workflow) throw new Error("no workflow is mapped to this control");
        const ref = String(body.ref ?? controlBranch(store.spec, control) ?? "");
        if (!ref) throw new Error("dispatch requires a ref");
        const inputs = body.inputs ?? {};
        if (typeof inputs !== "object" || inputs === null || Array.isArray(inputs)) {
          throw new Error("inputs must be an object");
        }
        const stringInputs: Record<string, string> = {};
        for (const [key, value] of Object.entries(inputs)) stringInputs[String(key)] = String(value);
        handle = await store.provider.dispatch(workflow, ref, stringInputs);
      } else {
        throw new Error("action must be 'rerun' or 'dispatch'");
      }
      sendJson(res, { ok: true, control, run_id: handle.runId, url: handle.url });
    } catch (err) {
      sendJson(res, { ok: false, error: err instanceof Error ? err.message : String(err) }, 400);
    }
  }

  // Guarded promotion of the upstream lane (main) to the downstream lane
  // (release/prod). This is the ONE sanctioned path from the dashboard to prod:
  // it only proceeds when prod is verified empty AND main is a clean fast-forward,
  // behind a typed confirmation. GitHub also rejects a non fast-forward ref update.
  async function handlePromote(req: IncomingMessage, res: ServerResponse): Promise<void> {
    const body = await readBody(req, res);
    if (body === null) return;
    if (body.confirm !== "PROMOTE PROD") {
      sendJson(res, { ok: false, error: "type PROMOTE PROD to confirm" }, 400);
      return;
    }
    const [upstream, downstream] = store.spec.lanes;
    if (!upstream || !downstream) {
      sendJson(res, { ok: false, error: "no promotion lanes configured" }, 400);
      return;
    }
    try {
      const deployControl = downstream.steps.find((step) => step.role === "server" && step.control)?.control;
      if (deployControl && loadPipelineBlocks(blocksPath)[deployControl]?.blocked) {
        sendJson(res, { ok: false, error: `${deployControl} is stopped; start it before promoting` }, 409);
        return;
      }
      const [online] = await store.provider.playerCount(downstream.runtime);
      if (online === null) {
        sendJson(res, { ok: false, error: "cannot confirm prod is empty" }, 409);
        return;
      }
      if (online > 0) {
        sendJson(res, { ok: false, error: `prod is not empty (${online} online)` }, 409);
        return;
      }
      const headSha = await store.provider.refSha(upstream.desired.ref);
      const baseSha = await store.provider.refSha(downstream.desired.ref);
      if (headSha === baseSha) {
        sendJson(res, { ok: false, error: "already in sync" }, 409);
        return;
      }
      // Squash promotion rewrites commit IDs without changing the deployed
      // files; identical trees mean there is nothing to promote (mirrors
      // collectPromotion's source-equality rule).
      const [headMeta, baseMeta] = await Promise.all([
        store.provider.commitMeta(headSha),
        store.provider.commitMeta(baseSha),
      ]);
      if (headMeta.treeSha && headMeta.treeSha === baseMeta.treeSha) {
        sendJson(res, { ok: false, error: "already in sync (identical source tree)" }, 409);
        return;
      }
      const comparison = await store.provider.compare(baseSha, headSha);
      if (comparison.status !== "ahead") {
        sendJson(res, { ok: false, error: `not a fast-forward of ${downstream.desired.branch} (${comparison.status ?? "unknown"})` }, 409);
        return;
      }
      // THE promotion contract (scripts/verify-delivery.py): every check must
      // pass before the ref moves. The gates above stay layered on top.
      const contract = await evaluateContract(options, headSha);
      if (contract && !contract.pass) {
        const failing = contract.checks.filter((check) => !check.pass);
        sendJson(res, {
          ok: false,
          error: `promotion contract failed: ${failing.map((check) => check.check).join(", ")}`,
          checks: contract.checks,
        }, 409);
        return;
      }
      await store.provider.updateRef(downstream.desired.branch, headSha, false);
      sendJson(res, { ok: true, target: downstream.desired.branch, sha: headSha });
    } catch (err) {
      sendJson(res, { ok: false, error: err instanceof Error ? err.message : String(err) }, 400);
    }
  }

  // Submit an approving review on a PR. Same-origin + a typed confirmation; the
  // owner acting here on their own machine is the owner-approval gate.
  async function handlePrApprove(req: IncomingMessage, res: ServerResponse, prNumber: number): Promise<void> {
    const body = await readBody(req, res);
    if (body === null) return;
    if (body.confirm !== "APPROVE") {
      sendJson(res, { ok: false, error: "type APPROVE to confirm" }, 400);
      return;
    }
    try {
      await store.provider.approvePr(prNumber);
      sendJson(res, { ok: true, number: prNumber });
    } catch (err) {
      sendJson(res, { ok: false, error: err instanceof Error ? err.message : String(err) }, 400);
    }
  }

  // Squash-merge a PR into main. The CI-green + clean-mergeable + base-main rails
  // are enforced HERE against freshly fetched PR state, not just the UI, so a
  // stale page or a hand-crafted request can never merge a red or conflicting PR.
  async function handlePrMerge(req: IncomingMessage, res: ServerResponse, prNumber: number): Promise<void> {
    const body = await readBody(req, res);
    if (body === null) return;
    if (body.confirm !== `MERGE ${prNumber}`) {
      sendJson(res, { ok: false, error: `type MERGE ${prNumber} to confirm` }, 400);
      return;
    }
    try {
      const pr = (await store.provider.listOpenPrs()).find((one) => one.number === prNumber);
      if (!pr) {
        sendJson(res, { ok: false, error: "PR not found or not open" }, 404);
        return;
      }
      if (pr.baseRef !== "main") {
        sendJson(res, { ok: false, error: `only PRs into main merge here (base ${pr.baseRef})` }, 409);
        return;
      }
      if (pr.isDraft) {
        sendJson(res, { ok: false, error: "PR is a draft" }, 409);
        return;
      }
      if (pr.ciRollup !== "OK") {
        sendJson(res, { ok: false, error: `CI is not green (${pr.ciRollup})` }, 409);
        return;
      }
      if (pr.mergeable !== "MERGEABLE") {
        sendJson(res, { ok: false, error: `not cleanly mergeable (${pr.mergeable})` }, 409);
        return;
      }
      await store.provider.mergePr(prNumber);
      sendJson(res, { ok: true, number: prNumber });
    } catch (err) {
      sendJson(res, { ok: false, error: err instanceof Error ? err.message : String(err) }, 400);
    }
  }

  async function handle(req: IncomingMessage, res: ServerResponse): Promise<void> {
    const url = new URL(req.url ?? "/", "http://localhost");
    const path = url.pathname;
    if (req.method === "GET") {
      const asset = STATIC[path];
      if (asset) return serveStatic(res, asset);
      if (path === "/api/config") {
        return sendJson(res, { refreshSeconds: store.refreshSeconds, spec: clientSpecView(store.spec) });
      }
      if (path === "/api/status") return sendJson(res, store.snapshot());
      if (path === "/api/healthz") {
        const [payload, status] = healthzPayload(
          store.secondsSinceUpdate(),
          store.refreshSeconds,
          store.snapshot().generatedAt,
        );
        return sendJson(res, payload, status);
      }
      if (path === "/api/stream") return streamSnapshots(req, res);
      if (path.startsWith("/api/logs/")) return streamRunLogs(req, res, path.slice("/api/logs/".length));
      if (path.startsWith("/api/serverlog/")) return streamServerLog(req, res, path.slice("/api/serverlog/".length));
      return sendError(res, 404, "not found");
    }
    if (req.method === "POST") {
      if (path.startsWith("/api/blocks/")) return handleBlock(req, res, path.slice("/api/blocks/".length));
      if (path.startsWith("/api/trigger/")) return handleTrigger(req, res, path.slice("/api/trigger/".length));
      if (path === "/api/promote") return handlePromote(req, res);
      if (path.startsWith("/api/pr/")) {
        const [numStr = "", verb = ""] = path.slice("/api/pr/".length).split("/");
        const prNumber = Number(numStr);
        if (!Number.isInteger(prNumber) || prNumber <= 0) return sendError(res, 400, "invalid pr number");
        if (verb === "approve") return handlePrApprove(req, res, prNumber);
        if (verb === "merge") return handlePrMerge(req, res, prNumber);
        return sendError(res, 404, "not found");
      }
      return sendError(res, 404, "not found");
    }
    return sendError(res, 405, "method not allowed");
  }

  return createServer((req, res) => {
    handle(req, res).catch((err) => {
      if (!res.headersSent) sendError(res, 500, err instanceof Error ? err.message : "internal error");
      else res.end();
    });
  });
}
