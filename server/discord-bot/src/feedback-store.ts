/**
 * Feedback lifecycle store: maps event IDs to GitHub issue numbers, tracks status,
 * and writes the status projection file the Minecraft server reads for /feedback status.
 *
 * Idempotency contract: recordIssue() checks for an existing event_id row before inserting.
 * If the sidecar crashes after createIssue() returns but before recordIssue() is called, the
 * next restart re-reads the same event (cursor not advanced), finds no DB record, and calls
 * GitHub again — this can produce a duplicate issue (at-most-twice). All other crash points
 * are covered: if the row exists, we skip GitHub entirely.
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
  constructor(private readonly db: BotDb) {}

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
   * Call AFTER createIssue() succeeds so the real issue number is known. A crash between
   * createIssue() and this call leaves no record → the next restart may call GitHub again
   * (acceptable; rare at-most-twice scenario — see module comment).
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
    this.db.insertFeedbackIssue(row);
    return { issueNumber: params.issueNumber, isNew: true };
  }

  /**
   * Write the status projection JSON atomically. Callers should fire-and-forget this
   * (void + log error) so a slow filesystem never wedges the feedback handler.
   */
  async writeProjection(statusPath: string): Promise<void> {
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
    const json = JSON.stringify({ v: 1, by_issue: byIssue });
    const tmp = `${statusPath}.tmp`;
    await writeFile(tmp, json, 'utf8');
    await rename(tmp, statusPath);
  }
}
