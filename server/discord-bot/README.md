# New Haven — Discord onboarding bot

Word-of-mouth onboarding for the New Haven server. A person joins the Discord,
links their Minecraft account (which whitelists them and hands over install
steps), and every linked member can mint a couple of single-use invites of their
own (trusted `Local`s mint without limit).

Design spec: `notes/discord-onboarding-spike-2026-08-17.md`.

## What it does

- **Gate = the server whitelist.** Linking runs `whitelist add`; unlinking runs
  `whitelist remove`. Written to itzg's console-in FIFO — **no RCON, no open
  port, no docker socket.** Mojang and Discord are outbound-only.
- **Guided link**, not a slash command: a button in `#start` opens a modal for
  the Minecraft name. On submit the bot resolves it via Mojang, whitelists it,
  grants `Settler` (which reveals channels + posts the welcome announcement to
  the welcome channel, naming who invited them when known), and DMs the install
  steps. Re-click the button to switch accounts (removes old, adds new).
- **One Minecraft account per Discord user.** Re-linking updates the single link.
- **Nickname sync** (`SYNC_NICKNAME`, default on): sets the member's Discord
  nickname to their Minecraft name on link, clears it on unlink. Best-effort —
  needs **Manage Nicknames**, and Discord won't let the bot rename the server
  owner or anyone whose top role is above the bot's.
- **Leaving the Discord auto-unlinks** (removes from the whitelist).
- **Referral loop:** any linked `Settler` may `/invite` — single-use, non-expiring,
  capped (`SETTLER_INVITE_CAP`, default 2). Hand-grant `Local` for uncapped
  minting. Bump an individual with `/admin grant-invites`. Join attribution is
  tracked (who brought whom, correctable via `/admin set-inviter`); **no reward**
  to the inviter beyond the welcome shout-out.
- **Reconciliation:** on boot and via `/admin audit`, the bot diffs its database
  against `whitelist.json` and reports/repairs drift.
