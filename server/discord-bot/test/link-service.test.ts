import { describe, expect, it, vi } from 'vitest';
import { BotDb } from '../src/db.js';
import { LinkService } from '../src/link-service.js';
import { ServerDownError, type ConsolePipe } from '../src/console-pipe.js';
import type { Config } from '../src/config.js';
import type { MojangProfile } from '../src/mojang.js';

const cfg = {
  whitelistJson: '/x/whitelist.json',
  confirmTimeoutMs: 100,
} as unknown as Config;

function fakePipe(): ConsolePipe & { adds: string[]; removes: string[] } {
  const adds: string[] = [];
  const removes: string[] = [];
  return {
    adds,
    removes,
    whitelistAdd: (n) => adds.push(n),
    whitelistRemove: (n) => removes.push(n),
    writeLine: () => undefined,
  };
}

const profile = (name: string, hex: string): MojangProfile => ({
  name,
  uuid: hex,
  dashedUuid: `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`,
});

const ALICE = profile('Alice', '069a79f444e94726a5befca90e38aaf5');
const ALICE2 = profile('Alice2', '11111111111111111111111111111111');
const ALICE3 = profile('Alice3', '22222222222222222222222222222222');

describe('LinkService.link', () => {
  it('rejects an invalid name before any Mojang call', async () => {
    const db = new BotDb(':memory:');
    const svc = new LinkService(cfg, db, fakePipe(), { resolve: vi.fn() });
    expect((await svc.link('d1', 'no')).kind).toBe('invalid_name');
    db.close();
  });

  it('reports no_such_player when Mojang returns null', async () => {
    const db = new BotDb(':memory:');
    const svc = new LinkService(cfg, db, fakePipe(), { resolve: async () => null });
    expect((await svc.link('d1', 'Ghosty')).kind).toBe('no_such_player');
    db.close();
  });

  it('links, whitelists, confirms, and stores', async () => {
    const db = new BotDb(':memory:');
    const pipe = fakePipe();
    const svc = new LinkService(cfg, db, pipe, {
      resolve: async () => ALICE,
      confirm: async () => true,
    });
    const out = await svc.link('d1', 'Alice');
    expect(out.kind).toBe('ok');
    expect(pipe.adds).toEqual(['Alice']);
    expect(db.getLinkByDiscord('d1')?.uuid).toBe(ALICE.dashedUuid);
    db.close();
  });

  it('re-link removes the old account then adds the new', async () => {
    const db = new BotDb(':memory:');
    const pipe = fakePipe();
    let p = ALICE;
    const svc = new LinkService(cfg, db, pipe, {
      resolve: async () => p,
      confirm: async () => true,
    });
    await svc.link('d1', 'Alice');
    p = ALICE2;
    await svc.link('d1', 'Alice2');
    expect(pipe.removes).toEqual(['Alice']);
    expect(pipe.adds).toEqual(['Alice', 'Alice2']);
    expect(db.allLinks()).toHaveLength(1);
    db.close();
  });

  // Security invariant: a Discord user must never hold more than one whitelist
  // slot. Stacking a second account would put an unattributed player on the
  // server without spending an invite — the exact bypass the referral gate
  // exists to prevent. Every account a user ever links except their current one
  // must be removed from the whitelist, no matter how many times they re-link.
  it('never lets one Discord user hold two whitelist slots (invite-bypass guard)', async () => {
    const db = new BotDb(':memory:');
    const pipe = fakePipe();
    let p = ALICE;
    const svc = new LinkService(cfg, db, pipe, {
      resolve: async () => p,
      confirm: async () => true,
    });

    await svc.link('d1', 'Alice');
    p = ALICE2;
    await svc.link('d1', 'Alice2');
    p = ALICE3;
    await svc.link('d1', 'Alice3');

    // Every prior account was removed; only the newest add is not matched by a
    // remove — so at most one slot is ever held. removes === adds minus the last.
    expect(pipe.removes).toEqual(['Alice', 'Alice2']);
    expect(pipe.adds).toEqual(['Alice', 'Alice2', 'Alice3']);
    expect(pipe.adds.length - pipe.removes.length).toBe(1);

    // Exactly one durable link, and it is the current account (unique on UUID).
    expect(db.allLinks()).toHaveLength(1);
    expect(db.getLinkByDiscord('d1')?.uuid).toBe(ALICE3.dashedUuid);
    db.close();
  });

  it('refuses a uuid already linked to another member', async () => {
    const db = new BotDb(':memory:');
    const svc = new LinkService(cfg, db, fakePipe(), {
      resolve: async () => ALICE,
      confirm: async () => true,
    });
    await svc.link('d1', 'Alice');
    const out = await svc.link('d2', 'Alice');
    expect(out.kind).toBe('taken_by_other');
    db.close();
  });

  it('records intent and reports server_down when the pipe has no reader', async () => {
    const db = new BotDb(':memory:');
    const downPipe: ConsolePipe = {
      whitelistAdd: () => {
        throw new ServerDownError('/x');
      },
      whitelistRemove: () => undefined,
      writeLine: () => undefined,
    };
    const svc = new LinkService(cfg, db, downPipe, {
      resolve: async () => ALICE,
      confirm: async () => true,
    });
    const out = await svc.link('d1', 'Alice');
    expect(out.kind).toBe('server_down');
    // Intent persisted so reconcile retries later.
    expect(db.getLinkByDiscord('d1')?.name).toBe('Alice');
    db.close();
  });
});

describe('LinkService.unlink', () => {
  it('removes from whitelist and drops the row', async () => {
    const db = new BotDb(':memory:');
    const pipe = fakePipe();
    const svc = new LinkService(cfg, db, pipe, { resolve: async () => ALICE, confirm: async () => true });
    await svc.link('d1', 'Alice');
    const removed = await svc.unlink('d1');
    expect(removed?.name).toBe('Alice');
    expect(pipe.removes).toContain('Alice');
    expect(db.getLinkByDiscord('d1')).toBeUndefined();
    db.close();
  });

  it('returns undefined for an unlinked user', async () => {
    const db = new BotDb(':memory:');
    const svc = new LinkService(cfg, db, fakePipe(), {});
    expect(await svc.unlink('nobody')).toBeUndefined();
    db.close();
  });
});
