# Docs

The home for New Haven documentation that is not a per-mod or per-app README.
Grouped by how current each doc is, so you can tell live from frozen at a glance.

## Start here

- [Local development](development.md), including Omarchy/Herdr and the LAN server.
- [Simplified release system](release-skeleton.md): one runner, one build, beta,
  and explicit production artifact promotion.
- [Current setup status](setup-status.md): installed components and blockers.

1. [`delivery.md`](delivery.md) — how we ship: a short introduction for a new
   developer; stages, handoff, what "done" proves.
2. [`delivery-operations.md`](delivery-operations.md) — release checklist, commands,
   stop conditions, diagnosis, and recovery boundaries.
3. [`STATUS.md`](STATUS.md) — latest recorded outcome, in-flight board, and
   remaining proof.

## Operate — live, kept current

- [`delivery-investigation-plan.md`](delivery-investigation-plan.md) — live register of
  open engineering questions: completed proof, remaining uncertainty, and
  recovery/feedback/Discord follow-ups.
- [`client-join-smoke.md`](client-join-smoke.md) — credential-free headless launch,
  exact-pack verification, and promotion identity checks.
- [`deploy-performance.md`](deploy-performance.md) — measured deploy-time notes, verified
  promotion CI reuse, and persistent Gradle caches.
- [`hot-reload.md`](hot-reload.md) — dev-only live method-body hot-swap, separate
  from releases.
- [`operations/backup-recovery.md`](operations/backup-recovery.md) — what the versioned
  recovery archive covers, the private configuration it excludes, and the read-only
  plan/extraction drills.

## Reference — pack & mods

- [`modlist.md`](modlist.md) — the annotated mod table (Side column = install side).
  Source for the generated views in [`client/mods-shared.md`](../client/mods-shared.md),
  [`client/mods-client.md`](../client/mods-client.md), and [`modlists/`](modlists/) —
  regenerate with `python3 scripts/gen-modlists.py` (CI runs `--check`).
- [`pack-visual-quirks.md`](pack-visual-quirks.md) — living "what is this?" lookup:
  known visual quirks, causes, and where to look.
- [`parked-reference-features.md`](parked-reference-features.md) — preserved feature work
  (quests, Field Guide), release exclusion, and migration behavior for existing beta data.
- [`client/settings.md`](../client/settings.md) — player-facing recommended client settings.

## History — dated snapshots

- [Production deployment, September 17](history/production-deployment-2026-09-17.md)
  — successful release receipt, hashes, and verification limits.
- [`history/`](history/) — all dated, point-in-time records kept for provenance.
  **Not** live status; query the running system before acting on them.

---

The custom-mod build/deploy inventory is [`mods/manifest.toml`](../mods/manifest.toml).
Query the live system before operating; a dated record is not a current health check.
