# Production deployment — September 17, 2026

**Outcome: deployed and verified.** This dated receipt records what was checked;
it is not a claim about future uptime or a standing approval for another deploy.

| Evidence | Result |
|---|---|
| Production promotion | [PR #244](https://github.com/mzalea/new-haven/pull/244), owner merged |
| Production workflow | [Run 35281820281](https://github.com/mzalea/new-haven/actions/runs/35281820281), success at **22:32:57 UTC** |
| Production revision | `e0b9ac10b90c1dc9750febf9ac5ff1f4d63e1108` |
| Tested main/beta revision | `7a5216f990d34310bccfb5e8ef1fbb20049ee9c2` |
| Complete source tree, both revisions | `e4ffb041f5b477ff014f1dbcc33c884133a7ce6e` |
| Client-join gate | Passed in the production workflow before production mutation |
| Fresh backup | Gate passed; `new-haven-prod-deploy-20260917-222638.tar`, 25,563,863,040 bytes; one previous archive retained |
| Minecraft | Healthy, started **22:31:45 UTC**, zero recorded restarts at inspection |
| Server/client provenance | Both markers identify the production revision; no quarantine marker |
| Client artifacts | All 150 indexed public production files fetched and hash-verified; all 7 custom jars match the running container's jars |
| Beta/prod mod publications | No differing mod index entries compared with the tested beta publication |
| Discord sidecar | Running from the new image, started **22:27:54 UTC**, zero recorded restarts at inspection |
| Feedback runtime evidence | Compiled lifecycle entry point present; status and online projection files refreshed within four seconds at inspection |
| Retired features | Quest-definition and Field Guide loading paths absent; feature work preserved separately |

## Artifact receipt

```text
Production pack.toml SHA-256:
41e2660e588166520d34bd77bf79fe9dfb316f191d78419d046ae2c1d07dd3d8

Tested beta pack.toml SHA-256:
b975c2fdf904783273069d49a5e8dca17f08ae947153a9f74ee886f46c4d3d5c

Production/beta Core jar SHA-256:
8366ecfede4a4ef2a6d17228487cfd1f061047198febc5fb89da094c50f1fbe8
```

Different pack root hashes do not by themselves imply different mods; mod
publication entries and custom jar bytes were compared separately. The final
local beta smoke ran at
22:16:25–22:17:51 UTC, applied the `b975c2fd…` pack (including 3D Skin Layers 1.11.3),
joined as `SmokeBot`, stayed ten seconds, and completed teardown. Production then
reran its own required smoke. The older pack's join result was not substituted.

## Pipeline improvements exercised

- [PR #242](https://github.com/mzalea/new-haven/pull/242): parked quests/Field Guide
  and archived stale runtime inputs while leaving progress/player data alone.
- [PR #243](https://github.com/mzalea/new-haven/pull/243): fixed credential-free
  offline client launch and allowed identical-tree promotion merge SHAs.
- [PR #245](https://github.com/mzalea/new-haven/pull/245): removed per-job Gradle
  cache transfers and added verified main-CI reuse for promotion PRs.
- [Promotion CI run 35275010355](https://github.com/mzalea/new-haven/actions/runs/35275010355)
  completed in 15 seconds; release join/backup/handoff checks were retained.

The production promotion was squash-merged. Its one new commit replaces 27 main
commits in ancestry, which explains GitHub's ahead/behind display. Content equality
was verified rather than inferred from that count. No force-push or second deploy
was used to alter the display.

## Limits and acceptance

The automated smoke is an offline loading/handshake check against an isolated
server. It does not establish Microsoft login, production-world gameplay, or a
genuine feedback submission/status/offline-delivery cycle. Fresh projection files
show the producer/consumer are publishing, not that a player received an update.

The backup gate is not a restore drill. Local archive consistency, full recovery
coverage, and off-site disaster recovery remain separate investigations.

The same receipt was recorded on the
[merged PR](https://github.com/mzalea/new-haven/pull/244#issuecomment-5722164388).
For a new release, use [Delivery operations](../delivery-operations.md) and gather
new evidence rather than copying this receipt forward.
