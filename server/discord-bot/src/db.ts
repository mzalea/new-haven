/**
 * SQLite persistence. Tables:
 *   link            — Discord<->Minecraft identity (one MC account per Discord user)
 *   invite          — minted referral invites and attribution
 *   feedback_issue  — event_id → GitHub issue mapping + lifecycle status
 *   delivery_queue  — UUID-keyed durable in-game notification queue
 *   kv              — small key/value store (e.g. outbox cursor)
 */
import Database from 'better-sqlite3';

export interface LinkRow {
  discord_id: string;
  uuid: string; // dashed, lowercase
  name: string;
  linked_at: number;
}

export interface InviteRow {
  code: string;
  inviter_discord_id: string;
  created_at: number;
  used_by: string | null;
  used_at: number | null;
}

export interface FeedbackIssueRow {
  event_id: string;
  issue_number: number;
  player_uuid: string;
  player_name: string;
  feedback_text: string;
  status: string;
  status_reason: string | null;
  target_env: string | null;
  created_at: number;
  updated_at: number;
}

export interface DeliveryQueueRow {
  id: number;
  player_uuid: string;
  player_name: string;
  message: string;
  delivered: number;
  created_at: number;
}

export class BotDb {
  private readonly db: Database.Database;

  constructor(path: string) {
    this.db = new Database(path);
    this.db.pragma('journal_mode = WAL');
    this.db.pragma('foreign_keys = ON');
    this.migrate();
  }

