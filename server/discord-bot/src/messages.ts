/**
 * Player-facing copy. Kept in one place so tone stays consistent and the install
 * steps have a single source of truth (mirrored from the client pack docs).
 */
import type { Config } from './config.js';

export function installSteps(cfg: Config): string {
  return [
    '## 🎣 How to Join New Haven',
    "You're whitelisted! Here's how to get in-game:",
    '',
    '**1. Install Prism Launcher**',
    '<https://prismlauncher.org/download>',
    '',
    '**2. Sign in**',
    'In Prism: **Accounts → Manage Accounts → Add Microsoft**, then log in.',
    '',
    '**3. Download the modpack**',
    `<${cfg.packUrl}>`,
    '',
    '**4. Import it into Prism**',
    '**Add Instance → Import → Browse**, select the `New-Haven.zip` you just downloaded, then click **OK**.',
    '_If the instance folder name has a space, rename it without one — a known Prism quirk._',
    '',
    '**5. Play** 🌊',
    `Double-click **New Haven** to launch, then **Multiplayer → New Haven** → Join.  (\`${cfg.mcServerAddress}\`)`,
    '',
    '⏳ _First launch downloads the mods (a few hundred MB) and takes a bit. After that it auto-updates every launch._',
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

export function welcomeAnnouncement(discordId: string, mcName: string): string {
  return `🌊 <@${discordId}> just linked in as **${mcName}** — welcome to New Haven!`;
}
