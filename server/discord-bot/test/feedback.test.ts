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

function deps(over: Partial<FeedbackDeps> = {}) {
  const pipe = fakePipe();
  const logs: string[] = [];
  const base: FeedbackDeps = {
    github: { token: 't', repo: 'mzalea/new-haven' },
    labels: ['feedback'],
    pipe,
    log: (m) => void logs.push(m),
    limiter: new SlidingWindow(5, 60 * 60 * 1000),
  };
  // pipe + logs re-applied after the override so callers keep the capturing fakes.
  return { ...base, ...over, pipe, logs };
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
    await handler(feedbackEvent()); // 1st: filed
    await handler(feedbackEvent()); // 2nd: over limit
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
});
