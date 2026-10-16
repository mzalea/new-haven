# New host setup status — 2026-10-16 UTC

Tracking: https://github.com/mzalea/new-haven/issues/389.

## Implemented and verified

- Working checkout: `/home/michael/Work/new-haven`, branch `work/local-setup`.
- mise pins: Temurin `21.0.12+101.0.LTS`, Node `22.23.3`, Python `3.12.15`.
  Runtimes installed; setup installs both npm lockfiles and pinned PyYAML in
  `.dev/venv` for the existing workflow-parsing tests.
- Full checks pass in the working checkout and a fresh independent worktree at
  `/home/michael/Work/new-haven-verify`: 430 Python tests (one existing skip),
  61 dashboard tests, 106 Discord bot tests, typechecks and application builds,
  manifest/datapack/Trees/mirror/generated-modlist checks.
- All six Gradle mods build. Required GameTests pass: Good Dog 4, Core 49,
  Tempo 12, Villagers 4. Trees remains its tracked prebuilt artifact.
- Rendered development Compose passes isolation/mount/port assertions. Tests
  exercise missing jars, unavailable Docker, occupied ports, unknown mod names,
  the Core → Good Dog build dependency, and shell-password isolation.
- Fixed an existing marker-duration test that intermittently failed when its
  subprocess crossed a wall-clock second; it now checks the recorded timestamps.
- CI uses the same mod-check implementation as local development, pins the Node
  and Python test runtimes, checks development Compose, and includes bot checks.
- No active Paperclip references found in repository workflows, user systemd
  units, autostart files, or local launchers. Historical backup material is left
  archived and is not imported.

## Production and recovery evidence

Read-only SSH authenticated with the archived deployment key and strict host-key
checking against archived known_hosts. The remote hostname is `new-haven`, the
login is `mz`, and the live checkout HEAD observed was
`65b1525e33cb9d4b5758f6a6cdf67da3ccbec58e`. Credentials were used only in private
mode-0600 temporary files and removed after each read-only check.

The newest existing recovery archive is on `mc.mzalea.com` at:

`/opt/new-haven/backups/new-haven-prod-manual-20261010-195504-9a2427de.tar`

Its manifest timestamp is `2026-10-10T19:55:05.516632+00:00`. The repository's
validator checked schema 2, stopped-world consistency, safe unique paths,
required recovery roots, custom/vendored artifact hashes and SQLite hash.
World-only transfer completed: 15,458 entries (6.3 GiB) staged privately at
`.dev/recovery/beta-world-final/world`; only that world
may be installed into shared beta. Do not install production environment files,
bot state, or delivery-success markers. No production snapshot was taken.

The local migration archive `new-haven-data.tar.zst` also matched its recorded
SHA256 `59e2afde8c37311fe54853d051ef0afff8853594259aee063bb2694417810fad`.
It contains historical beta/partial copies; the newer validated production
recovery archive is the selected source instead.

GitHub `release/prod` was observed at
`9ec25a19439cd8636431ccade5fab20346cc5e14` before setup.
`NH_CLIENT_JOIN_SMOKE=on`. No release reference was advanced or production
service changed.

## Prepared, pending installation

The checked-in `scripts/dev/prepare-host.sh` creates the `newhaven` account,
`/var/lib/new-haven/runners`, and `/srv/new-haven`; it grants newhaven Docker
access and enables Docker. The optional `--developer-docker` additionally grants
Michael Docker access for LAN tasks. Docker group membership confers root-level
host control. An automatic approval review rejected the earlier combined grant;
explicit approval for the desired account scope is pending.

`systemd/new-haven-runner@.service` is a system service template for build, beta,
and prod instances. `systemd/new-haven-dashboard.service` runs as newhaven, on
localhost, through `/usr/bin/mise exec`. Its root-owned
`/etc/new-haven/dashboard.env` must define `NH_CHECKOUT=/srv/new-haven/beta`.
Install the pinned service-account mise tools and build the dashboard before
starting this unit. Unit parsing succeeds except the expected missing runner
executable before installation.

A credential-free Prism cache is staged at `.dev/service-prism`, with only Java,
libraries/assets/metadata, New-Haven-Beta components and managed pack files.
Accounts, maps, screenshots and player saves are excluded. Its instance points
to the beta pack and uses service-account Java paths. It still requires
installation under `/var/lib/new-haven/.local/share/PrismLauncher` and a verified
isolated client-join smoke run.

## Outstanding acceptance and blockers

1. Administrator access: Docker socket access is currently denied; account and
   permanent service directories do not exist. Install Xvfb (`xorg-server-xvfb`
   on Arch), software rendering prerequisites and packwiz before runner checks.
2. Create independent service-account-owned checkouts at `/srv/new-haven/beta`
   and `/srv/new-haven/pack`; recover only needed SSH/private configuration into
   restricted account files. Build beta jars, install the staged world, and
   generate a separate beta RCON password.
3. Update GitHub variable `NH_BETA_ROOT` and its legacy secret to
   `/srv/new-haven/beta`, and `PACK_REPO` to `/srv/new-haven/pack`, only when those
   checkouts are ready. Existing values still point to `/home/michael/projects`.
4. Three old runner registrations remain offline (IDs 2, 22, 23; labels nh-beta,
   nh-build, nh-prod). No jobs were queued at the initial audit. Recheck queued
   jobs before enabling replacements; cancel only obsolete deployments. Remove
   old registrations only after replacements validate.
5. Start LAN server, join with the matching authenticated development client,
   and verify restart persistence. Docker permission currently blocks this.
6. Run feature-PR CI on a replacement runner, validate beta startup and client
   publication/handoff, and run the isolated client-join smoke. These checks
   have not passed on the restored infrastructure yet.

## Delivery simplification direction

The old release flow is not a requirement. The first simplification is a shared
local/CI mod-check command. The next useful change is one verified artifact set
with recorded source and hashes, consumed by beta and explicitly promoted to
production. This would replace repeated builds in CI, beta deploy, client smoke,
and prod deploy. Preserve save-safe restart, world persistence, exact client
identity and the join gate while simplifying orchestration. That artifact
pipeline is not implemented or claimed as verified in this setup change.
