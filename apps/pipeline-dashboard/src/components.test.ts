import assert from 'node:assert/strict';
import test from 'node:test';
import { completeComponents, evaluateClientStatus, evaluateServerStatus } from './evaluate.ts';
import { collectServer } from './collect.ts';
import type { Marker, DesiredRef, RuntimeSummary } from './types.ts';

const old = 'a'.repeat(40), current = 'b'.repeat(40), hash = 'c'.repeat(64);
const desired: DesiredRef = { sha: current, version: 'test', title: null, committedAt: null };
const runtime: RuntimeSummary = { status: 'OK', summary: 'healthy', startedAt: null, health: 'healthy' };
function receipt(): Marker {
  const components = Object.fromEntries(['server', 'data', 'client', 'bot'].map(name => [name,
    { source_sha: old, input_hash: hash, version: 'test', ...(name === 'client' ? { pack_sha256: hash } : {}) }]));
  return { schema_version: 1, kind: 'component_deployment', channel: 'prod', components,
    evaluated_source: { sha: current, kind: 'github', dirty: false },
    inputs_by_channel: { prod: Object.fromEntries(Object.keys(components).map(name => [name, hash])) } };
}
test('evaluated release can be current while server and client retain earlier applied SHAs', () => {
  const marker = receipt();
  assert.equal(completeComponents(marker), true);
  assert.equal(evaluateServerStatus(desired, marker, runtime)[0], 'OK');
  const client: Marker = { source: { sha: old }, version: 'test', pack_toml_sha256: hash };
  assert.equal(evaluateClientStatus(desired, client, true, false, hash, marker)[0], 'OK');
  const server = collectServer('prod', desired, marker, null, { Running: true, Health: { Status: 'healthy' } }, null);
  assert.equal(server.deployed.sha, old);
  assert.equal(server.deployed.evaluatedSha, current);
});
test('partial, stale, or hash-mismatched component evidence cannot report ready', () => {
  const marker = receipt();
  delete marker.evaluated_source;
  assert.equal(evaluateServerStatus(desired, marker, runtime)[0], 'WARN');
  const client: Marker = { source: { sha: old }, version: 'test', pack_toml_sha256: hash };
  assert.equal(evaluateClientStatus(desired, client, true, false, hash, marker)[0], 'WARN');
  const mismatched = receipt();
  mismatched.components!.server!.input_hash = 'd'.repeat(64);
  assert.equal(completeComponents(mismatched), false);
  assert.equal(evaluateClientStatus(desired, { ...client, source: { sha: current } }, true, false, hash, receipt())[0], 'WARN');
});
