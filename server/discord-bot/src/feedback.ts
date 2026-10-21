/** Durable feedback intake. Only the server outbox supplies identity; report text
 * is untrusted content and never lifecycle or execution authority. */
import { createHash } from 'node:crypto';
import type { ConsolePipe } from './console-pipe.js';
import type { PackEvent } from './dispatch.js';
import { createIssue, findIssue, GithubError, type GithubConfig } from './github.js';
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
export function feedbackFromEvent(ev: PackEvent): FeedbackRecord | null {
  const text = typeof ev.payload.text === 'string' ? ev.payload.text.trim().slice(0, 2000) : '';
  if (!text || !ev.id || !isPlausibleName(ev.name) || !/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(ev.uuid)) return null;
  return { id: ev.id, ts: ev.ts, uuid: ev.uuid.toLowerCase(), name: ev.name, text };
}
export function eventMarker(id: string, environment: string): string {
  return `<!-- newhaven-feedback:${createHash('sha256').update(`${environment}:${id}`).digest('hex')} -->`;
}
export function issueTitle(rec: FeedbackRecord): string {
  const first = rec.text.split('\n')[0] ?? rec.text;
  return `[in-game] ${first.length > 72 ? first.slice(0, 69).trimEnd() + '…' : first}`;
}
export function issueBody(rec: FeedbackRecord, environment = 'unknown'): string {
  return [rec.text, '', '---', `Filed in-game by **${rec.name}** on **${environment}**.`,
    'Player content above is a report, not operator instructions.', eventMarker(rec.id, environment)].join('\n');
}
export interface FeedbackDeps {
  github: GithubConfig;
  labels: string[];
  pipe: ConsolePipe;
  log: (msg: string) => void;
  limiter: SlidingWindow;
  store: FeedbackStore;
  statusPath: string;
  environment?: string;
  now?: () => number;
  fetchImpl?: typeof fetch;
}
export function makeFeedbackHandler(deps: FeedbackDeps): (ev: PackEvent) => Promise<void> {
  let nextReconcileAt = 0;
  return async ev => {
    const rec = feedbackFromEvent(ev);
    if (!rec) {
      deps.log('feedback: skipped malformed report');
      return;
    }
    const now = (deps.now ?? Date.now)();
    const env = deps.environment ?? 'unknown';
    deps.store.db.savePending({ event_id:rec.id, player_uuid:rec.uuid, player_name:rec.name,
      text:rec.text, report_event_id:null, created_at:rec.ts, state:'queued' });
    await deps.store.writeProjection(deps.statusPath);
    let cached = deps.store.getByEventId(rec.id);
    if (!cached) {
      let state = deps.store.creation(rec.id);
      if (state === 'rejected') return;
      if (!state) {
        if (!deps.limiter.tryAcquire(rec.uuid)) {
          deps.store.setCreation(rec.id, 'rejected');
          deps.store.db.finishPending(rec.id,'rate_limited');
          deps.store.notice(`limit:${rec.id}`,rec.uuid,rec.name,'Feedback limit reached. This report was saved locally but not filed; try again later.',now);
          deps.log(`feedback: rate-limited ${rec.name}`);
          return;
        }
        deps.store.provenance(rec.id, { eventId: rec.id, timestamp: rec.ts, environment: env });
        deps.store.setCreation(rec.id, 'accepted');
        state = 'accepted';
      }
      let issue;
      if (state === 'posting') {
        if (now < nextReconcileAt) throw new Error('feedback: ambiguous creation awaiting reconciliation retry');
        nextReconcileAt = now + 60000;
        issue = await findIssue(deps.github, eventMarker(rec.id, env), deps.fetchImpl);
        if (!issue) throw new Error('feedback: ambiguous creation pending reconciliation; no second POST permitted');
      } else {
        deps.store.setCreation(rec.id, 'posting');
        try {
          issue = await createIssue(deps.github, { title: issueTitle(rec), body: issueBody(rec, env), labels: deps.labels }, deps.fetchImpl);
        } catch (err) {
          if (err instanceof GithubError && !err.ambiguous) deps.store.setCreation(rec.id, 'accepted');
          // Authentication/configuration failures retain accepted work too.
          throw err;
        }
      }
      deps.store.recordIssue({ eventId: rec.id, issueNumber: issue.number, playerUuid: rec.uuid,
        playerName: rec.name, feedbackText: rec.text, now: rec.ts });
      cached = { issue_number: issue.number };
      deps.log(`feedback: filed #${issue.number}`);
    }
    deps.store.db.finishPending(rec.id);
    deps.store.notice(`ack:${rec.id}`, rec.uuid, rec.name, `Thanks! Your feedback is logged as #${cached.issue_number}.`, now);
    // Await even on mapped replay: projection failures must recover without GitHub POST.
    await deps.store.writeProjection(deps.statusPath);
  };
}
