import { feedbackInteractions } from './feedback-interactions.js';
/**
 * New Haven onboarding bot — entrypoint. Boots the client, registers commands,
 * ensures the #start link prompt exists, reconciles against whitelist.json, and
 * wires the join/leave/interaction events.
 */
import {
  Client,
  Events,
  GatewayIntentBits,
  Partials,
  type GuildMember,
  type TextChannel,
} from 'discord.js';
import { loadConfig } from './config.js';
import { BotDb } from './db.js';
import { createConsolePipe } from './console-pipe.js';
import { LinkService } from './link-service.js';
import { SlidingWindow } from './rate-limit.js';
import { registerCommands } from './discord/commands.js';
import { routeInteraction } from './discord/interactions.js';
import { attributeJoin, refreshInviteCache } from './discord/referral-service.js';
import { revokeMemberRole } from './discord/roles.js';
import type { AppContext } from './discord/context.js';
import { LINK_PROMPT_TITLE, linkPromptBody } from './messages.js';
import { linkButtonRow, linkPromptEmbed } from './discord/ui.js';
import { reconcile } from './reconcile.js';
import { readWhitelist } from './whitelist.js';
import { OutboxTail } from './outbox-tail.js';
import { makeDispatcher, type HandlerRegistry } from './dispatch.js';
import { makeFeedbackHandler } from './feedback.js';
import { FeedbackStore } from './feedback-store.js';
import { startFeedbackMaintenance } from './feedback-runtime.js';

async function main(): Promise<void> {
  const cfg = loadConfig();
  const db = new BotDb(cfg.sqlitePath);
  const pipe = createConsolePipe(cfg.consolePipe);
  const linkService = new LinkService(cfg, db, pipe);
  const relinkLimiter = new SlidingWindow(cfg.relinkRatePerHour, 60 * 60 * 1000);
  const feedbackStore = new FeedbackStore(db);
  const stopMaintenance = startFeedbackMaintenance(db, feedbackStore, pipe, cfg.events.statusPath);
  let eventsTail: OutboxTail | null = null;

  const client = new Client({
    intents: [GatewayIntentBits.Guilds, GatewayIntentBits.GuildMembers, GatewayIntentBits.GuildInvites],
    partials: [Partials.GuildMember],
  });

  const log = (msg: string): void => {
    const line = `[${new Date().toISOString()}] ${msg}`;
    console.log(line);
    void postAdmin(line).catch(() => undefined);
  };

  const ctx: AppContext = {
    cfg,
    db,
    pipe,
    linkService,
    relinkLimiter,
    client,
    inviteCache: new Map(),
    log,
  };

  async function postAdmin(msg: string): Promise<void> {
    const ch = await client.channels.fetch(cfg.channels.admin).catch(() => null);
    if (ch?.isTextBased() && 'send' in ch) await (ch as TextChannel).send(msg.slice(0, 1900));
  }

  // Isolate each boot step: a failure in one (e.g. missing invite-read perms for
  // referral tracking) must not crash the bot or block the core link flow.
  const step = async (label: string, fn: () => Promise<void>): Promise<void> => {
    try {
      await fn();
    } catch (err) {
      log(`startup step "${label}" failed (continuing): ${(err as Error).message}`);
    }
  };

  client.once(Events.ClientReady, async (c) => {
    console.log(`Logged in as ${c.user.tag}`);
    await step('register-commands', () => registerCommands(cfg.token, cfg.clientId, cfg.guildId));
    await step('invite-cache', async () => {
      const guild = await client.guilds.fetch(cfg.guildId);
      await refreshInviteCache(ctx, guild);
    });
    await step('link-prompt', () => ensureLinkPrompt(cfg.channels.start, client));
    await step('reconcile', () => startupReconcile(ctx, log));
    await step('events-tail', async () => {
      eventsTail = startEventsTail(ctx, feedbackStore);
    });
    log('Bot ready.');
  });

  // Gateway/client errors must never take the process down.
  client.on(Events.Error, (err) => log(`client error: ${err.message}`));

  client.on(Events.InteractionCreate, (i) => void routeInteraction(ctx, i));

  // A fresh join is invisible (no Settler role) and simply sees #start. We only
  // attribute which invite brought them; the link prompt drives the rest.
  client.on(Events.GuildMemberAdd, async (member: GuildMember) => {
    try {
      const inviterId = await attributeJoin(ctx, member);
      if (inviterId) log(`${member.user.tag} joined via <@${inviterId}>'s invite.`);
    } catch (err) {
      log(`join-attribution error: ${(err as Error).message}`);
    }
  });

  // Leaving the Discord unlinks: membership is access.
  client.on(Events.GuildMemberRemove, async (member) => {
    try {
      const removed = await linkService.unlink(member.id);
      if (removed) log(`${member.user?.tag ?? member.id} left — unlinked ${removed.name}, removed from whitelist.`);
    } catch (err) {
      log(`leave-unlink error for ${member.id}: ${(err as Error).message}`);
    }
  });

  // Keep attribution accurate even if a role was lost mid-session (defensive).
  client.on(Events.GuildMemberUpdate, async (_old, updated) => {
    if (!db.getLinkByDiscord(updated.id)) {
      await revokeMemberRole(updated as GuildMember, cfg.roles.member).catch(() => undefined);
    }
  });

  process.on('SIGTERM', () => {
    stopMaintenance();
    eventsTail?.stop();
    void shutdown(db, client);
  });
  process.on('SIGINT', () => {
    stopMaintenance();
    eventsTail?.stop();
    void shutdown(db, client);
  });

  await client.login(cfg.token);
}

