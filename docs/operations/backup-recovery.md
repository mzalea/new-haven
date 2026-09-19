# Recovery backup coverage

`scripts/deploy/backup-prod.sh` now captures a versioned recovery archive rather
than only `world`, `mods`, and `config`. Install with the selective-deployment
change: the old unconditional live pre-deploy backup workflow is incompatible
with this stopped-world contract.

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
state is unknown. **Do not stop production just to exercise this change.** The
current owner hold remains in force.

After an explicitly approved stop, `backup` creates a local archive by default.
Set `NH_BACKUP_MODE=restic` to also stream the archive to the existing configured
Restic repository. Credentials stay in the existing private process environment.
No new repository, account, schedule or provider snapshot is configured here.
`NH_BACKUP_CLASS` and `NH_BACKUP_KEEP` govern local retention; pruning happens only
after a validated new snapshot. Failed `.partial` archives never advance `latest`.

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
An actual production archive/restore drill is held until the owner-approved
stopped recovery set exists. Fixture success is not evidence of a live restore.
