# Docs

## Start here

1. [How we ship](delivery.md) — a short introduction for a new developer.
2. [Delivery operations](delivery-operations.md) — release checklist, commands,
   stop conditions, diagnosis, and recovery boundaries.
3. [Delivery status](STATUS.md) — latest recorded outcome and remaining proof.

## Operational references

- [Client-join smoke](client-join-smoke.md) — credential-free headless launch and
  exact-pack/promotion identity checks.
- [CI and deploy performance](deploy-performance.md) — verified CI reuse,
  persistent caches, and measured timings.
- [Investigation register](delivery-investigation-plan.md) — completed proof,
  remaining uncertainty, and recovery/feedback/Discord follow-ups.
- [Hot reload](hot-reload.md) — local development tooling, separate from releases.
- [Parked quests and Field Guide](parked-reference-features.md) — preserved work
  and migration behavior for retired runtime inputs.

## Pack references

- [Mod inventory](modlist.md) — source for generated client/server mod lists;
  regenerate with `python3 scripts/gen-modlists.py` (CI checks it).
- [Visual quirks](pack-visual-quirks.md) — known screenshot oddities and causes.
- [Design specs](specs/) — frozen design references; current implementation wins.

## History

- [Production deployment, September 17](history/production-deployment-2026-09-17.md)
  — successful release receipt, hashes, and verification limits.
- [Historical delivery records](history/) — earlier readiness and status notes.
- [Beta feedback](beta-feedback/) and [September 12 reconciliation](feedback-reconcile-2026-09-12.md)
  — dated player observations, not live deployment status.

The custom-mod build/deploy inventory is [`mods/manifest.toml`](../mods/manifest.toml).
Query the live system before operating; a dated record is not a current health check.
