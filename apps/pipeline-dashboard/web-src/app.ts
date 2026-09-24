// Frontend for the pipeline dashboard. Config (refresh interval + client spec)
// comes from /api/config; data arrives over /api/stream. All interaction is wired
// through one delegated click listener reading data-* attributes — no inline
// handlers, so the page needs no 'unsafe-inline' and a malformed title can never
// break a handler.

// ---- shapes (mirror the server's /api/status + /api/config) ---------------
type Status = "OK" | "WAITING" | "DEPLOYING" | "WARN" | "BLOCKED" | "FAIL" | "UNKNOWN" | "LIVE";
interface ClientStep { kind: string; title: string; display?: string; control?: string; role?: string }
interface ClientLane { id: string; title: string; refName: string; desiredKey: string; ref: string; steps: ClientStep[] }
interface ClientSpec { lanes: ClientLane[]; promotion: { label: string }; triggerDenylist: string[] }

interface Desired { sha: string | null; version: string | null; title: string | null; committedAt: string | null }
interface Stage {
  name: string; status: Status; reason: string; url: string | null; headSha: string | null;
  branch: string; commitTitle: string | null; updatedAt: string | null; active: boolean; runId: string | null;
}
interface ControlledStage extends Stage { runnerReason: string; blocked: boolean }
interface Runtime { status: string; summary: string; startedAt: string | null; health: string | null }
interface Players { online: number | null; max: number | null; error: string | null }
interface SparkWindow { s5: number | null; s10: number | null; m1: number | null; m5: number | null; m15: number | null }
interface SparkTick { min: number | null; med: number | null; p95: number | null; max: number | null }
interface SparkCpu { s10: number | null; m1: number | null; m15: number | null }
interface SparkMetrics {
  tps: SparkWindow; tick10s: SparkTick; tick1m: SparkTick;
  cpuSystem: SparkCpu; cpuProcess: SparkCpu; sampledAt: string | null; error: string | null;
}
interface PerfSample { t: string; tps: number | null; med: number | null; p95: number | null; cpu: number | null }
interface ServerPerformance {
  status: Status; reason: string; mspt: number | null; tps: number | null;
  msptByDim: Record<string, number>; cpuPct: number | null;
  memUsedMb: number | null; memLimitMb: number | null; entityCount: number | null;
  topEntities: Array<{ id: string; count: number }>;
  stalls: number | null; farChunk: number | null; msptHistory: number[];
  spark?: SparkMetrics | null; history?: PerfSample[]; error: string | null;
}
interface DeployProgress {
  started_at?: string; phase?: string; phase_at?: string;
  phases?: Array<{ name: string; at: string }>;
  workflow?: { run_id?: number | string; url?: string };
}
interface Server {
  status?: Status; reason?: string; active?: boolean; desired?: Desired;
  deployed?: { sha: string | null; version: string | null; dirty: boolean | null;
               durationSeconds?: number | null };
  runtime?: Runtime; players?: Players; observedAt?: string; performance?: ServerPerformance;
  progress?: DeployProgress | null;
}
interface PullRequest {
  number: number; title: string; author: string; headRef: string; baseRef: string;
  mergeable: string; reviewDecision: string; ciRollup: Status;
  changedFiles: number; additions: number; deletions: number; isDraft: boolean; url: string;
}
interface Client {
  status?: Status; reason?: string; active?: boolean; desired?: Desired;
  published?: { sha: string | null; version: string | null; packTomlSha256: string | null };
  packUrl?: { url: string; ok: boolean; error: string | null };
  markerUrl?: { url: string; ok: boolean; error: string | null; summary: string | null };
}
interface Runner { name: string | null; status: string | null; busy: boolean; labels: string[] }
interface BlockEntry { blocked: boolean; reason: string }
interface StagedCommit { sha: string; pr: number | null; title: string }
interface Promotion { behindBy: number | null; inSync: boolean | null; status?: string; error?: string | null; staged?: StagedCommit[] }
interface CheckRun {
  runId: string | null; workflow: string; branch: string; headSha: string | null;
  status: string; conclusion: string | null; event: string; updatedAt: string | null; url: string | null;
}
interface Snapshot {
  generatedAt: string;
  overall: { status: Status; reason: string; active: boolean };
  desired: Record<string, Desired>;
  promotion: Promotion;
  pipeline: { stages: Stage[] };
  checks: CheckRun[];
  pulls: PullRequest[];
  runners: { items: Runner[]; stages: Record<string, { status: Status; reason: string }> };
  controls: { blocks: Record<string, BlockEntry> };
  servers: Record<string, Server>;
  clients: Record<string, Client>;
  errors: string[];
}

// ---- config + module state -------------------------------------------------
let SPEC: ClientSpec = { lanes: [], promotion: { label: "" }, triggerDenylist: [] };
let REFRESH_SECONDS = 3;
let STALE_AFTER = 30;
let currentData: Snapshot | null = null;
let consoleStream: EventSource | null = null;

const ORIGIN = window.location.origin;
const LABELS: Record<string, string> = {
  OK: "On target", WAITING: "Waiting", DEPLOYING: "Deploying", WARN: "Attention",
  BLOCKED: "Blocked", FAIL: "Failed", UNKNOWN: "Not verified", LIVE: "Running",
};

// ---- small helpers ---------------------------------------------------------
const el = (id: string): HTMLElement => {
  const node = document.getElementById(id);
  if (!node) throw new Error(`missing #${id}`);
  return node;
};
const fmt = (value: unknown): string => (value === null || value === undefined ? "-" : String(value));
const shortSha = (value: string | null): string => (value ? value.slice(0, 7) : "-");
const esc = (value: unknown): string =>
  String(value ?? "").replace(/[&<>"']/g, (c) =>
    ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c] ?? c);
const badge = (status: string): string => `<span class="badge status-${status}">${LABELS[status] ?? status}</span>`;
const canTrigger = (control: string | undefined): boolean =>
  Boolean(control) && !SPEC.triggerDenylist.includes(control as string);
const severityRank = (status: string): number =>
  ({ OK: 0, WAITING: 0, LIVE: 0, DEPLOYING: 0, WARN: 1, UNKNOWN: 2, BLOCKED: 3, FAIL: 4 })[status] ?? 2;
function displayStatus(entity: { status?: string; active?: boolean }): string {
  if (entity.status === "BLOCKED") return "BLOCKED";
  return entity.active ? "LIVE" : entity.status ?? "UNKNOWN";
}
function relTime(iso: string | null): string | null {
  if (!iso) return null;
  const t = Date.parse(iso);
  if (Number.isNaN(t)) return null;
  const s = Math.max(0, Math.round((Date.now() - t) / 1000));
  if (s < 60) return `${s}s ago`;
  const m = Math.round(s / 60);
  if (m < 60) return `${m}m ago`;
  const h = Math.round(m / 60);
  if (h < 48) return `${h}h ago`;
  return `${Math.round(h / 24)}d ago`;
}
const upTime = (iso: string | null | undefined): string | null => {
  const r = relTime(iso ?? null);
  return r ? `up ${r.replace(" ago", "")}` : null;
};

