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
});
