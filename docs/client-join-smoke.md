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

## Release compatibility proof

Build and Beta runs this smoke when the exact compatibility key changes: server
inputs, prepared client payload, loader, pinned image or verifier. An unchanged
key may reuse successful trusted-main proof. There is no supported operator
switch to disable the required proof.

Production downloads the release and its `beta-proof` artifact. It checks source,
tree, run, archive hash, compatibility key, observed beta runtime and public client
hash before delivery. It does not rebuild or repeat an unchanged join.
See [the release contract](release-skeleton.md#build-and-client-reuse).

If beta installed the candidate but its proof failed, the previous receipt stays
in place. A retry requires exact candidate managed files and live datapacks;
health, quarantine, publication and join checks still apply. Do not edit a receipt
to manufacture successful proof. See [incident recovery](delivery-operations.md#incident-recovery).

The [September repair record](history/client-join-repair-2026-09-17.md) preserves
the earlier launch repair and three exact-pack joins; it is not today's promotion
procedure or evidence for a later candidate.
