# New Haven Villagers

A deliberately hollow villager mod for the New Haven pack. Villagers are ambient
scenery for now — no economy, no shops, no schedules. It does three things:

- **Arms.** Swaps the vanilla villager renderer for a humanoid rig so villagers
  visibly hold tools (client-only, Guard-Villagers-style geometry).
- **No trading.** Cancels the right-click that opens the vanilla merchant screen,
  so players don't build villager halls expecting an economy we haven't shipped.
- **No iron golems from villagers.** Cancels the golem a group of villagers
  summons, so a villager pen is not an infinite iron farm. Golems built from
  iron blocks and a pumpkin still work.

Villagers still wander, breed, and render normally; they simply can't be traded
with. When real village content lands, this stub is retired.

MIT. Built for NeoForge 21.1.235 / Minecraft 1.21.1 / Java 21.

```
./gradlew jar
```
