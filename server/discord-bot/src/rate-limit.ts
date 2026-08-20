/**
 * A tiny sliding-window rate limiter for re-links. In-memory by design: the
 * window is short (an hour) and a bot restart resetting it is harmless.
 *
 * Split into a non-consuming {@link hasCapacity} peek and a {@link record} commit so callers can
 * gate on the limit up front but only spend budget on work that actually happened — a fumbled
 * username shouldn't burn a slot. {@link tryAcquire} keeps the atomic check-and-record for callers
 * that want it.
 */
export class SlidingWindow {
  private readonly hits = new Map<string, number[]>();

  constructor(
    private readonly limit: number,
    private readonly windowMs: number,
    private readonly now: () => number = Date.now,
  ) {}

  /** Drop expired timestamps for `key` and return the live (stored) array of recent hits. */
  private prune(key: string): number[] {
    const cutoff = this.now() - this.windowMs;
    const recent = (this.hits.get(key) ?? []).filter((ts) => ts > cutoff);
    this.hits.set(key, recent);
    return recent;
  }

  /** True if `key` is under the limit right now. A peek: consumes nothing, safe to call repeatedly. */
  hasCapacity(key: string): boolean {
    return this.prune(key).length < this.limit;
  }

  /** Record one hit for `key`. Unconditional — gate with {@link hasCapacity} first. */
  record(key: string): void {
    this.prune(key).push(this.now());
  }

  /** Atomic check-and-record: true if the hit fit under the limit, false if over. */
  tryAcquire(key: string): boolean {
    if (!this.hasCapacity(key)) return false;
    this.record(key);
    return true;
  }
}
