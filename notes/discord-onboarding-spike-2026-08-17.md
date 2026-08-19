# Spec — Discord word-of-mouth onboarding

Date: 2026-08-17. Status: **BUILT + BETA-VERIFIED, PR OPEN** (2026-08-18) at
`server/discord-bot/` — P0–P2 implemented, 42 unit tests, tsc-strict clean.
Verified live against beta 2026-08-18 (real app New Haven#7787): full
button→modal→Mojang→pipe→`whitelist add`→confirm-poll→Settler grant→welcome, plus
`/invite`, and — critically — the **containerized sidecar's cross-container FIFO
write** to the mc container (the exact prod mechanism). Guild lockdowns applied:
`@everyone` stripped of Create Invite + Change Nickname, so invites/nicknames are
bot-controlled. Prod sidecar + `CONSOLE_IN_NAMED_PIPE=/data/.console.in` merged
into `server/compose.yml` (compose validated). Everything prod-ready EXCEPT the
captain-gated steps: place `.env` on the VPS, **one mc recreate** to activate the
pipe, `compose up -d discord-bot`, backfill pre-bot players, then flip enforcement.
See `server/discord-bot/README.md`.

## Goal

Grow the server by referral, no public listing. A person joins the Discord, links
their Minecraft account (which whitelists them and hands over install steps), and
trusted members can mint a few invites of their own. The loop repeats. Every hop
is capped and attributable.

## Architecture

A small Discord bot running as a **sidecar container** in the VPS
`/opt/new-haven` compose, sharing the itzg console-in pipe.

```
Discord ──interactions──▶  bot (VPS sidecar)  ──write──▶  console-in pipe  ──▶  MC server
   ▲                          │
   └──── roles / invites ──────┘   SQLite (link + invite tables)   ──outbound──▶ Mojang API
```

- **Stack:** discord.js + TypeScript (repo TS-strict rule), `better-sqlite3`.
- **The bot's two server capabilities:** (1) **write** to itzg's console-in pipe
  to run `whitelist add/remove`; (2) **read** `/data/whitelist.json` via a bind
  mount, to confirm writes landed and to reconcile. No RCON, no open port, no
  shared secret, no docker socket. Zero inbound network — Discord and Mojang are
  both outbound.
  - ⚠️ **Pipe location:** `CREATE_CONSOLE_IN_PIPE=true` alone puts the FIFO at
    `/tmp/minecraft-console-in` **inside** the mc container — unreachable by a
    sidecar. The mc service MUST also set `CONSOLE_IN_NAMED_PIPE=/data/.console.in`
    so the FIFO lands on the shared `/data` bind mount. FIFO-over-bind-mount works
    cross-container (same host inode: mc reads, bot writes).
  - **The bot never runs `whitelist on/off`** — only `whitelist add/remove`. It
    cannot toggle enforcement, so it can't lock anyone out on its own.
- **Secrets:** bot token + any config in a git-ignored env file the human applies.
- **Discord app config:** enable the `GUILD_MEMBERS` and `GUILD_INVITES` intents
  (member joins + invite-use tracking). Message content is **not** needed.

## Access gate = the whitelist

The server's own whitelist is the hard gate — it's already enabled, so there is
**zero server-side code to build**:

- **Link → `whitelist add <name>`.** Unlinked people can't connect.
- **Unlink → `whitelist remove <name>`.**
- **Leaving the Discord unlinks automatically.** On `guild_member_remove` the bot
  writes `whitelist remove <name>`, deletes the `link` row, and logs it to the
  admin channel. Membership *is* access — quit the community, lose the whitelist.
  (Requires the `GUILD_MEMBERS` intent, already enabled.)

This is also the cleanest experience for a brand-new player, because linking is
step one inside Discord — they're whitelisted *before* they ever open the game, so
connecting always succeeds with no dead-ends:

> join Discord → click **Link** → type name → bot: "you're in, here's how to
> install + connect" → they connect and it just works.

(An open server with an in-game "locked-down limbo" for unlinked players was
rejected: it needs a custom datapack/mod to jail + mute + silence join messages,
puts a stranger on the box, and drops confused newcomers into a box with no
explanation.)

## Roles & channels

Ladder: **Drifter → Settler → Local → Pioneer**. Only two rungs are bot-driven
(`ROLE_MEMBER` = Settler, `ROLE_INVITER` = Local); Drifter/Pioneer are cosmetic.

| Role        | How you get it            | Grants                                    |
|-------------|---------------------------|-------------------------------------------|
| `Drifter`   | fresh join (cosmetic)     | sees only `#start` (+ rules). Invisible.  |
| `Settler`   | auto, on successful link  | community channels + visibility           |
| `Local`     | **hand-granted** by you   | the ability to mint invites               |
| `Pioneer`   | hand-granted (cosmetic)   | prestige for OGs; bot ignores it          |

Unlinked members are walled off with Discord-native role-gated channels: no
community access, not shown in member lists, and **no "X joined" announcement
fires**. Granting `Settler` on link is what reveals them — and *that* is when the
welcome announcement posts (naming their linked MC name). Join = silent; link =
revealed + announced. A member who never links never appears to anyone.

## Interactions

Onboarding is a **guided prompt**, not a slash command to discover.

- **Link (button + modal).** On join, the bot posts a prompt in `#start` — an
  embed with a **"Link my Minecraft account"** button. Clicking opens a modal with
  one field (Minecraft name). On submit the bot:
  1. resolves name → UUID via Mojang (rejects "no such player" back in the modal),
  2. stores/updates the durable `link(discord_id ↔ uuid, name)`,
  3. writes `whitelist add <name>` to the pipe,
  4. grants the `Settler` role (reveals + announces),
  5. DMs the install steps.
- **Fixing a typo / changing account:** click the same Link button again.
  Re-submitting writes `whitelist remove <old>` then `whitelist add <new>` and
  updates the stored link. One button does first-link and re-link — idempotent.
- **`/status`** — shows the member their current linked name (and later: role,
  invites remaining).
- **`/invite`** (see referral loop) — gated to `Local`.
- **`/admin link <member> <name>`** — admin-only (Discord Manage Server
  permission). Links *another* member: same pipeline as the button (Mojang
  resolve → store link → whitelist if not already → grant `Settler`), but run by
  you on their behalf. Covers two needs:
  - **backfilling the ~6 players whitelisted before the bot existed** — one
    command each, and the DB catches up to reality;
  - any future hand-managed case (the DB stays authoritative instead of drifting
    when you whitelist someone manually).
- **`/admin unlink <member>`** — admin-only inverse: removes the link, writes
  `whitelist remove`, revokes `Settler`.

### Write confirmation (pipe is fire-and-forget)

After writing `whitelist add/remove` to the pipe, the bot **polls
`/data/whitelist.json` (read-only mount) until the UUID appears/disappears**
(timeout ~10 s). The reply reflects truth, not hope:

- confirmed → "✅ you're whitelisted" + install steps;
- timeout (server down/restarting) → "⏳ linked — server's restarting, whitelist
  lands when it's back"; the bot retries the pipe write until confirmed.

### Reconciliation

On startup (and via `/admin audit`), the bot diffs `whitelist.json` against its
`link` table and reports to the admin channel: whitelisted-but-unlinked entries
(candidates for `/admin link`) and linked-but-not-whitelisted ones (retry the
add). The DB and the server's file can't silently drift.

The **link is the durable identity** future features hang off (playtime roles,
in-game perks, referral tree, chat bridge). Bound on **UUID** so a Minecraft
name-change never breaks it.

## Install steps (the DM / `#start` content)

Sourced from a repo file so the bot and docs can't drift:

- Install Prism Launcher.
- Add instance → import from URL → `https://pack.mzalea.com/pack.toml` (note the
  space-in-folder bootstrap gotcha).
- Set account, launch, connect to `mc.mzalea.com:25565`.

## Referral loop

- Every linked `Settler` can `/invite`, capped at `SETTLER_INVITE_CAP` (default 2).
  You **hand-grant** the `Local` role to members you trust for **uncapped** minting,
  and can bump an individual Settler with `/admin grant-invites`.
- **`/invite`** mints a **single-use, non-expiring** Discord invite
  (`max_uses=1, max_age=0`) and DMs it. The bot counts `invite` rows per inviter
  and refuses past the member's effective cap (Locals have none).
- On `guild_member_add`, the bot diffs the guild's invite-use counts (standard
  Discord technique) to learn which code was used and records `invite.used_by` —
  yielding a full referral tree (who brought whom), correctable via
  `/admin set-inviter`. The welcome announcement names the inviter when known.
  **Attribution only, no reward to the inviter.** We track who referred whom;
  we don't pay for it.
