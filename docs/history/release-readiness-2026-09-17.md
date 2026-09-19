# Release readiness — September 17, 2026

> **Historical snapshot.** A dated, point-in-time record kept for provenance. It is **not** live status — query the running system (see [`../delivery-operations.md`](../delivery-operations.md)) before acting on anything here.

**Current result: quests/guide removal is live on beta; the client-join hurdle is
repaired (three real isolated joins passed, gate restored to `on`). No production
promotion was performed; the feedback lifecycle's live acceptance remains
unverified.**

## Latest update: client-join hurdle repaired

The `fix/client-join-headless` repair passed three real isolated client-join runs
against deployed beta `a5791d8c`, with pack SHA-256
`18ded9b7cbba0f41169e545475f2c7402986305a57e20958e161da7b77fbb0cc`.
The final run also verified all installed mod hashes against the packwiz inventory.
Each run joined as `SmokeBot`, stayed ten seconds, and completed teardown.

The cause was Prism's account dialog, even with `--offline`. The repaired gate uses
a disposable copy of Prism's cached runtime and explicitly runs packwiz plus the
offline Minecraft entry point, without account credentials. It does not prove
Microsoft login, GUI behavior, or gameplay acceptance. See
[the smoke runbook](client-join-smoke.md) for its exact contract and limitations.

The production candidate check now permits a different merge SHA only if its
complete Git tree equals the clean, healthy deployed beta revision's tree. It
still verifies the exact beta client publication before the smoke.

`NH_CLIENT_JOIN_SMOKE` was restored to `on` and read back. The pre-deploy backup
setting is also on. Production remains healthy at `04fb7187`, with unchanged
September 5 Minecraft/bot start times and 105 GiB free at preflight.

**Next boundary:** review/merge the repair into main, let beta complete, then
re-pin/recheck that final candidate before preparing production promotion. No
production branch update, deployment, or publication was performed. The earlier
missing-join and merge-SHA findings below are superseded by this evidence; the
feedback lifecycle's live acceptance remains an explicitly unverified release
condition. Quests and the Field Guide were removed by merged PR #242.

## Earlier investigation record

**Result: HOLD. Pre-merge checks ran; this candidate is not yet merge-ready.**
(Superseded by the client-join repair above.)

No production-promotion PR was opened. No production branch update, deployment,
restart, backup, publication, or configuration change was performed.

## Post-merge verification — approximately 05:52 UTC

