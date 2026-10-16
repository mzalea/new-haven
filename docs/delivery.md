# How we ship

Develop on a task branch, run `mise run check` and the affected
`mise run mod:check <mod>`, then open a PR.

The replacement delivery path is:

```text
PR checks → main builds once → beta deploy + client join → explicit production promotion
```

One `nh-runner` handles the jobs. Main produces an immutable release bundle;
beta and production consume its exact jars. Production is a manual GitHub
Actions action selecting a successful main run, with the client-join and recovery
gates retained. There is no release-branch promotion or dashboard service.

Read [the release guide](release-skeleton.md) for artifact identity, gates,
recovery and host installation, and [development.md](development.md) for local
LAN testing and Omarchy's default Herdr setup.

The replacement is prepared in PR #390. Check [setup-status.md](setup-status.md)
for what is installed and which infrastructure checks remain outstanding. A
passing local test suite is not a claim that delivery services are online.
