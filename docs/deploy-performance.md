# Delivery performance

## Current reuse model

The [selective delivery guide](release-skeleton.md#build-and-client-reuse) owns
reuse requirements. Trusted main artifacts provide verified per-mod build and
GameTest evidence; changed or invalid inputs rebuild. Docs-only successes do not
hide the latest retained shipping baseline. Client preparation follows actual
client inputs, and fresh joins follow exact compatibility changes. Production
consumes the beta-tested archive and proof without rebuilding.

Gradle keeps its daemon and local runner cache; the workflow does not transfer
the whole Gradle cache through Actions. These optimizations preserve verification.
For a fast local loop use [local reload and hot-swap](hot-reload.md).

## Recorded measurements

| Observation | Evidence | Limit |
| --- | --- | --- |
| October 16 production promotion: 3m57s | [setup record](setup-status.md#completed-live-delivery-test), run 38934751907 | Includes publication, safe saves and startup; not warm reload timing. |
| October 16 beta handoff: 46.23s; isolated join: 78.72s | Same setup record, run 38933843872 | One candidate and host state; excludes other workflow phases. |
| September cache and beta optimizations | [legacy measurements](history/deploy-performance-legacy.md) | Retired workflow; its commands, gate descriptions and timing floor do not apply today. |

Warm automatic production data reload timing remains unmeasured in the recorded
proof. Measure queue, checks/build, publication, handoff and join separately,
identifying run, source, change class and cache state. A timing target is not a
reason to remove recovery, public-pack verification or player protection.
