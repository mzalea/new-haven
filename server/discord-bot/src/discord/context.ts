/**
 * Shared runtime context passed to every handler — the app's wiring in one bag.
 */
import type { Client } from 'discord.js';
import type { Config } from '../config.js';
import type { BotDb } from '../db.js';
import type { ConsolePipe } from '../console-pipe.js';
import type { LinkService } from '../link-service.js';
import type { SlidingWindow } from '../rate-limit.js';
import type { InviteUses } from '../referral.js';

export interface AppContext {
  cfg: Config;
  db: BotDb;
  pipe: ConsolePipe;
  linkService: LinkService;
  relinkLimiter: SlidingWindow;
  client: Client;
  /** Last-known invite use-counts, for join attribution by diffing. */
  inviteCache: InviteUses;
  log: (msg: string) => void;
}
