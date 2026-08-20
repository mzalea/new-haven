# New Haven Villagers

A deliberately hollow villager mod for the New Haven pack. Villagers are ambient
scenery for now — no economy, no shops, no schedules. It does two things:

- **Arms.** Swaps the vanilla villager renderer for a humanoid rig so villagers
  visibly hold tools (client-only; reuses the Guard-Villagers-style geometry
  from the hearthfolk mod).
- **No trading.** Cancels the right-click that opens the vanilla merchant screen,
  so players don't build villager halls expecting an economy we haven't shipped.

Villagers still wander, breed, and render normally; they simply can't be traded
with. When real village content lands (see the parked `hearthfolk` mod), this
stub is retired.

MIT. Built for NeoForge 21.1.235 / Minecraft 1.21.1 / Java 21.

```
./gradlew jar
```
