# Death Recovery — Design Brief

Rule: death at sea is recoverable without becoming consequence-free.

## 1. Universal Graves at sea — and a loader problem

**Flag first:** Universal Graves (Patbox) ships for **Fabric/Quilt only** — its GitHub and
Modrinth pages list no NeoForge 1.21.1 build. The baseline as named cannot run on this
pack. **Decision: GraveStone (henkelmax) `neoforge-1.21.1-1.0.37`** — Corail Tombstone
rejected (not on Modrinth for NeoForge 1.21.1; only a client-only "Redrawn" repaint).
GraveStone places the grave at the death point; in deep ocean it lands on the seabed.
No surface-float — the recovery loop is dive-to-grave + Xaero death waypoint (§2).

## 2. Xaero death waypoint

Xaero's Minimap auto-drops a death waypoint at the death coordinates. At sea this *is*
the retrieval path — there are no landmarks over open water. Grave + waypoint already
delivers the full recovery loop: you know where, you must sail back. This is why Better
Respawn is redundant on top: respawning *near* the grave would delete the sail-back,
which is the entire remaining consequence.

## 3. Recommendation

Ship the grave mod alone at launch; keep Better Respawn shelved. The one bad experience
that reopens it: **the boatless slog** — die mid-ocean far from home, respawn at bed,
your boat is gone, and the trip back is a 15+ minute swim racing the grave expiry timer,
possibly dying again en route. If playtests hit that, test Better Respawn (or just raise
expiry to hours) before adding anything.

## 4. Server smoke test

Die at night in deep ocean (drown or drop from a boat), vanilla client on the dedicated
server. Verify: (a) grave position — seafloor vs floating, and whether it's diveable
without water breathing; (b) all items + XP captured, nothing floats away or despawns;
(c) Xaero waypoint appears at the grave, not the respawn point, and survives relog;
(d) retrieval works: sail back, dive, break/claim grave, full inventory returned.
Configure before launch: owner-only protection ON with no expiry (or ≥1h), grave
self-destruct long or off (`drop_items_on_expiration: true` if kept), surface-float
option ON if the seafloor dive at night proves miserable.
