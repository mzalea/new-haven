# Client-join repair — September 17, 2026

Historical repair evidence and then-current promotion procedure follow. The old
bypass variable and production rebuild path are retired; use the
[current smoke guide](../client-join-smoke.md).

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
