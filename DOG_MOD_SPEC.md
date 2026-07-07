# Good Dog — Spec v0.3 (working title)

A NeoForge 1.21.1 mod that turns tamed vanilla wolves into trained companions.
Dogs grow up *with* you: they earn XP by living and working alongside you, and
two things happen as they train — they get **less unruly** (automatic, felt
every session) and they earn **talents** (spent points, a handful of earned,
show-off-worthy behaviors). No classes, no professions: every dog starts a
vanilla menace and becomes the well-trained dog you raised.

---

## 1. Design pillars

1. **Vanilla wolf, upgraded.** No custom entity, no custom model. We attach data
   and AI goals to `net.minecraft.world.entity.animal.Wolf`. Vanilla taming,
   breeding, collars, and 1.20.5+ wolf variants/armor all keep working.
2. **A real dog, not a loot machine.** Skills are *behaviors you watch a dog do*,
   and most produce no items at all. The dog **participates** in your work — it
   points you at the fish, brings back what you dropped, drives the flock home —
   it doesn't randomly cough up treasure. Nothing "found a fish."
3. **Training civilizes the dog.** A fresh dog is vanilla chaos (crowds you,
   blocks doorways, begs, wanders off, drowns). As it levels, its **Composure**
   improves automatically — no points spent — until a maxed dog is a calm,
   disciplined companion. That progression *is* the feature; it's felt every
   second you play.
4. **A household, not an army.** Raise and love as many dogs as you like; they
   keep their training forever. But only a small **party** (~3) travels and works
   at your side — the rest stay home. The cap is on power in the field, never on
   how many dogs you get to keep.
5. **Slightly** game-changing, never OP. The earned talent capstones are "whoa,
   your dog can do *that*?" moments — a job done on command — not "your dog wins
   the game." You can afford one or two per dog, so they stay rare.
6. **Family server friendly & server-authoritative.** Readable at a glance;
   particles/sounds show what a dog can do; all state on the server, GUI is a
   view; multiplayer from day one.
7. **Buildable in phases.** Each phase compiles, runs, and is fun on its own.

## 2. Non-goals (v1)

- No DTN dependency or DTN-style outfit/food systems.
- No custom dog models or GeckoLib.
- No random-loot talents (treasure digging, ore veins, XP vacuums) — cut in the
  v0.3 rework; behaviors only.
- No commands beyond a couple of admin/debug ones.

### 2.1 Reference-player spike — useful dogs, not deleted dogs

The clearest comparison point is a player who knows Doggy Talents, named three
dogs something stupid, liked feeling like a boss with them, and was genuinely sad
when bugs or Minecraft pathfinding deleted one. Good Dog should speak to that
player directly:

- **The names matter.** If a player has Assface, Shitface, and Fuckface, the joke
  is the point and the attachment is real. The mod must preserve name + identity
  through death, restart, chunk unload, ownership transfer, and party/home swaps.
- **The dogs must be useful.** Doggy Talents worked because dogs did visible jobs.
  Good Dog cannot be only sentiment and safety; a trained dog needs to do things
  a player notices in normal play.
- **Usefulness should fit New Haven.** The target is not a private murder squad or
  free resource engine. The target is working-dog usefulness: farm dog, dock dog,
  search dog, guard dog, trail dog.
- **Power can feel strong without being broken.** A capstone can save a trip,
  recover a mistake, move a flock, warn before danger, or get a dog home. It
  should not mine, duplicate loot, erase combat risk, or replace another player's
  role.
- **The sadness case is non-negotiable.** A bonded dog can be downed, shaken, or
  sent home. It should not be accidentally gone forever because a wolf drowned,
  unloaded, teleported badly, or died in a cave.
- **Insurance is free; jobs cost points.** Doggy Talents spends six-plus talents
  on keeping the dog alive (Quick Healer, Pillow Paw, Fire Drill, Shock Absorber,
  Swimmer Dog…). Here survivability — including water competence; this is an
  ocean pack — is baseline for every bonded dog. Talent points only ever buy work.

