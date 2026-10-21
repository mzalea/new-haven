# New Haven

A custom Minecraft modpack and server project. This repository contains the
custom mods, gameplay datapacks, worldgen, client settings, and tooling used to
build and run the pack.

**Minecraft 1.21.1 · NeoForge 21.1.235 · Java 21**

## Play

Ask an existing member for a Discord invite, then follow the account-linking
steps in `#start` to get server access and installation instructions.

The client pack is distributed as a Prism Launcher instance:

1. Install [Prism Launcher](https://prismlauncher.org/) and add your Minecraft account.
2. Choose **Add Instance → Import from URL** and paste:
   ```text
   https://pack.mzalea.com/New-Haven.zip
   ```
3. Launch the instance and let the pack finish installing and updating.

See [recommended client settings](client/settings.md) for Java, memory, and
performance guidance, and the [mod list](docs/modlist.md) for what's in the pack.

## Help improve the pack

You can contribute without writing code: report a bug, suggest a feature, improve
a recipe or description, or explain something that was confusing while playing.
Use the in-game or Discord feedback flow, or
[open an issue](https://github.com/mzalea/new-haven/issues) if you have repository access.
For bugs, include what happened, what you expected, and how to reproduce it.

For code, datapack, configuration, or documentation changes, work on a branch and
open a pull request. The CI/CD pipeline selects the relevant automated checks
when a PR is opened or updated.

### Set up a checkout

You need repository access, Git, and [mise](https://mise.jdx.dev/). Read
[AGENTS.md](AGENTS.md) and the [development guide](docs/development.md) for build
tool prerequisites and local testing. Coding agents should follow that guidance too.

```sh
git clone https://github.com/mzalea/new-haven.git
cd new-haven
```

Review `mise.toml`, then set up the pinned tools and dependencies:

```sh
mise trust
mise install
mise run setup
mise run doctor
```

### Make a change

Start from an up-to-date `main` in a clean checkout:

```sh
git switch main
git pull --ff-only
git switch -c feat/describe-your-change
```

Use a descriptive branch name, such as `fix/boat-collision` or
`docs/client-settings`. Keep the PR focused on one change.

Run the repository checks from the root:

```sh
mise run check
```

If you changed a custom mod, also run its build and required GameTests, for example:

```sh
mise run mod:check newhaven-core
```

Replace `newhaven-core` with the mod's name in [mods/manifest.toml](mods/manifest.toml).
For in-game testing, follow the [local server and client guide](docs/development.md#lan-server-and-client).

### Open a pull request

Review your changes, stage the files you intend to include, and push your branch:

```sh
git status
git diff
git add path/to/changed-file
git commit -m "Describe the change"
git push -u origin HEAD
```

Replace `path/to/changed-file` with your changed files. Keep credentials and local
world data out of commits.

On [GitHub](https://github.com/mzalea/new-haven), choose **Compare & pull request**
and target **`main`**. Explain what changed, link the issue, and describe what you
tested or what still needs validation.

Leave the PR open for review and pipeline processing. Address feedback or failed
checks by committing and pushing to the same branch; CI runs again. Results and
failure details appear in the PR's **Checks** tab. Keep changes on your feature
branch rather than pushing directly to `main`.

### How changes reach the server

```text
branch → PR checks and review → merge to main → build → beta → production promotion
```

CI selects checks for each PR. Review is a separate step; passing checks does not
automatically approve or merge the change. After merge, shipping changes are
packaged and validated on beta. Documentation-only changes run checks without
producing a release. Production promotion is separate; eligible data reloads
require an explicit operator opt-in after a successful canary.

See [How we ship](docs/delivery.md) and the [release guide](docs/release-skeleton.md)
for the full delivery process.

## Use the pack for your own server

The custom mods and pack configuration can also be a starting point for a
separate server. Use the [development guide](docs/development.md) to build and
try the pack locally, then consult the
[server setup and operations guide](docs/delivery-operations.md) for hosting.
Your server needs its own configuration, credentials, and world data; New Haven's
Discord onboarding and release infrastructure are specific to this deployment.

The custom mods are [MIT licensed](LICENSE). Third-party mods and assets retain
their own licenses; see [vendored provenance](mods-vendored/PATCHES.md) and the
individual components before redistributing a pack.

## Repository map

| Path | Contents |
| --- | --- |
| [mods/](mods/) | Custom mods, individual READMEs, standalone builds, and the active manifest. |
| [pack/](pack/) | Gameplay datapacks, pinned worldgen packs, and pack version metadata. |
| [client/](client/) | Client settings and client/shared mod lists. |
| [server/](server/) | Server definitions, mod config overrides, and the Discord bot. |
| [scripts/](scripts/) | Development tools, validation, packaging, and delivery automation. |
| [mods-vendored/](mods-vendored/) | Pinned third-party jars and provenance. |
| [docs/](docs/README.md) | Development, operations, pack references, and dated history. |

For shared beta or production operations, use the
[operations runbook](docs/delivery-operations.md).
[Delivery status](docs/STATUS.md) links recorded deployment evidence; check the
live system before operating.
