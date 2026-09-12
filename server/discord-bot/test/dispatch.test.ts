import { describe, expect, it, vi } from 'vitest';
import { makeDispatcher, parseEnvelope, type HandlerRegistry, type PackEvent } from '../src/dispatch.js';

const ENVELOPE = JSON.stringify({
  id: 'evt-1',
  ts: 1_700_000_000_000,
  type: 'feedback',
  uuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5',
  name: 'SirZalea',
  payload: { text: 'the boat is too slow' },
});

describe('parseEnvelope', () => {
  it('parses a well-formed envelope with its typed payload', () => {
    const ev = parseEnvelope(ENVELOPE);
    expect(ev).toMatchObject({ id: 'evt-1', type: 'feedback', name: 'SirZalea' });
    expect(ev?.payload.text).toBe('the boat is too slow');
  });
  it('returns null for non-JSON', () => {
    expect(parseEnvelope('not json')).toBeNull();
  });
  it('returns null when type, uuid, or name is missing', () => {
    expect(parseEnvelope(JSON.stringify({ uuid: 'u', name: 'n', payload: {} }))).toBeNull(); // no type
    expect(parseEnvelope(JSON.stringify({ type: 't', name: 'n' }))).toBeNull(); // no uuid
    expect(parseEnvelope(JSON.stringify({ type: 't', uuid: 'u' }))).toBeNull(); // no name
  });
  it('defaults a missing or non-object payload to an empty object', () => {
    expect(parseEnvelope(JSON.stringify({ type: 't', uuid: 'u', name: 'n' }))?.payload).toEqual({});
    expect(
      parseEnvelope(JSON.stringify({ type: 't', uuid: 'u', name: 'n', payload: 'nope' }))?.payload,
    ).toEqual({});
  });
});

describe('makeDispatcher', () => {
  it('routes an event to the handler registered for its type', async () => {
    const feedback = vi.fn(async (_ev: PackEvent) => undefined);
    const registry: HandlerRegistry = { feedback };
    await makeDispatcher(registry, () => undefined)(ENVELOPE);
    expect(feedback).toHaveBeenCalledOnce();
    expect(feedback.mock.calls[0]![0].id).toBe('evt-1');
  });

  it('consumes an unparseable line (no throw) so the queue is never wedged', async () => {
    const logs: string[] = [];
    await expect(makeDispatcher({}, (m) => void logs.push(m))('garbage')).resolves.toBeUndefined();
    expect(logs.some((l) => l.includes('unparseable'))).toBe(true);
  });

  it('consumes an unknown event type (no throw) instead of wedging', async () => {
    const logs: string[] = [];
    const line = JSON.stringify({ type: 'mystery', uuid: 'u', name: 'n', payload: {} });
    await expect(makeDispatcher({}, (m) => void logs.push(m))(line)).resolves.toBeUndefined();
    expect(logs.some((l) => l.includes('mystery'))).toBe(true);
  });

  it('propagates a handler throw so the tailer keeps and retries the line', async () => {
    const registry: HandlerRegistry = {
      feedback: async () => {
        throw new Error('GitHub unreachable');
      },
    };
    await expect(makeDispatcher(registry, () => undefined)(ENVELOPE)).rejects.toThrow('GitHub unreachable');
  });
});
