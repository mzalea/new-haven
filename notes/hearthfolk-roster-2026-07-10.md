# Hearthfolk — roster ruling 2026-07-10 (captain + collaborator session)

Supersedes the role sequencing and most §8 questions in
`notes/hearthfolk-roles.md`; companion to `notes/hearthfolk-rulings-2026-07-10.md`.
docs/specs/HEARTHFOLK_SPEC.md §5 propagation pending (docs pass).

## Principle 1 — the village is the modpack's showroom

Every working role demonstrates a pack system a new player might otherwise
miss. The village is the tutorial nobody reads: watch the villager, learn the
mod exists.

## Principle 2 — two tiers; life is a floor, not a role

- **Working roles** carry an economy: stock table, production, buy lists.
- **Ambient roles** carry life only: one watchable beat, no economy.
- Engineering consequence: build one generic **job-site beat** (morning
  commute to job block → swing + right particles/sound → winter fireside →
  dusk meet) applied to every professioned villager by default. Working roles
  override it with their real systems. No villager is ever inert; cut roles
  leave no dead-eyed survivors.

## Working roster (locked unless noted)

| Role | Skin | Showcases | Economy |
|------|------|-----------|---------|
| Farmer | Farmer | crops + Serene Seasons | built; buys crops, sells produce |
| Fisher | Fisherman | Aquaculture + catch matrix | half-built; regional-fish stock; tackle/bait sale candidate |
| Butcher | Butcher | Farmer's Delight cooking | buys raw meats **and fish**, smokes/cooks them at his smoker POI, sells real FD dishes — mid-tier only; signature buff-dishes stay player-territory (TABLE_SPEC: cook is an emergent *player* role) |
| Shepherd | Shepherd (+Leatherworker absorbed) | husbandry (+ Lane 07 animal mods if landed) | real breeding + shearing; **pen population cap required** |
| Lumberjack | Fletcher | Dynamic Trees | plants/fells real DT trees; wood stock |
| Herbalist | Cleric | brewing + diving utility | berry rounds, brew loop; sells comfort brews (night vision, water breathing) |
| Tinker | Toolsmith (+Weaponsmith, Armorer absorbed) | tools + mineral demand | anvil work, sells tools, buys modest coal/iron |
| Cartographer | Cartographer | Small Ships + sea structures | **un-cut**: sells sea charts (wrecks, monuments, islands) — gives boats destinations |
| Millwright | Mason | Create (+ Steam 'n' Rails) | **candidate, gated on Lane 04 stability pass**: tends a real village mill, sells Create on-ramp kit; station-master beat if near rail. Guardrail: Create serves the settlement — never a prosperity requirement |

## Ambient tier

Generic job-site beat for all professioned villagers (smiths hammer anvils,
furnace-tending, librarian reads at lectern, etc.). Nitwit/At-leisure = the
no-job-block case: dock-sitting, work-watching, fireside-first. No stock, no
buy lists anywhere in this tier.

## Cut

Scholar, Keeper, Chronicler-as-was (Cartographer returns only as chart
seller). Their salvageable beats (lectern reading, anvil clang) fold into the
ambient tier.

## Build/design notes

- Stock tables live in datapack/config, not hardcoded — showcase roles couple
  to pack decisions (FD recipes, catch matrix), and pack changes must not
  require mod rebuilds.
- Cut criterion for new ideas: a working role must showcase a pack system AND
  answer "what does it visibly do from 20 blocks, what does it really change,
  what does it buy or sell." Ambient ideas only need the first beat.
- Build order after Fisher: Butcher first (closes ocean-to-plate inside the
  village; carries the fish/meat buy faucet), then generic job-site beat
  (village-wide life for one behavior's cost), then Shepherd → Lumberjack →
  Herbalist → Tinker → Cartographer → Millwright (post-Lane-04).
