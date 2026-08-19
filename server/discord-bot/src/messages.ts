/**
 * Player-facing copy. Kept in one place so tone stays consistent and the install
 * steps have a single source of truth (mirrored from the client pack docs).
 */
import type { Config } from './config.js';

export function installSteps(cfg: Config): string {
  return [
    '**Welcome to New Haven!** You are whitelisted. Here is how to get in:',
    '',
    '1. Install **Prism Launcher** — https://prismlauncher.org',
    '2. Add Instance → **Import from URL** → paste:',
    `   \`${cfg.packUrl}\``,
    '   (If your instance folder has a space in the name, rename it without one — a known Prism bootstrap quirk.)',
    '3. Set your Microsoft/Mojang account in Prism, then **Launch**.',
    `4. Multiplayer → connect to \`${cfg.mcServerAddress}\``,
    '',
    'See you on the water. 🎣',
  ].join('\n');
}

export const LINK_PROMPT_TITLE = 'Link your Minecraft account';

export function linkPromptBody(): string {
  return [
    "Welcome aboard! To join the server, link your Minecraft account.",
    '',
    'Click **Link my Minecraft account** below and enter your Minecraft (Java) username.',
    'That whitelists you and unlocks the rest of the community here.',
    '',
    'Typed it wrong or switching accounts? Just click the button again.',
  ].join('\n');
}

export function welcomeAnnouncement(discordId: string, mcName: string, inviterDiscordId?: string): string {
  const inviterSuffix = inviterDiscordId ? `, invited by <@${inviterDiscordId}>` : '';
  return `🌊 <@${discordId}> joined as **${mcName}**${inviterSuffix}. Welcome to New Haven!`;
}
