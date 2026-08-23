import { describe, expect, it } from 'vitest';
import { reconcile } from '../src/reconcile.js';
import type { LinkRow } from '../src/db.js';
import type { WhitelistEntry } from '../src/whitelist.js';

const link = (id: string, uuid: string, name: string): LinkRow => ({
  discord_id: id,
  uuid,
  name,
  linked_at: 0,
});
const wl = (uuid: string, name: string): WhitelistEntry => ({ uuid, name });

describe('reconcile', () => {
  it('flags whitelisted-not-linked and linked-not-whitelisted', () => {
    const links = [link('d1', 'u1', 'Alice'), link('d2', 'u2', 'Bob')];
    const whitelist = [wl('u1', 'Alice'), wl('u3', 'Carol')];
    const r = reconcile(links, whitelist);
    expect(r.whitelistedNotLinked.map((e) => e.name)).toEqual(['Carol']);
    expect(r.linkedNotWhitelisted.map((l) => l.name)).toEqual(['Bob']);
  });

  it('matches uuids case-insensitively', () => {
    const r = reconcile([link('d1', 'ABC', 'A')], [wl('abc', 'A')]);
    expect(r.whitelistedNotLinked).toHaveLength(0);
    expect(r.linkedNotWhitelisted).toHaveLength(0);
  });
});
