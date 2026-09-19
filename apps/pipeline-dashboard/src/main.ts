// Entry point: parse args, start the collector, bind the loopback server, run the
// watchdog (exit non-zero when the collector goes dead so a supervisor restarts).
import { parseArgs } from "node:util";
import { fileURLToPath } from "node:url";
import { dirname, join, resolve } from "node:path";
import { SnapshotStore } from "./store.ts";
import { createDashboardServer } from "./server.ts";
import { classifyFreshness } from "./evaluate.ts";

interface Args {
  port: number;
  refreshSeconds: number;
  repoRoot: string;
  webDir: string;
}

function parse(): Args {
  const { values } = parseArgs({
    options: {
      port: { type: "string", default: "8765" },
      "refresh-seconds": { type: "string", default: "3" },
      "repo-root": { type: "string" },
    },
  });
  const here = dirname(fileURLToPath(import.meta.url)); // dist/ (built) or src/ (dev)
  const appRoot = resolve(here, "..");
  return {
    port: Number(values.port),
    refreshSeconds: Number(values["refresh-seconds"]),
    repoRoot: values["repo-root"] ? resolve(values["repo-root"]) : resolve(appRoot, "..", ".."),
    webDir: join(appRoot, "web"),
  };
}

async function main(): Promise<number> {
  const args = parse();
  const store = new SnapshotStore(args.repoRoot, args.refreshSeconds);
  store.start();
  const server = createDashboardServer(store, { webDir: args.webDir, repoRoot: args.repoRoot });
  await new Promise<void>((ready) => server.listen(args.port, "127.0.0.1", ready));
  console.error(`pipeline dashboard on http://127.0.0.1:${args.port} (repo-root ${args.repoRoot})`);

  const pollMs = Math.max(1_000, Math.min(5_000, args.refreshSeconds * 1_000));
  return await new Promise<number>((done) => {
    const timer = setInterval(() => {
      const age = store.secondsSinceUpdate();
      if (classifyFreshness(age, args.refreshSeconds) === "dead") {
        console.error(`collector stalled: no snapshot in ${age.toFixed(0)}s; exiting for restart`);
        clearInterval(timer);
        done(1);
      }
    }, pollMs);
    const shutdown = (): void => {
      clearInterval(timer);
      done(0);
    };
    process.on("SIGINT", shutdown);
    process.on("SIGTERM", shutdown);
  });
}

main()
  .then((code) => process.exit(code))
  .catch((err) => {
    console.error(err);
    process.exit(1);
  });
