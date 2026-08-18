/**
 * Role helpers. Granting `Resident` is what reveals a member and triggers the
 * welcome announcement (channel visibility itself is configured on the Discord
 * side via role-gated permissions; the bot only manages the role).
 */
import type { GuildMember } from 'discord.js';

export async function grantResident(member: GuildMember, residentRoleId: string): Promise<boolean> {
  if (member.roles.cache.has(residentRoleId)) return false;
  await member.roles.add(residentRoleId, 'Linked Minecraft account');
  return true;
}

export async function revokeResident(member: GuildMember, residentRoleId: string): Promise<void> {
  if (member.roles.cache.has(residentRoleId)) {
    await member.roles.remove(residentRoleId, 'Unlinked Minecraft account');
  }
}

export function isSettler(member: GuildMember, settlerRoleId: string): boolean {
  return member.roles.cache.has(settlerRoleId);
}
