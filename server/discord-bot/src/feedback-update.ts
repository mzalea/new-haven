/** Trusted lifecycle updates. Player events and GitHub labels never call this interface. */
import type { BotDb } from './db.js';
import { VALID_STATUSES, type FeedbackStatus } from './feedback-store.js';
import { verifyFeedbackRelease, type RuntimeProofPaths } from './feedback-release-proof.js';

export interface FeedbackUpdate {
  updateId: string; issueNumber: number; status: FeedbackStatus; operator: string;
  summary?: string; nextAction?: string; relatedIssue?: number; revision?: string; artifactSha256?: string;
}
const workerStates = new Set(['recorded','being_investigated','needs_information','planning','awaiting_review','disposition_review']);
const transitions: Record<string,string[]> = {
  recorded:['being_investigated','needs_information','disposition_review'],
  being_investigated:['needs_information','planning','disposition_review'],
  needs_information:['being_investigated','disposition_review'],
  planning:['being_investigated','needs_information','awaiting_review','disposition_review'],
  awaiting_review:['being_investigated','approved','disposition_review'],
  disposition_review:['being_investigated','deferred','closed','archived','not_planned'],
  approved:['in_development','being_investigated'],
  in_development:['in_beta_testing','being_investigated'],
  in_beta_testing:['available_on_live','in_development','being_investigated'],
  available_on_live:['being_investigated','in_development','closed'],
  deferred:['being_investigated'], closed:['being_investigated'], archived:['being_investigated'],not_planned:['being_investigated'],
};
export function validateUpdate(raw: unknown): FeedbackUpdate {
  if (!raw || typeof raw !== 'object') throw new Error('Expected update object');
  const r = raw as Record<string, unknown>;
  if (Object.keys(r).some(k => !['updateId','issueNumber','status','operator','summary','nextAction','relatedIssue','revision','artifactSha256'].includes(k))
    || typeof r.updateId !== 'string' || !/^[a-zA-Z0-9_-]{1,80}$/.test(r.updateId)
    || !Number.isSafeInteger(r.issueNumber) || Number(r.issueNumber) < 1
    || typeof r.operator !== 'string' || !/^[a-zA-Z0-9_-]{1,64}$/.test(r.operator)
    || !(VALID_STATUSES as readonly unknown[]).includes(r.status)) throw new Error('Invalid feedback update');
  for (const key of ['summary','nextAction']) if (r[key] !== undefined && (typeof r[key] !== 'string'
    || (r[key] as string).length > 1000 || /[\u0000-\u001f\u007f]/.test(r[key] as string))) throw new Error('Invalid player-facing update');
  if (r.relatedIssue !== undefined && (!Number.isSafeInteger(r.relatedIssue) || Number(r.relatedIssue)<1)) throw new Error('Invalid related issue');
  if (r.revision !== undefined && (typeof r.revision !== 'string' || !/^[a-f0-9]{40}$/.test(r.revision))) throw new Error('Invalid revision');
  if (r.artifactSha256 !== undefined && (typeof r.artifactSha256 !== 'string' || !/^[a-f0-9]{64}$/.test(r.artifactSha256))) throw new Error('Invalid artifact digest');
  // Fixed ordering makes retries independent of request key ordering.
  return Object.fromEntries(['updateId','issueNumber','status','operator','summary','nextAction','relatedIssue','revision','artifactSha256']
    .filter(k => r[k] !== undefined).map(k=>[k,r[k]])) as unknown as FeedbackUpdate;
}
export async function applyFeedbackUpdate(db: BotDb, raw: unknown, proof?: RuntimeProofPaths,
  authority: 'worker'|'operator' = 'worker'): Promise<boolean> {
  const u = validateUpdate(raw);
  if (authority === 'worker' && !workerStates.has(u.status)) throw new Error('Human decision required');
  const row = db.getFeedbackIssueByNumber(u.issueNumber);
  if (!row) throw new Error('Unknown feedback issue');
  if (authority === 'worker' && (!workerStates.has(row.status)
    || (['awaiting_review','disposition_review'].includes(row.status) && row.status !== u.status)))
    throw new Error('Human decision required to resume this report');
  const key = `feedback-update:${u.updateId}`;
  const encoded = JSON.stringify({...u,authority});
  const prior = db.getKv(key);
  if (prior && prior !== encoded) throw new Error('updateId reused with different payload');
  if (!prior && row.status !== u.status && !transitions[row.status]?.includes(u.status)) throw new Error('Invalid lifecycle transition');
  if (['deferred','closed','archived','not_planned','disposition_review'].includes(u.status) && !u.summary?.trim())
    throw new Error('A reason is required');
  if (u.status !== 'recorded' && !u.summary?.trim()) throw new Error('A player-facing summary is required');
  const env = u.status === 'available_on_live' ? 'prod' : u.status === 'in_beta_testing' ? 'beta' : null;
  let evidence: unknown = null;
  if (env) {
    if (!proof || !u.revision || !u.artifactSha256) throw new Error('Runtime receipt, root, revision and release digest required');
    evidence = await verifyFeedbackRelease(proof,env,u.revision,u.artifactSha256);
  }
  if (prior) return false;
  return db.transaction(() => {
    // Verification yields to other operator updates. Revalidate authority,
    // deduplication and transition against the current transaction snapshot.
    const current = db.getFeedbackIssueByNumber(u.issueNumber);
    if (!current || current.event_id !== row.event_id) throw new Error('Feedback report changed during verification');
    const committed = db.getKv(key);
    if (committed && committed !== encoded) throw new Error('updateId reused with different payload');
    if (committed) return false;
    if (authority === 'worker' && (!workerStates.has(current.status)
      || (['awaiting_review','disposition_review'].includes(current.status) && current.status !== u.status)))
      throw new Error('Human decision required to resume this report');
    if (current.status !== u.status && !transitions[current.status]?.includes(u.status)) throw new Error('Invalid lifecycle transition');
    const at = Date.now();
    db.setKv(key,encoded);
    db.setKv(`feedback-evidence:${u.updateId}`,JSON.stringify({...u,authority,evidence,recordedAt:at}));
    db.updateFeedback(row.event_id,u.status,u.summary ?? null,env,at);
    db.appendHistory({operation_id:u.updateId,event_id:row.event_id,at,actor:authority,status:u.status,
      summary:u.summary ?? 'Status updated.',next_action:u.nextAction ?? '',related_issue:u.relatedIssue ?? null});
    db.enqueueOnce(`status:${u.updateId}`,row.player_uuid,row.player_name,`Feedback #${row.issue_number} has an update. Use /feedback status ${row.issue_number}.`,at);
    return true;
  });
}
