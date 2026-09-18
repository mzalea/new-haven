# Delivery status

**Reviewed September 18, 2026.** This is a recorded handoff, not a live monitor.
Use the [runtime checks](delivery-operations.md#1-what-is-deployed) before acting.

## Shipped

- September 17 production release: `e0b9ac10b90c1dc9750febf9ac5ff1f4d63e1108`.
- Tested main/beta source: `7a5216f990d34310bccfb5e8ef1fbb20049ee9c2`.
  Their repository trees are identical; different commit histories are expected
  after the squash promotion.
- Join gate repaired/enabled, fresh backup completed, server/client artifacts
  verified, Minecraft healthy, and Discord sidecar updated.
- Quests and Field Guide are parked outside the release.
- Promotion CI reuse passed in 15 seconds. The full suite retained its checks and
  dropped from 19m03s to 5m06s after removing redundant cache transfers.

[Production receipt](history/production-deployment-2026-09-17.md) ·
[Normal release checklist](delivery-operations.md#normal-release-checklist)

## Closeout and remaining proof

- Feedback has a concrete configuration blocker: the current bot reported intake
  disabled with no usable `GITHUB_TOKEN`. The operator must provision the scoped
  credential and recreate only the sidecar before genuine feedback acceptance.
- Human acceptance: normal production play and feedback/status/update delivery
  are not recorded as complete.
- Recovery: archive-header inspection found zero-byte mounted-jar placeholders
  and operational files outside the selection. The restore drill must supply
  those inputs; standalone restore and off-site recovery remain unproven.
- Discord permissions/identity-isolation audit and dashboard history/notification
  improvements remain follow-ups.
- The local source-tree-aware dashboard fix and the separate
  `chore/condense-and-orient` refactors are not part of the deployed release.
- This documentation closeout is prepared separately on
  `docs/pipeline-runbook-closeout`; it is not a production change or approval to
  merge unrelated local refactors.

The [investigation register](delivery-investigation-plan.md#closeout-status--reviewed-september-18-2026)
states the evidence and limits for each work area. Use GitHub issues for product
work; the [September 12 board](history/status-2026-09-12.md) is historical.

[September 18 read-only follow-up](history/operations-followup-2026-09-18.md)
records the backup coverage and disabled-intake evidence.
