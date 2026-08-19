/**
 * Discord-aware referral operations: seed/refresh the invite cache, mint capped
 * single-use invites, and attribute joins by diffing the cache.
 */
import type { Guild, GuildMember, TextChannel } from 'discord.js';
import type { AppContext } from './context.js';
import { diffUsedCode, toUses } from '../referral.js';

/** Snapshot the guild's current invite use-counts into the cache. */
export async function refreshInviteCache(ctx: AppContext, guild: Guild): Promise<void> {
  const invites = await guild.invites.fetch();
  ctx.inviteCache = toUses(invites.map((i) => ({ code: i.code, uses: i.uses })));
}

export type MintResult =
  | { kind: 'ok'; url: string }
  | { kind: 'at_cap'; cap: number; used: number };

/**
 * Mint a single-use, non-expiring invite for `inviter`, enforcing the per-member
 * cap. Pass null for effectiveCap to allow unlimited minting (Local role).
 */
export async function mintInvite(
  ctx: AppContext,
  startChannel: TextChannel,
  inviter: GuildMember,
  effectiveCap: number | null,
): Promise<MintResult> {
  const used = ctx.db.countInvitesByInviter(inviter.id);
  if (effectiveCap !== null && used >= effectiveCap) {
    return { kind: 'at_cap', cap: effectiveCap, used };
  }

  const invite = await startChannel.createInvite({
    maxUses: 1,
    maxAge: 0,
    unique: true,
    reason: `Referral invite minted by ${inviter.user.tag}`,
  });

  ctx.db.insertInvite({
    code: invite.code,
    inviter_discord_id: inviter.id,
    created_at: Date.now(),
  });
  // Keep the cache consistent so this fresh code doesn't look "used" on next join.
  ctx.inviteCache.set(invite.code, 0);

  return { kind: 'ok', url: invite.url };
}

/**
 * On a member joining, determine which invite brought them and record it.
 * Returns the inviter's Discord ID if attribution succeeded.
 */
export async function attributeJoin(ctx: AppContext, member: GuildMember): Promise<string | null> {
  const before = ctx.inviteCache;
  const after = toUses((await member.guild.invites.fetch()).map((i) => ({ code: i.code, uses: i.uses })));
  ctx.inviteCache = after;

  const code = diffUsedCode(before, after);
  if (!code) return null;

  const row = ctx.db.getInvite(code);
  if (!row || row.used_by) return null; // unknown code, or already attributed

  ctx.db.markInviteUsed(code, member.id, Date.now());
  return row.inviter_discord_id;
}
