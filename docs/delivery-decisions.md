# Delivery decisions

These reasons explain current safeguards. Historical commits and runbooks supply
evidence of decisions and reported incidents; they are not fresh runtime proof.
Use [Delivery operations](delivery-operations.md) for today's procedures.

| Decision | Reason and evidence |
| --- | --- |
| Build once; promote tested artifacts | Separate builds and squash histories made source labels insufficient to prove shipped bytes. The October replacement ([97292cb](https://github.com/mzalea/new-haven/commit/97292cbec1ab60270005da31f248c693e01df9b0)) introduced immutable releases; the [release guide](release-skeleton.md) defines archive/proof identities. |
| Keep exact client compatibility proof mandatory | The [September repair](history/client-join-repair-2026-09-17.md) found that Prism's account UI could stall headless smoke. The credential-free launch proves an exact pack can join; successful trusted-main proof can be reused only for the exact compatibility key. Authentication and gameplay remain separate acceptance. |
| Take world backups on demand, retain recovery coverage | Unconditional deployment archives filled the production disk; BlueMap tiles dominated regenerable content. [abbf187](https://github.com/mzalea/new-haven/commit/abbf1871fed663bc515c105a6c0e52b99495d23f) removed per-deploy snapshots and excluded those tiles. [Backup recovery](operations/backup-recovery.md) explains the recovery set, private configuration and drill limits. |
| Queue writes before draining and flushing | The recorded watchdog failures during safe stops showed that dirty chunks in memory were invisible to host IO-pressure checks until queued. [499cfcb](https://github.com/mzalea/new-haven/commit/499cfcb770b296e7b8215eee80d4c37640beb741) added queued save, drain and flush after Chunky pause. Do not simplify the sequence based on an apparently idle disk. |
| Preserve player/world state during feature withdrawal | Quests and Field Guide were deliberately parked outside runtime, with definitions retained separately and player records left intact. [Parked features](parked-reference-features.md) records the boundary; old source presence is not permission to reactivate a feature. |
| Keep local iteration isolated and production data opt-in | Local LAN development avoids turning a fast test loop into shared-server delivery. Complete target-diff classification prevents a later recipe edit from silently carrying unpromoted Java into production. Automatic production reload still requires its separate canary and operator opt-in. |

A previous [documentation consolidation](https://github.com/mzalea/new-haven/commit/8a180c8600df0a73f2c49704630f4da901fa6a3b)
already separated live instructions from history. Maintain that boundary when
behavior changes: update the authoritative procedure, link to rationale, and date
the evidence instead of adding a competing current runbook.

The October 20 research corpus at `/home/michael/Work/new-haven-history/README.md`
provides 412 commit annotations through main `f6776c8`, including remote/tag
supplements. It is a local research aid, not a required checkout dependency.
Its early Git timestamps contain inconsistencies; use ancestry and patches rather
than treating printed dates as a literal day-by-day deployment diary.
