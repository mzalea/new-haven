import { describe, expect, it } from 'vitest';
import { loadConfig } from '../src/config.js';

const base: NodeJS.ProcessEnv = {
  DISCORD_TOKEN: 't',
  DISCORD_CLIENT_ID: 'c',
  DISCORD_GUILD_ID: 'g',
  CHANNEL_START: 's',
  CHANNEL_WELCOME: 'w',
  CHANNEL_ADMIN: 'a',
  ROLE_RESIDENT: 'r',
  ROLE_SETTLER: 'se',
};

describe('loadConfig', () => {
  it('loads with defaults for tunables', () => {
    const cfg = loadConfig(base);
    expect(cfg.inviteCap).toBe(3);
    expect(cfg.maxAccountsPerUser).toBe(1);
    expect(cfg.consolePipe).toBe('/mcdata/.console.in');
  });

  it('throws on a missing required var', () => {
    const { DISCORD_TOKEN: _omit, ...rest } = base;
    expect(() => loadConfig(rest)).toThrow(/DISCORD_TOKEN/);
  });

  it('throws on a non-numeric tunable', () => {
    expect(() => loadConfig({ ...base, INVITE_CAP: 'lots' })).toThrow(/INVITE_CAP/);
  });
});
