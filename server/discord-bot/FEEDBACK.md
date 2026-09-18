# Feedback lifecycle operations (PR220 repair)

## Operator update interface

Run from the built bot directory, under the trusted bot/operator OS account:

```sh
node dist/feedback-update-cli.js /state/bot.sqlite /private/request.json
```

Request schema (unknown keys are rejected):

```json
{
  "updateId": "triage-42-20260911",
  "issueNumber": 42,
  "status": "being_investigated",
  "operator": "maintainer"
}
```

`updateId`: 1–80 ASCII letters/digits/underscore/hyphen, immutable per operation.
`issueNumber`: positive safe integer, must already exist in this environment's ledger.
`operator`: 1–64 ASCII letters/digits/underscore/hyphen, audit attribution; OS access
is the authorization boundary. It is not an authentication token.
Statuses: `recorded`, `needs_information`, `being_investigated`, `in_beta_testing`,
`available_on_live`, `not_planned`. No free-form reason/command/session/path fields.

The transaction stores operator evidence, updates status and queues a UUID-owned
notification together. Identical operation replay adds nothing; conflicting reuse
of an ID fails. Repeating the current status with another ID also adds no message.
The running consumer publishes status and flushes online queues every five seconds.
No dashboard HTTP route is added: its owner must invoke this validated interface
only after explicit operator approval, using fixed trusted paths and argv (no shell).
Issue text, issue closure, labels, dashboard stage and worker completion are not
deployment or execution authority. There is no GitHub label poller.

### Beta/live proof

For `in_beta_testing` or `available_on_live`, add the exact 40-character `revision`
and 64-character `artifactSha256` to the request, then supply trusted paths:

```sh
node dist/feedback-update-cli.js /state/bot.sqlite /private/request.json \
  /trusted/current-server-data/.newhaven-deploy.json /trusted/actual-mounted-artifact.jar
```

The current pipeline marker must be schema 1, `server_deploy`, clean GitHub source,
matching revision and channel (`beta` for beta testing, `prod` for live), with its
completed health verification. A sibling `.newhaven-handoff-failure.json` rejects
the update. The actual mounted artifact is hashed and must match the approved
digest. The operator is responsible for selecting the affected artifact and
attesting that the fix is included in that exact deployed revision. Do not pass a
build output or copied old marker as current runtime proof. A beta marker cannot
authorize live status. Evidence remains in private SQLite `kv` audit records.

This is deploy-time artifact proof, not an ongoing uptime monitor or automated
issue-to-commit inference. Repeating a deployment update revalidates the proof.

For component-managed deployments, the reader prefers the sibling
`.newhaven-components.json`. It requires completed, non-uncertain component
evidence and accepts either the evaluated release revision or the server
component's applied revision. The artifact must match a recorded managed custom
jar and the actual trusted artifact file. Stored evidence retains the server's
original applied SHA even after client-only, bot-only or reload releases; an
evaluated release SHA is not rewritten into the server component's provenance.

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
Offline updates stay in SQLite. Each poll sends at most five messages per player,
each at most 320 characters. Failed console writes leave pending rows and are
logged/retried. Names are validated before console writes, and renamed players
are resolved using current server UUID/name pairs rather than stored names.

FIFO acceptance is not a player receipt: a disconnect between snapshot and write
can miss chat, and a crash after write/before DB marking can repeat it. Durable
`/feedback status` remains the authoritative player view. No fake player traffic
is needed to test the queue. Projection publication is awaited and serialized;
background maintenance retries it independently of stalled GitHub intake.

Projection schema remains `{ "v": 1, "by_issue": { ... } }`. It contains private
UUIDs for ownership filtering and must not be served publicly. Player commands
show only owned issue/status entries (ops can see all), at most the latest ten in
the list; explicit issue lookup remains available. File reading/parsing runs off
the server tick, capped at 4 MiB, with a five-second cache refresh. The mod reads
`$GAMEDIR/feedback-status.json`, not an environment-variable override. Configure
the consumer's projection path to match that location. Never expose UUIDs,
worktree paths, sessions or the raw projection in player/dashboard public output.

## Beta runtime and configuration owner

Inspection found only `new-haven-beta` running (healthy); no bot container or
feedback user service. The base beta compose has no consumer. Production already
has the Discord bot; it uses the integrated maintenance/intake path.

`server/beta/compose.feedback.yml` provides an opt-in beta-only worker using the
same implementation, without Discord login/onboarding or a production service.
The parent/deployment operator owns enabling it after the corrected core artifact
is deployed through the approved pipeline:

1. Provision a repo-scoped **GitHub Issues read/write** credential as `GITHUB_TOKEN`
   through existing private configuration (no `.env` edits were made here).
2. Ensure beta `data` and a separate `feedback-state` directory are readable/writable
   by container UID 1000, and `/mcdata/console.in` is the existing itzg FIFO.
3. Start only the optional `feedback-beta` service with beta base + feedback compose
   and profile `feedback-beta`. Do not start the production Discord bot on beta.
4. Confirm real consumer health, mounted corrected core jar, fresh online snapshot,
   and a genuine player submission/join before declaring runtime feedback ready.

Worker configuration is explicit: `FEEDBACK_ENVIRONMENT=beta`, `GITHUB_REPO=mzalea/new-haven`,
`SQLITE_PATH=/state/bot.sqlite`, `EVENTS_OUTBOX_PATH=/mcdata/events.jsonl`,
`CONSOLE_PIPE=/mcdata/console.in`, plus `GITHUB_TOKEN`. No Discord credentials needed.
The production bot defaults provenance to `prod`; `FEEDBACK_ENVIRONMENT` may explicitly
set it. Runtime activation, credential availability and player acceptance were not
verified by this code repair. No secrets were read and no services were started.
