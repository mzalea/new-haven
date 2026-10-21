# Delivery status

## Latest recorded production release

Recorded October 20 Eastern / October 21 UTC, from retained promotion evidence:

- Source: `ab483a70670b3d673d8237632baedd4637b06ce4`.
- Client version: `0.4.0-midsummer.24`.
- Successful [Build and Beta run 39533976671](https://github.com/mzalea/new-haven/actions/runs/39533976671).
- Successful [production promotion 39536149709](https://github.com/mzalea/new-haven/actions/runs/39536149709)
  selected that tested run with `require_empty=true`.
- Beta proof records exact archive and client hashes and a passed fresh join.
  Promotion logs record public client verification, healthy startup and completed activation.

The retained local evidence is `.dev/herdr-research/implementation-state.json`
(`beta_proof` and completed `production_promotion`) and
`production-promotion-39536149709.log`. Earlier fields in that JSON still describe
pre-promotion blockers; the completed promotion and log supersede those fields.
These are dated observations, not a fresh live health query.

## Remaining proof and integration

- Automatic production data delivery remains subject to the live canary and
  explicit opt-in in [Selective delivery](release-skeleton.md#reload-transaction-and-enabling-automation).
  This release record does not establish those prerequisites or current enable-marker state.
- Human authenticated LAN join and restart persistence are not established by
  isolated SmokeBot proof; see the [setup record](setup-status.md).
- Feedback credentials, Discord permissions and genuine end-to-end player feedback
  acceptance require fresh evidence. A running bot or fresh projections alone are insufficient.
- Proposed automation and player-command work must be reconciled with these guides
  after its contracts are reviewed and merged. It is not described here as shipped.

Use [runtime observation](delivery-operations.md#what-is-deployed) before acting.
[September handoff](history/delivery-status-2026-09-19.md),
[September investigation](history/delivery-investigation-2026-09.md) and
[October 16 setup](setup-status.md) retain earlier evidence and its limits.

## Prepared changes — not released or activated

As recorded in the October 21 implementation handoffs:

- PR #415 prepares bounded collaborator-PR repair and isolated checks. Trusted
  default-branch orchestration validates exact head/base, test image, origin and
  one-use evidence before reporting readiness. It adds no auto-merge. Activation
  still needs runner-owner Codex authentication, a reviewed immutable offline
  image, service-account preflight and explicit `NH_PR_AGENT=enabled` opt-in.
  Development-account tests do not prove those service-account prerequisites.
- PR #416 prepares personal feedback receipts, list/detail/history/reply commands
  and dual v1/v2 projections. Deploy dual-projection bot support before new Core
  commands. Beta/live update claims require explicit issue-to-release association,
  exact runtime/artifact/compatibility proof and read-only health/drift checks by
  a trusted operator; merge alone is insufficient. No Docker socket or credentials
  are added to the bot for that verification. Real-player beta acceptance remains
  separate from automated command and mocked GitHub tests.

These are review handoffs, not current runtime capabilities or permission to
activate them. Reconcile this section and the feature-owned guides after reviewed
merges and exact beta acceptance. Production promotion/signoff is a later decision.
