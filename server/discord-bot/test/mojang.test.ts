import { describe, expect, it } from 'vitest';
import { dashUuid, isPlausibleName, resolveProfile } from '../src/mojang.js';

describe('dashUuid', () => {
  it('inserts dashes in 8-4-4-4-12 form', () => {
    expect(dashUuid('069a79f444e94726a5befca90e38aaf5')).toBe(
      '069a79f4-44e9-4726-a5be-fca90e38aaf5',
    );
  });
  it('is idempotent on already-dashed input', () => {
    const d = '069a79f4-44e9-4726-a5be-fca90e38aaf5';
    expect(dashUuid(d)).toBe(d);
  });
  it('rejects non-hex input', () => {
    expect(() => dashUuid('nope')).toThrow();
  });
});

describe('isPlausibleName', () => {
  it('accepts 3-16 word chars', () => {
    expect(isPlausibleName('SirZalea')).toBe(true);
    expect(isPlausibleName('abc')).toBe(true);
  });
  it('rejects too short, too long, and bad chars', () => {
    expect(isPlausibleName('ab')).toBe(false);
    expect(isPlausibleName('a'.repeat(17))).toBe(false);
    expect(isPlausibleName('has space')).toBe(false);
    expect(isPlausibleName('semi;colon')).toBe(false);
  });
});

describe('resolveProfile', () => {
  const okFetch = (async () =>
    new Response(JSON.stringify({ id: '069a79f444e94726a5befca90e38aaf5', name: 'Notch' }), {
      status: 200,
    })) as unknown as typeof fetch;

  it('returns dashed + undashed uuid and canonical name', async () => {
    const p = await resolveProfile('notch', okFetch);
    expect(p).toEqual({
      name: 'Notch',
      uuid: '069a79f444e94726a5befca90e38aaf5',
      dashedUuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5',
    });
  });

  it('returns null on 404', async () => {
    const f = (async () => new Response('', { status: 404 })) as unknown as typeof fetch;
    expect(await resolveProfile('ghost', f)).toBeNull();
  });

  it('throws on 5xx so callers can retry', async () => {
    const f = (async () => new Response('', { status: 503 })) as unknown as typeof fetch;
    await expect(resolveProfile('x', f)).rejects.toThrow();
  });
});
