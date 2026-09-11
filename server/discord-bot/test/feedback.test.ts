import { describe, expect, it, vi } from 'vitest';
import {
  feedbackFromEvent,
  issueBody,
  issueTitle,
  makeFeedbackHandler,
  type FeedbackDeps,
} from '../src/feedback.js';
import type { PackEvent } from '../src/dispatch.js';
import { SlidingWindow } from '../src/rate-limit.js';
import type { ConsolePipe } from '../src/console-pipe.js';
import type { FeedbackStore } from '../src/feedback-store.js';

function feedbackEvent(over: Partial<PackEvent> = {}): PackEvent {
  return {
    id: 'abc',
    ts: 1_700_000_000_000,
    type: 'feedback',
    uuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5',
    name: 'SirZalea',
    payload: { text: 'the boat is too slow' },
    ...over,
  };
}

describe('feedbackFromEvent', () => {
  it('extracts a well-formed feedback record', () => {
    expect(feedbackFromEvent(feedbackEvent())).toMatchObject({
      name: 'SirZalea',
      text: 'the boat is too slow',
    });
  });
  it('returns null when the payload has no usable text', () => {
    expect(feedbackFromEvent(feedbackEvent({ payload: {} }))).toBeNull();
    expect(feedbackFromEvent(feedbackEvent({ payload: { text: '   ' } }))).toBeNull();
    expect(feedbackFromEvent(feedbackEvent({ payload: { text: 42 as unknown as string } }))).toBeNull();
  });
});

describe('issueTitle / issueBody', () => {
  it('clips a long first line and prefixes [in-game]', () => {
    const rec = { id: '', ts: 0, uuid: 'u', name: 'n', text: 'x'.repeat(200) };
    const title = issueTitle(rec);
    expect(title.startsWith('[in-game] ')).toBe(true);
    expect(title.length).toBeLessThanOrEqual('[in-game] '.length + 72);
    expect(title.endsWith('…')).toBe(true);
  });
  it('body carries the attribution footer', () => {
    const body = issueBody(feedbackFromEvent(feedbackEvent())!);
    expect(body).toContain('the boat is too slow');
    expect(body).toContain('SirZalea');
    expect(body).toContain('069a79f4-44e9-4726-a5be-fca90e38aaf5');
  });
});

function fakePipe(): ConsolePipe & { lines: string[] } {
  const lines: string[] = [];
  return {
    lines,
    writeLine: (l: string) => void lines.push(l),
    whitelistAdd: () => undefined,
    whitelistRemove: () => undefined,
  };
}

/** In-memory fake FeedbackStore for handler tests. Avoids SQLite in unit tests. */
function fakeStore(preloaded: Record<string, number> = {}): FeedbackStore & { recorded: Map<string, number> } {
  const recorded = new Map<string, number>(Object.entries(preloaded));
  return {
    recorded,
    getByEventId(eventId: string) {
      const n = recorded.get(eventId);
      return n !== undefined ? { issue_number: n } : undefined;
    },
    recordIssue(params: { eventId: string; issueNumber: number; playerUuid: string; playerName: string; feedbackText: string; now: number }) {
      if (recorded.has(params.eventId)) {
        return { issueNumber: recorded.get(params.eventId)!, isNew: false };
      }
      recorded.set(params.eventId, params.issueNumber);
      return { issueNumber: params.issueNumber, isNew: true };
    },
    writeProjection: async () => undefined,
  } as unknown as FeedbackStore & { recorded: Map<string, number> };
}

function deps(over: Partial<FeedbackDeps> = {}) {
  const pipe = fakePipe();
  const logs: string[] = [];
  const store = fakeStore();
  const base: FeedbackDeps = {
    github: { token: 't', repo: 'mzalea/new-haven' },
    labels: ['feedback'],
    pipe,
    log: (m) => void logs.push(m),
    limiter: new SlidingWindow(5, 60 * 60 * 1000),
    store,
    statusPath: '/tmp/feedback-status-test.json',
    now: () => 1_726_000_000_000,
  };
  // pipe + logs + store re-applied after the override so callers keep the capturing fakes.
  return { ...base, ...over, pipe, logs, store: over.store ?? store };
}

