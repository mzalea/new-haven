# New Haven CI/CD — Captain Setup

**Everything on this page is captain-only** — it involves secrets and
infrastructure (a self-hosted runner, GitHub Actions secrets, branch
protection). An agent authored the pipeline but must not perform any step here.
Implements the ratified spike `notes/spikes/ship-newhaven-cicd-spike.md`.

## What already works with zero setup

`.github/workflows/ci.yml` runs on every PR and every push to a non-`main`
branch, on the **GitHub-hosted** `ubuntu-latest` runner (public pack code, no
secrets). It:

- builds `newhaven-core`, `tempo`, `gooddog`, `hearthfolk` jars (matrix, JDK 21),
- runs GameTests for `newhaven-core`, `tempo`, `hearthfolk` (`runGameTestServer`),
- runs `mods/newhaven-trees/verify.py` + JSON-validates every datapack.

The deploy workflows (`deploy-beta.yml`, `deploy-prod.yml`) are authored but
**dormant** — they target `[self-hosted, …]` labels and reference secrets that
don't exist yet, so GitHub simply never schedules them until you do the steps
below. That is by design.

> **Deviation to ratify:** the spike says "self-hosted for everything." CI here
> runs on GitHub-hosted runners because it handles only public code with no
> secrets, so CI works before any self-hosted infra exists. **Deploys stay
> self-hosted regardless.** To honor the spike fully once the runner exists,
> change `runs-on: ubuntu-latest` to `runs-on: [self-hosted, build]` in the
> three CI jobs (a comment marks each line).

---

## Phase 1 + 2 — one-time setup

### (a) Register the self-hosted Arcturus runner — DO NOT enable on boot

The ship's rule: **no project systemd unit auto-launches on boot.** Register the
runner but run it as a session-scoped / ship-owned unit you start manually — do
**not** run the runner's `svc.sh install` auto-start, and do **not**
`systemctl enable` it.

1. GitHub → repo `mzalea/new-haven` → Settings → Actions → Runners →
   *New self-hosted runner* (Linux x64). Copy the repo-scoped registration token.
2. On Arcturus, as a **non-login** user dedicated to the runner:
   ```
   mkdir -p ~/actions-runner && cd ~/actions-runner
   # download per the page, then:
   ./config.sh --url https://github.com/mzalea/new-haven \
     --token <REG_TOKEN> \
     --labels self-hosted,arcturus,beta,build \
     --unattended --replace
   ```
   The labels must include `beta` (for `deploy-beta.yml`), `arcturus` (for
   `deploy-prod.yml`), and `build` (for the optional CI switch).
3. **Run it manually, not on boot.** Either foreground for a session
   (`./run.sh`) or as a **ship-owned** `systemd --user` unit you `start` but
   never `enable`:
   ```
   systemctl --user start <ship-owned-runner-unit>   # start for the session
   # NEVER: systemctl --user enable ...   (no boot auto-launch)
   ```
   The runner long-polls GitHub **outbound** — no inbound ports, DHCP-safe.

### (b) GitHub Actions secrets + vars

Repo → Settings → Secrets and variables → Actions.

**Secrets** (exact names the workflows use):

| Secret | Used by | What it is |
|---|---|---|
| `PROD_DEPLOY_SSH_KEY` | deploy-prod | private SSH key for the VPS deploy user (dedicated `deploy` user recommended) |
| `PROD_KNOWN_HOSTS` | deploy-prod | the VPS's `known_hosts` line (pin the host key) |
| `PROD_HOST` | deploy-prod | VPS hostname (e.g. `mc.mzalea.com`) |
| `PROD_USER` | deploy-prod | VPS deploy username |
| `RESTIC_REPOSITORY` | deploy-prod (backup gate) | restic repo URL (B2) — only if `NH_BACKUP_MODE=restic` |
| `RESTIC_PASSWORD` | deploy-prod (backup gate) | restic repo password |
| `B2_ACCOUNT_ID` | deploy-prod (backup gate) | Backblaze B2 key id |
| `B2_ACCOUNT_KEY` | deploy-prod (backup gate) | Backblaze B2 application key |

