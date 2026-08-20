import { describe, expect, it } from 'vitest';
import { loadConfig } from '../src/config.js';

const base: NodeJS.ProcessEnv = {
  DISCORD_TOKEN: 't',
  DISCORD_CLIENT_ID: 'c',
  DISCORD_GUILD_ID: 'g',
  CHANNEL_START: 's',
  CHANNEL_WELCOME: 'w',
  CHANNEL_ADMIN: 'a',
  ROLE_MEMBER: 'r',
  ROLE_INVITER: 'se',
};

describe('loadConfig', () => {
  it('loads with defaults for tunables', () => {
    const cfg = loadConfig(base);
    expect(cfg.settlerInviteCap).toBe(2);
    expect(cfg.maxAccountsPerUser).toBe(1);
    expect(cfg.consolePipe).toBe('/mcdata/.console.in');
  });

  it('throws on a missing required var', () => {
    const { DISCORD_TOKEN: _omit, ...rest } = base;
    expect(() => loadConfig(rest)).toThrow(/DISCORD_TOKEN/);
  });

  it('throws on a non-numeric tunable', () => {
    expect(() => loadConfig({ ...base, SETTLER_INVITE_CAP: 'lots' })).toThrow(/SETTLER_INVITE_CAP/);
  });

  it('defaults syncNickname on and parses booleans', () => {
    expect(loadConfig(base).syncNickname).toBe(true);
    expect(loadConfig({ ...base, SYNC_NICKNAME: 'off' }).syncNickname).toBe(false);
    expect(loadConfig({ ...base, SYNC_NICKNAME: 'true' }).syncNickname).toBe(true);
  });

  it('throws on a non-boolean flag', () => {
    expect(() => loadConfig({ ...base, SYNC_NICKNAME: 'maybe' })).toThrow(/SYNC_NICKNAME/);
  });

  it('defaults the event outbox path', () => {
    expect(loadConfig(base).events.outboxPath).toBe('/mcdata/events.jsonl');
    expect(loadConfig({ ...base, EVENTS_OUTBOX: '/x/e.jsonl' }).events.outboxPath).toBe('/x/e.jsonl');
  });

  it('defaults ping on and parses its rate', () => {
    expect(loadConfig(base).ping).toEqual({ enabled: true, perHour: 10 });
    expect(loadConfig({ ...base, PING_ENABLED: 'off', PING_PER_HOUR: '3' }).ping).toEqual({
      enabled: false,
      perHour: 3,
    });
  });

  it('leaves feedback disabled with defaults when no GITHUB_TOKEN is set', () => {
    const fb = loadConfig(base).feedback;
    expect(fb.enabled).toBe(false);
    expect(fb.github.repo).toBe('mzalea/new-haven');
    expect(fb.perHour).toBe(5);
    expect(fb.labels).toEqual(['feedback', 'in-game']);
  });

  it('enables feedback and parses labels once GITHUB_TOKEN is present', () => {
    const fb = loadConfig({
      ...base,
      GITHUB_TOKEN: 'ghp_x',
      GITHUB_REPO: 'me/repo',
      FEEDBACK_LABELS: 'a, b ,,c',
      FEEDBACK_PER_HOUR: '3',
    }).feedback;
    expect(fb.enabled).toBe(true);
    expect(fb.github).toEqual({ token: 'ghp_x', repo: 'me/repo' });
    expect(fb.labels).toEqual(['a', 'b', 'c']);
    expect(fb.perHour).toBe(3);
  });
});
