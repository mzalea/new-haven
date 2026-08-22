import { describe, expect, it } from 'vitest';
import { confirmPresence, hasUuid, parseWhitelist } from '../src/whitelist.js';

const SAMPLE = JSON.stringify([
  { uuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5', name: 'Notch' },
  { uuid: '61699B2E-D327-4A01-9F1E-0EA8C3F06BC6', name: 'Dinnerbone' },
]);

describe('parseWhitelist', () => {
  it('parses entries and lowercases uuids', () => {
    const e = parseWhitelist(SAMPLE);
    expect(e).toHaveLength(2);
    expect(e[1]!.uuid).toBe('61699b2e-d327-4a01-9f1e-0ea8c3f06bc6');
  });
  it('returns [] for blank content', () => {
    expect(parseWhitelist('   ')).toEqual([]);
  });
  it('throws on non-array json', () => {
    expect(() => parseWhitelist('{}')).toThrow();
  });
});

describe('hasUuid', () => {
  it('matches case-insensitively', () => {
    const e = parseWhitelist(SAMPLE);
    expect(hasUuid(e, '069A79F4-44E9-4726-A5BE-FCA90E38AAF5')).toBe(true);
    expect(hasUuid(e, '00000000-0000-0000-0000-000000000000')).toBe(false);
  });
});

describe('confirmPresence', () => {
  const uuid = '069a79f4-44e9-4726-a5be-fca90e38aaf5';

  it('returns true immediately when state already matches', async () => {
    const ok = await confirmPresence(
      { path: 'x', dashedUuid: uuid, shouldExist: true, timeoutMs: 1000 },
      { read: async () => parseWhitelist(SAMPLE), now: () => 0 },
    );
    expect(ok).toBe(true);
  });

  it('polls until the entry appears', async () => {
    let calls = 0;
    const ok = await confirmPresence(
      { path: 'x', dashedUuid: uuid, shouldExist: true, timeoutMs: 5000, intervalMs: 10 },
      {
        read: async () => (++calls >= 3 ? parseWhitelist(SAMPLE) : []),
        now: () => calls * 100,
        wait: async () => undefined,
      },
    );
    expect(ok).toBe(true);
    expect(calls).toBeGreaterThanOrEqual(3);
  });

  it('times out returning false when the entry never appears', async () => {
    let t = 0;
    const ok = await confirmPresence(
      { path: 'x', dashedUuid: uuid, shouldExist: true, timeoutMs: 100, intervalMs: 10 },
      { read: async () => [], now: () => (t += 60), wait: async () => undefined },
    );
    expect(ok).toBe(false);
  });
});