**Variables** (non-secret; safe as Actions *variables*):

| Variable | Used by | Example |
|---|---|---|
| `PROD_ROOT` | deploy-prod | `/opt/new-haven` |
| `NH_BACKUP_MODE` | deploy-prod | `local` (start here) or `restic` |
| `NH_BETA_ROOT` | deploy-beta | empty to use the checkout, or the permanent `~/deploy/new-haven` |

No secret value ever appears in a workflow, script, log, or commit — everything
is `${{ secrets.* }}` / `${{ vars.* }}` / env indirection.

### (b2) Install deploy prerequisites on the VPS

The prod VPS ships jars via `rsync` and (in restic mode) snapshots via `restic`,
but **neither is installed on the box** (verified 2026-08-17 — a `tar`-only
fallback exists for backups, but `deploy-prod.yml` uses `rsync`). Before the
first prod deploy, on the VPS: `sudo apt install rsync restic`. Without `rsync`
the deploy step fails; without `restic` the backup gate needs `NH_BACKUP_MODE`
left at `local` (tar fallback).

### (c) Branch protection + the prod gate

- **`main`** (beta): Settings → Branches → add rule for `main`:
  require a pull request, require the **CI** status checks to pass, no direct
  pushes. This makes the gated-landing decision real mechanism, not discipline.
- **`release/prod`** (prod approval): create the branch off `main`, then add a
  rule for `release/prod`: require a PR, **require 1 approving review**, require
  CI green, no force-push. Keep the captain the only human with write access so
  the approving review is his by construction. The promote PR
  (`main → release/prod`) **is** the prod approval and the audit trail.

### Set `stop_grace_period` on both composes (data safety)

The save-safe scripts pass `-t 120` to `docker compose stop`, but the spike also
wants `stop_grace_period: 120s` on the `minecraft` service in both
`server/compose.yml` and `server/beta/compose.yml` so an unexpected
`compose down` also waits. This is a config edit for you to apply (and to
confirm 120s covers a clean NeoForge stop on the live world — spike §7 Q5).

---

## Testing each phase

- **Phase 0 (now):** open a PR from a lane branch → the **CI** checks appear and
  must go green to merge. Break a GameTest on purpose → the PR is blocked.
- **Phase 1 (beta):** after the runner is registered with the `beta` label and
  `main` protection is on, merge a trivial tune PR to `main` →
  `deploy-beta.yml` runs the save-safe local restart of `new-haven-beta` and the
  change is live on `:25566` with no manual deploy, world intact. You can dry-run
  the sequence locally first: `bash scripts/deploy/beta-deploy.sh`.
- **Phase 2 (prod):** with `release/prod` protected, the runner's `arcturus`
  label, and the secrets set, open + **approve** a `main → release/prod` promote
  PR → `deploy-prod.yml` runs the **backup gate first** (aborts on failure),
  rsyncs jars to the VPS, and does the save-safe restart. Rehearse the restore
  before trusting it:
  ```
  # on the VPS, with the server STOPPED:
  NH_PROD_ROOT=/opt/new-haven NH_BACKUP_MODE=local \
    bash scripts/deploy/backup-prod.sh restore <tarball-or-latest>
  # restic mode:
  NH_BACKUP_MODE=restic RESTIC_REPOSITORY=... RESTIC_PASSWORD=... \
    bash scripts/deploy/backup-prod.sh restore latest
  ```
  Also set up the **nightly off-box backup cron** on the VPS (independent of
  deploys; `save-all flush` → snapshot → restic→B2) — the real crash backstop
  per §4b.

## Deferred (not in this pipeline)

Client-pack publishing per channel (Phase 3), Orchard rejoining as the always-on
runner, Forgejo return, pull-based prod, BlueMap render publishing. See spike §6.
