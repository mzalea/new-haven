/**
 * Reconciliation: diff the bot's link table against the server's whitelist.json
 * so the two can never silently drift. Pure function — I/O lives at the edges.
 */
import type { LinkRow } from './db.js';
import type { WhitelistEntry } from './whitelist.js';

export interface ReconcileReport {
  /** In whitelist.json but not linked — candidates for `/admin link`. */
  whitelistedNotLinked: WhitelistEntry[];
  /** Linked but missing from whitelist.json — the add should be retried. */
  linkedNotWhitelisted: LinkRow[];
}

export function reconcile(links: LinkRow[], whitelist: WhitelistEntry[]): ReconcileReport {
  const linkedUuids = new Set(links.map((l) => l.uuid.toLowerCase()));
  const whitelistedUuids = new Set(whitelist.map((e) => e.uuid.toLowerCase()));

  return {
    whitelistedNotLinked: whitelist.filter((e) => !linkedUuids.has(e.uuid.toLowerCase())),
    linkedNotWhitelisted: links.filter((l) => !whitelistedUuids.has(l.uuid.toLowerCase())),
  };
}
