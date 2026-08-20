import { describe, expect, it, vi } from 'vitest';
import { makePingHandler, type PingDeps } from '../src/ping.js';
import type { PackEvent } from '../src/dispatch.js';
import { SlidingWindow } from '../src/rate-limit.js';
import type { ConsolePipe } from '../src/console-pipe.js';

function ev(over: Partial<PackEvent> = {}): PackEvent {
  return { id: 'i', ts: 1, type: 'ping', uuid: 'u-1', name: 'SirZalea', payload: {}, ...over };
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

function deps(over: Partial<PingDeps> = {}) {
  const pipe = fakePipe();
  const logs: string[] = [];
  const base: PingDeps = {
    pipe,
    log: (m) => void logs.push(m),
    limiter: new SlidingWindow(10, 60 * 60 * 1000),
  };
  return { ...base, ...over, pipe, logs };
}

describe('makePingHandler', () => {
  it('calls the API and acks the player in-game', async () => {
    const fetchImpl = vi.fn(
      async () => new Response('Keep it simple.', { status: 200 }),
    ) as unknown as typeof fetch;
    const d = deps({ fetchImpl });
    await makePingHandler(d)(ev());
    expect((fetchImpl as unknown as ReturnType<typeof vi.fn>)).toHaveBeenCalledOnce();
    expect(d.pipe.lines.some((l) => l.startsWith('tellraw SirZalea ') && l.includes('Keep it simple.'))).toBe(
      true,
    );
  });

  it('rate-limits a spammer and does not call the API', async () => {
    const fetchImpl = vi.fn(async () => new Response('zen', { status: 200 })) as unknown as typeof fetch;
    const d = deps({ fetchImpl, limiter: new SlidingWindow(1, 60 * 60 * 1000) });
    const handler = makePingHandler(d);
    await handler(ev());
    await handler(ev());
    expect((fetchImpl as unknown as ReturnType<typeof vi.fn>)).toHaveBeenCalledOnce();
    expect(d.pipe.lines.some((l) => l.includes('pinging a lot'))).toBe(true);
  });

  it('rethrows on a retryable API failure so the tailer retries', async () => {
    const fetchImpl = (async () => new Response('boom', { status: 503 })) as unknown as typeof fetch;
    const d = deps({ fetchImpl });
    await expect(makePingHandler(d)(ev())).rejects.toThrow();
  });

  it('consumes (does not throw) on a permanent API failure', async () => {
    const fetchImpl = (async () => new Response('nope', { status: 404 })) as unknown as typeof fetch;
    const d = deps({ fetchImpl });
    await expect(makePingHandler(d)(ev())).resolves.toBeUndefined();
    expect(d.logs.some((l) => l.includes('PERMANENT'))).toBe(true);
  });
});