- **In-game event channel** — the pack's lightweight "command layer". newhaven-core
  writes one JSON line per in-game command to `events.jsonl` under the shared `./data`
  mount (`{id, ts, type, uuid, name, payload}`); the bot tails that file and dispatches
  each line by its `type` to a handler. This is where server behavior that needs network
  or secrets (which a datapack can't do, and which shouldn't sit on the game box) lives —
  add a new behavior by writing a sidecar handler, no Minecraft restart. Two handlers ship:
  - `/feedback <message>` → **GitHub issue** (optional; on when `GITHUB_TOKEN` is set),
    attributed to the player, rate-limited, acked in-game with the issue number.
  - `/ping [note]` → calls a **basic public API** (GitHub's unauthenticated "zen") and
    acks the result in-game — the worked example of the "call an API from a slash command"
    path (on by default; `PING_ENABLED=off` to drop it).

  Outbound-only; a persisted byte-offset read cursor means a restart never re-files or
  drops an event, and a transient outage is retried rather than lost. Unknown event types
  are logged and skipped, so an older bot never wedges on a newer command.

## Commands

| Command | Who | Effect |
|---|---|---|
| Link button (in `#start`) | anyone | link / re-link a Minecraft account |
| `/status` | anyone | your linked name + invites remaining |
| `/invite` | `Settler` (capped), `Local` (uncapped) | mint a single-use invite |
| `/admin link <member> <name>` | Manage Server | link someone (backfills pre-bot players) |
| `/admin unlink <member>` | Manage Server | unlink + remove from whitelist |
| `/admin grant-invites <member> [amount]` | Manage Server | give a member bonus invites above the Settler cap |
| `/admin set-inviter <member> <inviter>` | Manage Server | set or correct who invited a member |
| `/admin audit` | Manage Server | reconcile report |

## Setup (human steps)

### 1. Create the Discord application
1. https://discord.com/developers/applications → **New Application**.
2. **Bot** tab → copy the **token** (this is `DISCORD_TOKEN`).
3. **General Information** → copy the **Application ID** (`DISCORD_CLIENT_ID`).
4. **Bot** tab → **Privileged Gateway Intents** → enable **Server Members
   Intent**. (Message Content is *not* needed.)
5. **OAuth2 → URL Generator**: scopes `bot` + `applications.commands`; bot
   permissions — **all** of these (missing any one breaks a feature):
   **Manage Roles** (grant Settler), **Manage Server** (read invites for referral
   attribution), **Manage Nicknames** (nickname sync), **Create Invite**,
   **View Channels**, **Send Messages**, **Embed Links** (the link prompt is an
   embed), **Read Message History**. This is permissions integer **402738209** —
   the direct invite URL is:
   `https://discord.com/oauth2/authorize?client_id=<APP_ID>&permissions=402738209&scope=bot%20applications.commands`
   Open it and add the bot to the guild.
6. Put the bot's role **above** `Settler` and `Local` in the role list so it
   can assign them.

### 2. Set up the guild
Role ladder: **Drifter → Settler → Local → Pioneer**. Only two are bot-driven:
`Settler` (`ROLE_MEMBER`, auto on link — can mint up to `SETTLER_INVITE_CAP`
invites) and `Local` (`ROLE_INVITER`, hand-granted — uncapped `/invite`).
`Drifter` (newcomer) and `Pioneer` (OG) are cosmetic — the bot never touches them.

- Channels: `#start` (visible to everyone), a member-only community area, and a
  private admin-log channel.
- Roles: create all four; the bot only needs the `Settler` and `Local` IDs.
  Configure channel permissions so that **without `Settler`, a member sees only
  `#start`** (and isn't shown in the member list / gets no join announcement).
  Granting `Settler` is what reveals them.
- Turn on Developer Mode (User Settings → Advanced) and right-click to **Copy
  ID** for each channel and role.

**Lock down invites and nicknames** so the referral model is enforced (Server
Settings → Roles → `@everyone` → Permissions):
- Remove **Create Invite** — otherwise anyone can make a Discord invite and
  bypass the capped, attributed `/invite`.
- Remove **Change Nickname** — so nicknames stay pinned to the Minecraft name the
  bot sets on link (needs the bot's Manage Nicknames).
(The server owner and any Administrator role bypass both — Discord can't restrict
them. Revoke any pre-existing invites for a clean slate.)

### 3. Configure and deploy
The `discord-bot` sidecar and the `minecraft` service's console-pipe env
(`CREATE_CONSOLE_IN_PIPE` + `CONSOLE_IN_NAMED_PIPE=/data/.console.in`) are
**already in `server/compose.yml`**. To bring it up on the VPS:

1. Place `.env` at `/opt/new-haven/server/discord-bot/.env` with every value
   filled. **Never commit `.env`.** (Use a hidden-prompt write for the token.)
2. `mkdir -p /opt/new-haven/server/discord-bot/state && chown 1000:1000 $_`
   (holds the bot's SQLite DB; owned by uid 1000 so the container can write it).
3. **Recreate the `minecraft` service once** so `CONSOLE_IN_NAMED_PIPE` takes
   effect and the FIFO lands on `/data` — this is the only server restart the
   whole feature needs. (Verify the FIFO: `ls -l data/.console.in` → a `p` file.)
4. `docker compose up -d --build discord-bot`.
5. On first boot the bot registers its commands, posts the link prompt in
   `#start`, and logs a reconcile report to the admin channel. Backfill the
   pre-bot whitelisted players with `/admin link`. Enforcement (`whitelist on`)
   stays **off** until every active player is backfilled — the bot never toggles it.

### 4. (Optional) In-game event channel
newhaven-core writes `events.jsonl` on the shared `./data` mount; the bot tails it
and dispatches by `type`. `/ping` works with no configuration. `/feedback` needs a
token:

1. Create a **fine-grained** Personal Access Token (GitHub → Settings → Developer
   settings → Fine-grained tokens) scoped to **only the `mzalea/new-haven` repo**,
   with **Issues: Read and write** (least privilege — nothing else).
2. Put it in `.env` as `GITHUB_TOKEN` (see `.env.example` for the block). Leave it
   empty to keep the `/feedback` handler off — the bot runs onboarding and `/ping`
   regardless.
3. `docker compose up -d --build discord-bot`. No Minecraft restart is needed;
   newhaven-core writes `events.jsonl` on the shared `./data` mount, which the bot
   already sees at `/mcdata`.

## Develop / test locally

```sh
npm install
npm test          # unit tests (vitest)
npm run typecheck # tsc --noEmit
npm run dev       # runs against a real .env (needs a Discord app + guild)
```

The high/critical `npm audit` findings are in the **dev-only** test toolchain
(vitest/vite/esbuild dev servers) and are pruned from the production image
(`npm ci --omit=dev`); they never ship.

## Layout

```
src/
  config.ts          env parsing (fails fast on missing vars)
  mojang.ts          name → UUID resolution (outbound HTTPS)
  console-pipe.ts    the only server power: write to the console FIFO
  whitelist.ts       read-only whitelist.json parse + confirm-poll
  db.ts              SQLite: link, invite, member_override, manual_attribution
  link-service.ts    link/relink/unlink pipeline (Discord-agnostic, tested)
  referral.ts        invite-diff attribution (pure)
  rate-limit.ts      sliding-window re-link + feedback limiter
  reconcile.ts       link-table vs whitelist.json diff (pure)
  github.ts          GitHub Issues client (outbound HTTPS; retryable-error flag)
  outbox-tail.ts     follow events.jsonl (cursor-persisted, retry-safe)
  dispatch.ts        parse the event envelope + route by type to a handler
  feedback.ts        "feedback" event → GitHub issue + in-game ack (pure + tested)
  ping.ts            "ping" event → basic API call + in-game ack (the worked example)
  messages.ts        player-facing copy + install steps
  discord/           discord.js layer: ui, commands, interactions, roles,
                     referral-service, context
  index.ts           entrypoint + event wiring
```
