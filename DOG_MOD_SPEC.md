# Good Dog — Spec v0.2 (working title)

A NeoForge 1.21.1 mod that turns tamed vanilla wolves into trainable companions.
Dogs earn XP by adventuring with you, level up, and spend skill points in a
simple three-branch skill tree — Jedi: Fallen Order style. No classes, no
professions: every dog starts the same and becomes what you train it to be.

---

## 1. Design pillars

1. **Vanilla wolf, upgraded.** No custom entity, no custom model. We attach data
   and AI goals to `net.minecraft.world.entity.animal.Wolf`. Vanilla taming,
   breeding, collars, and 1.20.5+ wolf variants/armor all keep working.
2. **Simple tree.** Three branches, ~6 nodes each, mostly linear within a
   branch (Fallen Order style: earlier node unlocks the next). A maxed dog is
   possible but takes real play time — specialization comes from what you
   unlock first, not from a locked-in class.
3. **Family server friendly.** Everything readable at a glance: particles,
   sounds, and collar bandana color show what a dog can do. No text walls.
4. **Server-authoritative.** All XP, levels, and skills live on the server;
   the client GUI is just a view. Works in multiplayer from day one.
5. **Buildable in phases.** Each phase compiles, runs, and is fun on its own.

## 2. Non-goals (v1)

- No DTN dependency or DTN-style outfit/food systems.
- No custom dog models or GeckoLib.
- No dog inventory GUI (saddlebags deferred to v2).
- No commands beyond a couple of admin/debug ones.

---

## 3. Core loop

```
Tame wolf (vanilla)  →  dog earns Dog XP by doing stuff near you
                     →  level up (max level 15, chime + particles)
                     →  each level grants 1 Skill Point
                     →  sneak + right-click dog with empty hand → Training screen
                     →  spend points on skill nodes
```

### 3.1 Dog XP sources (server-side events)

| Source | XP | Notes |
|---|---|---|
| Dog kills a hostile mob | 8 | |
| Owner kills a hostile mob within 16 blocks of dog | 3 | "watching and learning" |
| Owner harvests a mature crop within 12 blocks | 1 | cap 40/day per dog |
| Owner catches a fish within 12 blocks | 2 | |
| Owner mines an ore block within 12 blocks | 1 | cap 40/day per dog |
| Owner feeds dog a cooked meat / (if FD loaded) FD meal | 5 | 5-min cooldown |
| Dog survives a raid/night with owner (dawn tick check) | 10 | optional, Phase 4 |

XP-to-level curve: `xpForLevel(n) = 25 + 15 * (n - 1)` (roughly 25, 40, 55…).
Total to level 15 ≈ 1,950 XP — a few play sessions per dog. All values in a
server config.

### 3.2 Feedback

- Level up: `PLAYER_LEVELUP` sound at higher pitch + happy particles + brief
  green name flash.
- Unspent points: small periodic sparkle above the dog (toggleable client
  config) so kids notice.
- Bandana overlay texture on the collar tints toward the branch with the most
  points spent (green = Homestead, brown = Wilds, red = Guardian). Pure
  cosmetic render layer.

---

## 4. The skill tree

Three branches, mostly linear. Node costs are 1 point unless noted. A node
requires the node above it in the same branch (arrows below).

### Branch A — HOMESTEAD (green) · the Farmer/Fisherman/Baker vibe

| # | Node | Effect |
|---|---|---|
| A1 | **Crop Warden** | Dog scares rabbits, foxes, and (config list) crop-griefing mobs away from farmland within 16 blocks while standing/sitting near it. |
| A2 | **Shepherd** | While owner holds wheat/seeds/a lead, dog gently herds nearby cows/sheep/pigs/chickens toward the owner. |
| A3 | **Forager's Nose** | Every 3 min (cooldown), dog sniffs and emits a particle trail toward the nearest berry bush, beehive, or sweet-berry/sugar-cane cluster within 48 blocks. |
| A4 | **Fetch the Catch** | When owner's fishing bobber hooks an item, dog swims out, grabs it, and returns it to the owner (item goes straight to owner or drops at feet). |
| A5 | **Clam Digger** | On beach/river sand, dog occasionally digs (loot table: clams→pearl-ish loot, kelp, junk, rare treasure). 5-min cooldown, must be told to "dig" via sneak-interact while on sand. |
| A6 (2 pts) | **Hearth Hound** | While the dog is sitting, owner + players within 8 blocks slowly regen (Regeneration I pulse every 10s) when their hunger is high. Cozy campfire dog. |

