import { test } from "node:test";
import assert from "node:assert/strict";
import type { CommandResult, RuntimeSpec } from "./types.ts";
import { GitHubActionsProvider } from "./github.ts";

const ok = (stdout: string): CommandResult => ({ ok: true, stdout, stderr: "", error: null });
const local = (container: string): RuntimeSpec => ({ kind: "local", container, markerPath: "", failurePath: "", progressPath: "" });
const remote = (container: string, sshHost: string): RuntimeSpec => ({ kind: "remote", container, sshHost, markerPath: "", failurePath: "", progressPath: "" });

test("provider routes reads through the injected runner, no live gh", async () => {
  const calls: string[][] = [];
  const run = async (args: string[]): Promise<CommandResult> => {
    calls.push(args);
    if (args[1] === "run" && args.includes("list")) return ok(JSON.stringify([{ workflowName: "CI", headSha: "abc" }]));
    if (args[1] === "api") return ok(JSON.stringify([{ sha: "abc123" }]));
    if (args[0] === "docker" && args[1] === "inspect") return ok(JSON.stringify({ Running: true, Status: "running" }));
    return { ok: false, stdout: "", stderr: "", error: "unexpected" };
  };
  const provider = new GitHubActionsProvider({ run });
  assert.equal(await provider.refSha("main"), "abc123");
  assert.deepEqual(await provider.listRuns(), [{ workflowName: "CI", headSha: "abc" }]);
  const [state, error] = await provider.runtimeLocal("c");
  assert.equal(state?.Status, "running");
  assert.equal(error, null);
  assert.ok(calls.length > 0);
});

test("playerCount uses docker exec locally and ssh remotely", async () => {
  const calls: string[][] = [];
  const run = async (args: string[]): Promise<CommandResult> => {
    calls.push(args);
    return ok("localhost:25565 : version=1.21.1 online=2 max=20");
  };
  const provider = new GitHubActionsProvider({ run });
  assert.deepEqual(await provider.playerCount(local("beta-c")), [2, 20, null]);
  assert.deepEqual(calls.at(-1), ["docker", "exec", "beta-c", "mc-monitor", "status"]);
  await provider.playerCount(remote("prod-c", "prod-h"));
  assert.equal(calls.at(-1)![0], "ssh");
  assert.ok(calls.at(-1)!.at(-1)!.includes("docker exec prod-c mc-monitor status"));
});

test("serverLog merges stderr locally and over ssh", async () => {
  const calls: string[][] = [];
  const run = async (args: string[]): Promise<CommandResult> => {
    calls.push(args);
    return ok("line-one");
  };
  const provider = new GitHubActionsProvider({ run });
  const [okFlag, text] = await provider.serverLog(local("c"), 10);
  assert.equal(okFlag, true);
  assert.equal(text, "line-one");
  assert.deepEqual(calls.at(-1), ["sh", "-c", "docker logs --tail 10 c 2>&1"]);
  await provider.serverLog(remote("c", "h"), 10);
  assert.equal(calls.at(-1)![0], "ssh");
  assert.ok(calls.at(-1)!.at(-1)!.includes("docker logs --tail 10 c 2>&1"));
});

test("sparkMetrics sends spark tps to the console and parses the scraped block", async () => {
  const calls: string[][] = [];
  const sparkBlock = [
    "[16:35:28] [spark-worker/INFO] [.../...]: [⚡] TPS from last 5s, 10s, 1m, 5m, 15m:",
    "[16:35:28] [spark-worker/INFO] [.../...]: [⚡]  19.97, 19.99, 20.0, 20.0, *20.0",
    "[16:35:28] [spark-worker/INFO] [.../...]: [⚡] Tick durations (min/med/95%ile/max ms) from last 10s, 1m:",
    "[16:35:28] [spark-worker/INFO] [.../...]: [⚡]  0.1/1.2/49.9/50.1;  0.1/1.1/1.6/50.1",
    "[16:35:28] [spark-worker/INFO] [.../...]: [⚡] CPU usage from last 10s, 1m, 15m:",
    "[16:35:28] [spark-worker/INFO] [.../...]: [⚡]  32%, 40%, 38%  (system)",
    "[16:35:28] [spark-worker/INFO] [.../...]: [⚡]  30%, 40%, 37%  (process)",
  ].join("\n");
  const run = async (args: string[]): Promise<CommandResult> => {
    calls.push(args);
    return ok(sparkBlock);
  };
  const provider = new GitHubActionsProvider({ run });
  const local1 = await provider.sparkMetrics(local("c"));
  assert.equal(local1.error, null);
  assert.deepEqual(local1.tps, { s5: 19.97, s10: 19.99, m1: 20, m5: 20, m15: 20 });
  assert.equal(local1.tick10s.p95, 49.9);
  assert.equal(local1.cpuProcess.m1, 40);
  // local drives `sh -c`; the script sends spark tps via console and scrapes the log
  const localCmd = calls.at(-1)!;
  assert.equal(localCmd[0], "sh");
  assert.ok(localCmd[2]!.includes("mc-send-to-console spark tps"));
  assert.ok(localCmd[2]!.includes("docker logs --since"));
  // remote goes over ssh
  await provider.sparkMetrics(remote("c", "h"));
  assert.equal(calls.at(-1)![0], "ssh");
});