/** Post the link prompt once; skip if an identical bot message already exists. */
async function ensureLinkPrompt(startChannelId: string, client: Client): Promise<void> {
  const ch = await client.channels.fetch(startChannelId);
  if (!ch?.isTextBased() || !('send' in ch)) return;
  const channel = ch as TextChannel;
  const recent = await channel.messages.fetch({ limit: 25 }).catch(() => null);
  const existing = recent?.find(
    (m) =>
      m.author.id === client.user?.id &&
      (m.embeds[0]?.title === LINK_PROMPT_TITLE || m.content.includes(LINK_PROMPT_TITLE)),
  );
  const embedPayload = { content: '', embeds: [linkPromptEmbed()], components: [linkButtonRow()] };
  // Plain-text fallback if the bot lacks the Embed Links permission (button needs none).
  const textPayload = {
    content: `**${LINK_PROMPT_TITLE}**\n\n${linkPromptBody()}`,
    embeds: [],
    components: [linkButtonRow()],
  };
  if (existing) {
    // Refresh the existing prompt IN PLACE so copy changes apply on restart without a
    // manual delete/repost (avoids leaving a stale prompt in the channel).
    await existing.edit(embedPayload).catch(() => existing.edit(textPayload).catch(() => undefined));
    return;
  }
  await channel.send(embedPayload).catch(() => channel.send(textPayload).catch(() => undefined));
}

/**
 * Start tailing newhaven-core's event outbox (events.jsonl) and dispatching each line by its type to a
 * handler. Handlers:
 *   feedback    → GitHub issue + store mapping + projection write
 *   player_join → consumed for backward compatibility; fresh snapshots drive delivery
 *
 * Missing credentials block intake without consuming reports. Maintenance runs
 * independently so queued updates can still be published and delivered.
 */
function startEventsTail(
  ctx: AppContext,
  feedbackStore: FeedbackStore,
): OutboxTail {
  const fb = ctx.cfg.feedback;
  const registry: HandlerRegistry = {};

  if (fb.enabled) {
    const limiter = new SlidingWindow(fb.perHour, 60 * 60 * 1000);
    const feedbackDeps = {
      github: fb.github,
      labels: fb.labels,
      pipe: ctx.pipe,
      log: ctx.log,
      limiter,
      store: feedbackStore,
      statusPath: ctx.cfg.events.statusPath,
      environment: process.env.FEEDBACK_ENVIRONMENT ?? 'prod',
    };
    registry.feedback = makeFeedbackHandler(feedbackDeps);
    Object.assign(registry,feedbackInteractions(feedbackDeps,new SlidingWindow(fb.perHour,3600000)));
  } else {
    console.log('feedback: intake blocked (no GITHUB_TOKEN set); outbox will be retained');
    registry.feedback = async () => { throw new Error('Feedback credentials missing; retaining outbox event'); };
    registry.feedback_reply = registry.feedback;
    registry.feedback_read = registry.feedback;
  }

  registry.player_join = async () => {
    // Historical outbox events cannot prove current online identity. The fresh
    // server snapshot drives delivery in maintenance instead.
  };

  const CURSOR_KEY = 'events_outbox_offset';
  const tail = new OutboxTail({
    path: ctx.cfg.events.outboxPath,
    cursor: {
      load: () => Number(ctx.db.getKv(CURSOR_KEY) ?? '0') || 0,
      save: (offset) => ctx.db.setKv(CURSOR_KEY, String(offset)),
    },
    onLine: makeDispatcher(registry, ctx.log),
    onError: (err) => console.error(`events tail: ${(err as Error).message}`),
  });
  tail.start();
  ctx.log(`events: watching ${ctx.cfg.events.outboxPath} (handlers: ${Object.keys(registry).join(', ')})`);
  return tail;
}

async function startupReconcile(ctx: AppContext, log: (m: string) => void): Promise<void> {
  const report = reconcile(ctx.db.allLinks(), await readWhitelist(ctx.cfg.whitelistJson));
  // Retry adds for anyone linked-but-not-whitelisted (e.g. server was down at link time).
  for (const l of report.linkedNotWhitelisted) {
    try {
      ctx.pipe.whitelistAdd(l.name);
      log(`reconcile: re-added ${l.name} to whitelist.`);
    } catch (err) {
      log(`reconcile: could not re-add ${l.name}: ${(err as Error).message}`);
    }
  }
  if (report.whitelistedNotLinked.length) {
    log(
      `reconcile: ${report.whitelistedNotLinked.length} whitelisted but unlinked — ` +
        `use /admin link to backfill: ${report.whitelistedNotLinked.map((e) => e.name).join(', ')}`,
    );
  }
}

async function shutdown(db: BotDb, client: Client): Promise<void> {
  try {
    await client.destroy();
  } finally {
    db.close();
    process.exit(0);
  }
}

main().catch((err) => {
  console.error('Fatal:', err);
  process.exit(1);
});
