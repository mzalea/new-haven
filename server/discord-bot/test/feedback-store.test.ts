import { describe, expect, it, beforeEach } from 'vitest';
import { BotDb } from '../src/db.js';
import { FeedbackStore, VALID_STATUSES } from '../src/feedback-store.js';
import { writeFile, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

function makeDb(): BotDb {
  return new BotDb(':memory:');
}

function makeStore(db: BotDb): FeedbackStore {
  return new FeedbackStore(db);
}

const BASE = {
  eventId: 'evt-abc-123',
  issueNumber: 42,
  playerUuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5',
  playerName: 'SirZalea',
  feedbackText: 'the boat is too slow',
  now: 1_726_000_000_000,
};

describe('FeedbackStore.recordIssue', () => {
  it('inserts a new mapping and returns isNew=true', () => {
    const store = makeStore(makeDb());
    const result = store.recordIssue(BASE);
    expect(result).toEqual({ issueNumber: 42, isNew: true });
  });

  it('returns the cached issue number for a duplicate event_id (idempotent replay)', () => {
    const store = makeStore(makeDb());
    store.recordIssue(BASE);
    // Simulate crash-after-insert-before-cursor-save: same event replayed
    const result = store.recordIssue({ ...BASE, issueNumber: 999 }); // different number: must return cached
    expect(result).toEqual({ issueNumber: 42, isNew: false });
  });

  it('normalises player UUID to lowercase', () => {
    const db = makeDb();
    const store = makeStore(db);
    store.recordIssue({ ...BASE, playerUuid: 'UPPER-CASE-UUID' });
    const row = db.getFeedbackIssueByEventId(BASE.eventId);
    expect(row?.player_uuid).toBe('upper-case-uuid');
  });

  it('initial status is "recorded"', () => {
    const db = makeDb();
    const store = makeStore(db);
    store.recordIssue(BASE);
    const row = db.getFeedbackIssueByEventId(BASE.eventId);
    expect(row?.status).toBe('recorded');
  });

  it('getByEventId returns undefined for unknown event', () => {
    const store = makeStore(makeDb());
    expect(store.getByEventId('does-not-exist')).toBeUndefined();
  });

  it('getByEventId returns the row after insert', () => {
    const store = makeStore(makeDb());
    store.recordIssue(BASE);
    const row = store.getByEventId(BASE.eventId);
    expect(row?.issue_number).toBe(42);
  });
});

describe('FeedbackStore.writeProjection', () => {
  let tmpFile: string;

  beforeEach(() => {
    tmpFile = join(tmpdir(), `nh-test-proj-${process.pid}-${Math.random()}.json`);
  });

  it('writes a valid JSON projection with by_issue map', async () => {
    const db = makeDb();
    const store = makeStore(db);
    store.recordIssue(BASE);
    await store.writeProjection(tmpFile);
    const raw = await readFile(tmpFile, 'utf8');
    const parsed = JSON.parse(raw) as { v: number; by_issue: Record<string, unknown> };
    expect(parsed.v).toBe(1);
    expect(parsed.by_issue['42']).toMatchObject({
      eventId: BASE.eventId,
      playerUuid: BASE.playerUuid.toLowerCase(),
      playerName: BASE.playerName,
      status: 'recorded',
      reason: null,
      env: null,
    });
    await rm(tmpFile, { force: true });
  });

  it('projection contains all issues from the store', async () => {
    const db = makeDb();
    const store = makeStore(db);
    store.recordIssue(BASE);
    store.recordIssue({ ...BASE, eventId: 'evt-xyz', issueNumber: 7, feedbackText: 'other note' });
    await store.writeProjection(tmpFile);
    const raw = await readFile(tmpFile, 'utf8');
    const parsed = JSON.parse(raw) as { by_issue: Record<string, unknown> };
    expect(Object.keys(parsed.by_issue)).toHaveLength(2);
    await rm(tmpFile, { force: true });
  });

  it('writes atomically (tmp then rename) — no partial reads', async () => {
    const db = makeDb();
    const store = makeStore(db);
    store.recordIssue(BASE);
    // Plant a known-stale value at the target path to verify it gets replaced
    await writeFile(tmpFile, 'STALE');
    await store.writeProjection(tmpFile);
    const content = await readFile(tmpFile, 'utf8');
    expect(content).not.toBe('STALE');
    expect(() => JSON.parse(content)).not.toThrow();
    await rm(tmpFile, { force: true });
  });

  it('VALID_STATUSES retains the legacy values alongside planning and review', () => {
    expect(VALID_STATUSES).toContain('awaiting_review');
    expect(VALID_STATUSES).toContain('disposition_review');
    expect(VALID_STATUSES).toContain('recorded');
    expect(VALID_STATUSES).toContain('needs_information');
    expect(VALID_STATUSES).toContain('being_investigated');
    expect(VALID_STATUSES).toContain('in_beta_testing');
    expect(VALID_STATUSES).toContain('available_on_live');
    expect(VALID_STATUSES).toContain('not_planned');
  });
});

describe('FeedbackStore — existing state preservation', () => {
  it('does not overwrite an existing issue on duplicate insert', () => {
    const db = makeDb();
    const store = makeStore(db);
    store.recordIssue(BASE);
    // Second insert for same event_id (different issue_number) must be a no-op
    store.recordIssue({ ...BASE, issueNumber: 9999 });
    const row = db.getFeedbackIssueByEventId(BASE.eventId);
    expect(row?.issue_number).toBe(42); // original preserved
  });

  it('two different event_ids get distinct rows', () => {
    const db = makeDb();
    const store = makeStore(db);
    store.recordIssue(BASE);
    store.recordIssue({ ...BASE, eventId: 'evt-other', issueNumber: 99 });
    expect(db.allFeedbackIssues()).toHaveLength(2);
  });
});