- New member lands in `#start` → the link prompt. Loop closes.

## Security & anti-abuse

- **Ownership is verified free by online-mode.** `ONLINE_MODE: true`, so only the
  real owner of a Mojang account can log in as it — whitelisting a wrong/foreign
  name is harmless, the imposter still can't join. No codes or in-game step in v1.
- **One link per Discord account** — re-linking *updates* the single link, never
  adds a second → nobody whitelists armies of alts.
- **Rate-limit** re-links per user (e.g. 5/hour).
- Entry is invite-gated; invites are single-use + capped (Settlers 2, Locals uncapped).
- Bot is outbound-only: no inbound port, no RCON, no shared secret, no docker
  socket. Its sole server power is the whitelist add/remove it writes to the pipe.

*Deferred hardening:* if the Discord↔account binding itself ever needs to be
airtight (not just the whitelist), add a one-time code typed in-game and confirmed
from the server log. Not needed for v1.

## Data model (one SQLite file)

```
link(discord_id PK, uuid, name, linked_at)
invite(code PK, inviter_discord_id, created_at, used_by, used_at)
member_override(discord_id PK, bonus_invites)         -- per-member cap bumps
manual_attribution(discord_id PK, inviter_discord_id) -- override of who invited whom
```

## Config values (starting points, all tunable)

