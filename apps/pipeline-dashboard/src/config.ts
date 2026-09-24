// Static config and timeouts.
import { homedir } from "node:os";
import { join } from "node:path";

export const GH_REPO = "mzalea/new-haven";
export const PACK_HOST = "https://pack.mzalea.com";
export const BETA_CONTAINER = "new-haven-beta";
export const PROD_CONTAINER = "new-haven";
export const PROD_SSH_HOST = "mzalea-mc";

export const STATE_DIR = join(homedir(), ".local", "state", "new-haven");
export const BLOCKS_PATH = join(STATE_DIR, "pipeline-blocks.json");
// Persisted perf trail (per lane): one sample per minute, capped at 24h. Survives
// dashboard restarts so the sparkline isn't wiped on every redeploy.
export const PERF_HISTORY_DIR = join(STATE_DIR, "perf-history");
export const PERF_HISTORY_APPEND_SECONDS = 60;
export const PERF_HISTORY_CAP = 1_440; // 24h at one sample/min
export const PERF_HISTORY_SNAPSHOT_WINDOW = 240; // last ~4h attached to each snapshot

// All timeouts in milliseconds.
export const GITHUB_TIMEOUT = 8_000;
export const HTTP_TIMEOUT = 5_000;
export const CMD_TIMEOUT = 8_000;
export const SSH_TIMEOUT = 8_000;
// Metrics bundle several docker/rcon/log commands into one round trip; give it
// more headroom than a single command (docker stats --no-stream alone is ~2s).
export const METRICS_TIMEOUT = 15_000;
// tps/entities come from RCON (`docker exec … rcon-cli`), and each call opens+closes
// a connection the server logs. Metrics poll far faster than those numbers move, so
// hold the last RCON reading this long and only re-query when it's stale — cpu/mem and
// the log tail stay live every poll; RCON gets hit ~once per this window instead.
export const RCON_METRICS_TTL_MS = 30_000;
// spark: send `spark tps` to the console, wait for its async reply, then scrape
// the log. ssh + a ~3s settle + docker logs; give it comfortable headroom.
export const SPARK_TIMEOUT = 15_000;
export const SPARK_SETTLE_MS = 3_000;
// How often the store re-polls spark (per lane). Kept well above the 3s snapshot
// cadence so prod's console log isn't flooded with [⚡] blocks. See store.ts.
export const SPARK_REFRESH_SECONDS = 25;
export const LOG_TIMEOUT = 30_000;
export const LOG_POLL_MS = 3_000;
export const LOG_STREAM_MAX_MS = 180_000;

// Snapshot age bands. stale: warn + fail healthz. dead: collector stopped, exit
// for restart. dead must exceed one worst-case collection cycle.
export const STALE_FLOOR_SECONDS = 30;
export const DEAD_FLOOR_SECONDS = 180;

// Fields requested from the runs API; also the shape Provider.listRuns returns.
export const RUN_JSON_FIELDS =
  "workflowName,displayTitle,headBranch,headSha,event,status,conclusion,createdAt,updatedAt,url";

// Upper bound on how long a handoff may report "deploying" before the dashboard
// stops believing the progress marker and falls back to the failure marker.
// Derived from the deploy's own budgets: NH_STOP_GRACE 120 + NH_HEALTH_TIMEOUT 600
// + the client publish gate 300, plus slack for the rsyncs between them.
export const DEPLOY_BUDGET_SECONDS = 1500;
