# Docs

## Start here

- [Local development](development.md): setup, checks and isolated LAN testing.
- [Delivery operations](delivery-operations.md): inspect runtime identity, release checklist and recovery.
- [Selective delivery](release-skeleton.md): classification, artifacts, compatibility proof and transaction gates.
- [Delivery status](STATUS.md): latest recorded release and verification limits.

## Focused guides

- [Client-join smoke](client-join-smoke.md): run the isolated handshake test and understand its limits.
- [Local hot reload](hot-reload.md): Java method-body iteration and local data reload.
- [Backup recovery](operations/backup-recovery.md): coverage, private configuration and extraction drills.
- [Performance](deploy-performance.md): current reuse model and dated measurements.
- [Delivery decisions](delivery-decisions.md): why the operational safeguards exist.
- [Setup record](setup-status.md): dated host installation evidence and interactive checks.

## Pack and mods

- [Mod inventory](modlist.md): annotated install sides; regenerate [derived views](modlists/README.md)
  and [client lists](../client/mods-shared.md) with `python3 scripts/gen-modlists.py`.
- [Visual quirks](pack-visual-quirks.md): known appearance and configuration references.
- [Parked features](parked-reference-features.md): quests and Field Guide preservation.
- [Client settings](../client/settings.md): player recommendations.
- [Tree overhaul](operations/tree-overhaul-runbook.md): recorded conversion and copy-only tools.

## Historical evidence

[Dated records](history/README.md) preserve investigations, deployment receipts and
superseded procedures. They do not establish current health or authorize operations.
The custom-mod build and delivery inventory is [mods/manifest.toml](../mods/manifest.toml).
