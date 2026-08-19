/**
 * Player-facing copy. Kept in one place so tone stays consistent and the install
 * steps have a single source of truth (mirrored from the client pack docs).
 */
import type { Config } from './config.js';

export function installSteps(cfg: Config): string {
  return [
    "**Welcome to New Haven!** Here's how to get in:",
    '',
    '**1. Install Prism Launcher**',
    '<https://prismlauncher.org/>',
    '',
    '**2. Add the New Haven instance**',
    'In Prism, go to **Add Instance → Import from URL** and paste:',
    '',
    `\`${cfg.packUrl}\``,
    '',
    "_If Prism has trouble importing it, make sure your instance folder name doesn't contain spaces._",
    '',
    '**3. Sign into Minecraft**',
    'Add your Microsoft/Mojang account in Prism, then **Launch**.',
    '',
    '**4. Join New Haven**',
    'The server should already be in your **Multiplayer** list.',
    '',
    'If not, connect manually with:',
    `\`${cfg.mcServerAddress}\``,
    '',
    'See you on the water. ⚓',
  ].join('\n');
}

export const LINK_PROMPT_TITLE = 'Link your Minecraft account';

export function linkPromptBody(): string {
  return [
    'Welcome aboard! To join the server, link your Minecraft account.',
    '',
    'Click **Link my Minecraft account** below and enter your Minecraft Java username. This will whitelist you and unlock the rest of the community here.',
    '',
    'Need to change it later? Just link again.',
  ].join('\n');
}

export function welcomeAnnouncement(discordId: string, inviterDiscordId?: string): string {
  const inviterSuffix = inviterDiscordId ? `, invited by <@${inviterDiscordId}>` : '';
  return `🏡 <@${discordId}> joined New Haven${inviterSuffix}. Welcome home!`;
}
