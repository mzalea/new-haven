# New Haven Inventory

Five compact storage actions for New Haven:

- Sort the open container.
- Sort the player's main inventory without touching the hotbar or equipment.
- Stow all eligible items.
- Stow only items already present in the container.
- Take container contents into the player's main inventory.

The client adds controls to compatible container screens. The server validates
the active menu and performs each move, so clients cannot bypass slot rules. The
network channel is optional during rolling updates; controls appear only when the
connected server advertises support.

MIT. Built for NeoForge 21.1.235 / Minecraft 1.21.1 / Java 21.

```sh
./gradlew build
```
