> Historical September handoff, with its October 16 transition note preserved.
> For current procedures use [Delivery operations](../delivery-operations.md).

# Delivery status

**October 16 update:** the replacement single-runner artifact pipeline is prepared
in PR #390; see [setup-status.md](../setup-status.md) and
[release-skeleton.md](../release-skeleton.md). The record below describes the
previous system and is historical. It does not report current runner readiness.

**Reviewed September 19, 2026.** This is a recorded handoff, not a live monitor.
Use the [runtime checks](../delivery-operations.md#what-is-deployed) before acting.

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

[Production receipt](../history/production-deployment-2026-09-17.md) ·
[Normal release checklist](../delivery-operations.md#normal-release)

## September 19 — clean-implementation pass (Phases 0–4 COMPLETE)

- **Phase 0 (triage/hygiene):** #246 merged; #247 closed (pins extracted to
  #250); #248 merged; #249 merged (squash-aware promotion detection); residue
  branches, stashes, and stale worktrees swept.
- **Phase 1 (#251, merged):** deploy markers carry `source.tree_sha` + hashes
  of every mounted jar; `scripts/verify-delivery.py drift {beta|prod}` compares
  live managed state to git at the deployed revision. **Live: beta clean, prod
  clean.**
- **Phases 2–4 (#252, merged):** `verify-delivery.py contract` is the
  machine-checkable promotion policy (7 checks), enforced by `/api/promote`
  and `promote-when-empty.sh`; `restore-proof` drill subcommand; CI gate
  requiring a `pack/version.toml` bump for client-visible changes. Also fixed
  #248's backup placement: the stopped-world backup now runs inside the
  handoff window, the early gate is the read-only coverage plan.
  **Live contract dry-run: PASS 7/7 for `github/main`.**

## Now — remaining live proof

1. **Next promotion** (empty window, `promote-when-empty.sh` or the dashboard):
   first end-to-end run of the contract path and the relocated stopped-world
   backup; produces the first #248-format archive.
2. **Restore drill** after that promotion: `verify-delivery.py restore-proof`
   (~60 GB scratch; fetches the archive, verified extraction, hermetic loopback
   boot, dated proof). From the first drillable archive on, the contract
   hard-requires a passing drill within 30 days.
3. Feedback intake still blocked on a scoped `GITHUB_TOKEN` for the bot
   sidecar (operator provisions the credential, recreates only the sidecar,
   then genuine submission → issue → status/update acceptance must pass).
4. Human acceptance of normal production play is not recorded.
5. Discord permissions/identity-isolation audit remains a follow-up.
6. **Phase 5 (optional):** backpack/villagers test gaps; contract readiness
   panel in the dashboard.

The [investigation register](delivery-investigation-2026-09.md#closeout-status--reviewed-september-18-2026)
states the evidence and limits for each work area. Use GitHub issues for product
work; the [September 12 board](../history/status-2026-09-12.md) is historical.