// ---- data logic ------------------------------------------------------------
const emptyStage = (name: string): Stage => ({
  name, status: "UNKNOWN", reason: "stage unavailable", url: null, headSha: null,
  branch: "", commitTitle: null, updatedAt: null, active: false, runId: null,
});
const stageByName = (data: Snapshot, name: string): Stage =>
  data.pipeline.stages.find((stage) => stage.name === name) ?? emptyStage(name);

function controlledStage(data: Snapshot, name: string, controlId: string): ControlledStage {
  const stage = stageByName(data, name);
  const block = data.controls.blocks[controlId];
  const runners = data.runners.stages[controlId];
  const runnerReason = runners ? runners.reason : "runner state unavailable";
  if (block && block.blocked) {
    return { ...stage, status: "BLOCKED", reason: block.reason || "manually blocked", runnerReason, active: false, blocked: true };
  }
  if (!stage.active && runners && runners.status === "FAIL" && !["OK", "FAIL"].includes(stage.status)) {
    return { ...stage, status: runners.status, reason: runners.reason, runnerReason, blocked: false };
  }
  return { ...stage, runnerReason, blocked: false };
}
function effectiveServer(server: Server, deployStage: ControlledStage): Server {
  if (server.status === "DEPLOYING") return server;
  if (deployStage.status === "WAITING" && server.status !== "FAIL") {
    return { ...server, status: "WAITING", reason: deployStage.reason, active: false };
  }
  return server;
}
function effectiveClient(client: Client, publishStage: ControlledStage): Client {
  if (["BLOCKED", "WAITING"].includes(publishStage.status) || publishStage.active) {
    return { ...client, status: publishStage.status, reason: publishStage.reason, active: publishStage.active };
  }
  return client;
}
function laneControlStages(data: Snapshot, lane: ClientLane): Record<string, ControlledStage> {
  const byRole: Record<string, ControlledStage> = {};
  for (const step of lane.steps) {
    if (step.control && step.role && step.display) byRole[step.role] = controlledStage(data, step.display, step.control);
  }
  return byRole;
}
function laneEffective(data: Snapshot, lane: ClientLane): { server: Server; client: Client } {
  const roleStage = laneControlStages(data, lane);
  const server = data.servers[lane.id] ?? {};
  const client = data.clients[lane.id] ?? {};
  return {
    server: roleStage.server ? effectiveServer(server, roleStage.server) : server,
    client: roleStage.client ? effectiveClient(client, roleStage.client) : client,
  };
}
function collectControlledStages(data: Snapshot): ControlledStage[] {
  const stages: ControlledStage[] = [];
  for (const lane of SPEC.lanes) {
    for (const step of lane.steps) {
      if (step.control && step.display) stages.push(controlledStage(data, step.display, step.control));
    }
  }
  return stages;
}

// ---- node model + rail -----------------------------------------------------
type NodeState = "done" | "active" | "failed" | "pending" | "warn" | "blocked";
interface Action {
  type: "console" | "serverlog" | "rerun" | "block";
  runId?: string; laneId?: string; title?: string; control?: string; controlId?: string; blocked?: boolean;
}
interface NodeModel { idx: string; name: string; state: NodeState; stat: string; chips: string[]; actions: Action[]; href?: string | null }

