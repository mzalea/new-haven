// Static config and timeouts.
import { homedir } from "node:os";
import { join } from "node:path";

export const GH_REPO = "mzalea/new-haven";
export const PACK_HOST = "https://pack.mzalea.com";
export const BETA_CONTAINER = "new-haven-beta";
export const PROD_CONTAINER = "new-haven";
export const PROD_SSH_HOST = "mzalea-mc";

export const BLOCKS_PATH = join(homedir(), ".local", "state", "new-haven", "pipeline-blocks.json");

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