Michael squash-merged PR #242 at 05:39:03 UTC as
`824497691f0224ccfd59745840c4b0f7c244ac72`. Its tree is identical to reviewed PR
commit `3b53d3c7`. [Beta run 35186570020](https://github.com/mzalea/new-haven/actions/runs/35186570020)
completed successfully.

A concurrent docs/ignore-only commit then advanced main/beta to
`a5791d8c95cb6969688ed60ab37b035f33ee5139`, with
[CI 35187183068](https://github.com/mzalea/new-haven/actions/runs/35187183068) and
[beta deployment 35187183098](https://github.com/mzalea/new-haven/actions/runs/35187183098)
both successful. There is no change between those two revisions under mods,
server, scripts, workflows, pack, or client. The original main CI run was
superseded/cancelled; it is not being reported as a successful run.

Verified on beta:

- Healthy container, zero restarts after deployment; marker matches `a5791d8c`.
- No FTB/Patchouli jars, quest-definition path, Field Guide datapack, or associated
  mounts remain in the inspected loading locations.
- Archive `.newhaven-parked/reference-content/handoff-bucbjc7o` contains 6 quest
  definition files, 17 guide files, and all 4 retired dependency jars.
- Quest progress (1 file), teams (2 files), and player data (3 files) remain
  present. This is presence evidence, not a before/after byte comparison of live
  saves. No firsts ledger was found; there is no baseline proving one existed.
- All 150 public indexed files and 7 custom jars were hash-verified after the
  removal deployment. The later docs-only deployment retains the same pack hash.
- 3,191 staged source files matched; 3,126 configured live datapack files matched
  with no stale extras. The earlier Field Guide drift is gone.

Current beta pack SHA-256:
`18ded9b7cbba0f41169e545475f2c7402986305a57e20958e161da7b77fbb0cc`.
Index SHA-256:
`00fae88e91ff6235932c9c7b5b0a1002a6083cd0e68ab826bcd52ff761148884`.
Mounted/public Core jar SHA-256:
`8366ecfede4a4ef2a6d17228487cfd1f061047198febc5fb89da094c50f1fbe8`.

### Client-join attempt: failed before a game client joined

The desktop was free, so the existing smoke script ran using the exact verified
beta jars in the isolated source checkout and the pack hash above. Its isolated
offline server became RCON-ready. Prism started in the cloned profile, reported
that the intentionally excluded `accounts.json` was absent, and did not launch a
client that joined within the 420-second limit. The script exited nonzero. This
is missing compatibility evidence, not a demonstrated mod-handshake mismatch.
The exact launcher failure still needs diagnosis; do not infer that copying
production account credentials into the clone is an approved fix.

Cleanup completed, and follow-up checks found no smoke container, network, or
clone process. Real beta remained healthy. Production remains on `04fb7187`,
healthy with unchanged September 5 Minecraft/bot start times. The workflow join
override remains `off`; no override or block was changed.

**Next action:** repair the isolated Prism launch path and repeat join/hash/dwell
verification against a newly pinned current beta revision. Quest/guide acceptance
is out of release scope. The earlier feedback acceptance and promotion-SHA
contract questions remain separate pre-production conditions.

## Earlier preparation and scope decision

**Scope update:** Michael subsequently removed quests and the Field Guide from
this release. Their earlier acceptance/hold findings below are historical, not
requests to finish those features for release. The removal is prepared in
[PR #242](https://github.com/mzalea/new-haven/pull/242), commit `3b53d3c7`, on
`fix/park-quests-and-field-guide`; the original implementation is preserved on
`feature/quests-and-field-guide` at `fac7467d`. Resume readiness against the removal
revision once reviewed/deployed to beta, checking that the features are absent
and existing progress is preserved. The original candidate receipt is not proof
for that new revision.

Removal verification: all six deployable custom mods built; Core unit tests and
39 GameTests passed; Create track-support integration passed; 155 Python tests
passed; a locally generated beta client pack contains no FTB/Patchouli mods or
quest/guide files in Core. At that handoff, live migration and a new client join
remained post-merge checks. The PR was left unmerged for Michael; production was
not advanced. The post-merge evidence above supersedes that beta status.
The complete PR CI suite also passed:
[run 35184933201](https://github.com/mzalea/new-haven/actions/runs/35184933201).

This is the execution record for the [delivery runbook](../delivery-operations.md),
not a standing approval. Evidence was collected beginning at 04:47 UTC. Recheck
the pinned revisions and runtime identity when resuming.

Final read-only check at **04:54:53 UTC**: main and prod refs still matched the
candidate/base below; both production container start times were unchanged and
both reported zero restarts.

## Candidate and stop boundary

| Item | Value |
|---|---|
| Candidate | `fac7467d6dc9cbd2680a1087e84e06e9c706f2b3` |
| Production base | `04fb71875ec795502eeabe622e4f5f05f6f43520` |
| GitHub comparison | Ahead by 23 commits, behind by zero; fast-forward ancestry |
| Version | `0.4.0-midsummer.1` in both channels; use SHA/hash for identity |
| CI | [35182834586](https://github.com/mzalea/new-haven/actions/runs/35182834586), success |
| Latest full beta deployment | [35183144514](https://github.com/mzalea/new-haven/actions/runs/35183144514), manual dispatch, success |
| Production deployment | [33981740527](https://github.com/mzalea/new-haven/actions/runs/33981740527), September 5 |
| Test checkout | Detached, clean candidate at `/tmp/opencode/new-haven-readiness-fac7467d` |

The earlier investigation's 56-commit comparison is historical: current main
history differs. This run used the exact candidate above, not the old local
feature branch or its uncommitted documentation/gameplay changes.

**Stop before merge:** advancing `release/prod` starts production deployment.
Do not merge a promotion PR, push that ref, click dashboard Promote, run the
empty-window promotion script, or dispatch publication/recovery as part of this
preparation. Repository variables and operator blocks were left unchanged.

## Checks completed

| Check | Result and boundary |
|---|---|
| Candidate CI | Passed, including Core build/GameTests and pinned Create track-support integration; dashboard job passed |
| Custom-mod manifest | Passed: 8 entries |
| Beta/prod Compose mirror | Passed with declared environment differences and feature hold |
| Compose parse | Both files passed `config --no-env-resolution --no-interpolate --quiet`; does not validate secret values or start containers |
| Datapacks | 1,346 JSON files and 29 `pack.mcmeta` files validated |
| Generated modlists | In sync |
| Python script tests | 225 passed in the isolated candidate checkout |
| Discord bot | Typecheck, 106 tests, and production TypeScript build passed; no bot process started |
| Bot dependency audit | Production-only audit: zero findings; full install reported five dev-toolchain findings |
| Beta public publication | Marker source/version/pack hash and index hash verified |
| Beta indexed files | All 154 hosted index entries downloaded and hash-verified |
| Beta custom jars | All 7 client-shipped custom jars hashed inside the container and matched public pack bytes |
| Beta staged inputs | 3,197 candidate source files matched permanent beta staging inputs |
| Beta live datapacks | Compared 3,128 candidate files in configured directory packs; found 15 extra legacy Field Guide files, detailed below |
| Retained production assets | 2 worldgen zips, 4 vendored jars, and the prebuilt Trees jar matched candidate hashes |
| Production health | Minecraft healthy, zero restarts, started September 5; bot running since September 5 |
| Production provenance | Server and public client still identify `04fb7187`; no quarantine marker |
| Preserved prod state | Required server/bot env files and bot SQLite exist; contents were not read |
| Storage | 105 GiB available on the production filesystem at inspection |
| Deployment sync dry run | Checksum-based `rsync -acni --delete --exclude='ftbquests/quests/'` for the three managed trees; no writes |
| Backup preflight | Backup toggle on, local mode; two existing September 5 archives, approximately 24.6 GB each |

The dry run showed 27 content additions/changes: three config files plus Field
Guide staging files, trial-vault loot, limestone-unification files, and fishing
treasure content. No deletions were reported. Timestamp-only entries were not
counted as content changes. The Field Guide staging files are synced to the VPS
but intentionally not mounted/listed in prod's `DATAPACKS`.

The Python tests print an intentional quarantine message while testing failure
handling against stubs. That output did not quarantine a live server.

### Artifact receipt

Beta `pack.toml` SHA-256:

```text
f6e89509549ed4bc88a4521e66cf4baf1fc58af8d573b3740c9c4715e01b97b4
```

Beta index SHA-256:

```text
fc62427f069dbc273810f9fa638f852c4782e2af52974f612db4e0f07ad82fc4
```

These hashes matched both at the beginning and end of the publication audit.
The server marker still matched the candidate at audit completion.

| Mounted custom artifact | SHA-256, equal to public beta jar |
|---|---|
| Core | `96477d4857837484984bf860f26966d5c7bbe8255938f4c264d947ad9972a452` |
| Tempo | `b9419cac232ae1f89ea872eacf0c703032f67a66d16eeeb603621cdc05f92500` |
| Good Dog | `f1e90fe44bf802b5b2a62fe15c17953cc23676ac0007512d0294fe85fbfe7446` |
| Backpack | `19558e59a7361de30271006484b3d751de25796ca2f361b61167940d03ab30ed` |
| Villagers | `f2d03b6ae8d1fe75fff7ecbbded9f34c581c6e8053f2fa0c1d5950f976258f8c` |
| Inventory | `aec550d44ab4b122fe276acd3de4d03f4ee2ff9d823095efb9125e049074fbb6` |
| Trees | `8175f84258801632ffa3d3b735f60795e0fc9e57a36912422989e0cf224f4802` |

Limit: hashed `.pw.toml` descriptors do not prove their external download payloads
were downloaded or loaded. Third-party handshake compatibility still needs the
join test. Staged config equality is not a claim that every generated runtime
config is byte-identical or loaded. Production will rebuild its jars later.

## Blockers and unresolved release conditions

### 1. Exact-candidate join proof is missing

**Evidence:** an interactive Prism Minecraft client was running on Arcturus at
both checks. `client-join-smoke.sh` explicitly refuses to run in that condition.
No attempt was made to terminate or bypass the user's client. The production
workflow variable remains `NH_CLIENT_JOIN_SMOKE=off`.

**Owner / next action:** Michael closes the interactive game when convenient;
the delivery maintainer builds the candidate's required jars in the isolated
checkout and runs the smoke with the verified pack hash above. Retain join,
10-second dwell, and cleanup evidence. Decide the override policy before release;
this run did not enable or approve bypassing the gate.

### 2. The production quest hold preserves an input that the new mount can load

**Observed on the VPS:**

- `/opt/new-haven/pack/config/ftbquests/quests/chapters` contains
  `ocean.snbt`, `cooking_growing.snbt`, `server_quests.snbt`, `engineering.snbt`,
  and `fishing.snbt`.
- No `.snbt` chapter files were found in the inspected runtime chapter directory.
- Candidate Compose adds `../pack/config/ftbquests:/config/ftbquests:ro`.
- The workflow's quest exclusion preserves the old source files. Disabling the
  explicit quest mirror does not disable the container's config-copy input.

**Inference to resolve before merge:** the new mount can feed legacy quest
definitions into runtime despite withholding the new definitions. This is not a
claim that production was changed or that a resulting quest UI was observed.

**Owner / next action:** the release owner confirms intended quest behavior.
Recommendation: make the hold prevent unintended quest activation at the mount/
startup-copy boundary, then verify against the retained legacy input in isolation.
Do not delete existing player/quest state as a shortcut. If legacy activation is
intentional, document and test that behavior rather than calling it unchanged.

### 3. Beta's live Field Guide data is not a clean candidate tree

**Observed:** 15 files remain beneath
`server/beta/data/world/datapacks/newhaven_field_guide/data/newhaven/patchouli_books/field_guide/`
that are absent from the candidate datapack:

- `book.json`;
- five category files: companions, crops_and_seasons, farm_animals,
  first_arrival, and the_rails;
- nine entry files covering birds, dogs, crop seasons, growth timing, breeding,
  produce, commands, rest/calendar, and first train.

The candidate supplies its book in the Core jar instead. The staged datapack
matches source; persistent-world startup copying left the old files behind.

**Owner / next action:** the delivery maintainer makes the beta managed-datapack
cleanup reproducible and rechecks the affected behavior on clean candidate data.
The strongest reason this may not block unrelated production features is that the
Field Guide recipe is held off prod and no corresponding prod live datapack was
found. It still prevents calling beta a fully clean representation of this source.

### 4. Live feedback lifecycle acceptance is still missing

Bot tests and build passed, but beta has no running feedback consumer. Existing
[issue #229](https://github.com/mzalea/new-haven/issues/229) records the unavailable
status projection. No genuine submission/status/offline-delivery acceptance was
established for this candidate.

**Owner / next action:** the feedback/release owner arranges the isolated beta
consumer and player verification, or explicitly scopes the unverified behavior
out of the release. Unit tests alone do not establish live credential, cursor,
projection, or FIFO delivery.

## Other findings, not hidden passes

- `git diff --check 04fb7187 fac7467d` failed on CRLF/trailing-whitespace reports
  in the bundled `OpenSans-LICENSE.txt`. This is release hygiene, not an observed
  runtime fault. Normalize line endings in a reviewed change while preserving
  license text, or record the intentional third-party-file exception.
- No fresh production backup ran: the backup script stops the bot briefly and
  sends a world-save command, outside this no-production-mutation run. The
  deployment workflow must still take its mandatory snapshot at release time.
  No restore drill or off-site backup proof was established.
- No empty-server window was reserved. It must be rechecked when Michael chooses
  to release, not treated as a durable fact from this preparation.
- Current candidate is broader than its last docs commit: it includes Core chat/
  calendar presentation, client font, feedback lifecycle, rail support, dependency
  and config changes, and loot/limestone data. Good Dog source has no net change
  against prod after the pet-feature revert, although the manifest now includes
  its jar on clients. Acceptance should follow net changes, not commit titles alone.

## Resume checklist — stop at the human merge

1. Reconfirm production is still at the recorded base. Select a new pinned
   candidate if fixes have landed; never quietly replace the candidate in this record.
2. Resolve the quest hold behavior and beta stale-data finding in reviewable
   changes. Re-run affected checks and deploy the repaired candidate to beta.
3. When the desktop is free, build the candidate jars and prove exact-pack join
   and dwell. Re-verify the public pack hash immediately before the test.
4. Record acceptance for net player-facing changes, including feedback lifecycle,
   or an explicit release-scope decision. Keep Field Guide/new quest holds intact
   unless their owner changes that decision.
5. Refresh server/client/artifact evidence, production preflight, and GitHub checks.
6. Choose a promotion mechanism that preserves the identity contract. An ordinary
   GitHub merge/squash creates a new SHA; the enabled smoke gate currently compares
   beta's source SHA to the production workflow SHA exactly. Do not promise that
   a merge-created SHA is already beta-verified, or solve that by disabling the gate.
   Resolve this before presenting a promotion PR as ready.
7. If all gates are satisfied, prepare a pinned promotion PR with the net scope,
   evidence, holds, and known limits. Leave it unmerged, without auto-merge.
8. **Stop and hand the merge decision to Michael.** Merging into `release/prod`
   triggers the real backup/publication/restart. This run grants no approval for it.

Temporary audit helpers remain at `/tmp/opencode/new-haven-readiness-audit.py`
and `/tmp/opencode/new-haven-prod-retained-audit.py`. They inspect whitelisted
artifact/content paths and do not write to either server. `/tmp` is not durable;
the receipts and findings above are the persistent handoff. Recreate the isolated
checkout/helpers if needed rather than running checks against a dirty runtime tree.
