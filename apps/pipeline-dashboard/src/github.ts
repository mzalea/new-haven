// GitHub Actions collector: wrappers over gh/docker/ssh/mc-monitor via the
// injected RunFn/FetchFn. The Provider interface below is the injection seam the
// store/collect/server type against (and tests fake) — not a multi-backend
// abstraction; GitHub Actions + docker + local markers is the only backend.
import type {
  CommitMeta,
  Comparison,
  DockerState,
  FetchFn,
  PullRequest,
  RemoteRead,
  RunFn,
  RunHandle,
  RunRecord,
  Runner,
  RuntimeSpec,
  ServerPerformance,
  SparkMetrics,
  StagedCommit,
} from "./types.ts";
import { fetchUrl, runCommand } from "./command.ts";
import {
  METRIC_MARKERS,
  isoTimestamp,
  parseMarker,
  parseMcStatus,
  parseServerMetrics,
  parseSparkTps,
  performanceError,
  rollupPrChecks,
  sparkError,
} from "./evaluate.ts";
import {
  CMD_TIMEOUT,
  GH_REPO,
  GITHUB_TIMEOUT,
  LOG_TIMEOUT,
  METRICS_TIMEOUT,
  RCON_METRICS_TTL_MS,
  RUN_JSON_FIELDS,
  SPARK_SETTLE_MS,
  SPARK_TIMEOUT,
  SSH_TIMEOUT,
} from "./config.ts";

