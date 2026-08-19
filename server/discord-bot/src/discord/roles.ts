/**
 * Role helpers. Granting the member role (Discord display: "Settler") is what
 * reveals a member and triggers the welcome announcement; channel visibility
 * itself is configured on the Discord side via role-gated permissions, so the
 * bot only manages the role. The inviter role (display: "Local") gates /invite.
 */
import type { GuildMember } from 'discord.js';

export async function grantMemberRole(member: GuildMember, memberRoleId: string): Promise<boolean> {
  if (member.roles.cache.has(memberRoleId)) return false;
  await member.roles.add(memberRoleId, 'Linked Minecraft account');
  return true;
}

export async function revokeMemberRole(member: GuildMember, memberRoleId: string): Promise<void> {
  if (member.roles.cache.has(memberRoleId)) {
    await member.roles.remove(memberRoleId, 'Unlinked Minecraft account');
  }
}

export function isInviter(member: GuildMember, inviterRoleId: string): boolean {
  return member.roles.cache.has(inviterRoleId);
}

/**
 * Set a member's nickname to their Minecraft name (or clear it with null).
 * Best-effort: Discord forbids renaming the guild owner or anyone whose top role
 * is above the bot's, so failure is expected and swallowed — never break a link.
 * Returns true if the nickname was changed.
 */
export async function syncNickname(member: GuildMember, nick: string | null): Promise<boolean> {
  if ((member.nickname ?? null) === nick) return false;
  try {
    await member.setNickname(nick, nick ? 'Match Minecraft name' : 'Unlinked');
    return true;
  } catch {
    return false;
  }
}
