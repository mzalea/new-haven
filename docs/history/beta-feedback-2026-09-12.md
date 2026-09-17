# Beta field-test feedback — 2026-09-12

> **Historical snapshot.** A dated, point-in-time record kept for provenance. It is **not** live status — query the running system (see [`../delivery-operations.md`](../delivery-operations.md)) before acting on anything here.

Captured from `server/beta/data/events.jsonl` (the `/feedback` outbox). These items
were submitted in-game on beta but **never delivered** — the beta feedback worker
(`server/beta/compose.feedback.yml`, profile `feedback-beta`) was not running, so
nothing reached GitHub Issues and no `feedback-status.json` was written. Preserving
them here in git so they can't be lost. Player: SirZalea (`869df9f2-…`). Times UTC.

| # | Time | Feedback | Maps to |
|---|------|----------|---------|
| 1 | 06:09:48 | "the bird is still gliding us" | bird behavior — #219 tuning / #66 |
| 2 | 06:10:25 | "bird should just not go on our head but try to always stay airborne unless we stop, then it can scout mode for us sometimes or on some command idk when." | bird behavior — #219 tuning / #66 |
| 3 | 06:11:18 | "make dog feeding not breed them because I feed my dogs ALL THE TIME" | **new** — dog feeding UX |
| 4 | 06:12:11 | "dog movement is good, but they are still kinda spazzy like chill then sprint somewhere and back. maybe lower speed slightly to match players speed, and then chill speed when player not going far" | #179 Good Dog pathing |
| 5 | 06:13:23 | "cats, birds, hedgehog, anything tameable should get similar treatment as the dogs with the respawn at bed after death, 3 followers / sit out, and eventually all have improved pathing like wolves but themselves like bird flying/scout." | #178 companions parity |
| 6 | 06:16:47 | "dogs should give you some space still, spread out, and not always be up your butt but move when you move still, and spread out when more than 1" | #179 Good Dog pathing |

(A `"whats up"` test submission at 06:05:31 is omitted.)

## Themes

- **Companion pathing (dogs)** — #179. Movement is close but "spazzy": burst-then-stop.
  Wants speed matched to the player, a calmer chill speed when the player isn't ranging
  far, personal space (don't crowd), and spread-out formation with >1 follower.
- **Bird companion** — #219/#66. Stop the bird gliding onto the player's head; keep it
  airborne while moving; scout mode only when stopped or on command.
- **Dog feeding** — new. Feeding shouldn't trigger breeding (he feeds constantly).
- **Companion parity** — #178. Extend the dog treatment (bed-respawn after death,
  3 active followers / sit-out, wolf-like pathing plus species flavor e.g. bird
  flight/scout) to cats, birds, hedgehogs — all tameables.

## Delivery status

Undelivered as of capture. Routing into the tracker (issue comments / a new dog-feeding
issue) and wiring auto-delivery are tracked in the plan (Part D2/D3) and require an
explicit go before any GitHub writes.
