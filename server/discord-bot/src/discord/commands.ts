/**
 * Slash command definitions and (guild-scoped) registration. Guild-scoped
 * commands update instantly, which suits a single private server.
 */
import {
  PermissionFlagsBits,
  REST,
  Routes,
  SlashCommandBuilder,
  type RESTPostAPIApplicationCommandsJSONBody,
} from 'discord.js';

export function commandDefinitions(): RESTPostAPIApplicationCommandsJSONBody[] {
  const status = new SlashCommandBuilder()
    .setName('status')
    .setDescription('Show your linked Minecraft account and invites remaining.');

  const invite = new SlashCommandBuilder()
    .setName('invite')
    .setDescription('Mint a single-use invite to New Haven (Settlers: up to 2; Locals: unlimited).');

  const admin = new SlashCommandBuilder()
    .setName('admin')
    .setDescription('New Haven admin tools.')
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageGuild)
    .setDMPermission(false)
    .addSubcommand((sc) =>
      sc
        .setName('link')
        .setDescription('Link another member to a Minecraft account.')
        .addUserOption((o) => o.setName('member').setDescription('Discord member').setRequired(true))
        .addStringOption((o) =>
          o.setName('name').setDescription('Minecraft username').setRequired(true),
        ),
    )
    .addSubcommand((sc) =>
      sc
        .setName('unlink')
        .setDescription('Unlink a member and remove them from the whitelist.')
        .addUserOption((o) => o.setName('member').setDescription('Discord member').setRequired(true)),
    )
    .addSubcommand((sc) =>
      sc.setName('audit').setDescription('Diff the link table against whitelist.json.'),
    )
    .addSubcommand((sc) =>
      sc
        .setName('grant-invites')
        .setDescription('Grant a member bonus invites above the Settler default.')
        .addUserOption((o) => o.setName('member').setDescription('Discord member').setRequired(true))
        .addIntegerOption((o) =>
          o
            .setName('amount')
            .setDescription('Number of extra invites to grant (default 1)')
            .setMinValue(1),
        ),
    )
    .addSubcommand((sc) =>
      sc
        .setName('set-inviter')
        .setDescription('Manually set or override who invited a member.')
        .addUserOption((o) => o.setName('member').setDescription('The new member').setRequired(true))
        .addUserOption((o) =>
          o.setName('inviter').setDescription('Who invited them').setRequired(true),
        ),
    );

  return [status.toJSON(), invite.toJSON(), admin.toJSON()];
}

export async function registerCommands(
  token: string,
  clientId: string,
  guildId: string,
): Promise<void> {
  const rest = new REST({ version: '10' }).setToken(token);
  await rest.put(Routes.applicationGuildCommands(clientId, guildId), {
    body: commandDefinitions(),
  });
}
