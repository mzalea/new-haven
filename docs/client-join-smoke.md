# Client-join smoke: what it proves and how to run it

This gate starts a real modded client, applies the published beta pack, joins an
isolated server, and checks that the client stays connected. It does not touch the
live beta world or production server.

## Why the launch path changed

Prism 11.0.3's `LaunchController::decideAccount()` requires an authenticated account
even for `--offline`. An account-free cloned profile therefore waits at an invisible
dialog under Xvfb. Waiting longer does not fix that.

The smoke uses Prism's cached Minecraft/NeoForge/LWJGL metadata, libraries, assets,
and Java 21 runtime instead of its GUI. `cljoin-launch.py` runs packwiz explicitly
and invokes the cached ForgeWrapper entry point with an offline `SmokeBot` identity.
It never reads or copies `accounts.json`, launcher settings, saves, or screenshots.
No account/entitlement records are fabricated. Authentication and Prism's account
UI remain outside this test's coverage.

## The checks

1. Take the existing smoke-process lock, then prove the isolated Xvfb + forced
   software-GL surface actually renders (via `glxinfo`) before booting anything —
   the guard now checks whether the isolation surface is usable, not whether an
   interactive client happens to be running. This refuses to run if Xvfb/Mesa's
   `llvmpipe` renderer is missing or broken, so it still fails closed if the
   isolated surface itself is unavailable, but a live interactive session never
   blocks (or is disturbed by) the smoke.
2. Start a resource-capped, offline mirror of the server mod set on loopback.
3. Reflink only allowlisted runtime/client inputs into a disposable clone.
4. Reject clone symlinks that escape the clone; check component versions against
   the verified public pack and verify cached library hashes where supplied.
5. Clear the clone's cached pack hash while preserving packwiz's file inventory.
6. Run packwiz in non-GUI client mode; require the exact expected applied hash.
   Check installed mod bytes against packwiz's inventory and reject unmanaged jars.
7. Launch the actual game under Xvfb/software GL. Require exact-name server-side
   join evidence for `SmokeBot`, then a ten-second dwell and another presence check.
8. Stop/remove the smoke container/network and remove the clone. Cleanup failure
   makes an otherwise successful run fail.

The server uses a cached flat world with worldgen datapacks disabled. This is a
loading/handshake test, not a test of the production world, gameplay acceptance,
Microsoft authentication, or first-time launcher installation.

## Run on Arcturus

Use a clean checkout of the intended candidate. Build the custom jars that its
beta Compose mounts first, or stage the exact already-verified deployed artifacts
into the same paths. Do not point the smoke at an unrelated checkout's jars.

Prerequisites: Docker, Xvfb, Mesa software GL, Python 3.11+, reflink-capable storage,
and the installed `New-Haven-Beta` Prism runtime/cache. The adapter supports the
current Linux x86_64 Minecraft/NeoForge/LWJGL3 component layout; unsupported layouts
fail rather than silently launch a different configuration.

Verify the target beta publication with `scripts/verify-client-pack.py`, supplying
its full source SHA and version, and use its `--emit-pack-sha` output. Then:

```sh
NH_EXPECTED_PACK_SHA256='<verified 64-character pack.toml SHA-256>' \
  bash scripts/ci/client-join-smoke.sh
```

The expected hash is required even for manual runs. If beta advances before
packwiz finishes, the test fails the hash check. Re-pin/re-verify the candidate;
do not replace the expected hash with whatever happens to be cached.

## Promotion commits

`verify-beta-candidate.py` first requires a running, healthy, non-quarantined beta
with a clean GitHub deployment marker. It accepts a production candidate only if
its **complete Git tree equals that deployed beta revision's tree**. This permits
a promotion merge/squash to have a new commit ID without pretending untested
content is equivalent. Merely being descended from beta or having the same pack
version is insufficient.

The production workflow then verifies the public beta pack using that marker's
source SHA, captures its pack hash, builds the candidate, and runs the smoke.
Checkout uses full history so both commits can be resolved. A missing commit,
different tree, bad marker, unhealthy beta, or wrong publication blocks the gate.

`NH_CLIENT_JOIN_SMOKE=off` is still an explicit operator bypass. Normal release
readiness requires it to be on; changing that variable does not deploy anything.
Merge this repair into main and let beta finish before opening a promotion of
the repaired source. Production still changes only after its separate promotion.

After the successful repair runs below, the repository variable was restored to
`on` and read back. Production stayed at `04fb7187`. That setting is live operator
state; check it again before a later promotion.

## Verified repair evidence — September 17, 2026

Three local end-to-end runs passed against beta runtime source
`a5791d8c95cb6969688ed60ab37b035f33ee5139`, using its verified mounted custom jars
and public pack hash:

```text
18ded9b7cbba0f41169e545475f2c7402986305a57e20958e161da7b77fbb0cc
```

The first ran at 18:27–18:28 UTC, the second started at 18:36 UTC, and the final
run followed the installed-mod integrity check. All applied that exact pack,
joined as `SmokeBot`, stayed ten seconds, and completed teardown. These runs used the repair branch's harness
against the existing beta artifacts; they are not evidence of a production deploy
or a future beta publication after this PR merges.