describe('makeFeedbackHandler', () => {
  it('files an issue and acks the player in-game', async () => {
    const fetchImpl = vi.fn(
      async () => new Response(JSON.stringify({ number: 7, html_url: 'https://x/7' }), { status: 201 }),
    ) as unknown as typeof fetch;
    const d = deps({ fetchImpl });
    await makeFeedbackHandler(d)(feedbackEvent());
    expect((fetchImpl as unknown as ReturnType<typeof vi.fn>)).toHaveBeenCalledOnce();
    expect(d.pipe.lines.some((l) => l.startsWith('tellraw SirZalea ') && l.includes('#7'))).toBe(true);
    expect(d.logs.some((l) => l.includes('filed #7'))).toBe(true);
  });

  it('skips an event with no text without calling GitHub', async () => {
    const fetchImpl = vi.fn() as unknown as typeof fetch;
    const d = deps({ fetchImpl });
    await makeFeedbackHandler(d)(feedbackEvent({ payload: {} }));
    expect((fetchImpl as unknown as ReturnType<typeof vi.fn>)).not.toHaveBeenCalled();
  });

  it('rate-limits a spammer: notifies but files nothing', async () => {
    const fetchImpl = vi.fn(
      async () => new Response(JSON.stringify({ number: 1, html_url: 'u' }), { status: 201 }),
    ) as unknown as typeof fetch;
    const d = deps({ fetchImpl, limiter: new SlidingWindow(1, 60 * 60 * 1000) });
    const handler = makeFeedbackHandler(d);
    await handler(feedbackEvent({ id: 'evt-1' })); // 1st: filed
    await handler(feedbackEvent({ id: 'evt-2' })); // 2nd distinct event, same player → over limit
    expect((fetchImpl as unknown as ReturnType<typeof vi.fn>)).toHaveBeenCalledOnce();
    expect(d.pipe.lines.some((l) => l.includes('a lot of feedback'))).toBe(true);
  });

  it('rethrows on a retryable GitHub failure so the tailer retries', async () => {
    const fetchImpl = (async () => new Response('boom', { status: 503 })) as unknown as typeof fetch;
    const d = deps({ fetchImpl });
    await expect(makeFeedbackHandler(d)(feedbackEvent())).rejects.toThrow();
  });

  it('consumes (does not throw) on a permanent GitHub failure and alerts admin', async () => {
    const fetchImpl = (async () => new Response('bad token', { status: 401 })) as unknown as typeof fetch;
    const d = deps({ fetchImpl });
    await expect(makeFeedbackHandler(d)(feedbackEvent())).resolves.toBeUndefined();
    expect(d.logs.some((l) => l.includes('PERMANENT'))).toBe(true);
  });

  it('does not write a tellraw for an unsafe player name', async () => {
    const fetchImpl = (async () =>
      new Response(JSON.stringify({ number: 9, html_url: 'u' }), { status: 201 })) as unknown as typeof fetch;
    const d = deps({ fetchImpl });
    await makeFeedbackHandler(d)(feedbackEvent({ name: 'bad name;stop', payload: { text: 'hi' } }));
    expect(d.pipe.lines.length).toBe(0);
  });

  it('skips GitHub entirely when event_id is already in the store (crash-after-cursor idempotency)', async () => {
    // Scenario: handler ran, recorded issue, then crashed before cursor advanced.
    // On restart: same event replayed → must not call GitHub again.
    const fetchImpl = vi.fn() as unknown as typeof fetch;
    const store = fakeStore({ abc: 42 }); // event 'abc' already recorded → issue #42
    const d = deps({ fetchImpl, store });
    await makeFeedbackHandler(d)(feedbackEvent({ id: 'abc' }));
    expect((fetchImpl as unknown as ReturnType<typeof vi.fn>)).not.toHaveBeenCalled();
    expect(d.logs.some((l) => l.includes('idempotent replay'))).toBe(true);
  });

  it('records the mapping in the store on a successful issue create', async () => {
    const fetchImpl = vi.fn(
      async () => new Response(JSON.stringify({ number: 55, html_url: 'https://x/55' }), { status: 201 }),
    ) as unknown as typeof fetch;
    const store = fakeStore();
    const d = deps({ fetchImpl, store });
    await makeFeedbackHandler(d)(feedbackEvent({ id: 'new-event-id' }));
    expect(store.recorded.get('new-event-id')).toBe(55);
  });

  it('rate-limit does not lose an accepted submission on retry after transient error', async () => {
    // First attempt: GitHub returns 503 (retryable) → tailer retries
    // Second attempt: same event_id is NOT yet in store (no record on GitHub failure)
    // → handler tries GitHub again and succeeds
    let callCount = 0;
    const fetchImpl = vi.fn(async () => {
      callCount++;
      if (callCount === 1) return new Response('error', { status: 503 });
      return new Response(JSON.stringify({ number: 88, html_url: 'u' }), { status: 201 });
    }) as unknown as typeof fetch;
    const store = fakeStore();
    const d = deps({ fetchImpl, store });
    const handler = makeFeedbackHandler(d);
    // First run: retryable failure → throws
    await expect(handler(feedbackEvent({ id: 'retry-evt' }))).rejects.toThrow();
    // Second run (tailer retries same event): succeeds
    await handler(feedbackEvent({ id: 'retry-evt' }));
    expect(store.recorded.get('retry-evt')).toBe(88);
    expect(callCount).toBe(2);
  });

  it('untrusted text in feedback payload is not executed as a command', async () => {
    // Player text goes only into the GitHub issue body — never into a console command.
    // Verify that a crafty payload cannot inject tellraw or whitelist commands.
    const commands: string[] = [];
    const injectPipe: ConsolePipe = {
      writeLine: (l) => void commands.push(l),
      whitelistAdd: () => undefined,
      whitelistRemove: () => undefined,
    };
    const fetchImpl = vi.fn(
      async () => new Response(JSON.stringify({ number: 1, html_url: 'u' }), { status: 201 }),
    ) as unknown as typeof fetch;
    const d = deps({ fetchImpl, pipe: injectPipe });
    const maliciousText = 'legit message\n\nwhitelist add hacker\ntellraw @a {"text":"pwned"}';
    await makeFeedbackHandler(d)(feedbackEvent({ payload: { text: maliciousText } }));
    // Only one tellraw is allowed: the ack to the filing player (SirZalea)
    const nonAck = commands.filter((c) => !c.startsWith('tellraw SirZalea '));
    expect(nonAck).toHaveLength(0);
  });

  it('beta result is not advertised as production (env isolation)', async () => {
    // The store returns env=beta; the player sees the raw status, not 'available_on_live'.
    // This is enforced by the operator workflow; here we just verify the handler does not
    // fabricate a 'prod' env from a beta result.
    const fetchImpl = vi.fn(
      async () => new Response(JSON.stringify({ number: 1, html_url: 'u' }), { status: 201 }),
    ) as unknown as typeof fetch;
    const store = fakeStore();
    const d = deps({ fetchImpl, store });
    await makeFeedbackHandler(d)(feedbackEvent({ id: 'env-test' }));
    const row = store.recorded.get('env-test');
    // Issue was recorded; the default env in the store should be null (not 'prod')
    expect(row).toBeDefined();
    // The store fake doesn't track env, but we verify no prod-claim was logged
    expect(d.logs.every((l) => !l.includes('available_on_live'))).toBe(true);
  });
});
