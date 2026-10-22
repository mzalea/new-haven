# Disposable feedback journey

The opt-in fixture runs actual native Core commands and the standalone worker in
separate processes, using an isolated outbox, journal, SQLite database, projections
and POSIX FIFO. It never connects to beta or production or reads player data.
Normal standalone Gradle builds/GameTests do not require Node.

For a deterministic run, commit the reviewed source and use the qualified immutable
image configured for PR tests:

```sh
NH_PR_TEST_IMAGE=sha256:YOUR_QUALIFIED_IMAGE mise exec -- python scripts/feedback-canary/run.py \
  --mode local-http --output "$PWD/.dev/feedback-canary"
```

Local mode keeps container networking disabled; loopback HTTP stands in for the
GitHub server. The actual GitHub client, standalone entrypoint, worker restarts,
SQLite reconciliation and native commands still execute. This proves integration,
not GitHub authorization or authenticated player login. The native fixture uses
synthetic FakePlayers and temporary snapshot membership without a network login.

After exact review, passing CI and a successful shipping main run, the dedicated
**Synthetic feedback transport canary** workflow can run on that exact main source.
It requires that run ID and `synthetic-feedback-canary` confirmation. Its ephemeral
workflow token has `issues:write`; no permanent beta token is needed. Only the
harness and standalone worker inherit it; npm/build/Core subprocesses do not.

The actual-mode driver verifies the authenticated source/run, immutable release
and beta proof, matching build inputs, and the complete tracked app, Core/GoodDog source/wrapper/config, canary/control
execution-input inventory plus every Core class resource against the
archived jar. ModDev still supplies the development runtime and engine transforms;
the report states that distinction. The candidate jar/archive remain immutable.
A changed main source requires a new successful candidate, not silent substitution.

Eight constant `FBC-01` through `FBC-08` rows cover native submission, standalone
transport, offline/reconnect FIFO delivery, ownership/history/paging/read marks,
native reply, worker reconciliation, second Core JVM persistence, and cleanup.
Disabled submissions must still permit history. A synthetic lost successful
comment response tests restart deduplication without repeating the comment POST.

Actual mode creates one explicitly marked synthetic issue and one marked reply.
Before forwarding, the worker preload durably reserves one issue attempt and one
comment attempt across restarts. It checks exact synthetic title/body against the
owned native outbox event, and comments require the harness-persisted GET-verified
issue identity and exact owned native reply. Additional attempts, forged content,
unrelated targets and every other mutating method are blocked before fetch.
Live-mode GETs are limited to that verified issue or its comments; collection
scans and unrelated reports are rejected. Ambiguous issue creation stays failed
closed for explicit inspection. Nonworker subprocesses (including git, mkfifo and
native/build tools) strip tokens.
It GET-verifies exact number/title/body/event marker before closing only that
issue, then verifies it is closed. It never deletes or searches broadly for
cleanup. A creation attempt with unknown external identity fails cleanup closed;
retain the safe canary ID/event marker for operator inspection. Failed/interrupted
runs are incomplete, with bounded sanitized diagnostics. No row represents human
acceptance or replaces the exact client join or final production authorization.

The workflow retains only result/runner JSON, not credentials, databases, or raw
fixture logs. Local failure logs are bounded and token-sanitized. Real GitHub mode
requires explicit reviewed workflow execution; local mode performs no external
issue/comment mutations.
