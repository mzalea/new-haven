// Subprocess + fetch seams, injected so tests can stub them.
import { spawn } from "node:child_process";
import type { CommandResult, FetchFn, RunFn } from "./types.ts";
import { CMD_TIMEOUT, HTTP_TIMEOUT } from "./config.ts";

export const runCommand: RunFn = (args, timeoutMs = CMD_TIMEOUT) =>
  new Promise<CommandResult>((resolve) => {
    const [cmd, ...rest] = args;
    if (!cmd) {
      resolve({ ok: false, stdout: "", stderr: "", error: "no command given" });
      return;
    }
    let stdout = "";
    let stderr = "";
    let settled = false;
    const child = spawn(cmd, rest, { stdio: ["ignore", "pipe", "pipe"] });
    const finish = (result: CommandResult): void => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      resolve(result);
    };
    const timer = setTimeout(() => {
      child.kill("SIGKILL");
      finish({ ok: false, stdout, stderr, error: "timed out" });
    }, timeoutMs);
    child.stdout.on("data", (chunk) => (stdout += chunk.toString()));
    child.stderr.on("data", (chunk) => (stderr += chunk.toString()));
    child.on("error", (err) => finish({ ok: false, stdout, stderr, error: err.message }));
    child.on("close", (code) =>
      finish(
        code === 0
          ? { ok: true, stdout, stderr, error: null }
          : { ok: false, stdout, stderr, error: `exit ${code}` },
      ),
    );
  });

export const fetchUrl: FetchFn = async (url, timeoutMs = HTTP_TIMEOUT) => {
  try {
    const response = await fetch(url, {
      headers: { "User-Agent": "new-haven-dashboard" },
      signal: AbortSignal.timeout(timeoutMs),
    });
    if (!response.ok) return [false, null, `HTTP ${response.status}`];
    return [true, await response.text(), null];
  } catch (err) {
    return [false, null, err instanceof Error ? err.message : String(err)];
  }
};