function nodeState(entity: { status?: string; active?: boolean; blocked?: boolean }): NodeState {
  if (!entity || !entity.status) return "pending";
  if (entity.blocked) return "blocked";
  if (entity.active) return "active";
  switch (entity.status) {
    case "OK": return "done";
    case "FAIL": return "failed";
    case "BLOCKED": return "blocked";
    case "WARN": return "warn";
    default: return "pending";
  }
}
function runnersChip(stage: ControlledStage): string | null {
  const reason = stage.runnerReason || "";
  const match = reason.match(/([0-9]+) of ([0-9]+)/);
  if (match) return `runners ${match[1]}/${match[2]}`;
  if (/offline/.test(reason)) return "runners offline";
  if (/busy/.test(reason)) return "runners busy";
  return null;
}
function stageStat(role: string | undefined, stage: ControlledStage): string {
  if (stage.blocked) return "stopped";
  if (stage.active) return role === "server" ? "deploying" : "running";
  switch (stage.status) {
    case "OK": return role === "server" ? "deployed" : "passed";
    case "WAITING": return "waiting";
    case "FAIL": return stage.reason || "failed";
    case "WARN": return stage.reason || "attention";
    default: return stage.reason || "not verified";
  }
}
function serverStat(effServer: Server, server: Server): string {
  if (effServer.status === "WAITING" && effServer.reason) return effServer.reason;
  const summary = server.runtime?.summary;
  return summary ? summary.replace(" / ", " - ") : effServer.reason || "runtime unknown";
}
function clientStat(effClient: Client): string {
  if (effClient.active) return "publishing";
  switch (effClient.status) {
    case "OK": return "published";
    case "BLOCKED": return "stopped";
    case "WAITING": return "waiting";
    case "FAIL": return effClient.reason || "pack unreachable";
    default: return effClient.reason || "not verified";
  }
}
function stageActions(step: ClientStep, stage: ControlledStage): Action[] {
  const actions: Action[] = [];
  if (stage.runId) actions.push({ type: "console", runId: stage.runId, title: step.title });
  if (stage.runId && canTrigger(step.control)) actions.push({ type: "rerun", control: step.control, runId: stage.runId });
  if (step.control) actions.push({ type: "block", controlId: step.control, blocked: stage.blocked });
  return actions;
}
function buildNodes(data: Snapshot, lane: ClientLane): NodeModel[] {
  const desired = data.desired[lane.desiredKey] ?? { sha: null, version: null, title: null, committedAt: null };
  const roleStage = laneControlStages(data, lane);
  const server = data.servers[lane.id] ?? {};
  const client = data.clients[lane.id] ?? {};
  const effServer = roleStage.server ? effectiveServer(server, roleStage.server) : server;
  const effClient = roleStage.client ? effectiveClient(client, roleStage.client) : client;
  const players = server.players ?? { online: null, max: null, error: null };
  const online = players.online;
  const known = typeof online === "number";
  const nodes: NodeModel[] = [];
  lane.steps.forEach((step, index) => {
    const idx = String(index + 1).padStart(2, "0");
    if (step.kind === "source") {
      const chips: string[] = [];
      if (desired.version) chips.push(desired.version);
      const committed = relTime(desired.committedAt);
      if (committed) chips.push(committed);
      nodes.push({ idx, name: step.title, state: desired.sha ? "done" : "pending",
        stat: `<span class="mono">${esc(lane.ref)} - ${shortSha(desired.sha)}</span>`, chips, actions: [] });
    } else if (step.kind === "stage" && step.role) {
      const stage = roleStage[step.role];
      if (!stage) return;
      const state = nodeState(stage);
      const chips: string[] = [];
      // Runner availability only matters while a stage is trying to run. On a
      // done/failed stage it is stale noise — the runner may be busy with an
      // unrelated PR check, which would misread as "this stage is stuck".
      if (state === "pending" || state === "active") {
        const runners = runnersChip(stage);
        if (runners) chips.push(runners);
      }
      const ran = relTime(stage.updatedAt);
      if (ran) chips.push(ran);
      nodes.push({ idx, name: step.title, state, stat: stageStat(step.role, stage), chips, href: stage.url, actions: stageActions(step, stage) });
    } else if (step.kind === "server") {
      const chips: string[] = [];
      if (known) chips.push(`${online} online`);
      const up = upTime(server.runtime?.startedAt);
      if (up) chips.push(up);
      nodes.push({ idx, name: step.title, state: nodeState(effServer), stat: serverStat(effServer, server), chips,
        actions: [{ type: "serverlog", laneId: lane.id, title: `${lane.title} server` }] });
    } else if (step.kind === "client" && step.role) {
      const stage = roleStage[step.role];
      nodes.push({ idx, name: step.title, state: nodeState(effClient), stat: clientStat(effClient),
        href: stage ? stage.url : null, chips: effClient.status === "OK" ? ["in sync"] : [],
        actions: stage ? stageActions(step, stage) : [] });
    } else if (step.kind === "players") {
      const reachable = Boolean(client.packUrl?.ok);
      nodes.push({ idx, name: step.title, state: reachable ? "done" : "failed",
        stat: known ? (online > 0 ? `${online} online` : "nobody online") : "count unavailable",
        chips: known ? [`${online} / ${players.max}`] : [],
        actions: [{ type: "serverlog", laneId: lane.id, title: `${lane.title} server` }] });
    }
  });
  return nodes;
}
function renderActions(actions: Action[]): string {
  if (!actions.length) return "";
  const buttons = actions.map((a) => {
    if (a.type === "console") return `<button class="btn" data-action="console" data-run-id="${esc(a.runId)}" data-title="${esc(a.title)}">Console</button>`;
    if (a.type === "serverlog") return `<button class="btn primary" data-action="serverlog" data-lane="${esc(a.laneId)}" data-title="${esc(a.title)}">Server log</button>`;
    if (a.type === "rerun") return `<button class="btn" data-action="rerun" data-control="${esc(a.control)}" data-run-id="${esc(a.runId)}">Re-run</button>`;
    return `<button class="btn ${a.blocked ? "danger" : ""}" data-action="block" data-control="${esc(a.controlId)}" data-blocked="${a.blocked ? "true" : "false"}">${a.blocked ? "Start" : "Stop"}</button>`;
  }).join("");
  return `<div class="actions">${buttons}</div>`;
}
function chipClass(chip: string): string {
  if (/online/.test(chip)) return "chip online";
  if (/live|now/.test(chip)) return "chip live";
  if (/runners|ago|up |^[0-9]/.test(chip)) return "chip time";
  return "chip";
}
function renderNode(model: NodeModel): string {
  const chips = model.chips.map((c) => `<span class="${chipClass(c)}">${esc(c)}</span>`).join("");
  const name = model.href ? `<a class="node-link" href="${esc(model.href)}">${esc(model.name)}</a>` : esc(model.name);
  return `<div class="card ${model.state}">
    <div class="card-top"><span class="idx">${model.idx}</span><span class="statedot sd-${model.state}"></span></div>
    <h3>${name}</h3>
    <div class="stat state-${model.state}">${model.stat}</div>
    <div class="chips">${chips}</div>
    ${renderActions(model.actions)}
  </div>`;
}
function linkClass(state: NodeState): string {
  if (state === "done") return "full";
  if (state === "active") return "flow";
  if (state === "failed") return "fail";
  return "";
}
function tokenIndex(states: NodeState[]): number {
  let index = states.indexOf("active");
  if (index < 0) index = states.indexOf("failed");
  if (index < 0) states.forEach((s, i) => { if (s === "done") index = i; });
  return index < 0 ? 0 : index;
}
function tokenHtml(sha: string | null, state: NodeState): string {
  if (state === "active") return `<div class="token">${shortSha(sha)} &#9656; here</div>`;
  if (state === "failed") return `<div class="token fail">${shortSha(sha)} &#10005; stuck</div>`;
  return `<div class="token deployed">${shortSha(sha)} deployed</div>`;
}
function laneStateSummary(data: Snapshot, lane: ClientLane, states: NodeState[]): { status: Status; desc: string } {
  const eff = laneEffective(data, lane);
  const roleStage = laneControlStages(data, lane);
  const entities: Array<{ status?: string; reason?: string }> = [eff.server, eff.client, ...Object.values(roleStage)];
  if (states.includes("active")) return { status: "LIVE", desc: `${lane.title} deploy in progress` };
  let worst: Status = "OK";
  let reason = "in sync";
  for (const entity of entities) {
    if (entity.status && severityRank(entity.status) > severityRank(worst)) {
      worst = entity.status as Status;
      reason = entity.reason ?? reason;
    }
  }
  return { status: worst, desc: reason };
}
function renderLane(data: Snapshot, lane: ClientLane): string {
  const desired = data.desired[lane.desiredKey] ?? { sha: null, version: null, title: null, committedAt: null };
  const nodes = buildNodes(data, lane);
  const states = nodes.map((n) => n.state);
  const ti = tokenIndex(states);
  const summary = laneStateSummary(data, lane, states);
  const laneCls = summary.status === "LIVE" ? "is-run" : summary.status === "FAIL" ? "is-fail" : "";
  let rail = "";
  nodes.forEach((node, i) => {
    const token = i === ti ? tokenHtml(desired.sha, states[ti] ?? "pending") : "";
    rail += `<div class="node">${token}${renderNode(node)}</div>`;
    if (i < nodes.length - 1) rail += `<div class="link ${linkClass(states[i + 1] ?? "pending")}"><span class="line"></span><span class="chev"></span></div>`;
  });
  return `<article class="lane ${laneCls}">
    <header class="lane-head">
      <div class="lane-title"><h2>${esc(lane.title)}</h2><span>${esc(lane.refName)}</span></div>
      <div class="release"><div class="commit">${esc(fmt(desired.title))}</div>
        <div class="ref">${shortSha(desired.sha)} &middot; <b>${esc(fmt(desired.version))}</b></div></div>
    </header>
    <div class="lane-state"><span class="badge status-${summary.status}">${LABELS[summary.status] ?? summary.status}</span>
      <span class="lane-desc">${esc(summary.desc)}</span></div>
    <div class="lane-scroll"><div class="rail">${rail}</div></div>
  </article>`;
}
type GateMode = "promote" | "synced" | "unverified";
function gate(mode: GateMode, title: string, sub: string, extra = ""): string {
  const synced = mode === "synced";
  const button = mode === "promote"
    ? `<button class="btn promote" data-action="promote">Promote main to prod</button>`
    : `<button class="btn promote" disabled>${synced ? "Nothing to promote" : "Promote main to prod"}</button>`;
  return `<div class="promotion"><div class="gate ${synced ? "synced" : ""}">
    <span class="gate-icon">&darr;</span>
    <div class="gate-body"><div class="gate-title">${title}</div><div class="gate-sub">${sub}</div></div>
    ${button}
  </div>${extra}</div>`;
}
// The promote manifest: the commits staged on main but not yet on prod.
function renderStaged(staged: StagedCommit[]): string {
  if (!staged.length) return "";
  const rows = staged.map((c) => {
    const tag = c.pr !== null
      ? `<a class="staged-pr" href="https://github.com/mzalea/new-haven/pull/${c.pr}">#${c.pr}</a>`
      : `<span class="staged-pr none">${esc(c.sha)}</span>`;
    return `<li>${tag}<span class="staged-title">${esc(c.title)}</span></li>`;
  }).join("");
  return `<details class="staged" open>
    <summary>Staged for prod &middot; <b>${staged.length}</b> commit${staged.length === 1 ? "" : "s"}</summary>
    <ol class="staged-list">${rows}</ol>
  </details>`;
}
function renderPromotion(data: Snapshot): string {
  const promotion = data.promotion;
  const behind = promotion.behindBy;
  if (promotion.error || behind === null || behind === undefined) {
    return gate("unverified", "Promotion", "drift unknown");
  }
  if (promotion.inSync === true) {
    return gate("synced", "Production is up to date", "source matches main &middot; <b>0 pending changes</b>");
  }
  if (promotion.status !== "ahead" || behind === 0) {
    return gate("unverified", "Promotion &mdash; review needed", "source differs or equality is unverified; review the branch comparison");
  }
  return gate("promote", "Promotion &mdash; changes pending",
    `prod is <b>${behind} behind main</b> &middot; promote when empty`,
    renderStaged(promotion.staged ?? []));
}

