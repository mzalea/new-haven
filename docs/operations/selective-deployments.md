# Selective deployments

The beta/prod workflows run `scripts/deploy/selective-deploy.py`. It compares the
candidate's component inputs with **last successful applied receipts**, not a push
diff. Receipts live beside the world at `.newhaven-components.json`.

| Changed inputs | Action |
| --- | --- |
| Bot source/build/service | Build and replace only `discord-bot`; preserve private config and SQLite |
| Client pins/config/resources/version | Generate, join-test and publish only that client channel |
| Vetted data in an existing pack | Back up affected files and verify `/reload`; players stay connected |
| Mods, Minecraft service/config, worldgen, pack lifecycle, unknown data | Save-safe Minecraft restart |
| Docs/dashboard/CI-only source | Advance evaluated release; preserve each component's applied SHA |

Mixed changes combine actions. Restart absorbs reload. Only existing recipes,
loot tables, predicates and non-function tags qualify for this initial reload
allowlist. Unclassified runtime paths/Compose structures fail explicitly.

## Production restart hold

Push-triggered production runs have **no restart approval**. A plan needing a
Minecraft stop/start fails with `HOLD` before builds, runtime staging or client
publication. The target independently enforces the same exact-SHA check.

After owner approval, dispatch **Deploy Prod** on `release/prod` with
`approved_restart_sha` set to that full commit SHA. Leave it blank while the
current production restart hold applies. Approval for a different SHA is rejected.
Both channels require an empty server before and after the restart countdown;
unknown/unreachable counts refuse the restart and preserve the running server.

The first component-managed deployment has no trusted component receipt and
therefore bootstraps through a full handoff. **The first production rollout is
restart-dependent and is held.** Do not invent receipts to turn it into a no-op.

World snapshots default to `none`. `world_snapshot=stopped` explicitly requests a
production snapshot after save-safe stop. It requires the separate backup-coverage
implementation; otherwise it refuses before stop. Affected runtime files and bot
SQLite recovery copies are retained independently of full-world snapshots.

## Read-only plans

From an exact candidate checkout (the coordinator uses committed `HEAD`):

```sh
python3 scripts/deploy/selective-deploy.py beta \
  --root /home/michael/projects/new-haven
python3 scripts/deploy/selective-deploy.py prod \
  --root /opt/new-haven --host mzalea-mc
```

Without `--execute`, these only read deployment evidence and print the plan.
`--output PATH` saves the complete plan. For production execution the coordinator
also needs `--beta-root` and healthy compatible beta evidence.

## Transaction and failure contract

- A channel lock spans planning, generation, join proof, publication and execution.
- A persistent target process holds `.newhaven-runtime.lock` through the public
  client handoff. Legacy entry points share that lock and refuse component-managed
  runtimes so they cannot leave stale component receipts.
- Candidate files are archived from the exact Git commit and uploaded under
  `.newhaven-staging/<sha>-<id>`, outside active mounts. Source and jar digests are
  checked before mutation. Unchanged jars are reused only with applied byte hashes.
- Stop/save occurs before changing active Minecraft inputs or activating a
  restart-dependent client. Startup health and mounted custom-jar hashes must pass
  before server/data/client success is recorded.
- A failed or disconnected restart transaction retains durable quarantine and
  recovery inputs. Never start the previous server against a newly published pack.
- Reload/bot/client-only mutation is marked uncertain before it starts. A failure
  followed by a source revert still requires repair. Uncertain data requires a
  full restart, so production's hold applies rather than silently claiming success.
- Each successful component is recorded separately. A later bot failure does not
  undo a verified server/client success; a new plan selects the unfinished work.
- `evaluated_source` is present only when all requested component inputs are
  satisfied. Dashboard, CI/promotion, client recovery and feedback readers understand
  component provenance while retaining legacy marker compatibility.

Staging/recovery directories are private and ignored by Git. They are deliberately
retained for diagnosis; remove superseded stages only after confirming that no
failed transaction needs them. They can contain private SQLite recovery data.

## Client reproducibility and isolated join proof

`client/pack-seed.toml` pins the public configuration seed. Client-only mods,
dependencies, shaders and shared server mods use exact Modrinth version IDs.
`verify-client-pins.py` rejects implicit dependency additions, missing entries,
version drift and a seed whose Minecraft/NeoForge version differs from Compose.

The normal coordinator verifies an immutable staged publication and runs the
existing disposable join harness before touching the target. For a local draft,
generate with `publish-client-pack.sh --channel beta --dry-run`, then:

```sh
python3 scripts/ci/check-generated-client.py --pack client/modpack-beta
```

This serves only that generated pack on a temporary loopback endpoint and tests an
isolated offline client against a disposable server. It does not publish a pack,
restart permanent beta, or connect to production. The desktop-client safeguard
remains in force.

## Held operator work

- Production stop/start, restart-dependent client activation and an actual stopped
  production backup/restore drill require the owner's release of the hold.
- Feedback intake still requires the owner to provide the Issues token privately.
  Bot readiness alone does not prove intake; use a genuine player submission after
  configuration, never a fabricated feedback event.
- Manual client recovery reuses the retained publication from public Git history,
  including legacy releases predating the pin file. Component-managed recovery
  also requires the exact applied pack hash; it never rebuilds unknown client bytes.
- Quarantined restart recovery requires inspection of the retained plan, client
  identity, rollback files and failure marker. Automatic rollback is deliberately
  not offered: returning an old server against a new client is unsafe.

### Forward recovery of a quarantined handoff

After repairing the cause (or testing a corrected candidate in beta), explicitly
dispatch the appropriate deployment with `recover_quarantine=true`. Production
still requires `approved_restart_sha` for the candidate and remains held until
the owner provides it. The quarantined server must already be stopped; recovery
does not bypass unknown player counts or stop a live server implicitly.

The equivalent coordinator option is `--recover`. It requires a valid quarantine
receipt, rebuilds/retests the server/client pair, includes packs introduced by the
failed candidate when reconciling managed data, and clears quarantine only after
verified startup and applied receipts. Bot changes still follow their own applied
state. Recovery can use a corrected revision rather than being trapped on a broken
candidate. It never edits receipts to manufacture success.

Publication checks bind the expected pack hash as well as source SHA, so retrying
a source revision cannot accept a stale Pages response with different bytes.
