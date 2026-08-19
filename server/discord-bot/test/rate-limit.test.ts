import { describe, expect, it } from 'vitest';
import { SlidingWindow } from '../src/rate-limit.js';

describe('SlidingWindow', () => {
  it('allows up to the limit then blocks', () => {
    let t = 0;
    const w = new SlidingWindow(2, 1000, () => t);
    expect(w.tryAcquire('u')).toBe(true);
    expect(w.tryAcquire('u')).toBe(true);
    expect(w.tryAcquire('u')).toBe(false);
  });

  it('frees up as the window slides', () => {
    let t = 0;
    const w = new SlidingWindow(1, 1000, () => t);
    expect(w.tryAcquire('u')).toBe(true);
    expect(w.tryAcquire('u')).toBe(false);
    t = 1001;
    expect(w.tryAcquire('u')).toBe(true);
  });

  it('tracks keys independently', () => {
    let t = 0;
    const w = new SlidingWindow(1, 1000, () => t);
    expect(w.tryAcquire('a')).toBe(true);
    expect(w.tryAcquire('b')).toBe(true);
  });

  it('hasCapacity peeks without consuming — repeated failed attempts stay free', () => {
    let t = 0;
    const w = new SlidingWindow(1, 1000, () => t);
    // A user fumbling their username peeks many times but records nothing...
    for (let n = 0; n < 5; n++) expect(w.hasCapacity('u')).toBe(true);
    // ...so their first *successful* change still fits, then fills the single slot.
    w.record('u');
    expect(w.hasCapacity('u')).toBe(false);
  });

  it('record appends a hit and respects the sliding window', () => {
    let t = 0;
    const w = new SlidingWindow(2, 1000, () => t);
    w.record('u');
    w.record('u');
    expect(w.hasCapacity('u')).toBe(false);
    t = 1001;
    expect(w.hasCapacity('u')).toBe(true);
  });
});
