# Feedback lifecycle operations

## Player inbox v2 and lifecycle updates

The current feature contract is [Feedback workflow](../../docs/feedback-workflow.md).
Existing intake,
ambiguous-POST reconciliation, cursor preservation and ownership constraints remain.

The trusted operator CLI accepts:

```json
{
  "updateId": "investigation-42-1",
  "issueNumber": 42,
  "status": "being_investigated",
  "operator": "maintainer",
  "summary": "We reproduced the conflicting recipe on the crafting table.",
  "nextAction": "Prepare a focused recipe change and regression check."
}
```

`summary` and `nextAction` are single-line player-facing text, each at most 1,000
characters. They must exclude private infrastructure details. Optional
`relatedIssue` is a positive issue number for a relationship, not a duplicate
closure instruction. Original feedback remains unchanged. Every unique update
appends dated history; conflicting update IDs are rejected. Negative disposition
recommendations and human deferral/closure require a summary explaining why.
The default programmatic update authority is worker-limited; only the trusted
operator CLI explicitly supplies operator authority. No player event invokes it.
There is no new GitHub state mutation, label poller or unattended agent here.

For beta/live status, supply the final two arguments; omit them for investigation/review updates:

```sh
node dist/feedback-update-cli.js DB REQUEST.json CURRENT_RUNTIME_RECEIPT TARGET_ROOT
```

`CURRENT_RUNTIME_RECEIPT` is the target's `.newhaven-runtime.json`, not the legacy
`.newhaven-deploy.json`. `artifactSha256` now names the **release archive** digest
in the receipt's embedded compatibility proof, rather than a single Core jar.
`revision` and the release digest explicitly associate this issue with that release;
the maintainer must establish inclusion from the reviewed PR/source. The adapter
requires the correct beta/prod container identity, source/run/client proof,
observed managed bytes without missing/extra/symlinked files, healthy matching
Docker image, and no quarantine/reload-block flag. Paths are trusted CLI arguments,
never player/request-controlled. This is a read-only, point-in-time verification;
it does not deploy, acquire production authority or act as an uptime monitor.
If the pipeline worker changes that contract, update this consumer and its fixture
tests together. Do not synthesize a receipt or downgrade to a legacy marker.

## Intake and recovery

One consumer per outbox/SQLite pair. Keep the existing `events_outbox_offset`,
`feedback_issue`, delivery rows and identity links. Additive KV state records
creation intent, source event timestamp/environment, notification dedupe and audit.
No migrations reset cursors or mappings. Use separate beta and prod SQLite/data.

Admission is charged only for a new event; accepted retries bypass the in-memory
per-player window (five/hour by default). Rate-rejected events are durably marked
and produce no repeat player spam. Restart resets the short admission window.
GitHub issue bodies end with a SHA-256 event/environment marker and do not publish
player UUIDs. A mapped replay repairs projection/ack without another issue POST.

Before POST the durable state is `posting`. After a network/5xx/ambiguous success
or crash, the consumer lists existing repository issues including closed issues,
at most once/minute (100 pages maximum, 15-second request timeout). A matching
marker recovers the issue mapping. An absent marker does **not** authorize a second
POST: the line stays pending, blocking later intake, with explicit retry errors.
The operator must investigate unresolved ambiguous creation (including edited or
deleted markers); do not reset the cursor/state or blindly create another issue.
Explicit HTTP rejections such as 429/401 retain admission and can retry POST after
configuration/rate limits recover. This is not exactly-once delivery.

## Player delivery and privacy

The mod writes `feedback-online.json` every 100 ticks with timestamp and current
UUID/name pairs; the consumer requires a snapshot no older than 15 seconds.
Historical `player_join` lines are consumed but cannot establish online identity.
Offline updates stay in SQLite. Pending notices coalesce into one message per player,
at most once per thirty seconds, each at most 320 characters. Failed console writes leave pending rows and are
logged/retried. Names are validated before console writes, and renamed players
are resolved using current server UUID/name pairs rather than stored names.

FIFO acceptance is not a player receipt: a disconnect between snapshot and write
can miss chat, and a crash after write/before DB marking can repeat it. Durable
`/feedback status` remains the authoritative player view. No fake player traffic
is needed to test the queue. Projection publication is awaited and serialized;
background maintenance retries it independently of stalled GitHub intake.