// ---- pull request checks ---------------------------------------------------
type CheckState = "running" | "queued" | "passed" | "failed" | "cancelled";
function checkState(check: CheckRun): CheckState {
  if (check.status === "in_progress") return "running";
  if (["queued", "waiting", "pending", "requested"].includes(check.status)) return "queued";
  if (check.status !== "completed") return "queued";
  if (check.conclusion === "success") return "passed";
  if (check.conclusion === "cancelled" || check.conclusion === "skipped") return "cancelled";
  return "failed";
}
function renderCheckRow(check: CheckRun): string {
  const state = checkState(check);
  const dot = { running: "sd-active", queued: "sd-pending", passed: "sd-done", failed: "sd-failed", cancelled: "sd-pending" }[state];
  const when = relTime(check.updatedAt);
  const label = state === "failed" || state === "cancelled" ? check.conclusion || state : state;
  const action = check.runId
    ? `<button class="btn" data-action="console" data-run-id="${esc(check.runId)}" data-title="${esc(`${check.branch} CI`)}">Console</button>`
    : check.url
      ? `<a class="btn" href="${esc(check.url)}">open</a>`
      : "";
  return `<div class="check check-${state}">
    <span class="statedot ${dot}"></span>
    <span class="check-branch mono">${esc(check.branch)}</span>
    <span class="check-wf">${esc(check.workflow)}</span>
    <span class="check-meta mono">${shortSha(check.headSha)}${when ? ` &middot; ${when}` : ""}</span>
    <span class="check-state check-state-${state}">${esc(label)}</span>
    ${action}
  </div>`;
}
function renderChecks(data: Snapshot): string {
  const checks = data.checks ?? [];
  // Only what you'd act on gets a row: in-flight or broken. Passing branches are
  // summarized in the header so a wall of green never crowds out the signal.
  const shown = checks.filter((check) => checkState(check) !== "passed");
  const running = shown.filter((check) => ["running", "queued"].includes(checkState(check))).length;
  const failing = shown.filter((check) => ["failed", "cancelled"].includes(checkState(check))).length;
  const passing = checks.length - shown.length;
  const parts: string[] = [];
  if (running) parts.push(`${running} running`);
  if (failing) parts.push(`<span class="checks-bad">${failing} failing</span>`);
  if (passing) parts.push(`${passing} passing`);
  const summary = parts.length ? parts.join(" &middot; ") : "no open checks";
  const rows = shown.length ? `<div class="checks-list">${shown.map(renderCheckRow).join("")}</div>` : "";
  return `<div class="checks-head"><span class="checks-title">Pull request checks</span><span class="checks-count">${summary}</span></div>${rows}`;
}

// ---- server performance ----------------------------------------------------
// A single polyline sparkline of recent mspt, coloured by the latest sample.
function sparkline(values: number[], warn = 25, fail = 50): string {
  if (values.length < 2) return "";
  const w = 120;
  const h = 26;
  const max = Math.max(fail, ...values);
  const span = max || 1;
  const points = values
    .map((value, index) => {
      const x = (index / (values.length - 1)) * w;
      const y = h - (value / span) * h;
      return `${x.toFixed(1)},${y.toFixed(1)}`;
    })
    .join(" ");
  const last = values[values.length - 1] ?? 0;
  const cls = last > fail ? "spark-fail" : last > warn ? "spark-warn" : "spark-ok";
  return `<svg class="spark ${cls}" viewBox="0 0 ${w} ${h}" preserveAspectRatio="none" aria-hidden="true"><polyline points="${esc(points)}"/></svg>`;
}
const n1 = (v: number | null | undefined): string => (v === null || v === undefined ? "–" : v.toFixed(1));
const pct0 = (v: number | null | undefined): string => (v === null || v === undefined ? "–" : `${v.toFixed(0)}%`);

// Series for the sparkline: prefer the persisted 95%ile trail (spikes show), then
// median, then the in-RAM instant-mspt ring so something draws before spark replies.
function perfSeries(perf: ServerPerformance): number[] {
  const history = perf.history ?? [];
  const p95 = history.map((s) => s.p95).filter((v): v is number => v !== null);
  if (p95.length >= 2) return p95;
  const med = history.map((s) => s.med).filter((v): v is number => v !== null);
  if (med.length >= 2) return med;
  return perf.msptHistory;
}

// Spark's rolling windows: the headline row for tick health. Empty when spark
// hasn't reported (fresh boot / unreachable) so the card still renders the rest.
function sparkRows(spark: SparkMetrics | null | undefined): string {
  if (!spark || spark.error) return "";
  const t = spark.tick10s;
  return `<div class="spark-rows">
    <div class="spark-row"><span class="spark-k">TPS</span><span class="spark-v">${n1(spark.tps.m1)} <i>1m</i> &middot; ${n1(spark.tps.m5)} <i>5m</i> &middot; ${n1(spark.tps.m15)} <i>15m</i></span></div>
    <div class="spark-row"><span class="spark-k">tick ms</span><span class="spark-v">${n1(t.med)} <i>med</i> &middot; ${n1(t.p95)} <i>95%</i> &middot; ${n1(t.max)} <i>max</i> <small>(10s)</small></span></div>
    <div class="spark-row"><span class="spark-k">CPU</span><span class="spark-v">${pct0(spark.cpuProcess.m1)} <i>proc</i> &middot; ${pct0(spark.cpuSystem.m1)} <i>sys</i> <small>(1m)</small></span></div>
  </div>`;
}

