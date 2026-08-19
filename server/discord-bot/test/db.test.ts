import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { BotDb } from '../src/db.js';

let db: BotDb;

beforeEach(() => {
  db = new BotDb(':memory:');
});
afterEach(() => db.close());

describe('link table', () => {
  it('upserts and reads back a link', () => {
    const prev = db.upsertLink({ discord_id: 'd1', uuid: 'U1', name: 'Alice', linked_at: 1 });
    expect(prev).toBeUndefined();
    const row = db.getLinkByDiscord('d1');
    expect(row?.name).toBe('Alice');
    expect(row?.uuid).toBe('u1'); // stored lowercased
  });

  it('re-link updates the single row and returns the previous', () => {
    db.upsertLink({ discord_id: 'd1', uuid: 'u1', name: 'Alice', linked_at: 1 });
    const prev = db.upsertLink({ discord_id: 'd1', uuid: 'u2', name: 'Alice2', linked_at: 2 });
    expect(prev?.uuid).toBe('u1');
    expect(db.allLinks()).toHaveLength(1);
    expect(db.getLinkByDiscord('d1')?.uuid).toBe('u2');
  });

  it('enforces one-user-per-uuid via unique constraint', () => {
    db.upsertLink({ discord_id: 'd1', uuid: 'u1', name: 'Alice', linked_at: 1 });
    expect(() =>
      db.upsertLink({ discord_id: 'd2', uuid: 'u1', name: 'Bob', linked_at: 2 }),
    ).toThrow();
  });

  it('deleteLink removes and returns the row', () => {
    db.upsertLink({ discord_id: 'd1', uuid: 'u1', name: 'Alice', linked_at: 1 });
    expect(db.deleteLink('d1')?.name).toBe('Alice');
    expect(db.getLinkByDiscord('d1')).toBeUndefined();
  });
});

describe('invite table', () => {
  it('counts, marks used, and ignores double-attribution', () => {
    db.insertInvite({ code: 'c1', inviter_discord_id: 'd1', created_at: 1 });
    db.insertInvite({ code: 'c2', inviter_discord_id: 'd1', created_at: 2 });
    expect(db.countInvitesByInviter('d1')).toBe(2);

    db.markInviteUsed('c1', 'newbie', 10);
    expect(db.getInvite('c1')?.used_by).toBe('newbie');

    db.markInviteUsed('c1', 'someoneElse', 20); // already used → no-op
    expect(db.getInvite('c1')?.used_by).toBe('newbie');
  });
});

describe('member_override table', () => {
  it('returns 0 for unknown members', () => {
    expect(db.getBonusInvites('nobody')).toBe(0);
  });

  it('accumulates bonus invites additively', () => {
    db.addBonusInvites('d1', 3);
    expect(db.getBonusInvites('d1')).toBe(3);
    db.addBonusInvites('d1', 2);
    expect(db.getBonusInvites('d1')).toBe(5);
  });

  it('tracks members independently', () => {
    db.addBonusInvites('d1', 2);
    db.addBonusInvites('d2', 1);
    expect(db.getBonusInvites('d1')).toBe(2);
    expect(db.getBonusInvites('d2')).toBe(1);
  });
});