test("sparkMetrics reports an error when the console yields nothing", async () => {
  const run = async (): Promise<CommandResult> => ok("");
  const provider = new GitHubActionsProvider({ run });
  const m = await provider.sparkMetrics(local("c"));
  assert.notEqual(m.error, null);
  assert.equal(m.tps.m1, null);
});

test("compare returns ahead/behind counts", async () => {
  const calls: string[][] = [];
  const run = async (args: string[]): Promise<CommandResult> => {
    calls.push(args);
    return ok(JSON.stringify({ status: "ahead", ahead_by: 3, behind_by: 0 }));
  };
  const provider = new GitHubActionsProvider({ run });
  assert.deepEqual(await provider.compare("base", "head"), { status: "ahead", aheadBy: 3, behindBy: 0, commits: [] });
  assert.deepEqual(calls.at(-1), ["gh", "api", "repos/mzalea/new-haven/compare/base...head"]);
});

test("compare surfaces staged commits newest-first, one row per PR", async () => {
  const run = async (): Promise<CommandResult> => ok(JSON.stringify({
    status: "ahead",
    ahead_by: 4,
    behind_by: 0,
    commits: [
      // squash merge: single commit tagged with the PR number
      { sha: "1111111111", commit: { message: "fix(supp): make wicker_fence jumpable (#164)" } },
      // merge PR: the merge commit + the branch commit it folds in (same title, no PR)
      { sha: "2222222222", commit: { message: "Merge pull request #165 from mzalea/x\n\nfeat(tempo): slow saplings" } },
      { sha: "3333333333", commit: { message: "feat(tempo): slow saplings" } },
      // a genuine direct-to-main commit (no PR, unique title) — must survive
      { sha: "4444444444", commit: { message: "hotfix: bump heap" } },
    ],
  }));
  const provider = new GitHubActionsProvider({ run });
  const cmp = await provider.compare("base", "head");
  assert.deepEqual(cmp.commits, [
    { sha: "44444444", pr: null, title: "hotfix: bump heap" },
    { sha: "22222222", pr: 165, title: "feat(tempo): slow saplings" },
    { sha: "11111111", pr: 164, title: "fix(supp): make wicker_fence jumpable (#164)" },
  ]);
});

test("commitMeta returns the title line and normalized date", async () => {
  const run = async (): Promise<CommandResult> =>
    ok(JSON.stringify({ commit: { message: "fix: thing\n\nbody", committer: { date: "2026-08-24T02:50:40Z" } } }));
  const provider = new GitHubActionsProvider({ run });
  assert.deepEqual(await provider.commitMeta("abc"), { title: "fix: thing", date: "2026-08-24T02:50:40Z", treeSha: null });
});

test("commitMeta includes validated tree identity for squash-promotion equality", async () => {
  for (const tree of ["a".repeat(40), "invalid", "", null]) {
    const run = async (): Promise<CommandResult> =>
      ok(JSON.stringify({ commit: { message: "release", tree: { sha: tree } } }));
    const provider = new GitHubActionsProvider({ run });
    assert.equal((await provider.commitMeta("release")).treeSha, tree === "a".repeat(40) ? tree : null);
  }
});

test("serverMetrics throttles RCON: a second poll within TTL skips rcon-cli and reuses the cached reading", async () => {
  const scripts: string[] = [];
  const metricsOut =
    "50.00% 1.5GiB / 10GiB\n__NHTPS__\nOverall: 20.0 TPS (6.3 ms/tick)\n__NHENT__\nTotal: 254\n__NHSTALL__\n0\n__NHFAR__\n0\n";
  const run = async (args: string[]): Promise<CommandResult> => {
    if (args[0] === "sh" && args[1] === "-c" && (args[2] ?? "").includes("docker stats")) {
      scripts.push(args[2]!);
      return ok(metricsOut);
    }
    return { ok: false, stdout: "", stderr: "", error: "unexpected" };
  };
  const provider = new GitHubActionsProvider({ run });
  const first = await provider.serverMetrics(local("c"));
  const second = await provider.serverMetrics(local("c"));

  assert.equal(scripts.length, 2);
  assert.ok(scripts[0]!.includes("rcon-cli"), "first poll queries RCON");
  assert.ok(!scripts[1]!.includes("rcon-cli"), "second poll within TTL skips RCON");
  assert.equal(first.tps, 20);
  assert.equal(second.tps, 20, "cached tps is reused when RCON is skipped");
  assert.equal(second.entityCount, 254, "cached entity count is reused when RCON is skipped");
});
