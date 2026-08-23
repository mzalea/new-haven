/**
 * Follows an append-only JSONL file (newhaven-core's feedback-outbox.jsonl, shared via the ./data
 * mount) and hands each complete line to a handler. Poll-based rather than fs.watch: file watching is
 * unreliable across Docker bind mounts, and the volume is tiny.
 *
 * Two invariants make it safe across restarts and outages:
 *  - At-least-once, no loss: the persisted cursor only ever advances past lines the handler ACKed
 *    (returned without throwing). A handler that throws (e.g. GitHub unreachable) leaves its line at
 *    the front of the buffer to be retried on the next poll — and the cursor still points at it, so a
 *    restart re-reads it too.
 *  - No dupes: the cursor is a byte offset; a line is emitted exactly once unless its handler throws.
 *
 * Bytes (not decoded strings) are buffered so a multi-byte UTF-8 character split across two reads is
 * never corrupted.
 */
import { closeSync, existsSync, fstatSync, openSync, readSync } from 'node:fs';

export interface OutboxCursor {
  /** Last acked byte offset. 0 on a fresh install. */
  load(): number;
  save(offset: number): void;
}

export interface OutboxTailOptions {
  path: string;
  cursor: OutboxCursor;
  /** Called per complete line. Throw to signal "not done — retry me" (line is kept). */
  onLine: (line: string) => Promise<void> | void;
  /** Non-throwing observer for read/handler errors (for logging). */
  onError?: (err: unknown) => void;
  pollMs?: number;
}

const NEWLINE = 0x0a;

export class OutboxTail {
  private offset: number;
  private partial: Buffer = Buffer.alloc(0);
  private timer: NodeJS.Timeout | null = null;
  private running = false;

  constructor(private readonly opts: OutboxTailOptions) {
    const start = opts.cursor.load();
    this.offset = Number.isFinite(start) && start > 0 ? start : 0;
  }

  start(): void {
    if (this.timer) return;
    this.timer = setInterval(() => void this.poll(), this.opts.pollMs ?? 1000);
    // Don't keep the process alive just for the poll timer.
    if (typeof this.timer.unref === 'function') this.timer.unref();
  }

  stop(): void {
    if (this.timer) {
      clearInterval(this.timer);
      this.timer = null;
    }
  }

  /**
   * One read+drain cycle. Reads any new bytes, then emits complete lines — including a line left
   * buffered by a previous failed poll, so a retry doesn't wait for fresh input.
   */
  async poll(): Promise<void> {
    if (this.running) return; // never overlap; an in-flight GitHub call can outlast the interval
    this.running = true;
    try {
      this.readNewBytes();
      await this.drain();
    } catch (err) {
      this.opts.onError?.(err);
    } finally {
      this.running = false;
    }
  }

  private readNewBytes(): void {
    if (!existsSync(this.opts.path)) return;
    const fd = openSync(this.opts.path, 'r');
    try {
      const size = fstatSync(fd).size;
      if (size < this.offset) {
        // File shrank → truncated or rotated. Restart from the top.
        this.offset = 0;
        this.partial = Buffer.alloc(0);
      }
      if (size <= this.offset) return;
      const len = size - this.offset;
      const buf = Buffer.allocUnsafe(len);
      const read = readSync(fd, buf, 0, len, this.offset);
      this.partial = Buffer.concat([this.partial, buf.subarray(0, read)]);
      this.offset += read;
    } finally {
      closeSync(fd);
    }
  }

  private async drain(): Promise<void> {
    // committed = byte offset of the front of `partial`; only advances past acked lines.
    let committed = this.offset - this.partial.length;
    let nl: number;
    while ((nl = this.partial.indexOf(NEWLINE)) >= 0) {
      const lineBuf = this.partial.subarray(0, nl);
      const consumed = nl + 1;
      const line = lineBuf.toString('utf8').replace(/\r$/, '');
      if (line.trim().length) {
        try {
          await this.opts.onLine(line);
        } catch (err) {
          // Keep this line (and everything after) buffered; leave the cursor before it. Retry next poll.
          this.opts.onError?.(err);
          break;
        }
      }
      this.partial = this.partial.subarray(consumed);
      committed += consumed;
    }
    this.opts.cursor.save(committed);
  }
}