// The collector contract the store/collect/server depend on, kept as an interface
// so tests can inject a fake. GitHubActionsProvider is its one implementation.
export interface Provider {
  readonly label: string;
  fetch: FetchFn;
  refSha(ref: string): Promise<string>;
  packVersion(ref: string): Promise<string>;
  commitMeta(sha: string): Promise<CommitMeta>;
  listRuns(limit?: number): Promise<RunRecord[]>;
  listRunners(): Promise<Runner[]>;
  runtimeLocal(container: string): Promise<[DockerState | null, string | null]>;
  runtimeRemote(
    markerPath: string,
    failurePath: string,
    progressPath: string,
    container: string,
    sshHost: string,
  ): Promise<RemoteRead>;
  playerCount(runtime: RuntimeSpec): Promise<[number | null, number | null, string | null]>;
  serverLog(runtime: RuntimeSpec, tail?: number): Promise<[boolean, string]>;
  /** Live health metrics (tps/mspt/cpu/entities/log stalls) for one runtime. */
  serverMetrics(runtime: RuntimeSpec): Promise<ServerPerformance>;
  /** Spark's rolling TPS/tick/CPU windows via the console (slow-polled). */
  sparkMetrics(runtime: RuntimeSpec): Promise<SparkMetrics>;
  runLogs(runId: string): Promise<[boolean, string]>;
  rerun(runId: string): Promise<RunHandle>;
  dispatch(workflow: string, ref: string, inputs: Record<string, string>): Promise<RunHandle>;
  compare(base: string, head: string): Promise<Comparison>;
  /** Move a branch to `sha`; force=false must reject a non fast-forward. */
  updateRef(branch: string, sha: string, force?: boolean): Promise<void>;
  listOpenPrs(): Promise<PullRequest[]>;
  /** Submit an approving review on a PR. */
  approvePr(number: number): Promise<void>;
  /** Squash-merge a PR and delete its branch. */
  mergePr(number: number): Promise<void>;
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any -- upstream JSON is untyped
type Json = any;

async function ghJson(args: string[], run: RunFn): Promise<Json> {
  const result = await run(["gh", ...args], GITHUB_TIMEOUT);
  if (!result.ok) throw new Error(result.error || result.stderr || "gh command failed");
  return JSON.parse(result.stdout);
}

function sshWrap(sshHost: string, remoteCmd: string): string[] {
  return ["ssh", "-o", "BatchMode=yes", "-o", "ConnectTimeout=3", sshHost, remoteCmd];
}

async function githubRefSha(ref: string, repo: string, run: RunFn): Promise<string> {
  const data = (await ghJson(["api", `repos/${repo}/commits?sha=${ref}&per_page=1`], run)) as Array<{ sha: string }>;
  const first = data[0];
  if (!first) throw new Error(`no commit found for ${ref}`);
  return first.sha;
}

async function githubPackVersion(ref: string, repo: string, run: RunFn): Promise<string> {
  const data = (await ghJson(["api", `repos/${repo}/contents/pack/version.toml?ref=${ref}`], run)) as { content: string };
  const content = Buffer.from(data.content, "base64").toString("utf-8");
  for (const line of content.split("\n")) {
    const stripped = line.trim();
    if (stripped.startsWith("version") && stripped.includes('"')) {
      const parts = stripped.split('"');
      if (parts[1] !== undefined) return parts[1];
    }
  }
  throw new Error(`no version found for ${ref}`);
}

async function githubCommitMeta(sha: string, repo: string, run: RunFn): Promise<CommitMeta> {
  const data = (await ghJson(["api", `repos/${repo}/commits/${sha}`], run)) as {
    commit?: { message?: string; committer?: { date?: string }; author?: { date?: string }; tree?: { sha?: string } };
  };
  const commit = data.commit ?? {};
  const title = String(commit.message ?? "").split("\n")[0] ?? "";
  const date = commit.committer?.date ?? commit.author?.date ?? null;
  const tree = commit.tree?.sha;
  const treeSha = typeof tree === "string" && /^[0-9a-f]{40}$/.test(tree) ? tree : null;
  return { title, date: isoTimestamp(date), treeSha };
}

// Pull {pr, title} out of a commit message, handling both squash merges
// ("feat: thing (#123)") and merge commits ("Merge pull request #123 from ...").
function stagedFromMessage(sha: string, message: string): StagedCommit {
  const lines = String(message ?? "").split("\n");
  const first = (lines[0] ?? "").trim();
  const merge = first.match(/^Merge pull request #(\d+)/);
  if (merge) {
    const title = lines.slice(1).map((l) => l.trim()).find(Boolean) ?? first;
    return { sha: sha.slice(0, 8), pr: Number(merge[1]), title };
  }
  const squash = first.match(/\(#(\d+)\)\s*$/);
  return { sha: sha.slice(0, 8), pr: squash ? Number(squash[1]) : null, title: first };
}

async function githubCompare(base: string, head: string, repo: string, run: RunFn): Promise<Comparison> {
  const data = (await ghJson(["api", `repos/${repo}/compare/${base}...${head}`], run)) as {
    status?: string;
    ahead_by?: number;
    behind_by?: number;
    commits?: { sha?: string; commit?: { message?: string } }[];
  };
  const mapped = (data.commits ?? []).map((c) => stagedFromMessage(String(c.sha ?? ""), c.commit?.message ?? ""));
  // Collapse to one row per PR: a merge commit ("Merge pull request #N") lists both
  // itself and the branch commit it brought in (same title, no PR). Keep the PR row,
  // drop the folded-in child; genuine direct-to-main commits (unique title) survive.
  const prTitles = new Set(mapped.filter((c) => c.pr !== null).map((c) => c.title));
  const seenPr = new Set<number>();
  const deduped: StagedCommit[] = [];
  for (const c of mapped) {
    if (c.pr !== null) {
      if (seenPr.has(c.pr)) continue;
      seenPr.add(c.pr);
      deduped.push(c);
    } else if (!prTitles.has(c.title)) {
      deduped.push(c);
    }
  }
  // GitHub returns oldest-first; show newest-first (most recently staged on top).
  const commits = deduped.reverse();
  return { status: data.status, aheadBy: data.ahead_by ?? null, behindBy: data.behind_by ?? null, commits };
}

async function dockerState(container: string, run: RunFn): Promise<[DockerState | null, string | null]> {
  const result = await run(["docker", "inspect", "-f", "{{json .State}}", container], CMD_TIMEOUT);
  if (!result.ok) return [null, result.error || result.stderr || "docker inspect failed"];
  try {
    return [JSON.parse(result.stdout) as DockerState, null];
  } catch {
    return [null, "invalid docker state"];
  }
}

async function remoteRead(
  markerPath: string,
  failurePath: string,
  progressPath: string,
  container: string,
  sshHost: string,
  run: RunFn,
): Promise<RemoteRead> {
  const script =
    `if [ -f '${markerPath}' ]; then cat '${markerPath}'; else echo null; fi; ` +
    `printf '\\n__FAILURE__\\n'; ` +
    `if [ -f '${failurePath}' ]; then cat '${failurePath}'; else echo null; fi; ` +
    `printf '\\n__PROGRESS__\\n'; ` +
    `if [ -f '${progressPath}' ]; then cat '${progressPath}'; else echo null; fi; ` +
    `printf '\\n__STATE__\\n'; ` +
    `docker inspect -f '{{json .State}}' ${container} 2>/dev/null || echo null`;
  const result = await run(sshWrap(sshHost, script), SSH_TIMEOUT);
  if (!result.ok) {
    return { marker: null, failure: null, progress: null, state: null,
             error: result.error || result.stderr || "ssh failed" };
  }
  const [markersText = "", stateText = ""] = result.stdout.split("\n__STATE__\n");
  const [markerText = "", rest = ""] = markersText.split("\n__FAILURE__\n");
  const [failureText = "", progressText = ""] = rest.split("\n__PROGRESS__\n");
  const marker = parseMarker(markerText.trim());
  const failure = parseMarker(failureText.trim());
  const progress = parseMarker(progressText.trim());
  let state: DockerState | null = null;
  const trimmedState = stateText.trim();
  if (trimmedState && trimmedState !== "null") {
    try {
      state = JSON.parse(trimmedState) as DockerState;
    } catch {
      state = null;
    }
  }
  return { marker, failure, progress, state, error: null };
}

async function mcPlayerCount(
  container: string,
  sshHost: string | null,
  run: RunFn,
): Promise<[number | null, number | null, string | null]> {
  const args = sshHost
    ? sshWrap(sshHost, `docker exec ${container} mc-monitor status`)
    : ["docker", "exec", container, "mc-monitor", "status"];
  const result = await run(args, CMD_TIMEOUT);
  if (!result.ok) return [null, null, result.error || result.stderr.trim() || "player count unavailable"];
  return parseMcStatus(result.stdout);
}

async function serverLogTail(
  container: string,
  sshHost: string | null,
  tail: number,
  run: RunFn,
): Promise<[boolean, string]> {
  const remoteCmd = `docker logs --tail ${Math.trunc(tail)} ${container} 2>&1`;
  const args = sshHost ? sshWrap(sshHost, remoteCmd) : ["sh", "-c", remoteCmd];
  const result = await run(args, LOG_TIMEOUT);
  if (result.ok) return [true, result.stdout || ""];
  return [false, result.error || result.stderr.trim() || "server log unavailable"];
}

// The RCON-derived slice of a metrics reading — everything `neoforge tps` and
// `neoforge entity list` supply. Cached between polls so metrics can refresh fast
// without reopening an RCON connection each time.
type RconMetrics = Pick<
  ServerPerformance,
  "mspt" | "tps" | "msptByDim" | "entityCount" | "topEntities"
>;

function pickRcon(p: ServerPerformance): RconMetrics {
  return {
    mspt: p.mspt,
    tps: p.tps,
    msptByDim: p.msptByDim,
    entityCount: p.entityCount,
    topEntities: p.topEntities,
  };
}

function applyRcon(p: ServerPerformance, r: RconMetrics): void {
  p.mspt = r.mspt;
  p.tps = r.tps;
  p.msptByDim = r.msptByDim;
  p.entityCount = r.entityCount;
  p.topEntities = r.topEntities;
}

// One round trip that emits docker stats, `neoforge tps`, `neoforge entity list`,
// and log-derived stall/far-chunk counts, delimited by METRIC_MARKERS. Each piece
// falls back to a placeholder so a down RCON (tps/entities) still yields cpu/mem.
async function serverMetricsFor(
  container: string,
  sshHost: string | null,
  run: RunFn,
  includeRcon = true,
): Promise<ServerPerformance> {
  // RCON (tps/entities) is the only part that opens a logged connection. When the
  // caller is serving a cached RCON reading, skip both rcon-cli calls (emit the
  // "unavailable" placeholder the parser already tolerates) so this round trip stays
  // pure docker/log and the server sees no RCON connection at all.
  const tpsCmd = includeRcon
    ? `docker exec ${container} rcon-cli 'neoforge tps' 2>/dev/null || echo unavailable`
    : "echo unavailable";
  const entitiesCmd = includeRcon
    ? `docker exec ${container} rcon-cli 'neoforge entity list' 2>/dev/null || echo unavailable`
    : "echo unavailable";
  const script = [
    `docker stats --no-stream --format '{{.CPUPerc}} {{.MemUsage}}' ${container} 2>/dev/null || echo '? ?'`,
    `printf '\\n${METRIC_MARKERS.tps}\\n'`,
    tpsCmd,
    `printf '\\n${METRIC_MARKERS.entities}\\n'`,
    entitiesCmd,
    `printf '\\n${METRIC_MARKERS.stalls}\\n'`,
    `NHLOG=$(docker logs --tail 800 ${container} 2>&1)`,
    `printf '%s' "$NHLOG" | grep -cE "Can.t keep up" || true`,
    `printf '\\n${METRIC_MARKERS.farChunk}\\n'`,
    `printf '%s' "$NHLOG" | grep -cE "far chunk" || true`,
  ].join("; ");
  const args = sshHost ? sshWrap(sshHost, script) : ["sh", "-c", script];
  const result = await run(args, METRICS_TIMEOUT);
  if (!result.ok) return performanceError(result.error || result.stderr.trim() || "metrics unavailable");
  return parseServerMetrics(result.stdout);
}

// Spark can't reply over RCON (its output is async), so drive it through the
// console: stamp the clock, send `spark tps`, let its worker thread print the
// `[⚡]` block (~1s), then scrape the log window we just opened. Grepping for the
// ⚡ marker isolates the block from interleaved Chunky/RCON log noise. The console
// write needs uid 1000 (the server user); the whole thing is best-effort.
async function sparkMetricsFor(container: string, sshHost: string | null, run: RunFn): Promise<SparkMetrics> {
  const settleSeconds = Math.ceil(SPARK_SETTLE_MS / 1000);
  const script = [
    `TS=$(date +%s)`,
    `docker exec -u 1000 ${container} mc-send-to-console spark tps >/dev/null 2>&1 || true`,
    `sleep ${settleSeconds}`,
    `docker logs --since "$TS" ${container} 2>&1 | grep -F "⚡" || true`,
  ].join("; ");
  const args = sshHost ? sshWrap(sshHost, script) : ["sh", "-c", script];
  const result = await run(args, SPARK_TIMEOUT);
  if (!result.ok) return sparkError(result.error || result.stderr.trim() || "spark unavailable");
  const block = result.stdout.trim();
  if (!block) return sparkError("no spark response");
  return parseSparkTps(block);
}

export interface GitHubProviderOptions {
  repo?: string;
  run?: RunFn;
  fetch?: FetchFn;
}

export class GitHubActionsProvider implements Provider {
  readonly label = "GitHub";
  readonly repo: string;
  readonly run: RunFn;
  fetch: FetchFn;

  constructor(options: GitHubProviderOptions = {}) {
    this.repo = options.repo ?? GH_REPO;
    this.run = options.run ?? runCommand;
    this.fetch = options.fetch ?? fetchUrl;
  }

  refSha(ref: string): Promise<string> {
    return githubRefSha(ref, this.repo, this.run);
  }

  packVersion(ref: string): Promise<string> {
    return githubPackVersion(ref, this.repo, this.run);
  }

  commitMeta(sha: string): Promise<CommitMeta> {
    return githubCommitMeta(sha, this.repo, this.run);
  }

  async listRuns(limit = 40): Promise<RunRecord[]> {
    return (await ghJson(
      ["run", "list", "--repo", this.repo, "--limit", String(limit), "--json", RUN_JSON_FIELDS],
      this.run,
    )) as RunRecord[];
  }

  async listRunners(): Promise<Runner[]> {
    const payload = (await ghJson(["api", `repos/${this.repo}/actions/runners`], this.run)) as {
      runners?: Array<{ name?: string; os?: string; status?: string; busy?: boolean; labels?: Array<{ name?: string }> }>;
    };
    return (payload.runners ?? []).map((runner) => ({
      name: runner.name ?? null,
      os: runner.os ?? null,
      status: runner.status ?? null,
      busy: Boolean(runner.busy),
      labels: (runner.labels ?? []).map((label) => label.name).filter((name): name is string => Boolean(name)),
    }));
  }

  runtimeLocal(container: string): Promise<[DockerState | null, string | null]> {
    return dockerState(container, this.run);
  }

  runtimeRemote(markerPath: string, failurePath: string, progressPath: string, container: string, sshHost: string): Promise<RemoteRead> {
    return remoteRead(markerPath, failurePath, progressPath, container, sshHost, this.run);
  }

  playerCount(runtime: RuntimeSpec): Promise<[number | null, number | null, string | null]> {
    const sshHost = runtime.kind === "remote" ? runtime.sshHost ?? null : null;
    return mcPlayerCount(runtime.container, sshHost, this.run);
  }

  serverLog(runtime: RuntimeSpec, tail = 400): Promise<[boolean, string]> {
    const sshHost = runtime.kind === "remote" ? runtime.sshHost ?? null : null;
    return serverLogTail(runtime.container, sshHost, tail, this.run);
  }

  // Last RCON-derived reading per container, so metrics can poll fast without opening
  // an RCON connection every time (see RCON_METRICS_TTL_MS). Holds tps/mspt/entities.
  #rconCache = new Map<string, { at: number; rcon: RconMetrics }>();

  sparkMetrics(runtime: RuntimeSpec): Promise<SparkMetrics> {
    const sshHost = runtime.kind === "remote" ? runtime.sshHost ?? null : null;
    return sparkMetricsFor(runtime.container, sshHost, this.run);
  }

  async serverMetrics(runtime: RuntimeSpec): Promise<ServerPerformance> {
    const sshHost = runtime.kind === "remote" ? runtime.sshHost ?? null : null;
    const now = Date.now();
    const cached = this.#rconCache.get(runtime.container);
    const includeRcon = !cached || now - cached.at >= RCON_METRICS_TTL_MS;
    const perf = await serverMetricsFor(runtime.container, sshHost, this.run, includeRcon);
    if (includeRcon) {
      // Only refresh the cache when the read actually succeeded; a transient RCON miss
      // shouldn't blank a good reading — keep serving the last one until it recovers.
      if (perf.tps !== null || perf.entityCount !== null) {
        this.#rconCache.set(runtime.container, { at: now, rcon: pickRcon(perf) });
      } else if (cached) {
        applyRcon(perf, cached.rcon);
      }
    } else if (cached) {
      applyRcon(perf, cached.rcon);
    }
    return perf;
  }

  async runLogs(runId: string): Promise<[boolean, string]> {
    // `gh run view --log` only succeeds once the run has completed. While it is
    // still running, fall back to the run view (step-level status) so the console
    // reflects live progress; the log route re-polls until complete.
    const completed = await this.run(["gh", "run", "view", String(runId), "--repo", this.repo, "--log"], LOG_TIMEOUT);
    if (completed.ok) return [true, completed.stdout || ""];
    const view = await this.run(["gh", "run", "view", String(runId), "--repo", this.repo], LOG_TIMEOUT);
    if (view.ok) return [false, view.stdout || ""];
    return [false, view.error || view.stderr || completed.error || "no log output"];
  }

  async rerun(runId: string): Promise<RunHandle> {
    const result = await this.run(["gh", "run", "rerun", String(runId), "--repo", this.repo], GITHUB_TIMEOUT);
    if (!result.ok) throw new Error(result.error || result.stderr || "gh run rerun failed");
    return { runId: String(runId), url: null };
  }

  async dispatch(workflow: string, ref: string, inputs: Record<string, string>): Promise<RunHandle> {
    const args = ["workflow", "run", workflow, "--repo", this.repo, "--ref", ref];
    for (const [key, value] of Object.entries(inputs ?? {})) args.push("-f", `${key}=${value}`);
    const result = await this.run(["gh", ...args], GITHUB_TIMEOUT);
    if (!result.ok) throw new Error(result.error || result.stderr || "gh workflow run failed");
    return { runId: null, url: null };
  }

  compare(base: string, head: string): Promise<Comparison> {
    return githubCompare(base, head, this.repo, this.run);
  }

  async updateRef(branch: string, sha: string, force = false): Promise<void> {
    // PATCH the ref; GitHub rejects a non fast-forward with 422 when force=false.
    const result = await this.run(
      ["gh", "api", "-X", "PATCH", `repos/${this.repo}/git/refs/heads/${branch}`, "-f", `sha=${sha}`, "-F", `force=${force}`],
      GITHUB_TIMEOUT,
    );
    if (!result.ok) throw new Error(result.error || result.stderr || "gh ref update failed");
  }

  async listOpenPrs(): Promise<PullRequest[]> {
    const fields =
      "number,title,author,headRefName,baseRefName,mergeable,reviewDecision,statusCheckRollup,additions,deletions,changedFiles,isDraft,url";
    const data = (await ghJson(
      ["pr", "list", "--repo", this.repo, "--state", "open", "--limit", "40", "--json", fields],
      this.run,
    )) as Array<{
      number?: number;
      title?: string;
      author?: { login?: string; name?: string };
      headRefName?: string;
      baseRefName?: string;
      mergeable?: string;
      reviewDecision?: string;
      statusCheckRollup?: unknown;
      additions?: number;
      deletions?: number;
      changedFiles?: number;
      isDraft?: boolean;
      url?: string;
    }>;
    return data.map((pr) => ({
      number: Number(pr.number ?? 0),
      title: String(pr.title ?? ""),
      author: String(pr.author?.login ?? pr.author?.name ?? "unknown"),
      headRef: String(pr.headRefName ?? ""),
      baseRef: String(pr.baseRefName ?? ""),
      mergeable: String(pr.mergeable ?? "UNKNOWN"),
      reviewDecision: String(pr.reviewDecision ?? ""),
      ciRollup: rollupPrChecks(pr.statusCheckRollup),
      changedFiles: Number(pr.changedFiles ?? 0),
      additions: Number(pr.additions ?? 0),
      deletions: Number(pr.deletions ?? 0),
      isDraft: Boolean(pr.isDraft),
      url: String(pr.url ?? ""),
    }));
  }

  async approvePr(number: number): Promise<void> {
    const result = await this.run(
      ["gh", "pr", "review", String(number), "--repo", this.repo, "--approve"],
      GITHUB_TIMEOUT,
    );
    if (!result.ok) throw new Error(result.error || result.stderr || "gh pr review failed");
  }

  async mergePr(number: number): Promise<void> {
    const result = await this.run(
      ["gh", "pr", "merge", String(number), "--repo", this.repo, "--squash", "--delete-branch"],
      GITHUB_TIMEOUT,
    );
    if (!result.ok) throw new Error(result.error || result.stderr || "gh pr merge failed");
  }
}
