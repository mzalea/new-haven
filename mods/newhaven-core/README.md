# New Haven Core

Server-side world rules for New Haven — the home for pack behavior that does
not warrant its own mod:

- Seasonal calendar and day-length control (Serene Seasons / Better Days bridge).
- Crops: bonemeal growth-stage cap, offline growth catch-up on chunk load.
- Wildlife: data-driven spawn authority and rulesets, chunk-load repopulation,
  crowd caps, predator/prey tuning, `/repopcal` calibration commands.
- World feel: snow that only sticks in real snow biomes, empty-server
  hibernation, lie-down rest, zombie-reinforcement nerf, night wolf packs.
- Integrations: Open Parties and Claims rules (pacified claimed outposts,
  structure-claim blocklist), diet death reset, Dynamic Trees artifact cleanup,
  thrasher spawn guards, Chunky auto-pause, `/feedback` → GitHub issue outbox.

MIT. Built for NeoForge 21.1.235 / Minecraft 1.21.1 / Java 21.

```sh
./gradlew jar
```
