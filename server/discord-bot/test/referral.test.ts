import { describe, expect, it } from 'vitest';
import { diffUsedCode, toUses } from '../src/referral.js';

describe('diffUsedCode', () => {
  it('detects an incremented use-count', () => {
    const before = toUses([{ code: 'aaa', uses: 0 }, { code: 'bbb', uses: 2 }]);
    const after = toUses([{ code: 'aaa', uses: 1 }, { code: 'bbb', uses: 2 }]);
    expect(diffUsedCode(before, after)).toBe('aaa');
  });

  it('detects a vanished single-use code', () => {
    const before = toUses([{ code: 'aaa', uses: 0 }, { code: 'bbb', uses: 0 }]);
    const after = toUses([{ code: 'bbb', uses: 0 }]);
    expect(diffUsedCode(before, after)).toBe('aaa');
  });

  it('returns null on ambiguity (two candidates)', () => {
    const before = toUses([{ code: 'aaa', uses: 0 }, { code: 'bbb', uses: 0 }]);
    const after = toUses([{ code: 'aaa', uses: 1 }, { code: 'bbb', uses: 1 }]);
    expect(diffUsedCode(before, after)).toBeNull();
  });

  it('returns null when nothing changed', () => {
    const same = toUses([{ code: 'aaa', uses: 3 }]);
    expect(diffUsedCode(same, same)).toBeNull();
  });
});
