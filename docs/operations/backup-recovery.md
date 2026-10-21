# Recovery backup coverage

`scripts/deploy/backup-prod.sh` captures a versioned recovery archive rather than
only `world`, `mods`, and `config`.

## When backups run

**On demand, not on deploy.** Promotions used to take a stopped-world archive in
the handoff window. That was the longest part of a promotion and it filled the VPS
disk (#275), so it was removed. A promotion now reports the age of the newest
archive as an advisory line in the delivery contract and proceeds regardless.

The server must be stopped for a consistent world snapshot, so take one during an
empty window:

```
ssh mzalea-mc "NH_PROD_ROOT=/opt/new-haven NH_BACKUP_CLASS=manual \
  bash /opt/new-haven/scripts/deploy/backup-prod.sh backup"
```

The deploy still runs the read-only coverage plan below, which fail-closes on
malformed recovery inputs before any downtime.

## Included

- All regular server-data files: world, configs, downloaded mods, whitelist,
  operators, bans, server properties, feedback event outbox and deployment receipts.
- Actual Docker bind sources, including custom/vendored jars, worldgen archives,
  config overrides, datapacks and server icon. Zero-byte host mod placeholders
  are not treated as the actual mounted jars.
- Compose and bot source, plus an SQLite Online Backup API snapshot. The bot
  keeps running; WAL data is included without copying a moving WAL file.
- A recovery manifest with mounted-jar and SQLite digests. Restore verifies these
  and checks SQLite integrity before reporting successful extraction.

Named volumes, external mount sources, symlinks, missing inputs, changing files
and empty bind-mounted jars fail explicitly. FIFOs/sockets, regenerable Distant
Horizons caches and dependency caches are omitted.

## Not archived: BlueMap's rendered tiles

`server/data/bluemap/web` is excluded. It is derived output that BlueMap rebuilds
from the restored world, and it outweighs the world itself (36G against 35G), so
archiving it doubled every recovery tar for no recovery value. BlueMap's small
state files beside it are kept.

**What this means for a restore:** the world and player data come back
immediately; the web map is missing until BlueMap re-renders it, which it does on
its own over time. If a live map matters during an incident, plan for that gap.
The archive manifest records the exclusion under `regenerated_not_archived`.

## Disk safety

The archive is sized before it is written and refuses to start unless the free
space covers the estimate plus a margin, so a disk problem surfaces before the
server stops rather than halfway through a tar. Retention prunes **before** the
write, never after, so peak usage is `NH_BACKUP_KEEP` archives rather than
`NH_BACKUP_KEEP + 1`; at least one archive always survives a failed write.

## Private configuration

`.env*` files are excluded. This archive is a **recovery set requiring separately
held private configuration**, not a self-contained credential backup. The owner
must supply `server/.env` and `server/discord-bot/.env` privately when restoring.
Do not paste them into an issue, chat, or test log.
The archive itself remains private: generated server configuration and player/bot
state can be sensitive even with `.env` excluded. Archives are created mode 0600.

## Read-only coverage plan

On the VPS, from the staged candidate containing these scripts:

```sh
NH_PROD_ROOT=/opt/new-haven bash scripts/deploy/backup-prod.sh plan
```

This reads mount metadata and checks source paths. It neither stops Minecraft nor
creates a world snapshot. A full backup refuses while Minecraft is running or its
state is unknown. **Do not stop production just to exercise this change.** An implementation-era owner hold is not standing authorization; obtain the
current operator decision before any production backup or recovery.

After an explicitly approved stop, `backup` creates a local archive by default.
Set `NH_BACKUP_MODE=restic` to also stream the archive to the existing configured
Restic repository. Credentials stay in the existing private process environment.
No new repository, account, schedule or provider snapshot is configured here.
`NH_BACKUP_CLASS` and `NH_BACKUP_KEEP` govern local retention; pruning happens
before the new archive is written, down to `NH_BACKUP_KEEP - 1` and never below
one surviving archive. Failed `.partial` archives never advance `latest`.

## Isolated extraction drill

Use an explicit archive and a new directory outside `/opt/new-haven`:

```sh
NH_PROD_ROOT=/opt/new-haven NH_RESTORE_TARGET=/var/tmp/new-haven-restore-check \
  bash scripts/deploy/backup-prod.sh restore /opt/new-haven/backups/EXACT-ARCHIVE.tar
```

This extracts and verifies files only. It does not start Docker, connect Discord,
submit GitHub issues or replace any live files. A live-world boot drill still
requires an approved snapshot plus isolated Compose settings: no bot service,
outbound network disabled, separate bind roots and private test coordinates.
The safe extraction filter does not preserve archive ownership. Before a later
approved boot, assign the isolated Minecraft data and bot state to the image's
configured service UID/GID; do not apply ownership changes to the live tree.
Existing pre-format-2 archives lack the required manifest and are rejected by
this extractor; audit or recover those separately rather than inventing evidence.

The fixture suite covers WAL recovery, real bind bytes, server metadata, unsafe
paths/links, existing-target refusal and preservation of the last good backup.
The original implementation deferred a live drill pending an owner-approved
recovery set. Later commit
[df2e24f](https://github.com/mzalea/new-haven/commit/df2e24f)
reports a successful isolated drill after transport and dependency repairs.
That source-reported result is not a fresh drill or proof that today's archive
can restore. Record archive identity, verification, isolation and outcome for each
new drill; fixture success alone is not evidence of a live restore.
