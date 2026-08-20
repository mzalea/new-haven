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
    throw new GithubError(`GitHub request failed: ${(err as Error).message}`, true);
  }

  if (!res.ok) {
    const detail = await res.text().catch(() => '');
    const retryable = res.status >= 500 || res.status === 429;
    throw new GithubError(`GitHub issue create failed: HTTP ${res.status} ${detail.slice(0, 200)}`, retryable);
  }

  const body = (await res.json()) as { number?: number; html_url?: string };
  if (typeof body.number !== 'number' || typeof body.html_url !== 'string') {
    // A 2xx with an unexpected shape is not going to fix itself on retry.
    throw new GithubError('GitHub returned an unexpected issue payload', false);
  }
  return { number: body.number, url: body.html_url };
}
