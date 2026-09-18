/** Private operator interface. Never register this as a player/event handler. */
import { createHash } from 'node:crypto';
import { readFile, stat } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import type { BotDb } from './db.js';
import { VALID_STATUSES, type FeedbackStatus } from './feedback-store.js';

export interface FeedbackUpdate {
  updateId: string;
  issueNumber: number;
  status: FeedbackStatus;
  operator: string;
  revision?: string;
  artifactSha256?: string;
}
export function validateUpdate(raw: unknown): FeedbackUpdate {
  if (!raw || typeof raw !== 'object') throw new Error('Expected update object');
  const r = raw as Record<string, unknown>;
  if (Object.keys(r).some(k => !['updateId', 'issueNumber', 'status', 'operator', 'revision', 'artifactSha256'].includes(k))
      || typeof r.updateId !== 'string' || !/^[a-zA-Z0-9_-]{1,80}$/.test(r.updateId)
      || !Number.isSafeInteger(r.issueNumber) || Number(r.issueNumber) < 1
      || typeof r.operator !== 'string' || !/^[a-zA-Z0-9_-]{1,64}$/.test(r.operator)
      || !(VALID_STATUSES as readonly unknown[]).includes(r.status)) throw new Error('Invalid feedback update');
  if (r.revision !== undefined && (typeof r.revision !== 'string' || !/^[a-f0-9]{40}$/.test(r.revision))) throw new Error('Invalid revision');
  if (r.artifactSha256 !== undefined && (typeof r.artifactSha256 !== 'string' || !/^[a-f0-9]{64}$/.test(r.artifactSha256))) throw new Error('Invalid artifact digest');
  const validated = r as unknown as FeedbackUpdate;
  // Canonical field order makes replay independent of JSON property order.
  return {
    updateId: validated.updateId,
    issueNumber: validated.issueNumber,
    status: validated.status,
    operator: validated.operator,
    ...(validated.revision === undefined ? {} : { revision: validated.revision }),
    ...(validated.artifactSha256 === undefined ? {} : { artifactSha256: validated.artifactSha256 }),
  };
}

/** Paths are trusted CLI configuration, never request fields. Marker is the current
 * pipeline's .newhaven-deploy.json, and artifact is the actual mounted core jar.
 * Operator attests the issue fix is contained in this exact revision/digest.
 */
export async function applyFeedbackUpdate(db: BotDb, raw: unknown, proof?: { markerPath: string; artifactPath: string }): Promise<boolean> {
  const u = validateUpdate(raw);
  const env = u.status === 'available_on_live' ? 'prod' : u.status === 'in_beta_testing' ? 'beta' : null;
  let evidence: unknown = null;
  if (env) {
    if (!proof || !u.revision || !u.artifactSha256) throw new Error('Deployment marker, mounted artifact, revision and digest required');
    let marker;
    try {
      marker = JSON.parse(await readFile(join(dirname(proof.markerPath), '.newhaven-components.json'), 'utf8'));
    } catch (err) {
      if ((err as NodeJS.ErrnoException).code !== 'ENOENT') throw err;
      marker = JSON.parse(await readFile(proof.markerPath, 'utf8'));
    }
    try {
      await stat(join(dirname(proof.markerPath), '.newhaven-handoff-failure.json'));
      throw new Error('Deployment quarantined');
    } catch (err) {
      if ((err as NodeJS.ErrnoException).code !== 'ENOENT') throw err;
    }
    if (marker.kind === 'component_deployment') {
      const server = marker.components?.server;
      const required = env === 'prod' ? ['server', 'data', 'client', 'bot'] : ['server', 'data', 'client'];
      if (marker.schema_version !== 1 || marker.channel !== env
          || (marker.uncertain !== undefined && (!Array.isArray(marker.uncertain) || marker.uncertain.length > 0))
          || marker.evaluated_source?.kind !== 'github' || marker.evaluated_source?.dirty !== false
          || !/^[a-f0-9]{40}$/.test(marker.evaluated_source?.sha ?? '')
          || ![server?.source_sha, marker.evaluated_source?.sha].includes(u.revision)
          || !Object.values(server?.artifacts ?? {}).includes(u.artifactSha256)
          || !/^[a-f0-9]{64}$/.test(marker.components?.client?.pack_sha256 ?? '')
          || !Number.isFinite(Date.parse(marker.completed_at))
          || !Number.isFinite(Date.parse(server?.applied_at))
          || !required.every(name => {
            const entry = marker.components?.[name];
            return /^[a-f0-9]{40}$/.test(entry?.source_sha ?? '') && /^[a-f0-9]{64}$/.test(entry?.input_hash ?? '')
              && entry.input_hash === marker.inputs_by_channel?.[env]?.[name];
          })) {
        throw new Error('Server component proof does not match target revision/environment');
      }
    } else if (marker.schema_version !== 1 || marker.kind !== 'server_deploy' || marker.channel !== env
        || marker.source?.sha !== u.revision || marker.source?.dirty !== false || marker.source?.kind !== 'github'
        || !Number.isFinite(Date.parse(marker.health_verified_at))
        || marker.health_verified_at !== marker.completed_at) throw new Error('Deployment proof does not match target revision/environment');
    const digest = createHash('sha256').update(await readFile(proof.artifactPath)).digest('hex');
    if (digest !== u.artifactSha256) throw new Error('Mounted artifact digest mismatch');
    evidence = { marker, artifactSha256: digest };
  }
  return db.transaction(() => {
    const key = `feedback-update:${u.updateId}`;
    const prior = db.getKv(key);
    const encoded = JSON.stringify(u);
    if (prior) {
      if (prior !== encoded) throw new Error('updateId reused with different payload');
      return false;
    }
    const row = db.getFeedbackIssueByNumber(u.issueNumber);
    if (!row) throw new Error('Unknown feedback issue');
    db.setKv(key, encoded);
    db.setKv(`feedback-evidence:${u.updateId}`, JSON.stringify({ ...u, evidence, recordedAt: Date.now() }));
    if (row.status === u.status && row.target_env === env) return false;
    db.updateFeedback(row.event_id, u.status, null, env, Date.now());
    db.enqueueOnce(`status:${u.updateId}`, row.player_uuid, row.player_name,
      `Feedback #${u.issueNumber}: ${u.status.replaceAll('_', ' ')}.`, Date.now());
    return true;
  });
}
