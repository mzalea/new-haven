import { describe, expect, it } from 'vitest';
import { BotDb } from '../src/db.js';
import { PlayerDelivery } from '../src/player-delivery.js';
import type { ConsolePipe } from '../src/console-pipe.js';

function makeDb(): BotDb {
  return new BotDb(':memory:');
}

function fakePipe(): ConsolePipe & { lines: string[] } {
  const lines: string[] = [];
  return {
    lines,
    writeLine: (l: string) => void lines.push(l),
    whitelistAdd: () => undefined,
    whitelistRemove: () => undefined,
  };
}

const UUID = '069a79f4-44e9-4726-a5be-fca90e38aaf5';
const NAME = 'SirZalea';
const NOW = 1_726_000_000_000;

describe('PlayerDelivery', () => {
  it('coalesces a burst into one summary without marking report updates read', () => {
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    for (let n = 0; n < 8; n++) delivery.enqueue(UUID, NAME, 'x'.repeat(1000), NOW + n);
    const pipe = fakePipe();
    delivery.flush(UUID, NAME, pipe);
    expect(pipe.lines).toHaveLength(1);
    expect(JSON.parse(pipe.lines[0]!.slice(`tellraw ${NAME} `.length)).text).toContain('8 updates');
    expect(db.pendingDeliveries(UUID)).toHaveLength(0);
  });
  it('enqueue + flush delivers a pending message via tellraw', () => {
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    const pipe = fakePipe();
    delivery.enqueue(UUID, NAME, 'Issue #42 is now in beta testing.', NOW);
    delivery.flush(UUID, NAME, pipe);
    expect(pipe.lines).toHaveLength(1);
    expect(pipe.lines[0]).toMatch(/^tellraw SirZalea /);
    expect(pipe.lines[0]).toContain('in beta testing');
  });

  it('flush marks messages delivered — second flush sends nothing', () => {
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    const pipe = fakePipe();
    delivery.enqueue(UUID, NAME, 'Update for #42.', NOW);
    delivery.flush(UUID, NAME, pipe);
    const pipe2 = fakePipe();
    delivery.flush(UUID, NAME, pipe2);
    expect(pipe2.lines).toHaveLength(0); // already delivered
  });

  it('failed pipe retains the message and a new delivery instance retries it', () => {
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    const throwingPipe: ConsolePipe = {
      writeLine: () => { throw new Error('server down'); },
      whitelistAdd: () => undefined,
      whitelistRemove: () => undefined,
    };
    delivery.enqueue(UUID, NAME, 'Update.', NOW);
    expect(() => delivery.flush(UUID, NAME, throwingPipe)).toThrow('server down');
    expect(db.pendingDeliveries(UUID)).toHaveLength(1);
    const pipe2 = fakePipe();
    new PlayerDelivery(db).flush(UUID, NAME, pipe2);
    expect(pipe2.lines).toHaveLength(1);
    expect(db.pendingDeliveries(UUID)).toHaveLength(0);
  });

  it('flush sends nothing for a player with no pending deliveries', () => {
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    const pipe = fakePipe();
    delivery.flush('00000000-0000-0000-0000-000000000000', 'Unknown', pipe);
    expect(pipe.lines).toHaveLength(0);
  });

  it('flush skips an unsafe player name (injection guard)', () => {
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    const pipe = fakePipe();
    delivery.enqueue(UUID, 'bad;name', 'Update.', NOW);
    delivery.flush(UUID, 'bad;name', pipe);
    expect(pipe.lines).toHaveLength(0); // name failed isPlausibleName check
  });

  it('offline → reconnect: messages queued offline are flushed on login', () => {
    // Simulate: player offline when update enqueued, then logs in
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    // Enqueue while player is "offline" (no flush called)
    delivery.enqueue(UUID, NAME, 'Issue #5 resolved.', NOW);
    delivery.enqueue(UUID, NAME, 'Issue #7 in beta.', NOW + 1000);
    // Player logs in — both are summarized together
    const pipe = fakePipe();
    delivery.flush(UUID, NAME, pipe);
    expect(pipe.lines).toHaveLength(1);
  });

  it('multiple players have independent queues', () => {
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    const UUID2 = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa';
    delivery.enqueue(UUID, NAME, 'For player 1.', NOW);
    delivery.enqueue(UUID2, 'OtherPlayer', 'For player 2.', NOW);
    const pipe1 = fakePipe();
    delivery.flush(UUID, NAME, pipe1);
    expect(pipe1.lines).toHaveLength(1);
    expect(pipe1.lines[0]).toContain('player 1');
    const pipe2 = fakePipe();
    delivery.flush(UUID2, 'OtherPlayer', pipe2);
    expect(pipe2.lines).toHaveLength(1);
    expect(pipe2.lines[0]).toContain('player 2');
  });

  it('UUID normalised to lowercase for lookup', () => {
    const db = makeDb();
    const delivery = new PlayerDelivery(db);
    const pipe = fakePipe();
    // Enqueue with uppercase UUID
    delivery.enqueue(UUID.toUpperCase(), NAME, 'Update.', NOW);
    // Flush with lowercase UUID — should find it
    delivery.flush(UUID.toLowerCase(), NAME, pipe);
    expect(pipe.lines).toHaveLength(1);
  });
});