function perfCard(title: string, perf: ServerPerformance | undefined): string {
  if (!perf) {
    return `<div class="perf-card"><div class="perf-head"><h3>${esc(title)}</h3>${badge("UNKNOWN")}</div><div class="perf-none">metrics unavailable</div></div>`;
  }
  const state = nodeState({ status: perf.status });
  const gib = (mb: number): string => (mb / 1024).toFixed(1);
  const chips: string[] = [];
  if (perf.cpuPct !== null) chips.push(`<span class="chip">CPU ${perf.cpuPct.toFixed(0)}% &middot; ${(perf.cpuPct / 100).toFixed(1)} cores</span>`);
  if (perf.memUsedMb !== null && perf.memLimitMb !== null) chips.push(`<span class="chip">heap ${gib(perf.memUsedMb)}/${gib(perf.memLimitMb)} GiB</span>`);
  if (perf.entityCount !== null) chips.push(`<span class="chip">${perf.entityCount} entities</span>`);
  if (perf.stalls) chips.push(`<span class="chip perf-bad">${perf.stalls} stalls</span>`);
  if (perf.farChunk) chips.push(`<span class="chip perf-bad">${perf.farChunk} far-chunk</span>`);
  const dims = Object.entries(perf.msptByDim)
    .map(([dim, ms]) => `<span class="perf-dim">${esc(dim)} <b>${ms.toFixed(1)}</b></span>`)
    .join("");
  const top = perf.topEntities
    .slice(0, 5)
    .map((e) => `<li><span class="mono">${esc(e.id)}</span><b>${e.count}</b></li>`)
    .join("");
  const source = perf.spark && !perf.spark.error ? "spark" : "neoforge";
  const headline = perf.mspt !== null
    ? `<span class="perf-mspt">${perf.mspt.toFixed(1)}<small>ms/tick</small></span><span class="perf-tps">${perf.tps !== null ? perf.tps.toFixed(1) : "-"} TPS</span><span class="perf-src">${source}</span>`
    : `<span class="perf-none">${esc(perf.error ?? perf.reason)}</span>`;
  return `<div class="perf-card state-${state}">
    <div class="perf-head"><h3>${esc(title)}</h3>${badge(perf.status)}</div>
    <div class="perf-headline">${headline}${sparkline(perfSeries(perf))}</div>
    ${sparkRows(perf.spark)}
    ${dims ? `<div class="perf-dims">${dims}</div>` : ""}
    <div class="chips">${chips.join("")}</div>
    ${top ? `<details class="perf-top"><summary>top tickers</summary><ul>${top}</ul></details>` : ""}
  </div>`;
}
function renderPerformance(data: Snapshot): string {
  const cards = SPEC.lanes.map((lane) => perfCard(lane.title, data.servers[lane.id]?.performance)).join("");
  return `<div class="perf-head-row"><h2>Server performance</h2><span class="eyebrow">live tick health</span></div><div class="perf-grid">${cards}</div>`;
}

// ---- pull requests (approve / merge) ---------------------------------------
function renderPrCard(pr: PullRequest): string {
  const canMerge = pr.ciRollup === "OK" && pr.mergeable === "MERGEABLE" && !pr.isDraft && pr.baseRef === "main";
  const reviewChip = pr.reviewDecision
    ? `<span class="chip">${esc(pr.reviewDecision.replace(/_/g, " ").toLowerCase())}</span>`
    : "";
  const conflictChip = pr.mergeable === "MERGEABLE" ? "" : `<span class="chip perf-bad">${esc(pr.mergeable.toLowerCase())}</span>`;
  const draftChip = pr.isDraft ? `<span class="chip">draft</span>` : "";
  return `<div class="pr-card">
    <div class="pr-top">${badge(pr.ciRollup)}<a class="pr-num mono" href="${esc(pr.url)}">#${pr.number}</a><span class="pr-title">${esc(pr.title)}</span></div>
    <div class="pr-meta mono">${esc(pr.author)} &middot; ${esc(pr.headRef)} &rarr; ${esc(pr.baseRef)} &middot; +${pr.additions}/-${pr.deletions} &middot; ${pr.changedFiles} files</div>
    <div class="chips">${reviewChip}${conflictChip}${draftChip}</div>
    <div class="actions">
      <button class="btn" data-action="pr-approve" data-pr="${pr.number}">Approve</button>
      <button class="btn primary" data-action="pr-merge" data-pr="${pr.number}"${canMerge ? "" : " disabled"}>Merge</button>
    </div>
  </div>`;
}
function renderPulls(data: Snapshot): string {
  const pulls = data.pulls ?? [];
  const head = `<div class="pr-head"><span class="pr-heading">Pull requests</span><span class="pr-count">${pulls.length ? `${pulls.length} open` : "none open"}</span></div>`;
  if (!pulls.length) return head;
  return `${head}<div class="pr-list">${pulls.map(renderPrCard).join("")}</div>`;
}

// ---- attention / runners / diagnostics ------------------------------------
function attentionSignals(data: Snapshot): Array<[string, { status?: string; active?: boolean; reason?: string }]> {
  const laneEntities: Array<[string, { status?: string; active?: boolean; reason?: string }]> = [];
  for (const lane of SPEC.lanes) {
    const eff = laneEffective(data, lane);
    laneEntities.push([`${lane.title} server`, eff.server]);
    laneEntities.push([`${lane.title} client`, eff.client]);
  }
  const stages: Array<[string, ControlledStage]> = collectControlledStages(data).map((s) => [s.name, s]);
  const failedChecks: Array<[string, { status?: string; active?: boolean; reason?: string }]> = (data.checks ?? [])
    .filter((check) => checkState(check) === "failed")
    .map((check) => [`${check.branch} CI`, { status: "WARN", reason: `check ${check.conclusion || "failed"}` }]);
  return [...laneEntities, ...stages, ...failedChecks].filter(([, entity]) => ["WARN", "UNKNOWN", "FAIL"].includes(displayStatus(entity)));
}
function renderAttention(data: Snapshot): string {
  const signals = attentionSignals(data);
  if (!signals.length) {
    return `<div class="attention-head"><h2 class="attention-title">No issues detected</h2>${badge("OK")}</div>`;
  }
  const hasIssue = signals.some(([, entity]) => ["WARN", "FAIL"].includes(displayStatus(entity)));
  const heading = hasIssue
    ? `${signals.length} issue${signals.length === 1 ? " needs" : "s need"} attention`
    : `${signals.length} signal${signals.length === 1 ? "" : "s"} not verified`;
  const list = signals.map(([name, entity]) =>
    `<li class="attention-item">${badge(displayStatus(entity))}<strong>${esc(name)}</strong><span>${esc(fmt(entity.reason))}</span></li>`).join("");
  return `<div class="attention-head"><h2 class="attention-title">${heading}</h2>${badge(hasIssue ? "WARN" : "UNKNOWN")}</div>
    <ul class="attention-list">${list}</ul>`;
}
function renderRunners(data: Snapshot): string {
  const items = data.runners.items;
  if (!items.length) return '<span class="runner-label">Runner state unavailable</span>';
  const rendered = items.map((runner) => {
    const stateClass = runner.status !== "online" ? "offline" : runner.busy ? "busy" : "";
    const state = runner.status !== "online" ? "offline" : runner.busy ? "busy" : "available";
    const roles = runner.labels.filter((label) => ["nh-build", "nh-beta", "nh-prod"].includes(label)).join(" - ");
    return `<span class="runner ${stateClass}"><span class="runner-dot"></span><strong>${esc(runner.name)}</strong><span class="runner-meta">${state} - ${esc(roles)}</span></span>`;
  }).join("");
  return `<span class="runner-label">Runners</span>${rendered}`;
}
const row = (label: string, value: string): string => `<div class="row"><div class="label">${label}</div><div>${value}</div></div>`;
// Per-phase durations from the trail the deploy itself recorded. The last phase
// is still running, so it is measured against now rather than a successor.
function phaseTrail(progress: DeployProgress): string {
  const phases = progress.phases ?? [];
  if (!phases.length) return "";
  const parts = phases.map((entry, index) => {
    const from = Date.parse(entry.at);
    const next = index + 1 < phases.length ? Date.parse(phases[index + 1]!.at) : Date.now();
    const secs = Number.isNaN(from) || Number.isNaN(next) ? null : Math.max(0, Math.round((next - from) / 1000));
    const running = index + 1 === phases.length;
    const label = `${esc(entry.name)}${secs === null ? "" : ` ${secs}s`}`;
    return `<span class="phase${running ? " phase-now" : ""}">${label}</span>`;
  });
  return parts.join('<span class="phase-arrow">&rarr;</span>');
}

