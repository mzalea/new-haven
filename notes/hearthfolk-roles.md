# Hearthfolk roles — aliveness & profession-skin fit (design brief)

> Proposal only. docs/specs/HEARTHFOLK_SPEC.md §5 stays authoritative until a human
> promotes anything here. Written 2026-07-06 against spec + vision.md +
> modlist.md. Hard constraints assumed throughout: server-side only, vanilla
> client renders everything (riding-pose seats, arm swings, held items,
> particles, sounds, walk targets), pull never push, behaviors only near
> players, villages hibernate, nothing decays.
>
> **Annotation 2026-07-10:** the "server-side only" hard constraint above is
> superseded by the captain ruling
> [hearthfolk-rulings-2026-07-10.md](hearthfolk-rulings-2026-07-10.md) §2 —
> the posture is now *predominantly* server-side: vanilla-client-safe
> primitives stay the default because they are cheap, but client-side content
> is a legitimate deliberate spend when a beat earns it. The toolkit below
> still reads as the default palette, not a ceiling.
>
> **Annotation 2026-07-10 (roster):** the roster ruling
> [hearthfolk-roster-2026-07-10.md](hearthfolk-roster-2026-07-10.md) — now
> propagated into docs/specs/HEARTHFOLK_SPEC.md §5, the authoritative roster —
> supersedes §4's sequencing and most §8 questions here: smiths absorbed into
> one Tinker stock table; Cook→Butcher and Rancher→Shepherd naming;
> Forester→Lumberjack; Scholar and Keeper cut (their salvageable beats fold
> into the ambient tier's generic job-site beat); Chronicler returns as the
> Cartographer sea-chart seller; Herbalist gathers regrowing targets only;
> At-leisure ships inside the ambient tier rather than as its own milestone.

---

## 1. The aliveness toolkit (what "alive from 20 blocks" is made of)

Every beat below is assembled from the same seven cheap primitives, all
vanilla-client-safe and already proven or planned in the Farmer/Fisher chassis:

| Primitive | Cost | Reads from distance? |
|---|---|---|
| Walk target with purpose (job site, perimeter, fire) | ~free | Yes — motion is the #1 tell |
| Held item swap (rod, bread, book, axe, lantern) | ~free (equipment sync) | Yes |
| Arm swing (`swing(MAIN_HAND)`) | ~free | Mid-range |
| Sit via invisible marker-entity seat (Fisher's `SeatManager`) | low, must not leak | Yes — a seated villager is instantly "living" |
| Particles at a point (splash, smoke, poof, flame, note) | low | Yes |
| Sound at a point (vanilla events) | low | Yes (audio radius) |
| Real world mutation (crop harvested, sheep sheared, sapling placed) | varies | Yes — and it's *honest* theater (Law 3) |

**Rules of thumb used below:** every role gets (a) one *commute* — a scheduled
walk between two meaningful places, because motion sells life cheapest; (b) one
*work loop* — swing + particle + real state change where possible; (c) the
shared winter/fireside idle. Roles that can't afford Fisher-grade stagecraft get
exactly one signature beat and otherwise ride the chassis.

---

## 2. Aliveness per role

### Locked three (recap + gap-fill only — these are specced in §4)

**Farmer** *(built)* — tend-crops swing, deposit commute, composter idle,
winter fireside. Gap-fill suggestion: **held-item honesty** — carry wheat/bread
in hand during the deposit walk (free, and it narrates what just happened).

**Fisher** — dock sit + cast swing + splash/catch flourish (specced; the
showpiece). Gap-fill: **catch reveal** — on the catch moment, briefly hold the
rolled fish item overhead-in-hand before it goes to inventory. One equipment
swap, sells the "rare catch that makes everyone react" fantasy from vision.md.

**Forester** — perimeter planting round (real DT saplings — honest mutation),
one-tree Day Trip with breadcrumb walk home. Gap-fill: **carry the axe out,
carry a log home** — held-item swap at trip midpoint narrates the whole trip
to anyone who only sees the return leg.

### Draft + proposed roles

| Role | Signature beats (1–3, cheap, watchable) | Chassis reuse |
|---|---|---|
| **Cook** (Butcher) | 1. **Morning market walk**: commute to the Fisher's dock / Farmer's field area, brief stand + swing (v2 barter theater; v1 it's a flavor walk). 2. **Hearth loop**: stand at smoker/campfire POI, arm swing, campfire-smoke + occasional `smoker_smoke` particles, sizzle sound; held item = raw fish going in, cooked fish coming out. 3. Midday: carries a meal to the meeting point and idles there (pull — food is *displayed*, never offered at players). | Deposit commute, DayClock bands, fireside (their fire IS the job) |
| **Rancher** (Shepherd + Leatherworker) | 1. **Pen commute**: morning walk barn→pen, dusk walk back — bracketing the day with movement players see from the road. 2. **Shearing beat**: walk to a woolly sheep in the pen radius, swing, `poof` particles, sheep is *actually sheared* (honest, vanilla mechanic, wool to inventory). 3. Holds wheat while standing among animals (reads as feeding; no custom animal AI needed). | Farmer's tend/deposit loop with sheep instead of crops; leash keeps it in-pen |
| **Keeper** (Mason) | 1. **Dusk lantern round**: at the dusk band, walks a circuit of light-source POIs, swing + brief `flame` particle at each — the village "closes up for the night" visibly. 2. **Prosperity builder**: when a treasury milestone fires (§3.5 micro-templates), the Keeper is the one who paths there and swings while the lantern/stall appears — milestones get a *witness*. 3. Chalk-line idle: stands at a wall/path block, crouch-look + swing (pure flavor, one behavior). | Perimeter-walk logic from Forester's planting round; no Day Trip |
| **Scholar** (Librarian) | 1. **Lectern sit**: seat-entity at the lectern, held book, `page_turn` sound on an interval — a villager *reading* is the cheapest "inner life" in the toolkit. 2. Evening: reads by the bell/meeting point before MEET. 3. (v3) commission pickup walk when a letter completes. | Fisher's SeatManager verbatim; schedule bands only |
| **Herbalist** (Cleric) | 1. **Gathering round**: perimeter walk to flower/sweet-berry targets, swing + `happy_villager` poof; harvest only regrowing targets (berries) so nothing is stripped (Law 4-adjacent). 2. **Brew loop**: stand at brewing stand, `bubble/witch` particles + brew sound; held bottle. | Forester's perimeter round + Farmer's deposit; brewing stand is already the POI |
| **Tinker** (Toolsmith, absorbing Weaponsmith + Armorer) | 1. **Anvil beat**: stand at smithing POI, swing + `anvil_use`/`anvil_land` sound + `crit` spark particles — the clang carries 20+ blocks and IS the beat. 2. Holds the tool currently "being repaired" (rotates through a small display list). | Pure chassis: schedule + one work behavior + stock table |
| **Chronicler** (Cartographer) | 1. **Survey idle**: walks to the highest in-village POI or dock end, holds a map, looks at the horizon (look-target, free). That's the whole role's stagecraft — see honesty check §6. | Walk target + held item only |
| **At-leisure** (Nitwit) | 1. **Dock sitter**: seat-entity on dock/bench blocks near water (Sit-mod-adjacent, we already own the seat tech). 2. **Work watcher**: walk to within ~6 blocks of a currently-working role villager, stand and look at them — villagers watching villagers is absurdly cheap and makes *both* look alive. 3. First to the fireside in winter, last to leave. | 100% reuse: SeatManager + walk/look targets + fireside |

**Shared seasonal beats (all roles, via the season-override data — behaviors
note §5):** winter fireside
idle (Farmer's heat-seek, reused everywhere), autumn "rush" scheduling (longer
work bands, more deposit trips — the village visibly preparing), spring
planting-priority where relevant. These are config rows, not new code.

---

## 3. Profession → role map (all 13 + nitwit + unemployed)

Players read profession by outfit. Verdicts: **carries** a role, **absorbed**
(profession keeps spawning, RoleRegistry maps it onto another role — skins
still make sense), or **vanilla** (no Hearthfolk role; pure vanilla behavior;
we never *disable* a profession — structure-mod villages spawn these job
blocks and fighting that violates the zero-integration stance).

| Vanilla profession | Outfit read | Verdict | Why the skin fits |
|---|---|---|---|
| Farmer | straw hat | **Carries: Farmer** (locked) | The straw-hat guy farms. Perfect. |
| Fisherman | rain hat, fish on belt | **Carries: Fisher** (locked) | Perfect. |
| Fletcher | quiver, cap, woodsy tunic | **Carries: Forester** (locked) | Good-enough: reads "outdoorsy craftsman"; the real rationale is the useless fletching-table POI as donor (spec §4.3). Honest note: weakest skin-fit of the locked three, acceptable. |
| Butcher | white apron, red bandana | **Carries: Cook** | The apron guy cooks. Best non-locked fit in the roster. |
| Shepherd | brown hat, wool-trim coat | **Carries: Rancher** | Reads animal-keeper directly. |
| Leatherworker | apron + gloves | **Absorbed → Rancher** | Hide-work is the pen's downstream; apron+gloves reads ranch hand. Same role, cauldron POI just works. Rancher stock gains the leather line. |
| Mason | black apron, stonework gloves | **Carries: Keeper** | Handiwork apron fits "the one who maintains the village." Slight stretch (skin says stone, role says lanterns) — mitigated by the prosperity-builder beat, which is literal construction. |
| Librarian | glasses, book-red robe | **Carries: Scholar** | Perfect. |
| Cleric | purple robe | **Carries: Herbalist** | Mystic robe reads potion-brewer; brewing stand POI is already theirs. |
| Cartographer | gold monocle | **Carries: Chronicler (thin)** — see §6 | Monocle + map = surveyor. Skin fit is fine; the *role* is what's thin. |
| Toolsmith | black apron, tool belt | **Carries: Tinker** | Perfect. |
| Weaponsmith | eyepatch, apron | **Absorbed → Tinker** | Smith cuts are directional (§5). A smith-looking villager doing anvil-clang theater reads correctly regardless of which smith; vanilla trade tables already differ per profession if we ever want stock flavor splits, but v1 uses one Tinker stock table. |
| Armorer | welding visor | **Absorbed → Tinker** | Same as Weaponsmith. Absorb, don't disable: structure villages spawn grindstones/blast furnaces and we don't fight worldgen. |
| Nitwit | green robe | **Carries: At-leisure** | Green robe = the village's designated relaxer. Turns the roster's dead weight into its cheapest atmosphere engine. |
| Unemployed | base biome outfit | **Vanilla — deliberately untouched** | They are the labor pool; vanilla job-block acquisition is the behavior. Any custom idle here risks interfering with profession pickup. Zero code. |

**Pack-adjacent professions (not vanilla 13):**

| Profession | Verdict | Why |
|---|---|---|
| Sawmill's Carpenter | **Vanilla** (no role, ever, per §6 cut list) | Sawmill owns processed wood; Forester's raw-vs-processed differentiation depends on the carpenter staying as-is. RoleRegistry simply has no entry — safe by default. |
| Ribbits frog villagers | **Out of scope — hard caveat** | Likely not `Villager` entities; the install path (`EntityJoinLevelEvent` → profession check) must gate on `instanceof Villager` so Ribbits keep their own (already charming: group music, water crops) behavior. The chassis never assumes it owns a settlement (spec §2 already says this — restating because the roles table must not tempt anyone). |
| Wandering Trader | **Vanilla** | Not a village resident; the "traveler trickle" (§3.5) is its economic shadow already. |

### Biome-skin flavor overrides (cheap, all via season-override data/biome check)

| Biome skin | Flavor beat | Cost |
|---|---|---|
| Snowy Fisher | **Ice-fishing**: winter fishing spot may be an ice-adjacent block; campfire placed-by-worldgen nearby becomes the warm-up point; same sit/cast/splash beats over an ice hole read as a postcard | ~free (spot-selection tweak) |
| Desert/Savanna Farmer | No winter fireside (SS tropical season mapping) — **midday shade idle** instead: walk under nearest roof at the noon band | one schedule-band swap |
| Taiga Forester | Nothing needed — evergreen skin + winter trips already read right | zero |
| Snowy At-leisure | Fireside-first bias; sits by chimney (Sooty Chimneys block tag reused from Farmer heat-seek) | zero (weight tweak) |
| Jungle/Swamp Fisher | Prefer river/swamp-water spots — the biome tables (Aquaculture) already differentiate the *stock*, so the flavor is free in the trading screen | zero |

---

## 4. Build sequence after Fisher/Forester — challenging Cook → Scholar

**Cook at #4: confirmed, emphatically.** The pack is *ocean-to-plate*; the
village economy currently ends at "raw fish in a trading screen." Cook closes
the loop — fish and produce become meals *inside the village*, which is the
vision's sentence made visible. It also carries the v2 needs/barter system with
two live producers to buy from, exactly as the spec argues. No change.

**Scholar at #5: challenge.** Recommended sequence:

1. **Cook** (v2 barter + ocean-to-plate payoff)
2. **At-leisure** (Nitwit) — promote this *forward*. It is nearly free (seat
   tech + walk/look targets, no stock table, no economy, no needs), and it
   multiplies every other role's aliveness via the work-watcher beat. Ship it
   as a minor alongside/immediately after Cook, not as a distant "atmosphere
   role someday."
3. **Rancher** — the vision's food loop wants meat and wool before it wants
   books; Rancher gives Cook its second ingredient class (full menus), reuses
   the Farmer loop with animals, and its chassis stress (animal handling) is
   lower than Scholar's (written-book parsing, commission records — v3-flagged
   in the spec anyway).
4. **Herbalist** — comfort brews (night vision, water breathing) are
   *diving-adjacent utility*, which modlist.md explicitly names as a launch
   reward target. Cheap stagecraft.
5. **Scholar** — sit-and-read stagecraft is cheap, so a *thin* Scholar could
   land earlier, but its interesting half (commissions) is v3; better to land
   it when that lands.
6. **Tinker / Keeper** — service roles, after the food economy is whole.

Rationale in one line: sequence by *distance from the plate* — every next role
should either feed the ocean-to-plate loop or make it visibly lived-in.

## 5. Buy lists (treasury-funded emerald faucets)

Principle: a buy list is justified only where the fantasy is "the village
wants what players naturally gather doing the pack's core loop." Every faucet
is treasury-capped (§3.5) so this is theming, not inflation risk — but too
many faucets dilute the read of *who buys what*.

| Role | Buys from players | Verdict |
|---|---|---|
| Farmer | crops (live in v1) | Keep — the early-game faucet. |
| **Cook** | **raw fish, produce, raw meats** | **Add — the pack's headline faucet.** Fishing is the year-round anchor; Cook buying fish makes every social fishing session bankable at the village. This is the single most vision-aligned economy feature in the roster. |
| Rancher | wheat (feed), maybe wool/leather | Small list, low priority — feed-buying is flavorful ("buying for the animals"). |
| Tinker | coal/iron (modest) | Maybe, later — repairs need inputs, and mining isn't the pack's loop; keep tiny or skip. |
| Fisher, Forester, Herbalist, Scholar, Keeper, Chronicler, At-leisure | — | No. Producers don't buy their own product; services don't buy at all. |

## 6. Cut/keep honesty check

- **Chronicler — demote to "vanilla-plus, revisit later."** Weakest
  payoff-per-cost in the draft table: map-generation hooks are real chassis
  stress, the survey idle is one thin beat, and vanilla cartographer trades
  are already decent. **However** — flagging the one thing that would change
  this: once grove memory (§3.8) exists village-wide, *selling maps to sites
  the village actually discovered* ("the fisher found a wreck last week")
  becomes cheap and genuinely magical. Verdict: no role in the near roster;
  re-evaluate after Forester lands grove memory.
- **Keeper — keep, but amputate the mending half.** "Mends whitelisted blocks"
  quietly fights Law 4: nothing decays, so there is nothing honest to mend —
  it would be pure fake-work, which Law 3 calls waste. Keep the dusk lantern
  round (flavor, honest-ish: lanterns exist) and the prosperity-builder beat
  (fully honest — milestones already place micro-templates; giving them a
  witness costs one walk target). Drop the block-repair whitelist and the
  village damage-scanning entirely.
- **Scholar — keep, but its v1 shape is mostly a chair.** Sit-and-read is
  great atmosphere for near-zero cost; just be honest that the *role* (stock:
  books) is economically inert until commissions (v3). That's fine — it's
  cheap — but it's why it shouldn't outrank Rancher/Herbalist in sequence.
- **Tinker — keep, watch the repair-offer scope.** Repair-by-trade offer
  generation is the one place a "simple role" hides real work (durability
  math, offer rebuild interactions). If it fights back, v1 Tinker is a
  stock-table role (tools for emeralds) with the anvil-clang beat, and repairs
  wait. Anvil theater alone earns the slot.
- **At-leisure — keep, and promote (see §4).** Highest aliveness-per-line in
  the entire roster.
- **Everything else in the draft table earns its slot** as scoped above.
  Nothing new proposed beyond the spec's roster — coverage of all 15
  profession slots is achieved with 10 roles + 3 absorptions + 2 vanilla.

## 7. Top-5 aliveness beats if we could only build five

1. Fisher's dock sit + cast + catch flourish (specced — the showpiece).
2. At-leisure work-watcher + dock sitter (multiplies everyone else).
3. Cook's hearth loop (smoke + sizzle + held food — the plate made visible).
4. Rancher's honest shearing beat (real mutation, vanilla mechanic, reads far).
5. Keeper's dusk lantern round (the whole village "closes up" on schedule).

---

## 8. Open questions for the human

1. **Absorb vs. flavor-split the smiths:** Weaponsmith/Armorer → Tinker with
   one shared stock table, or per-profession stock flavor (weaponsmith sells
   arrows/shields)? One table is simpler; split is one config each. How much
   do you care that the eyepatch guy sells the same list as the tool-belt guy?
2. **At-leisure promotion:** OK to pull Nitwit forward to ship alongside Cook
   (it's a no-economy micro-role), or do you want the roadmap to stay
   strictly one-role-per-milestone?
3. **Rancher before Scholar** (this brief) vs. spec's Cook → Scholar: agree
   that "distance from the plate" beats "chassis stress coverage" as the
   sequencing principle?
4. **Keeper's mending cut:** confirm dropping the block-repair whitelist
   (Law 4 makes it fake-work) — this edits the §5 draft table row when
   promoted.
5. **Cook buy list scope:** fish + produce + raw meats, or fish only at first
   (cleanest read: "the Cook wants your catch")?
6. **Chronicler:** park until grove-memory maps are cheap, or cut the row
   from §5 outright and keep cartographer vanilla forever?
7. **Herbalist harvesting:** limiting gather rounds to regrowing targets
   (sweet berries) keeps the world un-stripped — acceptable that flower-poof
   beats are then pure flavor (no flower actually taken)?
