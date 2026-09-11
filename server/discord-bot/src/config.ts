/**
 * Environment-backed configuration. Fails fast and loud: a missing required
 * value throws at boot rather than surfacing as a confusing runtime error later.
 */

export interface Config {
  token: string;
  clientId: string;
  guildId: string;
  channels: { start: string; welcome: string; admin: string };
  roles: { member: string; inviter: string };
  consolePipe: string;
  whitelistJson: string;
  sqlitePath: string;
  mcServerAddress: string;
  packUrl: string;
  settlerInviteCap: number;
  relinkRatePerHour: number;
  confirmTimeoutMs: number;
  maxAccountsPerUser: number;
  syncNickname: boolean;
  events: EventsConfig;
  feedback: FeedbackConfig;
}

/**
 * The pack event channel. newhaven-core appends one typed envelope per in-game command to this file
 * (shared ./data mount); the sidecar tails it and dispatches by type. Not gated on any secret — the
 * per-type handlers (e.g. feedback) carry their own enablement.
 */
export interface EventsConfig {
  /** The outbox file newhaven-core writes, as seen inside the sidecar (shared ./data mount). */
  outboxPath: string;
  /**
   * Where the sidecar writes the feedback status projection JSON; read by newhaven-core for
   * /feedback status. Must be on the shared ./data volume so both containers see it.
   * Defaults to feedback-status.json next to the outbox.
   */
  statusPath: string;
}

/**
 * In-game /feedback -> GitHub issues, the first handler on the event channel. `enabled` is derived
 * purely from GITHUB_TOKEN being present, so a deployment without a token simply runs the bot without
 * this handler (no crash, no required var).
 */
export interface FeedbackConfig {
  enabled: boolean;
  github: { token: string; repo: string };
  perHour: number;
  labels: string[];
}

function req(env: NodeJS.ProcessEnv, key: string): string {
  const v = env[key];
  if (v === undefined || v.trim() === '') {
    throw new Error(`Missing required environment variable: ${key}`);
  }
  return v.trim();
}

function num(env: NodeJS.ProcessEnv, key: string, fallback: number): number {
  const raw = env[key];
  if (raw === undefined || raw.trim() === '') return fallback;
  const n = Number(raw);
  if (!Number.isFinite(n)) {
    throw new Error(`Environment variable ${key} must be a number, got: ${raw}`);
  }
  return n;
}

function bool(env: NodeJS.ProcessEnv, key: string, fallback: boolean): boolean {
  const raw = env[key]?.trim().toLowerCase();
  if (raw === undefined || raw === '') return fallback;
  if (['1', 'true', 'yes', 'on'].includes(raw)) return true;
  if (['0', 'false', 'no', 'off'].includes(raw)) return false;
  throw new Error(`Environment variable ${key} must be a boolean, got: ${raw}`);
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  return {
    token: req(env, 'DISCORD_TOKEN'),
    clientId: req(env, 'DISCORD_CLIENT_ID'),
    guildId: req(env, 'DISCORD_GUILD_ID'),
    channels: {
      start: req(env, 'CHANNEL_START'),
      welcome: req(env, 'CHANNEL_WELCOME'),
      admin: req(env, 'CHANNEL_ADMIN'),
    },
    roles: {
      member: req(env, 'ROLE_MEMBER'), // Discord display: "Settler" — auto on link
      inviter: req(env, 'ROLE_INVITER'), // Discord display: "Local" — uncapped /invite
    },
    consolePipe: env.CONSOLE_PIPE?.trim() || '/mcdata/.console.in',
    whitelistJson: env.WHITELIST_JSON?.trim() || '/mcdata/whitelist.json',
    sqlitePath: env.SQLITE_PATH?.trim() || '/state/bot.sqlite',
    mcServerAddress: env.MC_SERVER_ADDRESS?.trim() || 'mc.mzalea.com:25565',
    packUrl: env.PACK_URL?.trim() || 'https://pack.mzalea.com/New-Haven.zip',
    settlerInviteCap: num(env, 'SETTLER_INVITE_CAP', 2),
    relinkRatePerHour: num(env, 'RELINK_RATE_PER_HOUR', 5),
    confirmTimeoutMs: num(env, 'CONFIRM_TIMEOUT_MS', 10_000),
    maxAccountsPerUser: num(env, 'MAX_ACCOUNTS_PER_USER', 1),
    syncNickname: bool(env, 'SYNC_NICKNAME', true),
    events: loadEvents(env),
    feedback: loadFeedback(env),
  };
}

function loadEvents(env: NodeJS.ProcessEnv): EventsConfig {
  // EVENTS_OUTBOX supersedes the legacy FEEDBACK_OUTBOX; the latter is still honored so an existing
  // deployment keeps working until its compose/.env is updated to the typed events.jsonl file.
  const outboxPath =
    env.EVENTS_OUTBOX?.trim() || env.FEEDBACK_OUTBOX?.trim() || '/mcdata/events.jsonl';
  // statusPath defaults to feedback-status.json in the same directory as the outbox.
  const defaultStatusPath = outboxPath.replace(/[^/\\]+$/, 'feedback-status.json');
  return {
    outboxPath,
    statusPath: env.FEEDBACK_STATUS_PATH?.trim() || defaultStatusPath,
  };
}

function loadFeedback(env: NodeJS.ProcessEnv): FeedbackConfig {
  const token = env.GITHUB_TOKEN?.trim() ?? '';
  const labels = (env.FEEDBACK_LABELS?.trim() || 'feedback,in-game')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  return {
    enabled: token.length > 0,
    github: { token, repo: env.GITHUB_REPO?.trim() || 'mzalea/new-haven' },
    perHour: num(env, 'FEEDBACK_PER_HOUR', 5),
    labels,
  };
}
