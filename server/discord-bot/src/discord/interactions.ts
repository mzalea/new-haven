/**
 * Interaction router: buttons, modals, and slash commands all land here.
 */
import {
  MessageFlags,
  type ButtonInteraction,
  type ChatInputCommandInteraction,
  type GuildMember,
  type Interaction,
  type ModalSubmitInteraction,
  type TextChannel,
} from 'discord.js';
import type { AppContext } from './context.js';
import { CUSTOM_ID, linkModal } from './ui.js';
import { grantMemberRole, isInviter, revokeMemberRole, syncNickname } from './roles.js';
import { mintInvite } from './referral-service.js';
import { installSteps, welcomeAnnouncement } from '../messages.js';
import { reconcile } from '../reconcile.js';
import { readWhitelist } from '../whitelist.js';

const EPHEMERAL = MessageFlags.Ephemeral;

export async function routeInteraction(ctx: AppContext, i: Interaction): Promise<void> {
  try {
    if (i.isButton() && i.customId === CUSTOM_ID.linkButton) {
      await i.showModal(linkModal());
      return;
    }
    if (i.isModalSubmit() && i.customId === CUSTOM_ID.linkModal) {
      await handleLinkModal(ctx, i);
      return;
    }
    if (i.isChatInputCommand()) {
      await handleSlash(ctx, i);
      return;
    }
  } catch (err) {
    ctx.log(`interaction error: ${(err as Error).stack ?? String(err)}`);
    await safeReply(i, '⚠️ Something went wrong. Please try again in a moment.');
  }
}

async function fetchMember(ctx: AppContext, userId: string): Promise<GuildMember> {
  const guild = await ctx.client.guilds.fetch(ctx.cfg.guildId);
  return guild.members.fetch(userId);
}

async function handleLinkModal(ctx: AppContext, i: ModalSubmitInteraction): Promise<void> {
  await i.deferReply({ flags: EPHEMERAL });
  const rawName = i.fields.getTextInputValue(CUSTOM_ID.nameField);

  // Rate-limit *successful* account changes only — those churn the whitelist. Peek here (no consume)
  // so a fumbled username (invalid, misspelled, or already taken) never burns the budget: those paths
  // touch nothing, and locking a new player out mid-typo is exactly the wrong moment to be strict.
  if (!ctx.relinkLimiter.hasCapacity(i.user.id)) {
    await i.editReply('⏳ You are changing accounts too often. Try again in a little while.');
    return;
  }

  const outcome = await ctx.linkService.link(i.user.id, rawName);
  switch (outcome.kind) {
    case 'invalid_name':
      await i.editReply('❌ That is not a valid Minecraft username. Use 3–16 letters, numbers, or underscores.');
      return;
    case 'no_such_player':
      await i.editReply(`❌ Mojang has no player named **${rawName.trim()}**. Check the spelling and try again.`);
      return;
    case 'taken_by_other':
      await i.editReply('❌ That Minecraft account is already linked to another member.');
      return;
    case 'server_down':
      ctx.relinkLimiter.record(i.user.id); // linked & whitelist write attempted — a real change
      await i.editReply(
        `⏳ You are linked as **${outcome.profile.name}** — the server is restarting, and your whitelist will land when it is back.`,
      );
      return;
    case 'ok': {
      ctx.relinkLimiter.record(i.user.id); // real account change — count it against the limit
      const member = await fetchMember(ctx, i.user.id);
      const firstLink = !outcome.previous;
      const revealed = await grantMemberRole(member, ctx.cfg.roles.member);
      if (ctx.cfg.syncNickname) await syncNickname(member, outcome.profile.name);

      if (firstLink && revealed) await announceWelcome(ctx, i.user.id);

      const confirmLine = outcome.confirmed
        ? "✅ **You're whitelisted!**"
        : '✅ Linked — your whitelist entry should land momentarily.';
      await i.editReply(`${confirmLine}\n\n${installSteps(ctx.cfg)}`);
      return;
    }
  }
}

async function announceWelcome(ctx: AppContext, discordId: string): Promise<void> {
  const ch = await ctx.client.channels.fetch(ctx.cfg.channels.welcome);
  if (ch?.isTextBased() && 'send' in ch) {
    const inviterId = ctx.db.getInviterFor(discordId);
    await (ch as TextChannel).send(welcomeAnnouncement(discordId, inviterId));
  }
}

async function handleSlash(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  switch (i.commandName) {
    case 'status':
      return handleStatus(ctx, i);
    case 'invite':
      return handleInvite(ctx, i);
    case 'admin':
      return handleAdmin(ctx, i);
    default:
      await i.reply({ content: 'Unknown command.', flags: EPHEMERAL });
  }
}

async function handleStatus(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  const link = ctx.db.getLinkByDiscord(i.user.id);
  if (!link) {
    await i.reply({ content: 'You are not linked yet — use the **Link** button in #start.', flags: EPHEMERAL });
    return;
  }
  const used = ctx.db.countInvitesByInviter(i.user.id);
  const member = await fetchMember(ctx, i.user.id);
  let inviteLine: string;
  if (isInviter(member, ctx.cfg.roles.inviter)) {
    inviteLine = `Invites minted: **${used}** (unlimited as Local).`;
  } else {
    const cap = ctx.cfg.settlerInviteCap + ctx.db.getBonusInvites(i.user.id);
    inviteLine = `Invites remaining: **${Math.max(0, cap - used)}** of ${cap}.`;
  }
  await i.reply({ content: `Linked as **${link.name}**.\n${inviteLine}`, flags: EPHEMERAL });
}

