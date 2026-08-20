import { describe, expect, it } from 'vitest';
import { makeDispatcher, parseEnvelope, type PackEvent } from '../src/dispatch.js';

const LINE = JSON.stringify({
  id: 'i',
  ts: 1,
  type: 'feedback',
  uuid: 'u',
  name: 'SirZalea',
  payload: { text: 'hi' },
});

describe('parseEnvelope', () => {
  it('parses a well-formed envelope', () => {
    expect(parseEnvelope(LINE)).toMatchObject({ type: 'feedback', name: 'SirZalea', payload: { text: 'hi' } });
  });
  it('returns null for non-JSON', () => {
    expect(parseEnvelope('nope')).toBeNull();
  });
  it('returns null when type is missing or empty', () => {
    expect(parseEnvelope(JSON.stringify({ uuid: 'u', name: 'n', payload: {} }))).toBeNull();
    expect(parseEnvelope(JSON.stringify({ type: '', uuid: 'u', name: 'n' }))).toBeNull();
  });
  it('defaults a missing payload to an empty object', () => {
    expect(parseEnvelope(JSON.stringify({ type: 'ping', uuid: 'u', name: 'n' }))?.payload).toEqual({});
  });
});

function logger() {
  const l: string[] = [];
  return { log: (m: string) => void l.push(m), l };
}

describe('makeDispatcher', () => {
  it('routes an event to the handler for its type', async () => {
    const seen: PackEvent[] = [];
    const { log } = logger();
    const d = makeDispatcher({ feedback: async (e) => void seen.push(e) }, log);
    await d(LINE);
    expect(seen).toHaveLength(1);
    expect(seen[0]!.type).toBe('feedback');
  });

  it('consumes an unknown type without throwing', async () => {
    const { log, l } = logger();
    const d = makeDispatcher({}, log);
    await expect(d(LINE)).resolves.toBeUndefined();
    expect(l.some((m) => m.includes('no handler'))).toBe(true);
  });

  it('consumes a malformed line without throwing', async () => {
    const { log, l } = logger();
    const d = makeDispatcher({}, log);
    await expect(d('garbage')).resolves.toBeUndefined();
    expect(l.some((m) => m.includes('unparseable'))).toBe(true);
  });

  it('propagates a handler throw so the tailer retries the line', async () => {
    const { log } = logger();
    const d = makeDispatcher(
      {
        feedback: async () => {
          throw new Error('boom');
        },
      },
      log,
    );
    await expect(d(LINE)).rejects.toThrow('boom');
  });
});
