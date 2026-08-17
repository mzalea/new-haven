# Per-lane dev servers

Lightweight, isolated NeoForge instances so several lanes can test **in parallel**
without touching each other or the shared beta. Driven by `scripts/dev-server.sh`.

## Why lightweight

Arcturus has ~13 GB free and the shared **beta alone is ~9 GB** (full ~40-mod pack).
Full-pack clones don't fit. A dev instance is ~1.8 GB — only the lane's mods, a small
heap, low view distance, and a throwaway world. So they scale to parallel work.

**Two tiers:**
- **Dev instance** (this) — per-lane iteration. Cheap, disposable, parallel-friendly.
- **Shared beta** (`server/beta`) — the full-pack, prod-world canary. Used **serially**
  as the final check before a lane lands.

## Usage (run from inside a worktree)

```bash
# start an instance for the current branch (slug defaults to the branch name)
scripts/dev-server.sh up --normal \
  --modrinth chunky,serene-seasons,better-days \  # external mods (deps auto-resolved)
  --custom   newhaven-core,tempo                  # your mods, built from this worktree

scripts/dev-server.sh rcon "chunky start"          # send a console command
scripts/dev-server.sh logs                         # follow the log
scripts/dev-server.sh list                         # all dev instances + ports
scripts/dev-server.sh down                          # stop (world kept under .dev/<slug>)
```

Options: `--heap 3G` (default), `--normal`/`--flat` (world type), positional `slug`
to override the branch-derived name.

## What it does

- Container `nh-dev-<slug>`, ports auto-offset from a registry
  (`~/.local/state/new-haven/dev-instances`): game `256xx`, rcon `257xx` — never
  collides with beta (`25566/25576`) or prod (`25565`).
- Builds each `--custom` mod (`./gradlew build`) and **copies** the jar into the
  instance's `mods/` (copying, not bind-mounting, keeps `/data/mods` uid-1000 so
  itzg can still download the `--modrinth` mods there).
- `--modrinth` uses itzg with `MODRINTH_DOWNLOAD_DEPENDENCIES=required`, so you only
  list top-level mods and required deps come along.
- World + generated compose live in the worktree's `.dev/<slug>/` (gitignored,
  disposable — `rm -rf .dev/<slug>` to reset).

Loader is pinned to the pack: NeoForge `21.1.235`, MC `1.21.1`.
