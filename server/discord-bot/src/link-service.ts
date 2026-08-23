/**
 * The link pipeline, independent of Discord.js so it can be unit-tested and
 * reused by both the button flow and `/admin link`.
 *
 * A "link" resolves a name via Mojang, writes it to the whitelist through the
 * console pipe, confirms the write landed, and records the durable identity.
 * Re-linking the same Discord user swaps their single account: remove old, add new.
 */
import type { Config } from './config.js';
import type { BotDb, LinkRow } from './db.js';
import type { ConsolePipe } from './console-pipe.js';
import { ServerDownError } from './console-pipe.js';
import { resolveProfile, isPlausibleName, type MojangProfile } from './mojang.js';
import { confirmPresence } from './whitelist.js';

export type LinkOutcome =
  | { kind: 'ok'; profile: MojangProfile; previous: LinkRow | undefined; confirmed: boolean }
  | { kind: 'invalid_name' }
  | { kind: 'no_such_player' }
  | { kind: 'taken_by_other'; byDiscordId: string }
  | { kind: 'server_down'; profile: MojangProfile };

export interface LinkServiceDeps {
  resolve?: typeof resolveProfile;
  confirm?: typeof confirmPresence;
  now?: () => number;
}

export class LinkService {
  private readonly resolve: typeof resolveProfile;
  private readonly confirm: typeof confirmPresence;
  private readonly now: () => number;

  constructor(
    private readonly cfg: Config,
    private readonly db: BotDb,
    private readonly pipe: ConsolePipe,
    deps: LinkServiceDeps = {},
  ) {
    this.resolve = deps.resolve ?? resolveProfile;
    this.confirm = deps.confirm ?? confirmPresence;
    this.now = deps.now ?? Date.now;
  }

  /** Link (or re-link) `discordId` to `rawName`. Idempotent per Discord user. */
  async link(discordId: string, rawName: string): Promise<LinkOutcome> {
    const name = rawName.trim();
    if (!isPlausibleName(name)) return { kind: 'invalid_name' };

    const profile = await this.resolve(name);
    if (profile === null) return { kind: 'no_such_player' };

    // Enforce one-user-per-account: if this UUID is already someone else's, stop.
    const ownerOfUuid = this.db.getLinkByUuid(profile.dashedUuid);
    if (ownerOfUuid && ownerOfUuid.discord_id !== discordId) {
      return { kind: 'taken_by_other', byDiscordId: ownerOfUuid.discord_id };
    }

    const previous = this.db.getLinkByDiscord(discordId);
    const changingAccount = previous && previous.uuid.toLowerCase() !== profile.dashedUuid;

    try {
      // Remove the old account from the whitelist first when switching, so a user
      // never holds two whitelist slots.
      if (changingAccount && previous) this.pipe.whitelistRemove(previous.name);
      this.pipe.whitelistAdd(profile.name);
    } catch (err) {
      if (err instanceof ServerDownError) {
        // Still record intent so reconciliation retries the add when the server returns.
        this.db.upsertLink({
          discord_id: discordId,
          uuid: profile.dashedUuid,
          name: profile.name,
          linked_at: this.now(),
        });
        return { kind: 'server_down', profile };
      }
      throw err;
    }

    this.db.upsertLink({
      discord_id: discordId,
      uuid: profile.dashedUuid,
      name: profile.name,
      linked_at: this.now(),
    });

    const confirmed = await this.confirm(
      {
        path: this.cfg.whitelistJson,
        dashedUuid: profile.dashedUuid,
        shouldExist: true,
        timeoutMs: this.cfg.confirmTimeoutMs,
      },
      {},
    );

    return { kind: 'ok', profile, previous, confirmed };
  }

  /** Unlink `discordId`: remove from whitelist, drop the row. Returns removed row. */
  async unlink(discordId: string): Promise<LinkRow | undefined> {
    const existing = this.db.getLinkByDiscord(discordId);
    if (!existing) return undefined;
    try {
      this.pipe.whitelistRemove(existing.name);
    } catch (err) {
      if (!(err instanceof ServerDownError)) throw err;
      // Server down: drop the link anyway; reconciliation will show the stale
      // whitelist entry for cleanup when the server returns.
    }
    this.db.deleteLink(discordId);
    return existing;
  }
}
