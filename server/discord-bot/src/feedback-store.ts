/**
 * Feedback lifecycle store: maps event IDs to GitHub issue numbers, tracks status,
 * and writes the status projection file the Minecraft server reads for /feedback status.
 *
 * Creation intent is persisted before POST. Ambiguous outcomes are reconciled by
 * a stable GitHub marker before proceeding; this is not a distributed transaction.
 *
 * Projection write: atomic rename-over so readers (Minecraft mod) never see a partial file.
 */
import { writeFile, rename } from 'node:fs/promises';
import type { BotDb, FeedbackIssueRow } from './db.js';

export const VALID_STATUSES = [
  'recorded',
  'needs_information',
  'being_investigated',
  'in_beta_testing',
  'available_on_live',
  'not_planned',
  'planning', 'awaiting_review', 'disposition_review', 'approved', 'in_development',
  'deferred', 'closed', 'archived',
] as const;

export type FeedbackStatus = (typeof VALID_STATUSES)[number];

function isValidStatus(s: string): s is FeedbackStatus {
  return (VALID_STATUSES as readonly string[]).includes(s);
}

export interface RecordIssueParams {
  eventId: string;
  issueNumber: number;
  playerUuid: string;
  playerName: string;
  feedbackText: string;
  now: number;
}

export interface RecordIssueResult {
  issueNumber: number;
  /** True if newly inserted; false if already existed (idempotent replay). */
  isNew: boolean;
}

export class FeedbackStore {
  private projectionTail: Promise<void> = Promise.resolve();
  constructor(readonly db: BotDb) {}

  creation(eventId: string): string | undefined { return this.db.getKv(`creation:${eventId}`); }
  setCreation(eventId: string, state: string): void { this.db.setKv(`creation:${eventId}`, state); }
  provenance(eventId: string, value: unknown): void {
    this.db.setKv(`feedback-source:${eventId}`, JSON.stringify(value));
  }
  notice(eventId: string, uuid: string, name: string, message: string, now: number): void {
    this.db.enqueueOnce(eventId, uuid, name, message, now);
  }

  /**
   * Look up an existing event_id → issue_number mapping without inserting.
   * Returns undefined if this event has never been recorded.
   */
  getByEventId(eventId: string): Pick<FeedbackIssueRow, 'issue_number'> | undefined {
    return this.db.getFeedbackIssueByEventId(eventId);
  }

  /**
   * Record the event_id → issue_number mapping. If already recorded (crash-after-DB-insert
   * replay), returns the cached issue number instead of inserting again.
   *
   * Call after creation or marker reconciliation returns the real issue number.
   */
  recordIssue(params: RecordIssueParams): RecordIssueResult {
    const existing = this.db.getFeedbackIssueByEventId(params.eventId);
    if (existing) return { issueNumber: existing.issue_number, isNew: false };

    const row: FeedbackIssueRow = {
      event_id: params.eventId,
      issue_number: params.issueNumber,
      player_uuid: params.playerUuid.toLowerCase(),
      player_name: params.playerName,
      feedback_text: params.feedbackText,
      status: 'recorded',
      status_reason: null,
      target_env: null,
      created_at: params.now,
      updated_at: params.now,
    };
    this.db.transaction(() => {
      this.db.insertFeedbackIssue(row);
      this.db.finishPending(params.eventId);
      this.db.appendHistory({ operation_id: `received:${params.eventId}`, event_id: params.eventId,
        at: params.now, actor: 'player', status: 'recorded', summary: 'Report received.',
        next_action: 'Investigation has not started yet.', related_issue: null });
    });
    return { issueNumber: params.issueNumber, isNew: true };
  }

  /**
   * Serialize snapshots and await atomic publication. Replay retries failed writes.
   */
  async writeProjection(statusPath: string): Promise<void> {
    const previous = this.projectionTail;
    const next = previous.then(() => this.publish(statusPath), () => this.publish(statusPath));
    this.projectionTail = next;
    return next;
  }

  private async publish(statusPath: string): Promise<void> {
    const rows = this.db.allFeedbackIssues();
    const byIssue: Record<string, unknown> = {};
    for (const r of rows) {
      if (!isValidStatus(r.status)) continue; // skip corrupted rows
      byIssue[String(r.issue_number)] = {
        eventId: r.event_id,
        playerUuid: r.player_uuid,
        playerName: r.player_name,
        status: r.status,
        reason: r.status_reason ?? null,
        env: r.target_env ?? null,
        updatedAt: r.updated_at,
      };
    }
    const reports: Record<string, unknown> = {};
    for (const r of rows) {
      const history = this.db.history(r.event_id);
      const last = history.at(-1);
      reports[r.event_id] = { eventId: r.event_id, issueNumber: r.issue_number,
        playerUuid: r.player_uuid, playerName: r.player_name, text: r.feedback_text,
        status: r.status, reason: r.status_reason, env: r.target_env,
        createdAt: r.created_at, updatedAt: r.updated_at,
        summary: last?.actor === 'legacy' && r.status_reason ? r.status_reason : last?.summary ?? '', nextAction: last?.next_action ?? '',
        history: history.map(h => ({ operationId: h.operation_id, sequence: h.id, at: h.at, actor: h.actor, status: h.status,
          summary: h.summary, nextAction: h.next_action, relatedIssue: h.related_issue })),
        readSequence: this.db.readSequence(r.player_uuid,r.event_id),
        readSequences: this.db.readSequences(r.player_uuid,r.event_id) };
    }
    const v2 = statusPath.replace(/\.json$/, '') + '-v2.json';
    const tempV2 = `${v2}.${process.pid}.tmp`;
    await writeFile(tempV2, JSON.stringify({ v: 2, generatedAt: Date.now(), reports,
      pending: this.db.pending().filter(p => p.state !== 'posted') }), { encoding: 'utf8', mode: 0o600 });
    await rename(tempV2, v2);
    // Old Core still receives its six-state vocabulary during the bot-first rollout.
    for (const value of Object.values(byIssue)) {
      const entry = value as {status:string};
      if (['planning','awaiting_review','disposition_review','approved','in_development'].includes(entry.status)) entry.status = 'being_investigated';
      if (['deferred','closed','archived'].includes(entry.status)) entry.status = 'not_planned';
    }
    const json = JSON.stringify({ v: 1, by_issue: byIssue });
    const tmp = `${statusPath}.${process.pid}.tmp`;
    await writeFile(tmp, json, { encoding: 'utf8', mode: 0o600 });
    await rename(tmp, statusPath);
  }
}
