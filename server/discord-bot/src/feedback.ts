/**
 * The feedback handler: turns a "feedback" event (from newhaven-core's /feedback command) into a GitHub
 * issue, then acks the player in-game. Registered under type "feedback" in the dispatcher (dispatch.ts),
 * which is wired to {@link OutboxTail} in index.ts.
 *
 * Failure policy mirrors the tailer's retry contract:
 *  - no usable text    → log + return (consume; a malformed event never fixes itself)
 *  - rate-limited      → tell the player + return (consume; they're spamming)
 *  - event already in store → return without calling GitHub (crash-after-cursor idempotency)
 *  - GitHub, retryable → throw (tailer keeps the line and retries when GitHub is back)
 *  - GitHub, permanent → alert admin + tell the player + return (consume; don't wedge the queue)
 *
 * After a successful issue creation the event_id→issue_number mapping is recorded in SQLite
 * and the status projection file is rewritten atomically (best-effort; a write failure is
 * logged but never stalls the cursor advance).
 */
import type { ConsolePipe } from './console-pipe.js';
import type { PackEvent } from './dispatch.js';
import { createIssue, GithubError, type GithubConfig } from './github.js';
import { isPlausibleName } from './mojang.js';
import type { SlidingWindow } from './rate-limit.js';
import type { FeedbackStore } from './feedback-store.js';

export interface FeedbackRecord {
  id: string;
  ts: number;
  uuid: string;
  name: string;
  text: string;
}

/** Pull the feedback fields out of an event envelope. Returns null if there's no usable text. */
export function feedbackFromEvent(ev: PackEvent): FeedbackRecord | null {
  const text = typeof ev.payload.text === 'string' ? ev.payload.text.trim() : '';
  if (!text) return null;
  return { id: ev.id, ts: ev.ts, uuid: ev.uuid, name: ev.name, text };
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
  store: FeedbackStore;
  statusPath: string;
  now?: () => number;
  fetchImpl?: typeof fetch;
}

export function makeFeedbackHandler(deps: FeedbackDeps): (ev: PackEvent) => Promise<void> {
  const nowMs = deps.now ?? (() => Date.now());
  return async (ev: PackEvent): Promise<void> => {
    const rec = feedbackFromEvent(ev);
    if (!rec) {
      deps.log('feedback: skipped an event with no text');
      return;
    }

    // Idempotency: if this event_id was already processed in a prior run (handler completed
    // but cursor save was interrupted), skip GitHub entirely.
    const cached = deps.store.getByEventId(rec.id);
    if (cached) {
      deps.log(
        `feedback: event ${rec.id} already mapped to #${cached.issue_number} — skipping (idempotent replay)`,
      );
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
      // Record mapping now, before returning, so a cursor-advance crash leaves the record
      // in place and the next restart skips GitHub (idempotent).
      deps.store.recordIssue({
        eventId: rec.id,
        issueNumber: issue.number,
        playerUuid: rec.uuid,
        playerName: rec.name,
        feedbackText: rec.text,
        now: nowMs(),
      });
      deps.log(`feedback: filed #${issue.number} from ${rec.name} — ${issue.url}`);
      notify(deps.pipe, rec.name, `Thanks! Your feedback is logged as #${issue.number}. ✔`, 'green');
      // Best-effort projection update — never stalls the cursor advance.
      void deps.store.writeProjection(deps.statusPath).catch((e: unknown) => {
        console.error(`feedback-store: projection write failed: ${(e as Error).message}`);
      });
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
