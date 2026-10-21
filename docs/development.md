# Local development

The working checkout is `/home/michael/Work/new-haven`. Work on task branches and
use GitHub issues and PRs. Shared beta is a different checkout at
`/srv/new-haven/beta`; client publication uses `/srv/new-haven/pack`. Automated
work must never deploy from or reset the working checkout.

## Tooling and checks

Install mise, then run `mise trust` after reviewing mise.toml, `mise install`,
and `mise run setup`. Setup also creates `.dev/venv` with pinned Python test
dependencies. The root config pins Temurin Java 21, Node 22, and Python
3.12 to exact versions. Setup uses both npm lockfiles. Native better-sqlite3
compilation needs Python, make, and a C++ compiler (Arch packages `base-devel`).
Docker Engine with the Compose plugin and access to its socket are needed for
servers. Re-login after adding a user to the Docker group.

- `mise run doctor`: tools, compiler, Docker access, paths, and LAN port checks;
  starts no services. Occupied ports are expected while the dev server is running.
- `mise run check`: manifest, datapacks, Trees structure, Compose mirror,
  generated modlists, Python unit tests, dashboard and Discord bot typecheck,
  tests, and builds.
- `mise run mod:check newhaven-core`: standalone Gradle build and manifest-required
  GameTests; builds Good Dog first. Other manifest names work the same way.
  Trees remains the tracked prebuilt jar and receives structural verification.

Gradle wrappers remain independently usable from each mod directory. Hot reload
is optional; see [Local hot reload](hot-reload.md), and use explicit targets rather than shared
beta or prod defaults. Use `mise run dev:reload` for data on the isolated LAN server; rebuild and restart for mods or worldgen.

For independent edits use `git fetch origin main` then
`git worktree add ../new-haven-TASK -b work/TASK origin/main`.
Run setup in each worktree; scripts discover the checkout from their own path.
Each worktree has separate ignored `.dev` data, but the fixed development ports
and container name permit only one active LAN server on this host.

## LAN server and client

`mise run server:up` checks Docker and ports, builds all beta-required jars,
creates a private mode-0600 RCON environment file, validates every inherited bind
mount, and starts the beta definition plus server/dev/compose.yml. It never
publishes a client pack. Compose 2.24.4 or later is needed for `!override`.
The project and container are `new-haven-dev`. World data lives under ignored
`.dev/server/data`; Java heap is 8 GB and online authentication stays enabled.

LAN game: `<this-host-LAN-IP>:25567`; BlueMap: `http://<this-host-LAN-IP>:8102`.
RCON binds only `127.0.0.1:25577`. The generated password stays in
`.dev/server/local.env`; do not paste rendered Compose environment into reports.

Use `mise run server:logs`, `mise run server:status`, and `mise run server:down`.
Shutdown has a 120-second grace period and preserves the world. There is no reset
task. Confirm restart persistence by placing a block, stopping, starting, and
joining again. Allow the game/map ports through any host firewall only for the
intended LAN.

In Prism, copy/import a separate New Haven development instance with the matching
pack baseline and NeoForge 21.1.235, select the mise Java 21 runtime, and replace
its custom jars with the manifest `client = true` jars from each local
`mods/<name>/build/libs/` (including Trees). Remove older copies of those same
mods. Keep this instance separate from production and beta. A managed packwiz
launch can overwrite local jars: disable its update prelaunch command in this
copy while testing. Join the LAN port above using an authenticated account.
Do not publish this instance or change pack/version.toml for local testing.

## Herdr

Open Omarchy's default Herdr with **Super+Ctrl+Enter**. From inside its shell run
`cd /home/michael/Work/new-haven && mise run workspace`. This creates one project
workspace with Agent and Shell / logs panes, both rooted at the checkout.
The task refuses to control Herdr from outside a managed pane. The task starts Codex in Agent; use mise tasks in Shell / logs. All commands also work without
Herdr. See [the release guide](release-skeleton.md) for the streamlined delivery
path and host setup.

## Delivery boundary

The delivery pipeline uses one runner, selective checks and immutable build/test
evidence. Main applies eligible data to beta; production data reloads require
operator opt-in after a canary. Other production changes use explicit promotion.
Client compatibility proof is reused only for an exact unchanged pair. See
[release-skeleton.md](release-skeleton.md) for transaction and recovery gates.
Never deploy production as part of local setup.
