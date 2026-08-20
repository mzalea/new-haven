/**
 * The feedback "plugin": turns one outbox line from newhaven-core's /feedback command into a GitHub
 * issue, then acks the player in-game. Wired to {@link OutboxTail} in index.ts.
 *
 * Failure policy mirrors the tailer's retry contract:
 *  - unparseable line  → log + return (consume; a malformed line never fixes itself)
 *  - rate-limited      → tell the player + return (consume; they're spamming)
 *  - GitHub, retryable → throw (tailer keeps the line and retries when GitHub is back)
 *  - GitHub, permanent → alert admin + tell the player + return (consume; don't wedge the queue)
 */
import type { ConsolePipe } from './console-pipe.js';
import { createIssue, GithubError, type GithubConfig } from './github.js';
import { isPlausibleName } from './mojang.js';
import type { SlidingWindow } from './rate-limit.js';

export interface FeedbackRecord {
  id: string;
  ts: number;
  uuid: string;
  name: string;
  text: string;
}

/** Parse one outbox line. Returns null (skip) for anything malformed or empty. */
export function parseRecord(line: string): FeedbackRecord | null {
  let raw: unknown;
  try {
    raw = JSON.parse(line);
  } catch {
    return null;
  }
  if (typeof raw !== 'object' || raw === null) return null;
  const r = raw as Record<string, unknown>;
  if (typeof r.text !== 'string' || typeof r.name !== 'string' || typeof r.uuid !== 'string') return null;
  const text = r.text.trim();
  if (!text) return null;
  return {
    id: typeof r.id === 'string' ? r.id : '',
    ts: typeof r.ts === 'number' ? r.ts : 0,
    uuid: r.uuid,
    name: r.name,
    text,
  };
}

export function issueTitle(rec: FeedbackRecord): string {
  const firstLine = rec.text.split('\n')[0] ?? rec.text;
  const clipped = firstLine.length > 72 ? firstLine.slice(0, 69).trimEnd() + '…' : firstLine;
  return `[in-game] ${clipped}`;
}

export function issueBody(rec: FeedbackRecord): string {
  const when = rec.ts > 0 ? new Date(rec.ts).toISOString() : 'unknown time';
  return [
    rec.text,
    '',
    '---',
    `*Filed in-game via \`/feedback\` by **${rec.name}** (\`${rec.uuid}\`) at ${when}.*`,
  ].join('\n');
}

/** Best-effort in-game notice; skipped silently if the name is unsafe or the server is down. */
function notify(pipe: ConsolePipe, name: string, message: string, color: string): void {
  if (!isPlausibleName(name)) return; // never write an unvalidated name into a console command
  const component = JSON.stringify({ text: message, color });
  try {
    pipe.writeLine(`tellraw ${name} ${component}`);
  } catch {
    // ServerDownError etc. — the ack is a courtesy; the issue is already filed.
  }
}

export interface FeedbackDeps {
  github: GithubConfig;
  labels: string[];
  pipe: ConsolePipe;
  /** Admin-channel + console logger (index.ts `log`). */
  log: (msg: string) => void;
  limiter: SlidingWindow;
  fetchImpl?: typeof fetch;
}

export function makeFeedbackHandler(deps: FeedbackDeps): (line: string) => Promise<void> {
  return async (line: string): Promise<void> => {
    const rec = parseRecord(line);
    if (!rec) {
      deps.log('feedback: skipped an unparseable outbox line');
      return;
    }

    if (!deps.limiter.tryAcquire(rec.uuid)) {
      deps.log(`feedback: rate-limited ${rec.name}`);
      notify(deps.pipe, rec.name, "You've sent a lot of feedback just now — please try again shortly.", 'yellow');
      return;
    }

    try {
      const issue = await createIssue(
        deps.github,
        { title: issueTitle(rec), body: issueBody(rec), labels: deps.labels },
        deps.fetchImpl,
      );
      deps.log(`feedback: filed #${issue.number} from ${rec.name} — ${issue.url}`);
      notify(deps.pipe, rec.name, `Thanks! Your feedback is logged as #${issue.number}. ✔`, 'green');
    } catch (err) {
      const retryable = err instanceof GithubError ? err.retryable : true;
      if (retryable) {
        // Console-only (no admin spam): the tailer will retry this same line each poll until GitHub is back.
        console.warn(`feedback: GitHub unreachable, will retry ${rec.name}'s note: ${(err as Error).message}`);
        throw err;
      }
      deps.log(`feedback: PERMANENT GitHub failure — dropping ${rec.name}'s note: ${(err as Error).message}`);
      notify(deps.pipe, rec.name, "Your feedback couldn't be filed right now — the crew has been alerted.", 'red');
    }
  };
}
