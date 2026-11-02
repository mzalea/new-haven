/**
 * Minimal GitHub Issues client. Outbound-only HTTPS; the token is a fine-grained PAT scoped to the
 * one repo with Issues: Read and write. Private repos are no obstacle — the API only needs the token.
 *
 * Errors carry a {@link GithubError.retryable} flag so the caller can tell a transient outage (5xx /
 * 429 / network — worth retrying) from a permanent rejection (4xx: bad token, bad repo, validation —
 * retrying forever would only wedge the queue).
 */

export interface GithubConfig {
  /** Fine-grained PAT with Issues:RW on the repo. */
  token: string;
  /** "owner/name". */
  repo: string;
}

export interface NewIssue {
  title: string;
  body: string;
  labels?: string[];
}

export interface CreatedIssue {
  number: number;
  url: string;
}

export class GithubError extends Error {
  constructor(
    message: string,
    readonly retryable: boolean,
    readonly ambiguous = false,
  ) {
    super(message);
    this.name = 'GithubError';
  }
}

const API_VERSION = '2022-11-28';

export async function createIssue(
  gh: GithubConfig,
  issue: NewIssue,
  fetchImpl: typeof fetch = fetch,
): Promise<CreatedIssue> {
  const url = `https://api.github.com/repos/${gh.repo}/issues`;
  const payload: Record<string, unknown> = { title: issue.title, body: issue.body };
  if (issue.labels && issue.labels.length) payload.labels = issue.labels;

  let res: Response;
  try {
    res = await fetchImpl(url, {
      method: 'POST',
      signal: AbortSignal.timeout(15000),
      headers: {
        Authorization: `Bearer ${gh.token}`,
        Accept: 'application/vnd.github+json',
        'X-GitHub-Api-Version': API_VERSION,
        'Content-Type': 'application/json',
        'User-Agent': 'new-haven-discord-bot',
      },
      body: JSON.stringify(payload),
    });
  } catch (err) {
    // Transport-level failure (DNS, connection reset) — always worth a retry.
    throw new GithubError(`GitHub request failed: ${(err as Error).message}`, true, true);
  }

  if (!res.ok) {
    const detail = await res.text().catch(() => '');
    const retryable = res.status >= 500 || res.status === 429;
    throw new GithubError(`GitHub issue create failed: HTTP ${res.status} ${detail.slice(0, 200)}`, retryable, res.status >= 500);
  }

  const body = (await res.json()) as { number?: number; html_url?: string };
  if (typeof body.number !== 'number' || typeof body.html_url !== 'string') {
    // A 2xx with an unexpected shape is not going to fix itself on retry.
    throw new GithubError('GitHub returned an unexpected issue payload', true, true);
  }
  return { number: body.number, url: body.html_url };
}

/** Repository listing (including closed issues), not eventually indexed search.
 * Absence after an ambiguous POST is NOT permission to POST again.
 */
export async function findIssue(gh: GithubConfig, marker: string, fetchImpl: typeof fetch = fetch): Promise<CreatedIssue | undefined> {
  for (let page = 1; page <= 100; page++) {
    const res = await fetchImpl(`https://api.github.com/repos/${gh.repo}/issues?state=all&sort=created&direction=desc&per_page=100&page=${page}`, {
      signal: AbortSignal.timeout(15000),
      headers: { Authorization: `Bearer ${gh.token}`, Accept: 'application/vnd.github+json', 'X-GitHub-Api-Version': API_VERSION },
    });
    if (!res.ok) throw new Error(`GitHub reconciliation failed: HTTP ${res.status}`);
    const rows: unknown = await res.json();
    if (!Array.isArray(rows)) throw new Error('Invalid GitHub issue listing');
    for (const row of rows) {
      if (!row.pull_request && typeof row.body === 'string' && row.body.endsWith(marker)
          && Number.isInteger(row.number) && typeof row.html_url === 'string') {
        return { number: row.number, url: row.html_url };
      }
    }
    if (rows.length < 100) return undefined;
  }
  throw new Error('GitHub reconciliation listing exceeded 100 pages; operator review required');
}

/** Replies reconcile against a stable marker after an ambiguous POST, just like intake. */
export async function findFeedbackComment(gh: GithubConfig, issue: number, marker: string,
  fetchImpl: typeof fetch = fetch): Promise<boolean> {
  for (let page = 1; page <= 100; page++) {
    const res = await fetchImpl(`https://api.github.com/repos/${gh.repo}/issues/${issue}/comments?per_page=100&page=${page}`, {
      signal: AbortSignal.timeout(15000), headers: { Authorization: `Bearer ${gh.token}`,
        Accept: 'application/vnd.github+json', 'X-GitHub-Api-Version': API_VERSION },
    });
    if (!res.ok) throw new Error(`Reply reconciliation failed: HTTP ${res.status}`);
    const rows: unknown = await res.json();
    if (!Array.isArray(rows)) throw new Error('Invalid comment listing');
    if (rows.some(r => typeof r?.body === 'string' && r.body.endsWith(marker))) return true;
    if (rows.length < 100) return false;
  }
  throw new Error('Reply reconciliation page limit reached');
}
export async function postFeedbackComment(gh: GithubConfig, issue: number, body: string,
  fetchImpl: typeof fetch = fetch): Promise<void> {
  let res: Response;
  try {
    res = await fetchImpl(`https://api.github.com/repos/${gh.repo}/issues/${issue}/comments`, {
      method: 'POST', signal: AbortSignal.timeout(15000), headers: { Authorization: `Bearer ${gh.token}`,
        Accept: 'application/vnd.github+json', 'X-GitHub-Api-Version': API_VERSION, 'Content-Type': 'application/json' },
      body: JSON.stringify({ body }),
    });
  } catch { throw new GithubError('Reply delivery interrupted; reconciling before retry',true,true); }
  if (!res.ok) throw new GithubError(`Reply failed: HTTP ${res.status}`, res.status >= 500 || res.status === 429, res.status >= 500);
  const result: unknown = await res.json().catch(() => null);
  if (!result || typeof result !== 'object' || !Number.isSafeInteger((result as {id?:number}).id))
    throw new GithubError('Reply response ambiguous',true,true);
}