### Branch B — WILDS (brown) · the Hunter/Miner/Adventurer vibe

| # | Node | Effect |
|---|---|---|
| B1 | **Keen Ears** | Dog growls and faces toward hostile mobs within 24 blocks, including through walls (no glow yet, just the tell). |
| B2 | **Point!** | Active, 60s cooldown: hostile mobs within 32 blocks get the Glowing effect for 8s. Triggered when owner sneaks and looks at the dog for 1s (or via whistle item, Phase 4). |
| B3 | **Retriever** | Dog picks up item drops from mobs the owner kills within 16 blocks and delivers them to the owner. |
| B4 | **Ore Sniffer** | Every 3 min, dog sniffs toward the nearest exposed-or-buried ore (config-ranked list, iron+ by default) within 24 blocks — particle trail + excited digging animation at the spot above it. |
| B5 | **Danger Sense** | Dog whines and backs up when there is lava, a fall >10 blocks, or powder snow within 6 blocks of the owner's facing path. Also refuses to path into it. |
| B6 (2 pts) | **Homeward** | Active: sneak-interact menu option "Lead me home" — dog paths toward owner's bed/respawn point (same dimension), waiting for the owner to keep up. Cancels on sit. |

### Branch C — GUARDIAN (red) · the Fighter/Builder/Mad-Scientist vibe

