# Spike: Backpacked → Curios back slot ("backpacked-lite-curios")

Date: 2026-08-17 · Status: spike / not built · Grounded in decompiled Backpacked **3.0.5** (LGPL v2.1) + Curios **9.5.1+1.21.1**

## Question
Can we make the Backpacked backpack live in the Curios **back** slot instead of Backpacked's own
"Equipped Backpacks" menu — by forking/stripping the mod if needed?

## Verdict
**Yes, and a fork is the *clean* path here** (the opposite of the usual "prefer an external addon" advice).
Backpacked funnels "which stack is the equipped backpack" through a **single player-attached accessor**, and
stores all backpack state **on the ItemStack**. Repoint that one accessor at the Curios back slot and open +
render + persistence all follow for free. The "lite" part is deleting the now-redundant equipable-slot menu/economy.

## Why the architecture cooperates

### Storage — state lives on the stack, not the player
- Contents → `DataComponents.CONTAINER` on the stack (`BackpackInventory.loadBackpackContents` / `saveItemsToStack`)
- Cosmetic → `ModDataComponents.COSMETIC_PROPERTIES` on the stack
- Unlocked inv slots / augment bays → `ModDataComponents.UNLOCKABLE_SLOTS` / `UNLOCKABLE_AUGMENT_BAYS` on the stack
- **Only** player-attached data is *which stack is equipped*: `PlayerMixin.backpacked$Inventory` (a `BackpackInventory[]`),
  selected via `ModSyncedDataKeys.SELECTED_BACKPACK`.
- **The choke point:** everything reads the equipped stack through
  `BackpackedInventoryAccess.backpacked$GetBackpackInventory(int)` (impl in `PlayerMixin`) and
  `BackpackHelper.getBackpacks / getBackpackStack / setBackpackStack / equipBackpack`.

### Open — flows through that same accessor
`Keys.KEY_BACKPACK` → `MessageOpenBackpack(-1)` → `ServerPlayHandler.handleOpenBackpack`
→ `getSelectedBackpackIndex` → `BackpackItem.openBackpack(index)` → `backpacked$GetBackpackInventory(index)`
→ `BackpackContainerMenu` built from that `BackpackInventory` (which wraps the stack + its CONTAINER component).
Repoint the accessor → open opens the Curios-slot backpack unchanged.

### Render — free once the accessor moves
`BackpackLayer` is added via a plain `EntityRenderersEvent.AddLayers` (no mixin) and draws from
`ModSyncedDataKeys.COSMETIC_PROPERTIES`, which `BackpackEvents.updateBackpackProperties()` **already syncs from
the equipped stack every tick**. Redefine "equipped stack" = Curios back-slot stack → the existing sync feeds the
existing layer. **Zero render-code changes.**

### Curios side is ready
- Curios 9.5.1 already ships a **`back`** slot type (`data/curios/curios/slots/back.json`, order 80, `curios:tag` validator).
- Curios does **not** assign `back` to the player entity by default → we supply a `data/curios/entities/*.json` granting `back` size 1.
- Item acceptance via `CuriosCapability.ITEM` (`RegisterCapabilitiesEvent`) — register an `ICurioItem` for the backpack
  items with `canEquip = instanceof BackpackItem` and a **no-op render** (Backpacked's own layer draws it; avoid double-render).

## Build plan (fork = `newhaven-backpacked` or trimmed source module)
1. **Stand up the build** — clone Backpacked source, build against MrCrayfish **Framework 0.13.11** (already vendored) +
   optional Controllable. *This is the real friction — the MDK/Gradle setup, not the code.*
2. **Repoint the accessor** — back index 0 with the ItemStack in the player's Curios `back` slot handler:
   `backpacked$GetBackpackInventory(0)`, `getBackpacks`, `equipBackpack`, `setBackpackStack` read/write the Curios slot
   instead of the private `backpacked$Inventory` field. Collapse to single-equip (`maxEquipable=1`, already set in config).
3. **Register slot + capability** — `data/curios/entities` grants player `back:1`; `RegisterCapabilitiesEvent` binds
   `ICurioItem` to the backpack items.
4. **Strip the redundant UI** — remove/disable the "Equipped Backpacks" `ManagementInventory` equipable menu + the
   `[equipable]` unlock economy. Keep the inventory-slot unlock, cosmetics, and augment-bay screens (all stack-side, unaffected).
5. **Right-click to equip** — `BackpackItem.use` already calls `equipBackpack`; point it at the Curios slot so right-click
   stows into the back slot.

## Risks / open items
- **LGPL v2.1**: fork is legal; must keep license + copyright notices and publish the modified source.
- **Build friction**: reproducing Backpacked's Framework-based Gradle build is the main unknown-effort item.
- **Migration**: players who already equipped a backpack via the old store need a one-time move (old attachment → Curios slot),
  or the backpack looks "lost" on upgrade. Beta has live testers → needs a migration pass or a clean-slate note.
- **Update treadmill**: 3.0.5 is a vendored jar (not on Modrinth) → already off the update train; a fork formalizes that.
- **Framework dep stays** — the fork still ships alongside `framework.jar`.

## Effort
Medium. Repoint-the-accessor + slot datapack + capability is small and well-targeted; deleting the equipable UI and
standing up the Framework build are the bulk. Rendering, the risky part in the generic case, is essentially free here.

## Alternative (still valid)
Swap to **Traveler's Backpack** or **Sophisticated Backpacks + Curios addon** for a native back slot with zero fork —
at the cost of Backpacked's cosmetics/augments feel. Only fork because we specifically want to keep those.

## Artifacts
Decompiled 3.0.5 source: `scratchpad/bpk-src/` (CFR 0.152). Curios jar: `~/worktrees/lane-boats/server/to-be-sorted/jars/curios-neoforge-9.5.1+1.21.1.jar`.
