# Unattended PR readiness

This is an opt-in runner-native controller, not a merge or deployment service.
The default branch owns the orchestration, prompt, catalog and result validator.

## Lifecycle

1. An eligible same-repository collaborator PR opens/changes, an authorized user
   dispatches **PR agent**, or posts `/agent retry`. Default-branch updates also
   enqueue fresh planning for open PRs. Drafts, forks and `agent: paused` PRs are
   rejected. Bot state is keyed by PR, exact head and base.
2. The trusted controller makes a disposable checkout, merges main, and resolves
   only a version-only pack conflict mechanically. Codex reads a source snapshot
   through a restricted, network-disabled permission profile. It proposes a
   schema-shaped patch, reviewed test IDs and concrete human cases. It has no
   GitHub token, writable checkout, service mounts or test-execution authority.
3. The controller validates patch paths/modes, applies a small repair and commits
   as `github-actions[bot]`. A normal fast-forward push preserves concurrent human
   work. It publishes one bot status comment/check and explicitly dispatches
   **PR agent tests** because `GITHUB_TOKEN` pushes do not trigger ordinary CI.
4. The controller returns, freeing the single runner. Tests run in separate
   offline disposable containers. Only the candidate checkout, a fresh empty
   cache/home and read-only trusted test entrypoints are mounted. No Docker
   socket, login directory, SSH/RCON/publication files or GitHub token enters the
   container. Results record actual exits, elapsed time, exact head/base, catalog
   IDs, trusted control revision, run ID and a one-use state ticket.
5. The completed test workflow triggers a fresh controller job. It verifies the
   workflow/repository/ref, exact identities and complete result set before
   accepting evidence. A code-test failure permits at most one more repair pass
   (two total). Infrastructure/auth/image failures block without spending another
   pass. Superseded evidence is discarded. An explicit authorized retry may start
   a new bounded attempt; it is not an automatic recursive loop.

Unknown/malformed model output, missing auth, quota failure or oversize context
falls back to mandatory deterministic tests plus a concrete review blocker. A
model cannot remove mandatory tests or invent passing execution evidence. The
catalog is bounded to 80 minutes, with per-test timeouts, 4 CPUs, 12 GiB memory,
512 processes, bounded output and offline networking. Container/image/cleanup failures are infrastructure blockers rather than another Codex repair attempt. There are no shared writable dependency
caches between PRs. Image dependencies are prewarmed by the owner, not fetched by
PR code at runtime.

Statuses are `working`, `automated-blocked`, `human-pending`, and
`ready-for-review`. Readiness is advisory: this private repository's plan did not
support branch protection when inspected. No automatic merge policy is changed.
A gameplay change always needs a human scenario even if the model omits one.
Human prose or model checkboxes cannot record acceptance. Requests call for a
named tester, exact immutable beta release/run/hash, matching client and runtime,
prepared fixture, steps, expected/actual results, time and one response location.
PR-stage reports cannot invent those beta identities before main publishes them.
Production still requires the existing complete-pending-diff, exact compatibility
and explicit promotion gates. This implementation changes none of those gates.

## Runner-owner prerequisites and activation

Nothing is enabled merely by merging this feature. Before setting
`NH_PR_AGENT=enabled`, the owner must:

- Install Codex **0.162.1 or later** for the `newhaven` service account. Authenticate
  that account with its approved Codex login/provider (`codex login`, then
  `codex login status`). Do not copy Michael's auth files. The default uses saved
  runner-owner auth; no API key or paid service is provisioned by this change.
- Optionally set repository variables `NH_CODEX_BIN` to an absolute executable
  path and `NH_CODEX_MODEL` to an owner-approved model. No model is silently
  substituted. The invocation ignores user plugins/config so repository hooks,
  MCP servers and sandbox overrides cannot expand its authority; auth remains
  runner-owned. Required Linux permission-profile support must pass the harmless
  canary described below; no sandbox/approval bypass is permitted.
- Provision a **local immutable test image**; set `NH_PR_TEST_IMAGE` to its local
  `sha256:<64 hex>` image ID. The executor never pulls a tag or starts privileged
  containers. The owner must review/build the image before activation. The image
  contract is `/bin/sh`, Python/venv/pip, git, make/C++ compiler, Java/Node/Python
  matching `mise.toml`, Docker CLI/Compose (configuration validation only; no daemon/socket), and runnable tools on PATH. `/opt/wheels` must contain
  the pinned Python requirements; `/opt/nh-cache` contains only credential-free,
  prewarmed Gradle/Maven/npm/mise dependency downloads for the existing lockfiles.
  Warm dependencies on a nonproduction build environment without credentials.
  No auth files, account settings, production data or host sockets belong in it.
  The trusted collector snapshots complete Modrinth version metadata from candidate Git blobs before tests; the snapshot is mounted read-only and its hash is recorded. Cache misses fail closed while offline. Verify readability under the service
  user's numeric UID. An image build/warm-up is a prerequisite, not implemented
  by an untrusted PR or an inferred license to use production resources.
- Ensure `gh`, git, Python 3.12+, Docker and the matching runner label exist.
  Workflow-level `GITHUB_TOKEN` writes must be allowed for contents, checks,
  issues, PRs and Actions dispatch. The agent has no production secrets in its
  workflow. Keep only one `nh-runner` for this controller serialization design;
  adding concurrent workers requires a distributed state transaction design.
- Merge/review the trusted workflows first, run a disposable canary PR, then
  explicitly set `NH_PR_AGENT=enabled`. Existing PR CI remains unchanged until
  that opt-in; when enabled, isolated catalog checks replace the legacy PR job.
  Main build, beta and explicit production promotion remain unchanged.

Suggested canary: docs-only PR (repository checks, no game session); a harmless
config-test correction; an obvious pack-version conflict; failed tests and a
second-pass repair; interrupted/missing evidence; stale head/base; missing image
or auth; a gameplay PR yielding `human-pending`. Verify bot attribution, exact-head
check and runner release between jobs. Do not use Andrew's gameplay PR as an
activation experiment without a separate decision.

Run `python3 scripts/pr-agent/preflight.py` as the service account for read-only
prerequisite and permission probes. It never authenticates, copies credentials,
pulls images, starts game services or changes repository variables. Full login
entitlement, cache completeness and real workflow event/permission behavior must
be established by the owner on a canary; local mocks are not that evidence.

Source references: [Codex noninteractive mode](https://learn.chatgpt.com/docs/non-interactive-mode)
and [restricted permission profiles](https://learn.chatgpt.com/docs/permissions).
