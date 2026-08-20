import { describe, expect, it } from 'vitest';
import { createIssue, GithubError } from '../src/github.js';

const gh = { token: 'ghp_test', repo: 'mzalea/new-haven' };

describe('createIssue', () => {
  it('POSTs to the repo issues endpoint with auth + parses number/url', async () => {
    let seenUrl = '';
    let seenInit: RequestInit | undefined;
    const fetchImpl = (async (url: string, init?: RequestInit) => {
      seenUrl = url;
      seenInit = init;
      return new Response(JSON.stringify({ number: 42, html_url: 'https://github.com/mzalea/new-haven/issues/42' }), {
        status: 201,
      });
    }) as unknown as typeof fetch;

    const issue = await createIssue(gh, { title: 't', body: 'b', labels: ['feedback'] }, fetchImpl);

    expect(seenUrl).toBe('https://api.github.com/repos/mzalea/new-haven/issues');
    expect(seenInit?.method).toBe('POST');
    const headers = seenInit?.headers as Record<string, string>;
    expect(headers.Authorization).toBe('Bearer ghp_test');
    expect(JSON.parse(seenInit?.body as string)).toEqual({ title: 't', body: 'b', labels: ['feedback'] });
    expect(issue).toEqual({ number: 42, url: 'https://github.com/mzalea/new-haven/issues/42' });
  });

  it('omits labels when none given', async () => {
    let body = '';
    const fetchImpl = (async (_url: string, init?: RequestInit) => {
      body = init?.body as string;
      return new Response(JSON.stringify({ number: 1, html_url: 'u' }), { status: 201 });
    }) as unknown as typeof fetch;
    await createIssue(gh, { title: 't', body: 'b' }, fetchImpl);
    expect(JSON.parse(body)).toEqual({ title: 't', body: 'b' });
  });

  it('marks 5xx and 429 retryable', async () => {
    for (const status of [500, 502, 429]) {
      const f = (async () => new Response('boom', { status })) as unknown as typeof fetch;
      const err = await createIssue(gh, { title: 't', body: 'b' }, f).catch((e) => e);
      expect(err).toBeInstanceOf(GithubError);
      expect((err as GithubError).retryable).toBe(true);
    }
  });

  it('marks 4xx permanent (not retryable)', async () => {
    for (const status of [401, 403, 404, 422]) {
      const f = (async () => new Response('nope', { status })) as unknown as typeof fetch;
      const err = await createIssue(gh, { title: 't', body: 'b' }, f).catch((e) => e);
      expect(err).toBeInstanceOf(GithubError);
      expect((err as GithubError).retryable).toBe(false);
    }
  });

  it('treats a transport error as retryable', async () => {
    const f = (async () => {
      throw new Error('ECONNRESET');
    }) as unknown as typeof fetch;
    const err = await createIssue(gh, { title: 't', body: 'b' }, f).catch((e) => e);
    expect(err).toBeInstanceOf(GithubError);
    expect((err as GithubError).retryable).toBe(true);
  });
});