function deployElapsed(progress: DeployProgress): string {
  const started = Date.parse(progress.started_at ?? "");
  if (Number.isNaN(started)) return "unknown";
  return `${Math.max(0, Math.round((Date.now() - started) / 1000))}s`;
}

function serverDetail(name: string, server: Server): string {
  const players = server.players;
  const playersText = players && typeof players.online === "number"
    ? `${players.online} / ${players.max} online`
    : esc(fmt(players?.error ?? "unknown"));
  return `<section class="detail"><h3>${esc(name)} server ${badge(server.status ?? "UNKNOWN")}</h3>
    ${row("Reason", esc(fmt(server.reason)))}
    ${row("Desired", `<span class="mono">${shortSha(server.desired?.sha ?? null)}</span> &middot; ${esc(fmt(server.desired?.version))}`)}
    ${row("Deployed", `<span class="mono">${shortSha(server.deployed?.sha ?? null)}</span> &middot; ${esc(fmt(server.deployed?.version))}`)}
    ${row("Runtime", esc(fmt(server.runtime?.summary)))}
    ${row("Players", playersText)}
    ${lastDeployRow(server)}
    ${progressRows(server)}
    ${row("Observed", esc(fmt(server.observedAt)))}</section>`;
}
function lastDeployRow(server: Server): string {
  const secs = server.deployed?.durationSeconds;
  if (typeof secs !== "number") return "";
  const mins = Math.floor(secs / 60);
  return row("Last deploy", esc(mins ? `${mins}m ${secs % 60}s` : `${secs}s`));
}

function progressRows(server: Server): string {
  const progress = server.progress;
  if (!progress?.started_at) return "";
  const runId = progress.workflow?.run_id;
  // the deploy marker has carried workflow.run_id all along; nothing read it
  const runCell = runId
    ? `<button class="linkbtn" data-action="console" data-run-id="${esc(String(runId))}" `
      + `data-title="Deploy">run ${esc(String(runId))}</button>`
    : "not recorded";
  return `${row("Elapsed", esc(deployElapsed(progress)))}
    ${row("Phases", phaseTrail(progress) || "none recorded")}
    ${row("Workflow", runCell)}`;
}

function clientDetail(name: string, client: Client): string {
  const packUrl = client.packUrl;
  const markerUrl = client.markerUrl;
  return `<section class="detail"><h3>${esc(name)} client ${badge(client.status ?? "UNKNOWN")}</h3>
    ${row("Reason", esc(fmt(client.reason)))}
    ${row("Desired", `<span class="mono">${shortSha(client.desired?.sha ?? null)}</span> &middot; ${esc(fmt(client.desired?.version))}`)}
    ${row("Published", `<span class="mono">${shortSha(client.published?.sha ?? null)}</span> &middot; ${esc(fmt(client.published?.version))}`)}
    ${row("Pack", packUrl?.ok ? `<a href="${esc(packUrl.url)}">reachable</a>` : esc(fmt(packUrl?.error)))}
    ${row("Marker", markerUrl?.ok ? `<a href="${esc(markerUrl.url)}">reachable</a>` : esc(fmt(markerUrl?.summary ?? markerUrl?.error)))}</section>`;
}
let autoOpenedFor: string | null = null;
function maybeAutoOpenServerLog(data: Snapshot): void {
  for (const lane of SPEC.lanes) {
    const server = data.servers?.[lane.id] as Server | undefined;
    const progress = server?.progress;
    if (!progress?.started_at || progress.phase !== "target-startup") continue;
    const key = `${lane.id}:${progress.started_at}`;
    if (autoOpenedFor === key) return;
    autoOpenedFor = key;
    if (el("console").hidden) openServerLog(lane.id, `${lane.title} server`);
    return;
  }
}

function renderDiagnostics(data: Snapshot): string {
  const workflows = collectControlledStages(data).map((stage) =>
    `<div class="workflow-row"><strong>${esc(stage.name)}</strong>${badge(displayStatus(stage))}
      <span class="workflow-reason">${esc(stage.reason)} &middot; ${esc(stage.runnerReason || "runner state unavailable")} &middot; <span class="mono">${shortSha(stage.headSha)}</span></span>
      ${stage.url ? `<a href="${esc(stage.url)}">open run</a>` : "-"}</div>`).join("");
  let details = "";
  for (const lane of SPEC.lanes) details += serverDetail(lane.title, data.servers[lane.id] ?? {});
  for (const lane of SPEC.lanes) details += clientDetail(lane.title, data.clients[lane.id] ?? {});
  return `${details}<section class="detail workflow-list"><h3>Workflow runs</h3>${workflows}</section>`;
}

// ---- freshness -------------------------------------------------------------
function ageSeconds(): number | null {
  if (!currentData) return null;
  const stamped = Date.parse(currentData.generatedAt);
  if (Number.isNaN(stamped)) return null;
  return (Date.now() - stamped) / 1000;
}
function renderFreshness(): void {
  const updated = el("updated");
  const banner = el("staleness");
  const age = ageSeconds();
  if (age === null) {
    updated.textContent = "Connecting";
    banner.hidden = true;
    document.body.classList.remove("stale");
    return;
  }
  const stale = age >= STALE_AFTER;
  document.body.classList.toggle("stale", stale);
  const heading = stale ? "Last update" : `Live &middot; refresh every ${REFRESH_SECONDS}s`;
  updated.innerHTML = `${heading}<br>${esc(currentData?.generatedAt)} &middot; ${Math.round(age)}s ago`;
  if (stale) {
    banner.hidden = false;
    banner.textContent = `${Math.round(age)}s old (stale after ${STALE_AFTER}s). Collector may be stalled — values below are NOT live.`;
  } else {
    banner.hidden = true;
  }
}