| # | Node | Effect |
|---|---|---|
| C1 | **Thick Fur** | +4 max health, +2 armor. |
| C2 | **Taunt** | Mobs targeting the owner within 12 blocks switch target to the dog for 6s when the owner drops below 50% HP (15s cooldown). Dog gains brief Resistance during it. |
| C3 | **Lunge** | Dog's first hit on a target it hasn't hit in 10s is a leap attack: +50% damage and small knockback. |
| C4 | **Battle Harness** | Dog armor (vanilla wolf armor item) is 50% more effective and doesn't take durability from environmental damage. |
| C5 | **Tidy Up** | Dog hoovers nearby item drops (8 blocks) and holds up to a stack in its mouth-slot buffer; sneak-interact "Give" returns them. (Builder's cleanup dog — the lightweight version of saddlebags.) |
| C6 (2 pts) | **Lab Partner** | Dog vacuums XP orbs within 8 blocks into an internal tank (cap 30 levels' worth). Petting the dog (sneak-interact "Collect XP") transfers it to the owner. Any potion effect applied to the dog is mirrored to the owner at half duration (Mad Scientist crossover). |

Total nodes: 18. Total cost: 21 points vs. 15 available — even a maxed-level
dog can't have everything, so different family dogs stay different. A
**Retraining Biscuit** (craftable, moderately expensive: bone + gold ingot +
cake?) resets a dog's points.

---

## 5. UX details

- **Open the Training screen:** sneak + right-click your own tamed wolf with an
  empty hand. (Normal right-click keeps vanilla sit/stand.)
- **Training screen layout:** dog name + level + XP bar top; three vertical
  columns of nodes below (icons + 1-line tooltip); points remaining
  bottom-right; a small "actions" row for active abilities the dog has
  (Dig / Point / Lead me home / Give items / Collect XP) so actives are
  discoverable in one place.
- Actives can also trigger contextually as described per-node; the menu is the
  guaranteed path.
- Everything localized via lang file; keep strings short and kid-readable.

---

## 6. Technical architecture (NeoForge 1.21.1)

- **Mod id:** `gooddog`. Java 21. NeoForge 21.1.x (pin latest stable), Parchment mappings.
- **State:** NeoForge **data attachment** on the Wolf entity:
  `DogTraining { int xp, int level, int unspentPoints, Set<ResourceLocation> unlockedSkills, long cooldowns... }`
  registered via `AttachmentType` with codec serialization → survives save/load
  and works on vanilla wolves already in the world.
- **Skills as a registry:** small `Skill` record (id, branch, cost, prereq,
  icon) in a static registry/enum for v1. Effects implemented as:
  - AI goals added/removed on the wolf when a skill toggles (listen to
    `EntityJoinLevelEvent` for wolves; a helper `SkillGoalManager.sync(wolf)`
    re-applies goals after load or unlock).
  - Event handlers (e.g., owner-kill XP, bobber fetch, taunt trigger) that
    check the attachment.
- **XP hooks:** `LivingDeathEvent`, `ItemFishedEvent`, `BlockEvent.BreakEvent`
  (crop mature check + ore tag check), `EntityInteract` for feeding.
- **GUI:** one `Screen` (client) + open-request and spend-point **custom
  payloads** (`CustomPacketPayload`, 1.21.1 style) with server-side validation
  (owns dog, has points, prereq met).
- **Collar tint layer:** `RenderLayer<WolfRenderState...>`-style overlay; read
  branch totals from a synced subset of the attachment (sync via
  `IEntityWithComplexSpawn` payload or a small sync packet on change).
- **Config:** NeoForge `ModConfigSpec` server config for all XP values, caps,
  cooldowns, mob lists, ore ranking.
- **Compat (Phase 4, all optional via `ModList.get().isLoaded`):**
  - Farmer's Delight meals count as premium feed (bonus XP).
  - Aquaculture fish count for Fetch the Catch.
  - Create: none in v1 (treadmill dream deferred).

### Known risk areas (tell Claude Code explicitly)

- 1.21.1 uses **item components**, not NBT — training data lives on the
  *entity attachment*, not items, precisely to dodge most of this.
- Wolf render/anim code changed with 1.20.5 wolf variants — keep the collar
  layer minimal; if the render layer fights us, fall back to colored particles.
- Goal priorities: insert custom goals at priorities that don't fight
  sit/follow (audit `Wolf.registerGoals()` first and document chosen slots).
- AI assistants drift on NeoForge APIs — for events/payloads/attachments,
  check imports compile against the pinned NeoForge version before writing more
  code on top.

---

## 7. Build phases (one Claude Code session each)

**Phase 1 — Skeleton + XP + one skill.**
MDK setup, attachment, XP events (mob kills + feeding), level curve, level-up
feedback, hardcoded unlock of A1 Crop Warden via a debug command
(`/gooddog give-point`, `/gooddog unlock`). Exit criteria: tame a wolf, level it
in-game, see Crop Warden chase a rabbit off wheat.

**Phase 2 — Training screen.**
GUI, payloads, server validation, point spending, prereq chains, Retraining
Biscuit. Exit criteria: full loop with A1–A2 + C1 purchasable from the menu.

**Phase 3 — Skill build-out.**
Implement remaining nodes branch by branch (A fully, then B, then C). Add
actives row, cooldown handling, sounds/particles per skill, collar tint layer.
Exit criteria: all 18 nodes function in a test world checklist.

**Phase 4 — Polish + compat.**
Remaining XP sources (crop/ore/fishing proximity, dawn bonus), FD/Aquaculture
hooks, config exposure, unspent-point sparkle, lang polish, multiplayer pass on
the dedicated server, AutoModpack-friendly single-jar check.

---

## 8. Test checklist (run each phase)

- [ ] Dedicated server + 2 clients: XP, level-ups, and GUI all sync.
- [ ] Chunk unload/reload and full restart: attachment persists.
- [ ] Second player cannot open/spend on someone else's dog.
- [ ] Vanilla behaviors intact: sit, follow, teleport-to-owner, breeding, dye
      collar, wolf armor, wolf variants.
- [ ] Dog death: (config) either points lost with the dog, or memorial item?
      → v1: skills die with the dog; pair the server with a pet-safety mod or
      C1/C2 if that stings. Revisit in v2.
- [ ] No log spam / no goal-priority fights (watch for sit-flicker).