| Setting                 | Value                    |
|-------------------------|--------------------------|
| Invites per `Settler` | 2 (`SETTLER_INVITE_CAP`) |
| Invites per `Local`   | uncapped                 |
| Re-link rate limit      | 5 / hour                 |
| `Local` promotion     | manual, by you           |
| Baseline auto-role      | off (optional)           |

## Build order

- **P0 — spine + gate.** Discord role-gated channels (fresh join sees only
  `#start`, no announce) · sidecar container + console-pipe write +
  whitelist.json confirm-poll · link button/modal → Mojang resolve →
  `whitelist add` → grant `Settler` → DM steps · re-link typo fix · `/status` ·
  `/admin link|unlink` + backfill of the pre-bot whitelisted players ·
  **leave-Discord auto-unlink (`guild_member_remove` → whitelist remove)** ·
  startup reconcile audit.
- **P1 — onboarding polish.** `/howto` / install steps sourced from a repo file ·
  welcome announcement on link.
- **P2 — referral loop.** `/invite` single-use + Settler cap (Local uncapped) +
  join attribution + welcome shout-out + `/admin grant-invites|set-inviter`.
- **Later (optional).** Playtime-based auto-promote (read `world/stats/<uuid>.json`,
  still no RCON) · referral-tree view · leaderboard.

## Decided

- Host: compose sidecar in `/opt/new-haven` (shares the console-in pipe).
- Interaction: guided welcome prompt on join (button → modal) for members; slash
  commands are `/status`, `/invite` (Settler capped / Local uncapped),
  `/admin link|unlink|audit|grant-invites|set-inviter` (you).
- Gate: server whitelist (link = add, unlink = remove).
- **Leaving the Discord auto-unlinks (whitelist remove).** Membership = access.
- **One Minecraft account per Discord user** (re-link updates, never adds a second).
- Verification: online-mode; no in-game code in v1 — linking's payoff is the gate +
  onboarding + attribution, none of which need a code, so nothing is left on the table.
- **Referral: attribution tree only, no inviter reward.**
- Roles: `Settler` (auto on link, capped invites), `Local` (hand-granted, uncapped invites).

## Still open (needs captain green-light before building)

- Adding the sidecar service to the captain-managed prod compose.
