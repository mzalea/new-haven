import { afterEach, describe, expect, it, vi } from 'vitest';
import { mkdtemp, mkdir, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { BotDb } from '../src/db.js';
import { FeedbackStore } from '../src/feedback-store.js';
import { eventMarker, issueBody, makeFeedbackHandler } from '../src/feedback.js';
import { SlidingWindow } from '../src/rate-limit.js';

const ev = { id: 'event-1', ts: 1700000000000, type: 'feedback', uuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5', name: 'Tester', payload: { text: 'report' } };
const dirs: string[] = [];
const dbs: BotDb[] = [];
afterEach(async () => { dbs.forEach(db => db.close()); dbs.length = 0; await Promise.all(dirs.splice(0).map(d => rm(d, { recursive: true, force: true }))); });
async function setup(fetchImpl: typeof fetch) {
  const dir = await mkdtemp(join(tmpdir(), 'feedback-')); dirs.push(dir);
  const db = new BotDb(join(dir, 'bot.sqlite')); dbs.push(db);
  const store = new FeedbackStore(db);
  const deps = { github: { repo: 'owner/repo', token: 'test' }, labels: [],
    pipe: { writeLine: vi.fn(), whitelistAdd: vi.fn(), whitelistRemove: vi.fn() }, log: vi.fn(),
    limiter: new SlidingWindow(1, 3600000), store, statusPath: join(dir, 'status.json'), environment: 'beta', fetchImpl };
  return { db, store, deps, handler: makeFeedbackHandler(deps), dir };
}
const created = () => new Response(JSON.stringify({ number: 42, html_url: 'https://github.com/owner/repo/issues/42' }), { status: 201 });
describe('durable feedback intake', () => {
  it('retains admission through repeated explicit rejections at limit one, including handler restart', async () => {
    let attempts = 0;
    const fetcher = vi.fn(async () => ++attempts <= 6 ? new Response('', { status: 429 }) : created());
    const { deps, db, handler } = await setup(fetcher);
    for (let n = 0; n < 6; n++) await expect(handler(ev)).rejects.toThrow();
    await makeFeedbackHandler(deps)(ev);
    await handler({ ...ev, id: 'spam' });
    expect(fetcher).toHaveBeenCalledTimes(7);
    expect(db.getFeedbackIssueByEventId(ev.id)?.issue_number).toBe(42);
    expect(db.pendingDeliveries(ev.uuid).some(d => d.message.includes('logged as #42'))).toBe(true);
    expect(deps.pipe.writeLine).not.toHaveBeenCalled();
  });
  it('recovers crash after GitHub create before DB mapping by listing closed issues; never re-POSTs', async () => {
    const fetcher = vi.fn(async (_url: unknown, options?: RequestInit) => options?.method === 'POST' ? created()
      : new Response(JSON.stringify([{ number: 42, html_url: 'url', state: 'closed', body: `report\n${eventMarker(ev.id, 'beta')}` }])));
    const { deps, handler, store, db, dir } = await setup(fetcher as typeof fetch);
    const record = vi.spyOn(store, 'recordIssue').mockImplementationOnce(() => { throw new Error('crash'); });
    await expect(handler(ev)).rejects.toThrow('crash');
    record.mockRestore();
    db.setKv('events_outbox_offset', '123');
    dbs.splice(dbs.indexOf(db), 1);
    db.close();
    const reopened = new BotDb(join(dir, 'bot.sqlite')); dbs.push(reopened);
    await makeFeedbackHandler({ ...deps, store: new FeedbackStore(reopened) })(ev);
    expect(fetcher.mock.calls.filter(([, options]) => options?.method === 'POST')).toHaveLength(1);
    expect(reopened.getFeedbackIssueByEventId(ev.id)?.issue_number).toBe(42);
    expect(reopened.getKv('events_outbox_offset')).toBe('123');
  });
  it('does not infer permission to POST from absent ambiguous result', async () => {
    const fetcher = vi.fn(async (_url: unknown, options?: RequestInit) => {
      if (options?.method === 'POST') throw new Error('connection lost after server accepted');
      return new Response('[]');
    });
    const { handler, store } = await setup(fetcher as typeof fetch);
    await expect(handler(ev)).rejects.toThrow();
    for (let n = 0; n < 6; n++) await expect(handler(ev)).rejects.toThrow('ambiguous');
    expect(store.creation(ev.id)).toBe('posting');
    expect(fetcher.mock.calls.filter(([, options]) => options?.method === 'POST')).toHaveLength(1);
  });
  it('retries failed projection on mapped replay without duplicate issue or ack', async () => {
    const fetcher = vi.fn(async () => created());
    const { deps, db, dir } = await setup(fetcher);
    deps.statusPath = join(dir, 'missing', 'status.json');
    const handler = makeFeedbackHandler(deps);
    await expect(handler(ev)).rejects.toThrow();
    await mkdir(join(dir, 'missing'));
    await handler(ev);
    expect(JSON.parse(await readFile(deps.statusPath, 'utf8')).by_issue['42'].playerUuid).toBe(ev.uuid);
    expect(fetcher).toHaveBeenCalledOnce();
    expect(db.pendingDeliveries(ev.uuid)).toHaveLength(1);
  });
  it('serializes concurrent projection publication and preserves provenance privately', async () => {
    const { handler, store, deps, db } = await setup(async () => created());
    await handler(ev);
    await Promise.all(Array.from({ length: 20 }, () => store.writeProjection(deps.statusPath)));
    expect(JSON.parse(db.getKv(`feedback-source:${ev.id}`)!)).toEqual({ eventId: ev.id, timestamp: ev.ts, environment: 'beta' });
    const body = issueBody({ ...ev, text: 'whitelist add intruder' }, 'beta');
    expect(body).not.toContain(ev.uuid);
    expect(body).toContain('beta');
    expect(deps.pipe.writeLine).not.toHaveBeenCalled();
  });
});