// ---- in-page dialog (replaces window.confirm/prompt/alert) -----------------
// The native dialogs offer "don't allow this page to prompt you again", which
// then silently swallows every confirm — including the prod-safety "type PROMOTE
// PROD" gate, turning a guarded button into a one-click deploy. This modal can't
// be suppressed and keeps the same drop-in semantics (prompt → string|null,
// confirm → boolean, alert → void).
interface ModalSpec {
  title: string; message: string; okLabel: string;
  showCancel: boolean; danger: boolean;
  input: { value: string; placeholder: string } | null;
}
let modalResolve: ((value: string | null) => void) | null = null;

function closeModal(value: string | null): void {
  el("modal").hidden = true;
  const resolve = modalResolve;
  modalResolve = null;
  if (resolve) resolve(value);
}
function submitModal(): void {
  const input = el("modal-input") as HTMLInputElement;
  closeModal(input.hidden ? "" : input.value);
}
function openModal(spec: ModalSpec): Promise<string | null> {
  if (modalResolve) closeModal(null); // resolve any stray open modal as cancelled
  el("modal-title").textContent = spec.title;
  el("modal-message").textContent = spec.message;
  const input = el("modal-input") as HTMLInputElement;
  input.hidden = spec.input === null;
  input.value = spec.input?.value ?? "";
  input.placeholder = spec.input?.placeholder ?? "";
  const ok = el("modal-ok");
  ok.textContent = spec.okLabel;
  ok.classList.toggle("danger", spec.danger);
  ok.classList.toggle("primary", !spec.danger);
  el("modal-cancel").hidden = !spec.showCancel;
  el("modal").hidden = false;
  (spec.input ? input : ok).focus();
  return new Promise((resolve) => { modalResolve = resolve; });
}
function wireModal(): void {
  el("modal-ok").addEventListener("click", submitModal);
  el("modal-cancel").addEventListener("click", () => closeModal(null));
  el("modal").addEventListener("click", (event) => {
    if ((event.target as HTMLElement).id === "modal") closeModal(null);
  });
  el("modal-input").addEventListener("keydown", (event) => {
    if ((event as KeyboardEvent).key === "Enter") { event.preventDefault(); submitModal(); }
  });
}

type ConfirmOpts = { title?: string; okLabel?: string; danger?: boolean };
type PromptOpts = ConfirmOpts & { value?: string; placeholder?: string };
async function modalConfirm(message: string, opts: ConfirmOpts = {}): Promise<boolean> {
  const value = await openModal({
    title: opts.title ?? "Confirm", message, okLabel: opts.okLabel ?? "OK",
    showCancel: true, danger: opts.danger ?? false, input: null,
  });
  return value !== null;
}
async function modalPrompt(message: string, opts: PromptOpts = {}): Promise<string | null> {
  return openModal({
    title: opts.title ?? "Confirm", message, okLabel: opts.okLabel ?? "OK",
    showCancel: true, danger: opts.danger ?? false,
    input: { value: opts.value ?? "", placeholder: opts.placeholder ?? "" },
  });
}
async function modalAlert(message: string, opts: { title?: string } = {}): Promise<void> {
  await openModal({
    title: opts.title ?? "Notice", message, okLabel: "OK",
    showCancel: false, danger: false, input: null,
  });
}

// ---- write actions ---------------------------------------------------------
async function toggleBlock(stage: string, currentlyBlocked: boolean): Promise<void> {
  const blocked = !currentlyBlocked;
  let reason = "";
  if (blocked) {
    const answer = await modalPrompt("Reason for stopping this stage?", {
      title: "Stop stage", okLabel: "Stop", danger: true, value: "stopped from dashboard",
    });
    if (answer === null) return;
    reason = answer;
  } else if (stage.includes("prod")) {
    const confirmation = await modalPrompt(`Start ${stage}? Removes the prod safety block. Type START PROD.`, {
      title: "Start prod stage", okLabel: "Start", danger: true, placeholder: "START PROD",
    });
    if (confirmation !== "START PROD") return;
  } else if (!(await modalConfirm(`Start ${stage}?`, { title: "Start stage", okLabel: "Start" }))) {
    return;
  }
  const response = await fetch(`/api/blocks/${stage}`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Origin: ORIGIN },
    body: JSON.stringify({ blocked, reason }),
  });
  if (!response.ok) {
    await modalAlert(`Could not update block: ${response.status}`, { title: "Block failed" });
    return;
  }
  const entry = (await response.json()) as BlockEntry;
  if (currentData) {
    currentData.controls.blocks[stage] = entry;
    renderAll(currentData);
  }
}
async function refreshDashboard(): Promise<void> {
  const button = document.querySelector<HTMLButtonElement>('[data-action="refresh"]');
  if (button) { button.disabled = true; button.textContent = "Refreshing"; }
  await loadInitial();
  if (button) { button.disabled = false; button.textContent = "Refresh"; }
}
async function triggerRerun(control: string, runId: string): Promise<void> {
  if (!canTrigger(control)) { await modalAlert(`${control} cannot be triggered from here.`, { title: "Re-run" }); return; }
  if (!(await modalConfirm(`Re-run ${control} at the same commit?`, { title: "Re-run", okLabel: "Re-run" }))) return;
  try {
    const response = await fetch(`/api/trigger/${control}`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Origin: ORIGIN },
      body: JSON.stringify({ action: "rerun", run_id: runId }),
    });
    const body = (await response.json().catch(() => ({}))) as { error?: string };
    if (!response.ok) { await modalAlert(`Trigger failed: ${body.error ?? response.status}`, { title: "Re-run failed" }); return; }
    await modalAlert("Re-run started.", { title: "Re-run" });
  } catch (err) {
    await modalAlert(`Trigger failed: ${err instanceof Error ? err.message : String(err)}`, { title: "Re-run failed" });
  }
}
async function promoteProd(): Promise<void> {
  const confirmation = await modalPrompt("Promote main to prod? Deploys prod, only if empty. Type PROMOTE PROD.", {
    title: "Promote to production", okLabel: "Promote", danger: true, placeholder: "PROMOTE PROD",
  });
  if (confirmation !== "PROMOTE PROD") return;
  try {
    const response = await fetch("/api/promote", {
      method: "POST",
      headers: { "Content-Type": "application/json", Origin: ORIGIN },
      body: JSON.stringify({ confirm: confirmation }),
    });
    const body = (await response.json().catch(() => ({}))) as { error?: string; sha?: string };
    if (!response.ok) {
      await modalAlert(`Promote blocked: ${body.error ?? response.status}`, { title: "Promote blocked" });
      return;
    }
    await modalAlert(`Promoting at ${(body.sha ?? "").slice(0, 7)}. Watch the Production lane.`, { title: "Promoting" });
  } catch (err) {
    await modalAlert(`Promote failed: ${err instanceof Error ? err.message : String(err)}`, { title: "Promote failed" });
  }
}
async function approvePr(prNumber: number): Promise<void> {
  if (!(await modalConfirm(`Approve PR #${prNumber}?`, { title: `Approve #${prNumber}`, okLabel: "Approve" }))) return;
  try {
    const response = await fetch(`/api/pr/${prNumber}/approve`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Origin: ORIGIN },
      body: JSON.stringify({ confirm: "APPROVE" }),
    });
    const body = (await response.json().catch(() => ({}))) as { error?: string };
    if (!response.ok) { await modalAlert(`Approve failed: ${body.error ?? response.status}`, { title: "Approve failed" }); return; }
    await modalAlert(`Approved #${prNumber}.`, { title: "Approved" });
  } catch (err) {
    await modalAlert(`Approve failed: ${err instanceof Error ? err.message : String(err)}`, { title: "Approve failed" });
  }
}
async function mergePr(prNumber: number): Promise<void> {
  const confirmation = await modalPrompt(`Merge PR #${prNumber} into main? CI must be green. Type MERGE ${prNumber}.`, {
    title: `Merge #${prNumber}`, okLabel: "Merge", danger: true, placeholder: `MERGE ${prNumber}`,
  });
  if (confirmation !== `MERGE ${prNumber}`) return;
  try {
    const response = await fetch(`/api/pr/${prNumber}/merge`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Origin: ORIGIN },
      body: JSON.stringify({ confirm: confirmation }),
    });
    const body = (await response.json().catch(() => ({}))) as { error?: string };
    if (!response.ok) { await modalAlert(`Merge blocked: ${body.error ?? response.status}`, { title: "Merge blocked" }); return; }
    await modalAlert(`Merged #${prNumber}. Beta will redeploy from main.`, { title: "Merged" });
  } catch (err) {
    await modalAlert(`Merge failed: ${err instanceof Error ? err.message : String(err)}`, { title: "Merge failed" });
  }
}

