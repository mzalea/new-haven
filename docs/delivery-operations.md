# Delivery operations

The active design is documented in [release-skeleton.md](release-skeleton.md).
The old multi-runner/release-branch choreography is retired by the replacement
PR; its prior implementation remains available in Git history.

## Normal release

1. Develop using `mise run check` and `mise run mod:check <mod>`.
2. Open and review a task PR. Merge to main after checks pass.
3. **Build and Beta** builds a release once, deploys those artifacts to beta and
   proves the public client can join. Wait for the entire run to succeed.
4. In Actions, run **Promote tested release** from main. Supply that successful
   main run ID and the confirmation `deploy-production`.
5. Review the production job's recovery, client-join, publication and health
   checks. A red or unrunnable gate blocks delivery.

CLI equivalent for an explicitly authorized production decision:

```sh
gh workflow run promote.yml --ref main -f run_id=RUN_ID -f confirm=deploy-production
```

That command is not part of local setup. It touches production. There is no
`release/prod` branch update and no manual client-only publication path.

## Recovery and observation

Use Actions logs and `journalctl -u new-haven-runner.service` for automation.
Use `docker logs new-haven-beta` or SSH production logs for runtime diagnosis.
Inspect `.newhaven-deploy.json` and `.newhaven-handoff-failure.json` under the
appropriate server data directory. Do not treat stale marker files as proof of
current health; check the actual container and public pack.

An interrupted stopped handoff remains quarantined. Inspect it before retrying;
the prior runtime capture is preserved across a quarantined rerun. Runtime
rollback restores repository inputs and the corresponding client, never the
world. Redeploy a retained known-good artifact to beta before production accepts
it. Artifacts expire after 30 days unless retained separately.

See [operations/backup-recovery.md](operations/backup-recovery.md) for world
recovery. Production promotion validates an existing recovery archive; it does
not take a new world snapshot during downtime.
