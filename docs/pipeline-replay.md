# Historical replay of selective delivery

The regression suite replays each commit against its complete parent inventory,
using the pack registrations and metadata at those revisions. This demonstrates
classification; it does not claim a production deployment or a measured new
end-to-end latency.

| Actual change | New route | Work avoided with a valid warm baseline |
| --- | --- | --- |
| `c5c9f45` (#383), bookshelf loot | Repository checks → beta reload → optional production reload | Gradle, client generation/publication, fresh join and restart |
| `51d5bc7` (#384), wooden bucket recipes | Same declarative-data path | Same |
| `9e531c1` (#382), new dye pack registration | Beta candidate → manual production | Unchanged mod builds and unchanged compatibility test |
| `17643e4` (#381), palms/mud worldgen | Beta candidate → manual save-safe restart | Unchanged mod builds; never silently reload worldgen |
| `399fc3b` (#378), slab lighting Java | Core build/GameTests → beta compatibility gate → manual production | Unchanged independently tested mods; prepared client reused at promotion |
| Documentation only | Repository checks | Packaging, publication and all delivery |
| Client config/resource fix | Prepare client → beta join → manual client publication | Minecraft restart |
| Discord bot fix | App checks → manual bot service update | Minecraft build, publication and restart |

The pending-diff regression also includes **unpromoted Java followed by a recipe
fix**: production requires manual delivery of that complete candidate. It does
not infer safety from the most recent commit or beta's newer source marker.

For context, the previous GitHub runs showed:

- Beta run `34712095728`: 8m53 overall, including 149s cache restore and 121s
  cache upload. Run `34714444755`: 1m49 after earlier optimizations.
- Production run `38296527240`: about 7m31; the isolated client join took 86s
  and custom jars were built in both the smoke and production jobs.
- Run `38124334060`: about 29m15 with a 22m45 gap between jobs. The evidence
  does not establish the gap's cause. One runner job removes that handoff.
- Bookshelf beta run `38295751005` attempted 32 pending datapack changes, then
  failed both forward verification and compensation amid existing resource
  errors. Complete runtime baselines, full resource IDs, reviewed unchanged
  errors and retained compensation evidence address that failure pattern.

The new path uploads immutable release bytes before beta and durable beta proof
before any opted-in production data mutation. There are no network cache uploads
or PR-to-main artifact reuse. A sub-90-second warm data path is a target requiring
live canary measurement, not a result established by this replay.