async function handleInvite(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  const member = await fetchMember(ctx, i.user.id);
  const local = isInviter(member, ctx.cfg.roles.inviter);
  const settler = member.roles.cache.has(ctx.cfg.roles.member);
  if (!local && !settler) {
    await i.reply({ content: 'Link your Minecraft account first to mint invites.', flags: EPHEMERAL });
    return;
  }
  await i.deferReply({ flags: EPHEMERAL });
  const startCh = await ctx.client.channels.fetch(ctx.cfg.channels.start);
  if (!startCh?.isTextBased() || !('createInvite' in startCh)) {
    await i.editReply('⚠️ Cannot mint an invite right now (start channel misconfigured).');
    return;
  }
  const effectiveCap = local
    ? null
    : ctx.cfg.settlerInviteCap + ctx.db.getBonusInvites(i.user.id);
  let result;
  try {
    result = await mintInvite(ctx, startCh as TextChannel, member, effectiveCap);
  } catch (err) {
    ctx.log(`/invite mint failed: ${(err as Error).message}`);
    await i.editReply(
      '⚠️ I could not create an invite — I need the **Create Invite** permission in the start channel. Ask an admin to grant it there.',
    );
    return;
  }
  if (result.kind === 'at_cap') {
    await i.editReply(`You have used all **${result.cap}** of your invites.`);
    return;
  }
  await i.editReply(`Here is your single-use invite:\n${result.url}`);
}

async function handleAdmin(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  const sub = i.options.getSubcommand();
  if (sub === 'link') return adminLink(ctx, i);
  if (sub === 'unlink') return adminUnlink(ctx, i);
  if (sub === 'audit') return adminAudit(ctx, i);
  if (sub === 'grant-invites') return adminGrantInvites(ctx, i);
  if (sub === 'set-inviter') return adminSetInviter(ctx, i);
  await i.reply({ content: 'Unknown subcommand.', flags: EPHEMERAL });
}

async function adminLink(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  await i.deferReply({ flags: EPHEMERAL });
  const target = i.options.getUser('member', true);
  const name = i.options.getString('name', true);
  const outcome = await ctx.linkService.link(target.id, name);
  if (outcome.kind !== 'ok' && outcome.kind !== 'server_down') {
    await i.editReply(`Could not link <@${target.id}>: ${outcome.kind.replace(/_/g, ' ')}.`);
    return;
  }
  const member = await fetchMember(ctx, target.id);
  await grantMemberRole(member, ctx.cfg.roles.member);
  if (ctx.cfg.syncNickname) await syncNickname(member, outcome.profile.name);
  await i.editReply(`Linked <@${target.id}> as **${outcome.profile.name}** and granted Settler.`);
}

async function adminUnlink(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  await i.deferReply({ flags: EPHEMERAL });
  const target = i.options.getUser('member', true);
  const removed = await ctx.linkService.unlink(target.id);
  if (!removed) {
    await i.editReply(`<@${target.id}> was not linked.`);
    return;
  }
  try {
    const member = await fetchMember(ctx, target.id);
    await revokeMemberRole(member, ctx.cfg.roles.member);
    if (ctx.cfg.syncNickname) await syncNickname(member, null);
  } catch {
    // Member may have already left the guild; whitelist removal already happened.
  }
  await i.editReply(`Unlinked <@${target.id}> (was **${removed.name}**) and removed from the whitelist.`);
}

async function adminAudit(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  await i.deferReply({ flags: EPHEMERAL });
  const report = reconcile(ctx.db.allLinks(), await readWhitelist(ctx.cfg.whitelistJson));
  const lines = [
    `**Reconcile report**`,
    `Whitelisted but not linked (candidates for /admin link): ${report.whitelistedNotLinked.length}`,
    ...report.whitelistedNotLinked.map((e) => `  • ${e.name} (${e.uuid})`),
    `Linked but not whitelisted (add will be retried): ${report.linkedNotWhitelisted.length}`,
    ...report.linkedNotWhitelisted.map((l) => `  • ${l.name} <@${l.discord_id}>`),
  ];
  await i.editReply(lines.join('\n').slice(0, 1900));
}

async function adminSetInviter(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  await i.deferReply({ flags: EPHEMERAL });
  const member = i.options.getUser('member', true);
  const inviter = i.options.getUser('inviter', true);
  ctx.db.setManualInviter(member.id, inviter.id);
  await i.editReply(`Set inviter for <@${member.id}> to <@${inviter.id}>.`);
}

async function adminGrantInvites(ctx: AppContext, i: ChatInputCommandInteraction): Promise<void> {
  await i.deferReply({ flags: EPHEMERAL });
  const target = i.options.getUser('member', true);
  const amount = i.options.getInteger('amount') ?? 1;
  ctx.db.addBonusInvites(target.id, amount);
  const bonus = ctx.db.getBonusInvites(target.id);
  const cap = ctx.cfg.settlerInviteCap + bonus;
  await i.editReply(
    `Granted **${amount}** bonus invite${amount === 1 ? '' : 's'} to <@${target.id}>. Their Settler cap is now **${cap}** (${ctx.cfg.settlerInviteCap} base + ${bonus} bonus). Locals remain unlimited.`,
  );
}

async function safeReply(i: Interaction, content: string): Promise<void> {
  if (!('isRepliable' in i) || !i.isRepliable()) return;
  try {
    if (i.deferred || i.replied) await i.editReply(content);
    else await i.reply({ content, flags: EPHEMERAL });
  } catch {
    /* best effort */
  }
}