  private migrate(): void {
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS link (
        discord_id TEXT PRIMARY KEY,
        uuid       TEXT NOT NULL UNIQUE,
        name       TEXT NOT NULL,
        linked_at  INTEGER NOT NULL
      );
      CREATE TABLE IF NOT EXISTS invite (
        code               TEXT PRIMARY KEY,
        inviter_discord_id TEXT NOT NULL,
        created_at         INTEGER NOT NULL,
        used_by            TEXT,
        used_at            INTEGER
      );
      CREATE INDEX IF NOT EXISTS idx_invite_inviter ON invite (inviter_discord_id);
      CREATE TABLE IF NOT EXISTS member_override (
        discord_id    TEXT PRIMARY KEY,
        bonus_invites INTEGER NOT NULL DEFAULT 0
      );
      CREATE TABLE IF NOT EXISTS manual_attribution (
        discord_id         TEXT PRIMARY KEY,
        inviter_discord_id TEXT NOT NULL
      );
      CREATE TABLE IF NOT EXISTS kv (
        key   TEXT PRIMARY KEY,
        value TEXT NOT NULL
      );
      CREATE TABLE IF NOT EXISTS feedback_issue (
        event_id      TEXT PRIMARY KEY,
        issue_number  INTEGER NOT NULL,
        player_uuid   TEXT NOT NULL,
        player_name   TEXT NOT NULL,
        feedback_text TEXT NOT NULL,
        status        TEXT NOT NULL DEFAULT 'recorded',
        status_reason TEXT,
        target_env    TEXT,
        created_at    INTEGER NOT NULL,
        updated_at    INTEGER NOT NULL
      );
      CREATE INDEX IF NOT EXISTS idx_fi_player ON feedback_issue (player_uuid);
      CREATE INDEX IF NOT EXISTS idx_fi_issue  ON feedback_issue (issue_number);
      CREATE TABLE IF NOT EXISTS delivery_queue (
        id          INTEGER PRIMARY KEY AUTOINCREMENT,
        player_uuid TEXT NOT NULL,
        player_name TEXT NOT NULL,
        message     TEXT NOT NULL,
        delivered   INTEGER NOT NULL DEFAULT 0,
        created_at  INTEGER NOT NULL
      );
      CREATE INDEX IF NOT EXISTS idx_dq_player ON delivery_queue (player_uuid, delivered);
    `);
  }

  /** Small durable key/value store (e.g. the feedback outbox read cursor). */
  getKv(key: string): string | undefined {
    const r = this.db.prepare('SELECT value FROM kv WHERE key = ?').get(key) as
      | { value: string }
      | undefined;
    return r?.value;
  }

  setKv(key: string, value: string): void {
    this.db
      .prepare(
        `INSERT INTO kv (key, value) VALUES (?, ?)
         ON CONFLICT(key) DO UPDATE SET value = excluded.value`,
      )
      .run(key, value);
  }

  getLinkByDiscord(discordId: string): LinkRow | undefined {
    return this.db.prepare('SELECT * FROM link WHERE discord_id = ?').get(discordId) as
      | LinkRow
      | undefined;
  }

  getLinkByUuid(uuid: string): LinkRow | undefined {
    return this.db.prepare('SELECT * FROM link WHERE uuid = ?').get(uuid.toLowerCase()) as
      | LinkRow
      | undefined;
  }

  /** Insert or replace the caller's single link. Returns the previous row, if any. */
  upsertLink(row: LinkRow): LinkRow | undefined {
    const prev = this.getLinkByDiscord(row.discord_id);
    this.db
      .prepare(
        `INSERT INTO link (discord_id, uuid, name, linked_at)
         VALUES (@discord_id, @uuid, @name, @linked_at)
         ON CONFLICT(discord_id) DO UPDATE SET
           uuid = excluded.uuid, name = excluded.name, linked_at = excluded.linked_at`,
      )
      .run({ ...row, uuid: row.uuid.toLowerCase() });
    return prev;
  }

  deleteLink(discordId: string): LinkRow | undefined {
    const prev = this.getLinkByDiscord(discordId);
    this.db.prepare('DELETE FROM link WHERE discord_id = ?').run(discordId);
    return prev;
  }

  allLinks(): LinkRow[] {
    return this.db.prepare('SELECT * FROM link ORDER BY linked_at').all() as LinkRow[];
  }

  countInvitesByInviter(inviterDiscordId: string): number {
    const r = this.db
      .prepare('SELECT COUNT(*) AS n FROM invite WHERE inviter_discord_id = ?')
      .get(inviterDiscordId) as { n: number };
    return r.n;
  }

  insertInvite(row: Pick<InviteRow, 'code' | 'inviter_discord_id' | 'created_at'>): void {
    this.db
      .prepare(
        `INSERT INTO invite (code, inviter_discord_id, created_at, used_by, used_at)
         VALUES (@code, @inviter_discord_id, @created_at, NULL, NULL)`,
      )
      .run(row);
  }

  getInvite(code: string): InviteRow | undefined {
    return this.db.prepare('SELECT * FROM invite WHERE code = ?').get(code) as
      | InviteRow
      | undefined;
  }

  markInviteUsed(code: string, usedBy: string, usedAt: number): void {
    this.db
      .prepare('UPDATE invite SET used_by = ?, used_at = ? WHERE code = ? AND used_by IS NULL')
      .run(usedBy, usedAt, code);
  }

  getBonusInvites(discordId: string): number {
    const r = this.db
      .prepare('SELECT bonus_invites FROM member_override WHERE discord_id = ?')
      .get(discordId) as { bonus_invites: number } | undefined;
    return r?.bonus_invites ?? 0;
  }

  /** Returns the Discord ID of whoever invited this member, manual override first. */
  getInviterFor(discordId: string): string | undefined {
    const manual = this.db
      .prepare('SELECT inviter_discord_id FROM manual_attribution WHERE discord_id = ?')
      .get(discordId) as { inviter_discord_id: string } | undefined;
    if (manual) return manual.inviter_discord_id;
    const auto = this.db
      .prepare('SELECT inviter_discord_id FROM invite WHERE used_by = ? LIMIT 1')
      .get(discordId) as { inviter_discord_id: string } | undefined;
    return auto?.inviter_discord_id;
  }

  setManualInviter(discordId: string, inviterDiscordId: string): void {
    this.db
      .prepare(
        `INSERT INTO manual_attribution (discord_id, inviter_discord_id)
         VALUES (?, ?)
         ON CONFLICT(discord_id) DO UPDATE SET inviter_discord_id = excluded.inviter_discord_id`,
      )
      .run(discordId, inviterDiscordId);
  }

  addBonusInvites(discordId: string, amount: number): void {
    this.db
      .prepare(
        `INSERT INTO member_override (discord_id, bonus_invites)
         VALUES (?, ?)
         ON CONFLICT(discord_id) DO UPDATE SET bonus_invites = bonus_invites + excluded.bonus_invites`,
      )
      .run(discordId, amount);
  }

  // ── feedback_issue ──────────────────────────────────────────────────────────

  getFeedbackIssueByEventId(eventId: string): FeedbackIssueRow | undefined {
    return this.db
      .prepare('SELECT * FROM feedback_issue WHERE event_id = ?')
      .get(eventId) as FeedbackIssueRow | undefined;
  }

  getFeedbackIssueByNumber(issueNumber: number): FeedbackIssueRow | undefined {
    return this.db
      .prepare('SELECT * FROM feedback_issue WHERE issue_number = ?')
      .get(issueNumber) as FeedbackIssueRow | undefined;
  }

  insertFeedbackIssue(row: FeedbackIssueRow): void {
    this.db
      .prepare(
        `INSERT OR IGNORE INTO feedback_issue
         (event_id, issue_number, player_uuid, player_name, feedback_text,
          status, status_reason, target_env, created_at, updated_at)
         VALUES
         (@event_id, @issue_number, @player_uuid, @player_name, @feedback_text,
          @status, @status_reason, @target_env, @created_at, @updated_at)`,
      )
      .run(row);
  }

  allFeedbackIssues(): FeedbackIssueRow[] {
    return this.db
      .prepare('SELECT * FROM feedback_issue ORDER BY created_at')
      .all() as FeedbackIssueRow[];
  }

  // ── delivery_queue ───────────────────────────────────────────────────────────

  enqueueDelivery(playerUuid: string, playerName: string, message: string, now: number): void {
    this.db
      .prepare(
        `INSERT INTO delivery_queue (player_uuid, player_name, message, delivered, created_at)
         VALUES (?, ?, ?, 0, ?)`,
      )
      .run(playerUuid, playerName, message, now);
  }

  pendingDeliveries(playerUuid: string): DeliveryQueueRow[] {
    return this.db
      .prepare(
        'SELECT * FROM delivery_queue WHERE player_uuid = ? AND delivered = 0 ORDER BY created_at',
      )
      .all(playerUuid) as DeliveryQueueRow[];
  }

  markDelivered(id: number): void {
    this.db.prepare('UPDATE delivery_queue SET delivered = 1 WHERE id = ?').run(id);
  }

  close(): void {
    this.db.close();
  }

  transaction<T>(fn: () => T): T {
    return this.db.transaction(fn)();
  }

  updateFeedback(eventId: string, status: string, reason: string | null, env: string | null, now: number): void {
    this.db.prepare(`UPDATE feedback_issue SET status=?, status_reason=?, target_env=?, updated_at=? WHERE event_id=?`)
      .run(status, reason, env, now, eventId);
  }

  enqueueOnce(key: string, uuid: string, name: string, message: string, now: number): void {
    this.transaction(() => {
      if (this.getKv(`delivery:${key}`)) return;
      this.enqueueDelivery(uuid.toLowerCase(), name, message.slice(0, 320), now);
      this.setKv(`delivery:${key}`, 'queued');
    });
  }
}