// ---- console (run logs + live server log) ----------------------------------
function stopConsoleStream(): void {
  if (consoleStream) { consoleStream.close(); consoleStream = null; }
}
function closeConsole(): void {
  stopConsoleStream();
  el("console").hidden = true;
}
function streamInto(source: string, onFrame: (payload: { text?: string; complete?: boolean }) => void): void {
  stopConsoleStream();
  const stream = new EventSource(source);
  consoleStream = stream;
  stream.onmessage = (event) => onFrame(JSON.parse(event.data) as { text?: string; complete?: boolean });
  stream.onerror = () => { el("console-status").textContent = "stream ended"; stopConsoleStream(); };
}
function openConsole(runId: string, title: string): void {
  el("console-players").hidden = true;
  el("console-title").textContent = `${title} · run ${runId}`;
  const status = el("console-status");
  const body = el("console-body");
  status.textContent = "streaming";
  body.textContent = "Loading logs...";
  el("console").hidden = false;
  streamInto(`/api/logs/${runId}`, (payload) => {
    body.textContent = payload.text || "(no output yet)";
    body.scrollTop = body.scrollHeight;
    if (payload.complete) { status.textContent = "complete"; stopConsoleStream(); }
  });
}
function openServerLog(laneId: string, title: string): void {
  el("console-title").textContent = `${title} log`;
  const status = el("console-status");
  const body = el("console-body");
  const playersEl = el("console-players");
  status.textContent = "streaming";
  body.textContent = "Loading server log...";
  const server = currentData?.servers[laneId] ?? {};
  const players = server.players;
  if (players && typeof players.online === "number") {
    playersEl.hidden = false;
    playersEl.innerHTML = players.online > 0
      ? `<b>${players.online} online</b> of ${players.max}`
      : `<b>0 online</b> of ${players.max} - nobody on right now`;
  } else {
    playersEl.hidden = true;
  }
  el("console").hidden = false;
  streamInto(`/api/serverlog/${laneId}`, (payload) => {
    body.textContent = payload.text || "(no output yet)";
    body.scrollTop = body.scrollHeight;
    if (payload.complete) { status.textContent = "idle"; stopConsoleStream(); }
  });
}

// ---- top-level render ------------------------------------------------------
function renderAll(data: Snapshot): void {
  currentData = data;
  maybeAutoOpenServerLog(data);
  el("summary").innerHTML = `${badge(displayStatus(data.overall))}<span>${esc(data.overall.reason)}</span>`;
  renderFreshness();
  const attention = el("attention");
  attention.innerHTML = renderAttention(data);
  attention.classList.toggle("all-clear", attentionSignals(data).length === 0);
  el("runners").innerHTML = renderRunners(data);
  el("performance").innerHTML = renderPerformance(data);
  el("checks").innerHTML = renderChecks(data);
  el("prs").innerHTML = renderPulls(data);
  let lanesHtml = "";
  SPEC.lanes.forEach((lane, index) => {
    lanesHtml += renderLane(data, lane);
    if (index === 0 && SPEC.lanes.length > 1) lanesHtml += renderPromotion(data);
  });
  el("lanes").innerHTML = lanesHtml;
  el("diagnostics").innerHTML = renderDiagnostics(data);
  el("errors").textContent = data.errors.length ? data.errors.join(" | ") : "";
}

// ---- bootstrap -------------------------------------------------------------
async function loadConfig(): Promise<void> {
  const response = await fetch("/api/config", { cache: "no-store" });
  const config = (await response.json()) as { refreshSeconds: number; spec: ClientSpec };
  SPEC = config.spec;
  REFRESH_SECONDS = config.refreshSeconds;
  STALE_AFTER = Math.max(30, REFRESH_SECONDS * 8);
}
async function loadInitial(): Promise<void> {
  try {
    const response = await fetch("/api/status", { cache: "no-store" });
    renderAll((await response.json()) as Snapshot);
  } catch (err) {
    el("summary").textContent = `Dashboard unavailable: ${err instanceof Error ? err.message : String(err)}`;
  }
}
function startStream(): void {
  const stream = new EventSource("/api/stream");
  stream.onmessage = (event) => renderAll(JSON.parse(event.data) as Snapshot);
  stream.onerror = () => {
    el("errors").textContent = "stream disconnected; reconnecting";
  };
}
function wireEvents(): void {
  document.addEventListener("click", (event) => {
    const trigger = (event.target as HTMLElement).closest<HTMLElement>("[data-action]");
    if (!trigger) return;
    const { action, runId, title, lane, control, blocked, pr } = trigger.dataset;
    switch (action) {
      case "refresh": void refreshDashboard(); break;
      case "close-console": closeConsole(); break;
      case "promote": void promoteProd(); break;
      case "console": if (runId) openConsole(runId, title ?? "Run"); break;
      case "serverlog": if (lane) openServerLog(lane, title ?? "Server"); break;
      case "rerun": if (control && runId) void triggerRerun(control, runId); break;
      case "block": if (control) void toggleBlock(control, blocked === "true"); break;
      case "pr-approve": if (pr) void approvePr(Number(pr)); break;
      case "pr-merge": if (pr) void mergePr(Number(pr)); break;
    }
  });
  document.addEventListener("keydown", (event) => {
    if (event.key !== "Escape") return;
    if (!el("modal").hidden) { closeModal(null); return; }
    closeConsole();
  });
  el("console").addEventListener("click", (event) => { if ((event.target as HTMLElement).id === "console") closeConsole(); });
  wireModal();
}

async function main(): Promise<void> {
  wireEvents();
  await loadConfig();
  await loadInitial();
  startStream();
  setInterval(renderFreshness, 1000);
}
void main();
