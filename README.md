# New Haven

Custom Minecraft modpack and server rig.

- **Minecraft:** 1.21.1
- **Loader:** NeoForge 21.1.235
- **Java:** 21
- **Seed:** locked to `424015194276`; worldgen pinned to the zips in `pack/worldgen/`

## Layout

```
mods/          eight custom mods (MIT), each with its own README.
               manifest.toml is the single source of truth for what builds,
               tests, and ships where — CI and the deploy/client-pack
               pipelines all read it:
               gooddog, hearthfolk, tempo, newhaven-core, newhaven-backpack,
               newhaven-inventory, newhaven-trees, newhaven-villagers.
               Each builds with ./gradlew jar; newhaven-trees ships a
               prebuilt data-only jar (see its README).
mods-vendored/ pinned third-party jars; provenance in PATCHES.md.
pack/          datapacks/ (shipping gameplay),
               worldgen/ (version-locked Still Life + Lithosphere zips),
               version.toml.
server/        compose rig — prod compose.yml, beta/compose.yml,
               config-overrides/, discord-bot/ sidecar source.
client/        mod lists (client-side and shared) + client settings.
scripts/       CI validation, deploy, client-pack generation.
apps/          pipeline-dashboard (see its README).
docs/          operator + pack docs: modlist.md (mod-set source, generated
               views in client/ + docs/modlists/), pack-visual-quirks.md,
               specs/ (design-era references).
systemd/       dashboard user service.
LICENSE        MIT (covers the custom mods).
```

Mod naming: bare names (`gooddog`, `hearthfolk`, `tempo`) are standalone
player-facing mods with their own identity; `newhaven-*` mods are
pack-specific infrastructure.

## Running a server

1. Build the custom mods — in each `mods/<mod>/`, run `./gradlew jar`.
2. Set `RCON_PASSWORD` in `server/.env`.
3. `docker compose --project-directory server -f server/compose.yml up -d`.

The compose rig uses [itzg/minecraft-server](https://github.com/itzg/docker-minecraft-server):
it pulls the third-party mods, bind-mounts the custom jars from `mods/`, and
mounts the version-locked worldgen from `pack/worldgen/`.

## For developers — start here

New to the repo? The five-minute orientation:

**The essentials**

- **Custom mods** live in `mods/` — eight standalone Gradle builds. Build one with
  `./gradlew jar` (or `./gradlew build` to also run its tests + gametests) inside
  `mods/<mod>/`. `mods/manifest.toml` is the single source of truth for what builds,
  tests, and ships where — CI and the deploy/client-pack pipelines all read it.
- **Server** is the itzg compose rig in `server/` (see "Running a server" above).
  Prod is `server/compose.yml`; beta is the isolated `server/beta/compose.yml`.
- **CI gates** live in `scripts/ci/` (datapack validation, compose-mirror check,
  client-join smoke) and run from `.github/workflows/ci.yml` on every PR. Deploys are
  `deploy-beta.yml` (push to `main` → beta) and `deploy-prod.yml` (push to
  `release/prod` → prod, gated).
- **Docs** map is [`docs/README.md`](docs/README.md) — it separates live operational
  docs from frozen design specs and dated snapshots.

**Safe to ignore on day one** — real, but not needed to build or land a first change:

- `apps/pipeline-dashboard/` — operator status UI; the GitHub Actions tab shows the
  same pipeline state.
- `scripts/hot-reload/` — local rapid-iteration tooling.
- Operator-only scripts: `promote-when-empty.sh`, `clone-prod-player-to-beta.sh`,
  `reset-beta.sh`.
- `server/config-overrides/` — game-balance tuning (mod configs), not automation.
- `server/discord-bot/` — onboarding/whitelist sidecar, separate from the deploy path.
- `docs/specs/` — frozen design references; the live docs are elsewhere in `docs/`.

## Dashboard

Delivery-pipeline dashboard in [`apps/pipeline-dashboard/`](apps/pipeline-dashboard/)
(details in its README). Loopback-only.

```bash
cd apps/pipeline-dashboard && npm ci && npm run build && npm start
# http://127.0.0.1:8765
```

Persistent instance:

```bash
systemctl --user link ~/projects/new-haven/systemd/new-haven-dashboard.service
systemctl --user daemon-reload
systemctl --user enable --now new-haven-dashboard.service
```
