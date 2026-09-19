# Delivery status

**Reviewed September 19, 2026.** This is a recorded handoff, not a live monitor.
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

## September 19 triage (clean-implementation pass, Phase 0)

- **#246 merged** — runbook closeout docs are on main.
- **#247 closed** — selective deployment retired in favor of the single-path
  pipeline; its reproducibility hardening was extracted to **#250** (exact
  version-ID pins for every client input + `verify-client-pins.py`).
- **#248 open, verified ready** — backup coverage fix (bind-source bytes,
  isolated-recovery tests); awaiting owner merge, then the restore drill.
- **#249 open** — condense/orient refactors plus the squash-aware dashboard
  promotion work, now committed (tree-SHA equality in `collectPromotion()` and
  the promote guard; three-state promotion panel).
- Repo hygiene: squash-residue branches deleted, both stashes dropped
  (quest-era rescue superseded by the parked archive), stale `/tmp/opencode`
  worktrees removed, `main` fast-forwarded.

## Now — clean-implementation plan

Phased plan agreed September 19 (see the session plan; phases land as
evening-sized PRs):

1. **Phase 0 — settle in-flight state**: merge #249/#250, owner merges #248. *(this pass)*
2. **Phase 1 — drift detection + artifact identity**: enrich deploy markers with
   jar hashes/tree SHA; new `scripts/verify-delivery.py drift` + allowlist.
3. **Phase 2 — promotion contract**: `verify-delivery.py contract` checklist
   consumed by `/api/promote` and `promote-when-empty.sh`; one real promotion
   through the gate proves it.
4. **Phase 3 — backup/restore proof**: land #248, then `restore-proof` drill
   writing a dated proof the contract checks (30-day freshness).
5. **Phase 4 — pack/config identity**: CI-enforced `pack/version.toml` bumps;
   datapack version identity.
6. **Phase 5 (optional)** — backpack/villagers test gaps, contract readiness
   panel in the dashboard.

## Remaining proof (unchanged from September 18 closeout)

- Feedback intake blocked on a scoped `GITHUB_TOKEN` for the bot sidecar;
  operator provisions the credential and recreates only the sidecar, then
  genuine submission → issue → status/update acceptance must pass.
- Human acceptance of normal production play is not recorded.
- Recovery: isolated restore and off-site proof remain open (#248 + Phase 3).
- Discord permissions/identity-isolation audit remains a follow-up.

The [investigation register](delivery-investigation-plan.md#closeout-status--reviewed-september-18-2026)
states the evidence and limits for each work area. Use GitHub issues for product
work; the [September 12 board](history/status-2026-09-12.md) is historical.
