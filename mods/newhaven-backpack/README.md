# New Haven Backpack

Moves Backpacked's backpack into the Curios back slot:

- A helper mixin points Backpacked's equipped-backpack lookup at the back slot.
- Backpacks equipped in Backpacked's own slot migrate to the back slot on login.
- Adds a backpack button to the inventory screen.
- The elytra is also worn in the back slot (via the elytraslot mod), so mixins
  keep the elytra out of the chestplate armour slot — the chest stays free for
  real armour.

MIT. Built for NeoForge 21.1.235 / Minecraft 1.21.1 / Java 21.

```sh
./gradlew jar
```