Playtest validation (2026-07-06, direct feedback from that player about the
previous server's DTN dogs): *"Honestly I loved the dog mod, except when I lost
them"* — plus an unprompted proposal to cap the pack at three, and a defense of
maxed dogs: *"we had to work our butts off to level them up… you couldn't max out
each class, you had [to] pick and chose what direction you took the dog in."*
That independently confirms the sadness case, the §6 party cap, and the §5
specialization engine, and adds one nuance the spec must honor: **earned power is
allowed to feel a little OP.** If the grind is real, the payoff must be
brag-worthy — don't over-nerf the capstones.

Plain-language pitch: Good Dog is for the player who liked Doggy Talents because
their dogs were funny, useful companions. It starts smaller, but it is designed so
the dog remains *their dog* and the useful jobs point at this server's farm,
harbor, travel, and settlement loops.

---

## 3. Core loop

```
Tame wolf (vanilla)  →  bond it (deliberate act → it becomes a trained dog)
                     →  it earns Dog XP by living/working near you
                     →  levels up (max 15): Composure improves automatically
                     →  each level also grants 1 Talent Point
                     →  sneak + right-click dog, empty hand → Training screen
                     →  spend points on talent lines (specialize, can't max all)
```

Two things advance in parallel as a dog levels: **Composure** (automatic, §4) and
**Talents** (spent points, §5). Bonding and the party/home split are §6.

### 3.1 Dog XP sources — a life together, not an idle farm

A dog grows from the whole rhythm of adventuring with you: **meals** you cook,
**activity** you share, and **time** at your side. The three blend so training
feels organic instead of a feeding chore — but each is shaped so none of it is
idle-farmable: "time" is *active-play* time, and every activity has a daily cap.

**1. Meals — the deliberate lever (consumptive).** Feeding cooked dishes from the
ocean-to-plate/cooking lanes is the biggest, most intentional source. Big single
hits, on a cooldown, each consuming the dish, scaling with tier.

| Meal | XP | Notes |
|---|---|---|
| Feed dog a quality cooked meal | 20–40 | scales with dish tier; cooldown; consumes the dish |

**2. Shared activity — earned by doing things together (each capped/day).** No
single source can carry a dog on its own, so no one farm cheeses it.

| Activity | XP | Daily cap |
|---|---|---|
| Fight: dog or owner kills a hostile within 16 blocks of each other | 3–8 | ~5 kills/day |
| Fish caught within 12 blocks | 2 | modest |
| Mature crop harvested within 12 blocks | 1 | 40/day |
| Ore mined / new area explored near the dog | 1 | modest |
| Survive a night/raid together (dawn tick check) | 10 | 1/day (Phase 5) |

**3. Companion time — a gentle floor (active-play gated).** A slow trickle for
adventuring at your side, accrued only while the owner is *actually playing*
(moving/acting, world loaded) — never on wall-clock, so an AFK dog earns nothing.
Ensures a dog you genuinely travel with keeps growing between meals.

XP-to-level curve: `xpForLevel(n) = 25 + 15 * (n - 1)` (roughly 25, 40, 55…).
Total to level 15 ≈ 1,950 XP — a fully raised dog is a real pile of consumed meals
and shared miles, which is what gives a trained dog trade value (§6.1). All values
in a server config. Only **party** dogs earn any of it (a dog left home isn't
learning), which also throttles leveling a whole kennel at once.

### 3.2 The care loop — meeting each dog's needs

The pull to come back is **attachment and anticipation**, never timers and guilt —
cozy and family-friendly, not a dark pattern. For each **party** dog you keep up a
light care loop that turns "feed/play/walk your dog" into something you look
forward to.

- **A dog tells you what it wants — a rotating craving.** At any time a dog is
  jonesing for one of the three sources: a **meal** (hungry, gives you the eyes),
  an **itch to work/hunt** (restless for a fight or a fishing trip), or
  **restlessness for a walk** (wants to roam/explore). Reading its tells and
  providing the *current* craving is worth bonus XP + a visible burst of joy. This
  read-and-satisfy beat is the moment-to-moment fun (Nintendogs-ish).
- **Leveling needs a balanced diet.** The three sources (§3.1) each fill their own
  track toward the next level, and the level **gates on the neglected one** (the
  low bar of the three, Liebig-barrel style). You can't feed-spam to 15 — a stalled
  dog is telling you to go *do* things and *spend time* together. Each dog becomes a
  small project you round out; that's the addicting part.
- **A bond that grows and shows.** Meeting needs fills a bond meter; a well-tended
  dog is visibly peppier (brighter coat, happy barks, a proud particle), and bond
  is what unlocks the deepest Composure band (Bonded) and loyalty. Neglect never
  *punishes* — no death, no stat loss — the dog just goes quiet and grows slow. The
  pull is "my dog is thriving," not "my dog will suffer if I stop."
- **Routine & streaks — forgiving, not FOMO.** Tending across sessions compounds
  the bond and shows off, but it decays gently and never hard-resets to zero; you
  can miss a night. The party cap of 3 keeps this a warm daily ritual, not a job.

### 3.3 Neglect, downing & revival — sad in flavor, painless in mechanics

Neglect and death have real weight but never nuke your investment. The tone is
"funeral and homecoming"; the mechanics are "pick up collar, sleep, dog's back."

- **Neglect → run-down, not punished.** A cared-for dog is resilient; a neglected
  one is frail. Health **regen scales with care** — a recently-fed, high-bond dog
  heals fast; a hungry, run-down dog heals slowly or **not at all**. This is what
  gives the care loop teeth: neglect never docks stats or kills outright, it just
  makes the dog fragile (so you *want* to feed it) and quietly raises the stakes of
  taking a run-down dog into danger.
- **Death → downed, never deleted.** When a party dog dies out and about: a soft
  whimper + gray particle, and it leaves a **keepsake collar** (and a small grave
  marker) at the spot. The collar holds the dog's **permanent identity** — its
  levels, talents, and composure. You carry it home.
- **The rule: keep what's banked, lose what's in flight.** On death you keep
  everything you earned and locked in, and lose everything still in progress:
  - **Kept (permanent):** levels, talents, composure — the dog's identity. A level-12
    drover is still a level-12 drover; you never drop a whole level.
  - **Current level's XP bar → 0.** You lose progress *toward the next* level, not
    the level itself.
  - **Satchel inventory drops** at the death spot, like a player death — go grab it.
  - **Positive states reset to baseline** — bond momentum, care streak, thriving/peppy
    buffs. This is the "shaken" state.
- **Revival is painless.** Lay the collar on a bed / dog bed / by the hearth; after
  a night's rest (or a quality meal spent — food-economy hook) the dog returns
  reset-but-whole: full levels/talents/composure, XP bar and bond rebuilt through
  care. No permanent loss, no grind to rebuild the dog itself.

### 3.4 Feedback

- Level up: `PLAYER_LEVELUP` sound at higher pitch + happy particles + brief
  green name flash. Composure milestones (§4) get a distinct, prouder cue so the
  "my dog just grew up a little" moment is legible.
- Unspent points: small periodic sparkle above the dog (toggleable client config)
  so kids notice there's something to spend.
- Collar bandana overlay tints toward the talent line with the most points spent
  (see §5). Pure cosmetic render layer.

---

## 4. Composure — the automatic track (no points)

Just by earning XP a dog sheds vanilla wolf jank. The player spends nothing;
good training is its own reward and you literally watch the dog grow up. Each
band is a set of passive AI-goal changes gated on `level`, re-applied on load by
the same `SkillGoalManager.sync()` path the talents use.

| Level | Band | What changes |
|---|---|---|
| 1–3 | **Manners** | Keeps a respectful follow distance instead of crowding; steps out of doorways and off your path instead of body-blocking; drops the vanilla beg-spin/whine. |
| 4–6 | **Heel** | Walks at your side matching your pace (not the teleport-scramble behind you); auto-sits when you stand still for a beat, stands when you move. |
| 7–9 | **Sense** | Won't path into lava, off ledges >10, or into powder snow; won't aggro unprovoked; paddles to shore instead of drowning; returns on its own if it strays too far. |
| 10–12 | **Poise** | Settles down — lies down and curls up near a lit hearth/campfire or indoors at night; quiet unless there's a real reason to bark. |
| 13–15 | **Bonded** | Anticipates you: turns to face where you're looking, waits at doors, holds a stay through distractions. Reads as a genuinely trained adult dog. |

A level-1 dog is chaos; a level-15 dog is calm and disciplined. Composure is
guaranteed for every player — you can't misallocate your way into a janky dog.

---

## 5. Talents — the spent-points track (specialize, don't max)

On top of composure, points buy earned behaviors. **Three lines, three nodes
each**, linear within a line (earlier node unlocks the next). Every talent is a
job you watch the dog do; the ★capstones are the show-off moments. Capstones
honor the earned-power contract (§2.1): training is consumptive and slow, so each
★ must pass the *"would you brag about it in Discord"* test — dramatic on
command, never economy-breaking.

### 5.0 Working-dog fantasy

The talents should read like practical working dogs, not abstract RPG perks.
Strong reference shapes:

| Fantasy | New Haven version | Useful because |
|---|---|---|
| Clarkson's Farm sheepdog | Herds livestock, keeps a flock clustered, helps get animals through gates | Farming and animal handling become less annoying without becoming automated |
| Dock dog | Fetches dropped catches/items on shore, deck, or shallow water | Fishing trips and boat work feel smoother; no new loot is created |
| Search / police dog | Alerts toward threats, missing collars, graves, dropped items, or named dogs | Useful in caves, forests, storms, and post-death recovery |
| Guard dog | Intercepts one threat, warns before ambush, protects a camp edge | Helps players survive without turning the dog into the main combatant |
| Trail dog | Recalls, returns home, or helps orient the player toward home/boat/bed | Solves the common “where did my dog go?” and “how do I get back?” problems |

Keep every talent testable against this sentence: **the dog helps you do a New
Haven activity you were already doing.** If a talent creates resources by itself,
plays the game without the player, or only exists as combat DPS, cut or defer it.

The three-dog fantasy should be real but bounded. A player can bring a small pack
where one dog is the farm/shepherd dog, one is the guard/search dog, and one is
the dock/travel dog. That should feel great. It should not let three dogs solve
the whole server.

### Line W — WORKING (green) · the job dog

| # | Node | Cost | Effect |
|---|---|---|---|
| W1 | **Fetch** | 1 | You throw an item, or your fishing catch/a dropped item lands in reach — the dog retrieves it and brings it to your feet. Recovers what's *already yours*; no new loot. |
| W2 | **Herd** | 2 | Actually drives stray cows/sheep/pigs/chickens back toward your pen and keeps the flock clustered while you're near. Works fence gates along the way — opens, passes the flock through, usually remembers to close them. A job you watch, not a buff. |
| W3 | **★Drover** | 4 | On command (whistle/menu): drives your whole nearby flock into a pen, *or* fetches your last death-drops across a gap. The screenshot moment. |

### Line G — GUARD (red) · the watch dog

| # | Node | Cost | Effect |
|---|---|---|---|
| G1 | **Alert** | 1 | Barks and faces a threat *before* it reaches you — the creeper sneaking up is the flagship case; also hostiles in the dark, phantom overhead. Early warning — a tell, not combat. |
| G2 | **Escort** | 2 | Positions between you and danger; when you drop below half health, taunts what's targeting you for a few seconds (brief Resistance on the dog). |
| G3 | **★Night Watch** | 4 | Stands guard while you sleep — patrols a short radius and wakes/warns you before something reaches camp. Grounded, but genuinely changes how you play a night. |

### Line C — COMPANION (blue) · the bonded friend

| # | Node | Cost | Effect |
|---|---|---|---|
| C1 | **Recall** | 1 | Whistle it to your side from short range — never lose it around a corner or in a cave mouth. |
| C2 | **Pack Carry** | 2 | The dog wears a small satchel (a few slots); sneak-use opens it. Grounded saddlebags — an extra couple of pockets on a walk. |
| C3 | **★Bonded Whistle** | 4 | Whistle it to your side from anywhere in the dimension (and summon it up from home). The "never lose your dog again" fantasy, capped so it's a bond, not a taxi. |

**Point math (the specialization engine).** Leveling grants ~1 point per level →
about **14 points** in a full life. Node costs are **1 / 2 / 4** within a line
(a full line = 7; all three = 21, far out of reach). Three real builds fall out,
and each is a genuine RPG-style choice:

- **Single-purpose master** — one full line (7) + utility dabbling across the
  others with the remainder. The specialist with hobbies.
- **Dual-purpose dog** (the real K9 term) — two full lines, exactly 14, nothing
  else. Two ★capstones costs every last point; it feels elite because it is.
- **Jack of all trades** — all six lower nodes (9) + one ★capstone (4). Genuinely
  useful everywhere, master of nothing but its one show-off trick.

Three capstones is arithmetically impossible, so every dog is defined by what it
*gave up* — and the party of three (§6), not one superdog, is how a household
"collects them all". The
**Retraining Biscuit** (already built: cookie + bone + gold ingot) refunds points,
so choices are meaningful but never punishing. One curve rule from playtest
feedback (§2.1): a dog can *finish* its chosen line within a season of normal
play — the cap limits breadth, it never puts your chosen direction out of reach.

### 5.5 The handler layer — rituals, not talents

The long-term pull (the fishing-shaped part) doesn't live in the talent tree; it
lives in a thin layer of handler rituals on top. None of these cost points, add
required UI, or need explaining to a kid:

- **Praise (Phase 5).** Crouch-pet within a few seconds of a finished job → happy
  animation + a small capped composure trickle. Finishing work with your dog
  becomes a ritual (the theHunter: CotW bloodhound loop — petting is both
  nurturing and mechanically smart).
- **Reveal amplifier.** A dog at your side reacts to a catch or find *before* the
  reveal — tail-wag intensity telegraphs the tier. Pure theater: amplifies the
  sea lane's "everyone reacts" moment, creates no loot.
- **Quirks & record.** A long-lived dog's training screen accrues small logged
  memories ("survived the reef storm", "found 41 graves"). Feeds the vision's
  world-accumulates-memory pillar; zero balance impact.
- **Trials & titles (post-launch, quests-lane hook).** Community events on a
  built course — sheepdog trial, dock-dog retrieve, scent trial — award titles
  worn in the dog's name ("CH. Assface, Herding Trial '26"). Mostly datapack +
  a course build; the server's dog-trainer player is the natural judge.

---

## 6. The pack — party vs. home

Bonding is a **deliberate act**, and only a small party travels with you.

- **Taming ≠ bonding.** A vanilla-tamed wolf is just a tamed wolf. To make it a
  *trained dog* — eligible for XP, Composure, and Talents — you deliberately bond
  it (first sneak-interact offers "Bond with this dog"; a named dog stays named).
  That act turns a pet into a character.
- **Party cap ~3 (config).** Up to three bonded dogs are "with you" — following,
  working, earning XP. This is a household pack, and it rhymes with the three
  talent lines: you *could* raise one drover, one guard, one companion.
- **Home dogs are unlimited.** Told to stay (they know where home is — see the L7–9
  *Sense* band), a bonded dog keeps every level and talent forever. Raise a whole
  kennel; nothing is ever deleted to make room.
- **Swapping is diegetic and reversible.** Call a home dog to join the walk; if the
  party's full, send one home. No item sink, no permadeath — just "who's coming
  with me today." The cap is on power in the field, never on love.

### 6.1 Value, trading & breeding

Because training is consumptive (§3.1), a trained dog is *embodied labor* — a
level-15 drover is a pile of cooked meals someone spent. That cost is what makes
dogs worth **trading**, and a small dog-breeder economy real instead of trivial.

- **Hand-off transfers the dog, not the training.** A bonded dog can be given to
  another player; it keeps every level and talent, and the new owner **re-bonds**
  over a short loyalty beat (not an instant hot-potato). Value floats naturally on
  how well the dog was raised.
- **Sells through the village economy.** A raised dog is a legit good to move via
  the hearthfolk shop-stand lane — breeders who raise good dogs have something to
  sell. (Cross-lane hook, not a v1 requirement.)
- **Breeding can't shortcut training.** Puppies are born vanilla — **no inherited
  talents or levels** — so no one breeds a dynasty of pre-trained dogs. Every dog
  is earned. (A faint temperament nudge from trained parents at most; nothing
  farmable.)

---

## 7. UX details

- **Open the Training screen:** sneak + right-click your own bonded dog with an
  empty hand. (Normal right-click keeps vanilla sit/stand.)
- **Training screen layout:** dog name + level + XP bar top; a **Composure** strip
  showing the current band and next-band progress (read-only, so the automatic
  track is legible and celebrated); three vertical **Talent** columns below (icons
  + 1-line tooltip, owned nodes ✔); points remaining bottom-right; a small
  "actions" row for the dog's active abilities (Drover / Recall / Open satchel) so
  actives are discoverable in one place. A **party/home** toggle for this dog.
- Actives also trigger contextually (whistle item, Phase 5); the menu is the
  guaranteed path.
- Everything localized; keep strings short and kid-readable.

---

## 8. Technical architecture (NeoForge 1.21.1)

- **Mod id:** `gooddog`. Java 21. NeoForge 21.1.x (pinned 21.1.235), Parchment.
- **State:** NeoForge **data attachment** on the Wolf:
  `DogTraining { int xp, int level, int unspentPoints, Set<ResourceLocation> unlockedSkills, Map cooldowns }`
  via `AttachmentType` + codec → survives save/load, works on wolves already in
  the world. A `bonded` flag (or presence-of-attachment) marks trained dogs.
- **Composure as level-gated goals.** Each band is a goal-set added/removed by
  `SkillGoalManager.sync(wolf)` keyed on `level`, exactly like talent goals — one
  code path, re-applied on `EntityJoinLevelEvent`, so composure survives load and
  updates the instant a dog levels.
- **Talents as a registry:** small `Skill` record (id, line, cost, prereq, icon)
  in a static registry. Effects are AI goals (via `SkillGoalManager`) and event
  handlers that check the attachment. The `SkillTree` validator (typed
  `UnlockResult`, prereq-before-cost) is the single unlock path shared by the
  command, the spend-point payload, and the Retraining Biscuit — **already built.**
- **Party/home roster:** per-player set of bonded dog UUIDs with an "active"
  subset (cap = config). Home dogs get a persistent stay goal + home position
  (reuse the L7–9 home-return). Enforced server-side on bond / call-to-party.
- **XP hooks:** `LivingDeathEvent`, `ItemFishedEvent`, `BlockEvent.BreakEvent`,
  `EntityInteract` (feeding/bonding). Party-only gating on the owner lookup.
- **GUI:** one `Screen` (client) + open-request/spend-point **custom payloads**
  (`CustomPacketPayload`, 1.21.1) with server validation — **already built**;
  extend the screen with the Composure strip and party toggle.
- **Collar tint layer:** overlay render layer reading talent-line totals from a
  synced attachment subset.
- **Config:** `ModConfigSpec` server config: XP values/caps/cooldowns, party cap,
  composure band boundaries, mob lists.
- **Compat (Phase 5, `ModList.get().isLoaded`):** Farmer's Delight meals = premium
  feed; Aquaculture fish count for Fetch.

### Known risk areas (tell Claude Code explicitly)

- 1.21.1 uses **item components**, not NBT — training data lives on the entity
  attachment precisely to dodge this.
- Wolf render/anim changed with 1.20.5 variants — keep the collar layer minimal;
  fall back to colored particles if it fights us.
- **Goal priorities:** composure changes (heel, follow distance, auto-sit) touch
  the same slots as vanilla follow/sit — audit `Wolf.registerGoals()` and document
  every slot; watch for sit-flicker. (Crop Warden is verified at 7; re-audit as
  composure goals land.)
- AI assistants drift on NeoForge APIs — confirm events/payloads/attachments
  compile against the pinned version before building on top.

---

## 9. Build phases

**Phase 1 — Skeleton + XP + spine.** *(built)* MDK, attachment, XP events, level
curve, level-up feedback, points, debug commands. Two-layer test foundation
(unit + RCON smoke + restart-persistence).

**Phase 2 — Training screen + unlock spine.** *(built)* GUI, payloads, server
validation, point spending, prereq chains, `SkillTree` validator, Retraining
Biscuit. (Proving-ground nodes from v0.2 get reworked into the §5 lines.)

**Phase 3 — Composure + the pack.** The automatic composure ladder (all five
bands as level-gated goals) and the bond/party/home roster. Exit: a dog visibly
gets calmer as it levels; you can bond, cap the party at 3, and swap dogs home
without losing training.

**Phase 4 — Talent lines.** Implement W/G/C nodes and the three ★capstones,
actives row, whistle item, cooldowns, per-talent sounds/particles, collar tint.
Exit: all nine nodes + capstones function on a test-world checklist.

**Phase 5 — Polish + compat.** Remaining XP sources (proximity, dawn bonus),
FD/Aquaculture hooks, config exposure, unspent-point sparkle, lang polish,
multiplayer pass, single-jar/AutoModpack check.

---

## 10. Test checklist (run each phase)

- [ ] Dedicated server + 2 clients: XP, level-ups, composure, and GUI all sync.
- [ ] Chunk unload/reload and full restart: attachment + composure re-applies.
- [ ] Composure visibly steps at each band boundary; no sit/follow flicker.
- [ ] Party cap enforced; home dogs keep training; swap works; no dog is deleted.
- [ ] Trade hand-off transfers the dog + its training; new owner re-bonds.
- [ ] Bred puppies inherit no talents/levels; XP isn't idle/mob-farmable (daily caps).
- [ ] Second player cannot open/spend/bond on someone else's dog.
- [ ] Vanilla behaviors intact: sit, follow, teleport, breeding, dye collar, armor,
      variants.
- [ ] Dog death: keeps banked (levels/talents/composure), resets in-flight
      (current-level XP bar→0, positive states→baseline), drops satchel inventory;
      keepsake collar carries identity home; revive keeps levels/talents/composure.
- [ ] Regen scales with care: run-down/hungry dog heals slowly or not at all.
- [ ] No log spam / no goal-priority fights.
