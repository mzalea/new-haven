import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { appendFileSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { OutboxTail, type OutboxCursor } from '../src/outbox-tail.js';

/** In-memory cursor standing in for the sqlite kv store. */
function memCursor(initial = 0): OutboxCursor & { value: number } {
  return {
    value: initial,
    load() {
      return this.value;
    },
    save(offset: number) {
      this.value = offset;
    },
  };
}

describe('OutboxTail', () => {
  let dir: string;
  let path: string;
  beforeEach(() => {
    dir = mkdtempSync(join(tmpdir(), 'nh-outbox-'));
    path = join(dir, 'feedback-outbox.jsonl');
  });
  afterEach(() => rmSync(dir, { recursive: true, force: true }));

  it('emits each complete line once and advances the cursor to EOF', async () => {
    writeFileSync(path, 'a\nb\n');
    const seen: string[] = [];
    const cursor = memCursor();
    const tail = new OutboxTail({ path, cursor, onLine: (l) => void seen.push(l) });
    await tail.poll();
    expect(seen).toEqual(['a', 'b']);
    expect(cursor.value).toBe(4);
    // A second poll with no new bytes emits nothing.
    await tail.poll();
    expect(seen).toEqual(['a', 'b']);
  });

  it('buffers a partial (newline-less) trailing line until it completes', async () => {
    writeFileSync(path, 'first\npar');
    const seen: string[] = [];
    const cursor = memCursor();
    const tail = new OutboxTail({ path, cursor, onLine: (l) => void seen.push(l) });
    await tail.poll();
    expect(seen).toEqual(['first']);
    expect(cursor.value).toBe(6); // only past "first\n", NOT into "par"
    appendFileSync(path, 'tial\n');
    await tail.poll();
    expect(seen).toEqual(['first', 'partial']);
    expect(cursor.value).toBe(14); // "first\npartial\n"
  });

  it('resumes from a saved cursor without re-emitting old lines', async () => {
    writeFileSync(path, 'old\nnew\n');
    const seen: string[] = [];
    const tail = new OutboxTail({ path, cursor: memCursor(4), onLine: (l) => void seen.push(l) });
    await tail.poll();
    expect(seen).toEqual(['new']);
  });

  it('retries a failed line and does not advance the cursor past it', async () => {
    writeFileSync(path, 'ok\nboom\nafter\n');
    const seen: string[] = [];
    let failBoom = true;
    const cursor = memCursor();
    const tail = new OutboxTail({
      path,
      cursor,
      onLine: (l) => {
        if (l === 'boom' && failBoom) throw new Error('handler down');
        seen.push(l);
      },
    });
    await tail.poll();
    // 'ok' acked; 'boom' threw → stop before it. Cursor sits at end of 'ok\n' = 3.
    expect(seen).toEqual(['ok']);
    expect(cursor.value).toBe(3);
    // Recover; next poll retries 'boom' then continues to 'after'.
    failBoom = false;
    await tail.poll();
    expect(seen).toEqual(['ok', 'boom', 'after']);
    expect(cursor.value).toBe(14);
  });

  it('restarts from the top when the file is truncated', async () => {
    writeFileSync(path, 'one\ntwo\n');
    const seen: string[] = [];
    const cursor = memCursor();
    const tail = new OutboxTail({ path, cursor, onLine: (l) => void seen.push(l) });
    await tail.poll();
    expect(seen).toEqual(['one', 'two']);
    writeFileSync(path, 'fresh\n'); // smaller than the old offset
    await tail.poll();
    expect(seen).toEqual(['one', 'two', 'fresh']);
  });

  it('is a no-op while the file does not exist yet', async () => {
    const seen: string[] = [];
    const cursor = memCursor();
    const tail = new OutboxTail({ path: join(dir, 'missing.jsonl'), cursor, onLine: (l) => void seen.push(l) });
    await expect(tail.poll()).resolves.toBeUndefined();
    expect(seen).toEqual([]);
  });
});
