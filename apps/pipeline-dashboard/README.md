# pipeline-dashboard

A loopback delivery-pipeline dashboard: an Amazon-Pipelines-style stage graph with
a live console, a live Minecraft server log, live player counts, and in-place
re-run of build/beta stages. It observes the New Haven delivery pipeline and offers
a small set of write actions (stop/start a stage, re-run a build/beta run). The
one path to production is a guarded **Promote** — it fast-forwards `release/prod`
to `main` (firing the prod deploy) only when prod is empty and `main` is a clean
fast-forward, behind a typed confirmation; prod stage re-runs stay disabled.

It is **spec-driven**: the pipeline is a declarative `Spec` (`src/spec.ts`), and
every external interaction goes through the `GitHubActionsProvider` collector
(`src/github.ts`) — wrappers over `gh`, `docker`, `ssh`, and `mc-monitor`. The
`Provider` interface it implements is the injection seam the store/collector type
against (and tests fake), not a multi-backend abstraction.

## Run

```bash
npm ci
npm run build      # tsc: src -> dist, web-src/app.ts -> web/app.js
npm start          # node dist/main.js --port 8765
```

Open `http://127.0.0.1:8765`. It binds `127.0.0.1` only.

Flags: `--port` (8765), `--refresh-seconds` (3), `--repo-root` (defaults to the
repository root two levels up).

## Develop

```bash
npm run typecheck  # tsc --noEmit over src (incl. tests) + web
npm test           # node --test over src/**/*.test.ts (TS run via type-stripping)
```

No runtime dependencies — the server uses `node:http`, `fetch`, and
`child_process` (`gh`, `docker`, `ssh`, `mc-monitor`). `typescript` and
`@types/node` are the only devDependencies.

## Layout

```
src/
  config.ts       repo/host/paths + timeouts
  types.ts        shared types + the two external JSON contracts
  spec.ts         the pipeline Spec + derivations (controls, client view, gating)
  command.ts      runCommand / fetchUrl seams (injected for tests)
  github.ts       GitHubActionsProvider (gh/docker/ssh/mc-monitor) + Provider seam
  evaluate.ts     pure evaluators (server/client/stage/runner status, freshness)
  collect.ts      snapshot assembly
  blocks.ts       pipeline-block state (written here, read by the workflow gate)
  store.ts        SnapshotStore: background poll + SSE fan-out
  server.ts       HTTP/SSE routes (config/status/stream/logs/serverlog/blocks/trigger)
  main.ts         entry point + freshness watchdog
web/              static page (index.html, styles.css) + built app.js
web-src/app.ts    frontend source (typed; event-delegated, no inline handlers)
```

## Contracts held from the Python version it replaced

- The pipeline-block state file shape (`{ schema_version, blocks }`) — the Python
  workflow gate `scripts/check-pipeline-block.py` still reads it.
- The deploy/publish marker files are read-only inputs, parsed as-is.
- Freshness thresholds, overall-status severity ordering, and the loopback-only /
  watchdog / SSE behaviour.
