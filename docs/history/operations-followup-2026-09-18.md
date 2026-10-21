# Read-only operations follow-up — September 18, 2026

These checks add evidence to the [investigation register](../delivery-investigation-plan.md).
No production files, credentials, services, or player state were changed.

## Backup coverage: partial service recovery, not a standalone restore

At **15:02 UTC**, inspected headers of
`new-haven-prod-deploy-20260917-222638.tar` (25,563,863,040 bytes). This was a
header-only scan: no payload extraction, database queries, or world boot.

| Observation | Result |
|---|---|
| Headers inspected | 15,648 |
| Top-level entries | `world` (15,199), `mods` (113), `config` (334), `discord-bot-state` (2); counts include directories |
| Unsafe absolute/parent-traversal member paths | None observed |
| Symlink/hardlink members | None observed |
| Member payload beyond physical archive size | None detected |
| `world/level.dat` | Present, 39,840 bytes |
| `discord-bot-state/bot.sqlite` | Present, 53,248 bytes |

**Eleven jar members have zero bytes:** `newhaven-backpack.jar`, `backpacked.jar`,
`tempo.jar`, `framework.jar`, `newhaven-trees.jar`, `newhaven-villagers.jar`,
`newhaven-inventory.jar`, `enhancedmobcap.jar`, `newhaven-core.jar`, `vinery.jar`,
and `gooddog.jar`. These are the underlying host placeholders for jars supplied
through container bind mounts. The archive of host `server/data/mods` does not
capture the mounted jars' actual bytes.

The following live data-root files exist but are outside the archive's selected
roots: `whitelist.json`, `ops.json`, `banned-players.json`, `banned-ips.json`,
`server.properties`, `events.jsonl`, and `.newhaven-deploy.json`. Compose and its
source-side mounts are also separate recovery inputs. Credentials intentionally
remain under the existing private configuration process, not in this inspection.

Consequences for a future restore drill:

1. Provision the runtime definition and actual jars appropriate to the snapshot;
   do not treat placeholder files as usable mod artifacts or substitute latest.
2. Account for identity/access state and server properties outside the world.
3. Restore the bot ledger/cursor with a deliberate outbox plan. The tarball does
   not contain `events.jsonl`; do not reset the cursor or invent missing reports.
4. Re-provision private configuration through the operator and keep a test bot
   isolated from the production Discord guild.
5. Boot and inspect an isolated target before making any recovery claim.

This finding does not mean the world archive is unreadable. It means the archive
alone is insufficient to reconstruct the complete service. Payload consistency
and actual restorability remain unproven.

## Scheduling and off-site coverage

The VPS system timer list contained no New Haven backup timer. No files named for
New Haven, restic, or backups appeared in `/etc/cron.d`, `cron.daily`, `cron.hourly`,
or `cron.weekly`. Cron command bodies, user crontabs/timers, provider snapshots,
and off-site repositories were not inspected. Absence from these observations is
not proof that no other backup mechanism exists.

## Runtime and feedback configuration

Production still identified `e0b9ac10b90c1dc9750febf9ac5ff1f4d63e1108`, with no
quarantine. Minecraft was healthy and the bot running, both with zero recorded
restarts since the September 17 deployment. The feedback status and online
projection files were respectively about 3 and 5 seconds old at inspection.

The current bot container's startup logs contained `Bot ready.` and the explicit
**feedback intake blocked** message emitted when no nonempty `GITHUB_TOKEN` is
configured. No `Fatal:` or isolated startup-step failure message was found in
that inspected period. No credentials, player-message bodies, or database rows
were exposed by the check.

This establishes a concrete configuration blocker: **fresh status files and a
running bot do not mean GitHub feedback intake is enabled.** The code is deployed,
but issue creation needs operator-provisioned configuration before acceptance
testing can succeed.

The operator must provision a fine-grained token scoped to `mzalea/new-haven`
with Issues read/write in the bot's existing private configuration, then recreate
only the bot service. See [current intake evidence guidance](../delivery-operations.md#feedback-intake-evidence).
After that, a genuine player submission and status/update check can establish the
end-to-end result. That check has not yet happened.