The legacy projection remains `{ "v": 1, "by_issue": { ... } }`; the private
`feedback-status-v2.json` projection carries report text, pending operations and
append-only history for the new Core inbox. It contains private
UUIDs for ownership filtering and must not be served publicly. Player commands
show only owned issue/status entries (ops can see all), five reports per
page; explicit owned issue/receipt lookup and history remain available. File reading/parsing runs off
the server tick, capped at 4 MiB, with a five-second cache refresh. The mod reads
`$GAMEDIR/feedback-status.json`, not an environment-variable override. Configure
the consumer's projection path to match that location. Never expose UUIDs,
worktree paths, sessions or the raw projection in player/dashboard public output.

## Beta runtime and configuration owner (historical activation notes)

The original PR220 inspection found only `new-haven-beta` running (healthy), with no bot container or
feedback user service; this is historical, not a current runtime observation. The base beta compose has no consumer. Production already
has the Discord bot; it uses the integrated maintenance/intake path.

`server/beta/compose.feedback.yml` provides an opt-in beta-only worker using the
same implementation, without Discord login/onboarding or a production service.
The parent/deployment operator owns enabling it after the corrected core artifact
is deployed through the approved pipeline:

1. Provision a repo-scoped **GitHub Issues read/write** credential as `GITHUB_TOKEN`
   through existing private configuration (no `.env` edits were made here).
2. Ensure beta `data` and a separate `feedback-state` directory are readable/writable
   by the configured server UID/GID (`NH_SERVER_UID` / `NH_SERVER_GID`, defaults 1000).
   The beta base sets `CONSOLE_IN_NAMED_PIPE=/data/.console.in`; the consumer
   accesses the same FIFO at `/mcdata/.console.in`. The optional consumer runs
   with that same UID/GID; do not chown the server tree or reuse production state.
3. Start only the optional `feedback-beta` service with beta base + feedback compose
   and profile `feedback-beta`. Do not start the production Discord bot on beta.
4. Confirm real consumer health, mounted corrected core jar, fresh online snapshot,
   and a genuine player submission/join before declaring runtime feedback ready.

Worker configuration is explicit: `FEEDBACK_ENVIRONMENT=beta`, `GITHUB_REPO=mzalea/new-haven`,
`SQLITE_PATH=/state/bot.sqlite`, `EVENTS_OUTBOX_PATH=/mcdata/events.jsonl`,
`CONSOLE_PIPE=/mcdata/.console.in`, plus `GITHUB_TOKEN`. No Discord credentials needed.
The production bot defaults provenance to `prod`; `FEEDBACK_ENVIRONMENT` may explicitly
set it. Runtime activation, credential availability and player acceptance were not
verified by this code repair. No secrets were read and no services were started.

## Exact beta readiness sequence

The base FIFO setting takes effect on the next **normal exact-artifact beta
handoff/container recreate**, coordinated by the release owner. Starting only
`feedback-beta` cannot change an already-running Minecraft container's FIFO.
Do not create an unconsumed FIFO or symlink to the other container's private
`/tmp`: a file existing does not prove that the server reads it.

Keep the Issues read/write credential in operator-owned beta-only
`server/beta/.env.feedback` (mode 0600), separate from production and from the
server's existing `.env`. Never paste it into shell arguments, logs, PRs or chat.
Only the standalone worker receives it; no Discord credential is required.
The private `feedback-state/` directory must belong to the same configured UID/GID
and be mode 0700. Preserve any existing database/cursor; never reset it to retry.

Once the release owner has delivered the reviewed candidate and verified a
healthy beta with the shared FIFO, run as that beta owner from `server/beta`:

```sh
docker compose --env-file .env --env-file .env.feedback \
  -f compose.yml -f compose.feedback.yml --profile feedback-beta \
  up -d --build --no-deps feedback-beta
```

This targets only the worker. Do not run an unrestricted `up` or recreate
Minecraft outside the release handoff. Avoid printing rendered Compose config:
it contains the resolved token. Verify the worker stays running, uses its own
SQLite, writes fresh v1/v2 projections, and can open the real FIFO without writing
a command. Starting it may consume real pending beta events, so inspect pending
counts privately first; do not manufacture player lines for a smoke test.

To stop the worker without deleting receipts/state or affecting Minecraft:

```sh
docker compose --env-file .env --env-file .env.feedback \
  -f compose.yml -f compose.feedback.yml --profile feedback-beta \
  stop feedback-beta
```

The real-player checklist in [Feedback workflow](../../docs/feedback-workflow.md)
remains mandatory. Human acceptance additionally covers **every** case emitted
by the full production-pending candidate classifier; feedback alone is insufficient.
No acceptance pass follows merely from consumer startup or automated tests.
