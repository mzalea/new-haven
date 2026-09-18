import { afterEach, expect, it, vi } from 'vitest';
import { mkdtemp, readFile, writeFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createHash } from 'node:crypto';
import { BotDb } from '../src/db.js';
import { FeedbackStore } from '../src/feedback-store.js';
import { applyFeedbackUpdate } from '../src/feedback-update.js';
import { flushOnline } from '../src/feedback-runtime.js';

const uuid = '069a79f4-44e9-4726-a5be-fca90e38aaf5';
const revision = 'a'.repeat(40);
const artifactSha256 = createHash('sha256').update('actual jar fixture').digest('hex');
let db: BotDb; let dir: string;
afterEach(async () => { db?.close(); if (dir) await rm(dir, { recursive: true, force: true }); });
async function setup(channel = 'beta') {
  dir = await mkdtemp(join(tmpdir(), 'feedback-update-'));
  db = new BotDb(join(dir, 'bot.sqlite'));
  db.setKv('events_outbox_offset', '1234');
  new FeedbackStore(db).recordIssue({ eventId: 'source-event', issueNumber: 42, playerUuid: uuid, playerName: 'OldName', feedbackText: 'available_on_live', now: 1 });
  const markerPath = join(dir, '.newhaven-deploy.json');
  const artifactPath = join(dir, 'core.jar');
  await writeFile(artifactPath, 'actual jar fixture');
  await writeFile(markerPath, JSON.stringify({ schema_version: 1, kind: 'server_deploy', channel, source: { sha: revision, kind: 'github', dirty: false }, completed_at: '2026-09-11T00:00:00Z', health_verified_at: '2026-09-11T00:00:00Z' }));
  return { markerPath, artifactPath };
}
it('commits real operator transition atomically, dedupes, queues offline, flushes fresh renamed identity only', async () => {
  await setup();
  const update = { updateId: 'triage-1', issueNumber: 42, status: 'being_investigated', operator: 'maintainer' };
  expect(await applyFeedbackUpdate(db, update)).toBe(true);
  expect(await applyFeedbackUpdate(db, update)).toBe(false);
  expect(await applyFeedbackUpdate(db, { operator: update.operator, status: update.status, issueNumber: 42, updateId: update.updateId })).toBe(false);
  expect(db.getFeedbackIssueByNumber(42)?.status).toBe('being_investigated');
  expect(db.getKv('events_outbox_offset')).toBe('1234');
  const lines: string[] = [];
  const pipe = { writeLine: (s: string) => { lines.push(s); }, whitelistAdd: () => {}, whitelistRemove: () => {} };
  const snapshot = join(dir, 'online.json');
  await writeFile(snapshot, JSON.stringify({ v: 1, ts: 1000, players: [{ uuid, name: 'NewName' }] }));
  await flushOnline(db, pipe, snapshot, 30000);
  expect(lines).toHaveLength(0);
  expect(db.pendingDeliveries(uuid)).toHaveLength(1);
  await flushOnline(db, pipe, snapshot, 1001);
  expect(lines).toHaveLength(1);
  expect(lines[0]).toContain('tellraw NewName ');
  expect(lines[0]).not.toContain(uuid);
  expect(lines[0]).not.toContain('OldName');
  await flushOnline(db, pipe, snapshot, 1002);
  expect(lines).toHaveLength(1);
  await expect(applyFeedbackUpdate(db, { ...update, status: 'not_planned' })).rejects.toThrow('reused');
});
it('beta proof cannot mark live; exact mounted prod artifact and authoritative revision are required', async () => {
  const proof = await setup();
  const update = { updateId: 'release-1', issueNumber: 42, status: 'available_on_live', operator: 'maintainer', revision, artifactSha256 };
  await expect(applyFeedbackUpdate(db, update, proof)).rejects.toThrow('environment');
  expect(await applyFeedbackUpdate(db, { ...update, updateId: 'beta-1', status: 'in_beta_testing' }, proof)).toBe(true);
  expect(db.getFeedbackIssueByNumber(42)?.target_env).toBe('beta');
  const marker = JSON.parse(await readFile(proof.markerPath, 'utf8'));
  await writeFile(proof.markerPath, JSON.stringify({ ...marker, channel: 'prod' }));
  await expect(applyFeedbackUpdate(db, { ...update, revision: 'b'.repeat(40) }, proof)).rejects.toThrow('revision');
  await expect(applyFeedbackUpdate(db, { ...update, artifactSha256: '0'.repeat(64) }, proof)).rejects.toThrow('digest');
  expect(await applyFeedbackUpdate(db, update, proof)).toBe(true);
  expect(db.getFeedbackIssueByNumber(42)?.status).toBe('available_on_live');
  expect(db.getKv('feedback-evidence:release-1')).toContain(artifactSha256);
});
it('rolls back status and dedupe receipt if notification enqueue fails', async () => {
  await setup();
  const u = { updateId: 'atomic', issueNumber: 42, status: 'not_planned', operator: 'maintainer' };
  const enqueue = vi.spyOn(db, 'enqueueOnce').mockImplementationOnce(() => { throw new Error('disk full'); });
  await expect(applyFeedbackUpdate(db, u)).rejects.toThrow('disk full');
  expect(db.getFeedbackIssueByNumber(42)?.status).toBe('recorded');
  expect(db.getKv('feedback-update:atomic')).toBeUndefined();
  enqueue.mockRestore();
  expect(await applyFeedbackUpdate(db, u)).toBe(true);
  expect(db.pendingDeliveries(uuid)).toHaveLength(1);
});
it('rejects quarantined deployment and forged or mismatched online identity', async () => {
  const proof = await setup('prod');
  await writeFile(join(dir, '.newhaven-handoff-failure.json'), '{}');
  await expect(applyFeedbackUpdate(db, { updateId: 'q', issueNumber: 42, status: 'available_on_live', operator: 'maintainer', revision, artifactSha256 }, proof)).rejects.toThrow('quarantined');
  db.enqueueOnce('notice', uuid, 'OldName', 'Update', 1);
  const snapshot = join(dir, 'online.json');
  const pipe = { writeLine: vi.fn(), whitelistAdd: vi.fn(), whitelistRemove: vi.fn() };
  await writeFile(snapshot, JSON.stringify({ v: 1, ts: 1000, players: [{ uuid: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', name: 'OldName' }] }));
  await flushOnline(db, pipe, snapshot, 1001);
  expect(pipe.writeLine).not.toHaveBeenCalled();
  await writeFile(snapshot, JSON.stringify({ v: 1, ts: 1000, players: [{ uuid, name: 'name;stop' }] }));
  await expect(flushOnline(db, pipe, snapshot, 1001)).rejects.toThrow('Invalid');
  expect(db.pendingDeliveries(uuid)).toHaveLength(1);
});
it('rejects injection, unknown issue, body authority, and missing deployment proof', async () => {
  await setup();
  const u = { updateId: 'one', issueNumber: 42, status: 'available_on_live', operator: 'maintainer' };
  await expect(applyFeedbackUpdate(db, u)).rejects.toThrow('required');
  await expect(applyFeedbackUpdate(db, { ...u, status: 'recorded', command: 'stop' })).rejects.toThrow('Invalid');
  await expect(applyFeedbackUpdate(db, { ...u, status: 'recorded', issueNumber: 999 })).rejects.toThrow('Unknown');
  expect(db.pendingDeliveries(uuid)).toHaveLength(0);
});

it('retains actual server provenance while accepting a completed evaluated release revision', async () => {
  const proof = await setup('prod');
  const components = Object.fromEntries(['server', 'data', 'client', 'bot'].map(name => [name, {
    source_sha: revision, input_hash: 'c'.repeat(64), applied_at: '2026-09-18T00:00:00Z',
    ...(name === 'server' ? { artifacts: { 'newhaven-core': artifactSha256 } } : {}),
    ...(name === 'client' ? { pack_sha256: 'd'.repeat(64) } : {}),
  }]));
  const marker = { schema_version: 1, kind: 'component_deployment', channel: 'prod', components,
    completed_at: '2026-09-18T00:00:00Z',
    evaluated_source: { sha: 'b'.repeat(40), kind: 'github', dirty: false },
    inputs_by_channel: { prod: Object.fromEntries(Object.keys(components).map(name => [name, 'c'.repeat(64)])) } };
  const markerPath = join(dir, '.newhaven-components.json');
  await writeFile(markerPath, JSON.stringify(marker));
  const update = { updateId: 'component', issueNumber: 42, status: 'available_on_live', operator: 'maintainer', revision, artifactSha256 };
  await expect(applyFeedbackUpdate(db, { ...update, revision: 'c'.repeat(40) }, proof)).rejects.toThrow('component proof');
  await writeFile(markerPath, JSON.stringify({ ...marker, evaluated_source: null }));
  await expect(applyFeedbackUpdate(db, update, proof)).rejects.toThrow('component proof');
  await writeFile(markerPath, JSON.stringify(marker));
  expect(await applyFeedbackUpdate(db, { ...update, revision: 'b'.repeat(40) }, proof)).toBe(true);
  expect(db.getKv('feedback-evidence:component')).toContain('component_deployment');
  expect(db.getKv('feedback-evidence:component')).toContain(`"source_sha":"${revision}"`);
});
