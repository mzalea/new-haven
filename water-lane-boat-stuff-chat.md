# Loot pool cleanup and FRESH check

**Session ID:** ses_0c9ce90b0ffePYnp5fa6EAp8D4
**Created:** 7/6/2026, 2:50:37 AM
**Updated:** 7/6/2026, 4:10:40 AM

---

## Assistant

_Thinking:_



I’ll pick this up in the current repo state: first I’ll inspect the relevant loot/fish/edibles files and the freshness check path, then I’ll make the smallest corrections needed and run the check.

**Tool: todowrite**

---

## Assistant

_Thinking:_



**Tool: grep**

**Tool: glob**

**Tool: glob**

**Tool: glob**

**Tool: glob**

---

## Assistant

The matching docs point to the `sea/` and `table/` generated catalog flows. I’m narrowing on those rather than touching runtime worldgen paths.

_Thinking:_



**Tool: read**

---

## Assistant

_Thinking:_



**Tool: glob**

**Tool: glob**

**Tool: grep**

**Tool: grep**

---

## Assistant

_Thinking:_



**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_

**Addressing classification issues**

I’m seeing potential problems with the classification of fish and edibles. It looks like "slab" is causing false positives where it relates to the edible category. I’m wondering if changing it to "cut" might help? There are also issues with pool noodle misclassifying ingredients. The classifier may have tagged onion and rice crops incorrectly as seeds. I really need to spot-check everything before verifying the freshness and possibly running a final check on stale items. First, I should inspect the CSV tags for what's causing these issues, maybe using grep on ingredients.csv.

The spot-check found real false positives: sea edibles are pulling in UA building slabs because `slab` was treated as a food cue, and table edibles include obvious decor/non-food like `pool_noodle` and Vinery wine racks. I’m going to tighten those classifier exclusions and regenerate the catalogs.

**Tool: todowrite**

---

## Assistant

_Thinking:_

**Classifying fish types**

I’m trying to classify the minnow as a fish. It seems there are names without a reliable fish tag, and the EDIBLE_TAG returns the first edible option. However, the minnow tag might also be linked to foods? I might need a manual override to ensure the FISH_NAME appears before considering edible options. It gets tricky because "jellyfish" may not fit either. It’s all a bit confusing trying to get this right!

_Thinking:_

**Adjusting categorization for seafood**

I should adjust how I categorize tags for "fish" or "seafood". Right now, the animal tags are after "fish," but it might make sense to have them before instead. I also want to ensure that items like "raw mussel meat" or "fish fillet" are categorized properly as seafood. Maybe I can add a regex for seafood names. Some prepared dishes with cod should stay categorized as dishes, but raw items could go under seafood. I definitely need some updates here!

I’m also moving `aquaculture:minnow` back into fish/seafood. It was being treated as edible/animal product because tag and name heuristics were too broad for raw catch items.

**Tool: apply_patch**

---

## Assistant

_Thinking:_



One more small correction: the first patch moved minnow correctly, but I still need to remove the broad `slab` edible cue without losing the specific Elder Guardian food item.

**Tool: apply_patch**

---

## Assistant

Next I’m tightening the table classifier so raw seafood stays seafood and decorative/storage items don’t masquerade as drinks or dishes.

**Tool: apply_patch**

---

## Assistant

_Thinking:_



I’m regenerating the sea and table catalogs now, then I’ll run the `--check` freshness checks.

**Tool: bash**

**Tool: bash**

---

## Assistant

_Thinking:_



**Tool: read**

**Tool: read**

**Tool: grep**

**Tool: grep**

---

## Assistant

_Thinking:_

**Clarifying food classification**

I'm thinking about the classification of cooked perch regarding the fish species and its FISH_TAG. I’m not sure if cooked perch should have a raw fish tag. It seems like it should be labeled as edible. 

Maybe I should include EDIBLE_NAME before FISH_TAG for cooked varieties? I also noticed that the table has seafood and buckets, which could confuse if they’re labeled as non-food. Perhaps I should adjust the regex to specify what types of fish buckets are considered non-food?

_Thinking:_

**Examining food classifications**

I’m considering the ocean’s "Slab of Elder Guardian." It’s currently marked as a non-item, but I’m thinking it should be edible. The naming convention is tricky—'Slab of Elder Guardian' isn’t the same as 'elder guardian slab.' 

Also, is it better categorized as a prepared dish or a raw ingredient? Given the user's focus on fish and edibles, I might need to adjust that tag. For instance, cooked perch has a weird raw tag, but it should be marked edible. I need to ensure these classifications make sense!

_Thinking:_

**Clarifying bucket classification**

I'm thinking about adding "bucket of fish" to the NONFOOD category. It’s probably a good idea, but I’m unsure about "Bucket of Minnow." Should it just be excluded? I’ll need to ensure that the naming matches well; for instance, "minnow_bucket" should correspond with "bucket of minnow." I want to make sure everything aligns correctly in the table and that the rules are clear for future references.

The second spot-check caught two edge cases: `Cooked Perch` was still in fish species, and table seafood had fish buckets. I’m applying targeted overrides for cooked names and fish buckets, then regenerating again.

**Tool: apply_patch**

---

## Assistant

**Tool: apply_patch**

---

## Assistant

Regenerating the corrected catalogs and rerunning the focused checks.

**Tool: bash**

**Tool: bash**

---

## Assistant

_Thinking:_



**Tool: grep**

**Tool: grep**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_



The final sea pass still had edible block-form foods because the catch view should list held catch/food items, not placed blocks. I’m making blocks non-catch after decor is handled, and preserving the actual Elder Guardian slab item by name.

**Tool: apply_patch**

---

## Assistant

Regenerating sea once more after the block exclusion.

**Tool: bash**

---

## Assistant

_Thinking:_



The sea catch view now excludes placed blocks from catch-relevant categories; that reduces coral/decor counts too, which matches the catch-list purpose but is a broader side effect of treating blocks as non-catch.

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_

**Updating gear logs**

I think I need to exclude some bait or gear blocks, like the prismarine rod. I’ll make sure to check the item and look into the rod bundle block too. It's clear I need to update the AGENTS log since this is substantial. I should also add a timestamp note. Running a full sync and check could be necessary, and I need to ensure the manifest was built before code changes. Finally, I want to run a git diff before applying the patch.

The focused spot-check is clean for the reported fish/edible issues: raw fish species are fish, cooked fish/prepared seafood are edible, table fish buckets/pool noodles/wine storage are non-food. I’m adding the required repo edit-log note, then I’ll run both freshness checks.

**Tool: apply_patch**

---

## Assistant

_Thinking:_

**Evaluating agent notes**

I'm noticing something interesting: it seems like the AGENTS already had the same note regarding the environment. The mention of an existing line raises a question about whether there might be a patch or if this is just a duplicate. I need to read the top section to clarify. It’s essential to get a better understanding of the context before proceeding further with any adjustments!

**Tool: read**

---

## Assistant

_Thinking:_



Running `--check` for both lane catalogs now.

**Tool: bash**

**Tool: bash**

---

## Assistant

_Thinking:_

**Considering git commands**

Alright, let’s dig into this. I might need to use `git diff` or `git status` to check the changes in my repository. The `git status` command will show me the current state of the working directory and staging area, while `git diff` lets me see the differences between commits, branches, or working files. I wonder which one will give me the clarity I need. I’ll figure it out!

**Tool: bash**

**Tool: bash**

---

## Assistant

_Thinking:_



Both freshness checks are `FRESH`. The worktree has many pre-existing untracked/modified files, so I’m only reporting the files touched for this classifier/catalog pass and not touching unrelated state.

**Tool: todowrite**

---

## Assistant

Finished the fish/edibles spot-check and fixes.

Changed:
- `sea/scripts/classify_catch.py`
- `sea/catalog/CATCHES.md`
- `sea/catalog/catches.csv`
- `table/scripts/classify_ingredients.py`
- `table/catalog/INGREDIENTS.md`
- `table/catalog/ingredients.csv`
- `AGENTS.md`

Key corrections:
- `aquaculture:minnow` is now fish/seafood, not prepared edible/animal product.
- Cooked UA fish are edible, not fish species.
- UA slab/block false positives are out of sea edibles.
- Table false positives like `Pool Noodle`, Vinery wine storage, and fish buckets are non-food.
- Raw fish fillet and raw mussel meat are seafood.

Verification:
- `sea/scripts/sync_mods.sh --check` → `FRESH`
- `table/scripts/sync_mods.sh --check` → `FRESH`

---

## User

How many fish species are we working with so far. List them, along with biomes they belong to loosely realistic.

---

## Assistant

_Thinking:_

**Considering biomes for fish species**

I need to inspect the list of fish species and think about which biomes they might reasonably belong to. Since the user is looking for information, I'll want to provide a solid answer that includes 33 species and their loose biomes. I have the existing list, but I should also consider using more precise tags or classifications. I could perhaps summarize this in a table that outlines the raw catch species and their respective biomes as best as I can.

_Thinking:_

**Organizing fish species by biomes**

I’m considering that blackfish might belong in freshwater, while thinking about the Atlantic and Pacific oceans too. I need to categorize other species like perch and pike as freshwater fish in cold or temperate lakes, and lionfish in warm reefs. To keep things clear, I'll create a concise table that includes the 33 fish species and their associated loose biomes, possibly resembling Minecraft-like categories. Structuring the table by biome should help the user better understand the information.

So far: **33 fish species** in the catch catalog.

This excludes fillets, cooked dishes, guardian parts, loot, crates, tackle, and decor.

| Fish | Loose Realistic Biomes / Catch Zones |
|---|---|
| Arapaima | tropical rivers, wetlands, mangrove/swamp backwaters |
| Atlantic Cod | cold ocean, temperate ocean, coastal shelves |
| Atlantic Halibut | cold/deep ocean, northern coastal waters |
| Atlantic Herring | cold/temperate ocean, coastal schools |
| Bayad | warm rivers, savanna rivers, wetlands |
| Blackfish | rocky temperate coast, kelp coast, cold/lukewarm ocean |
| Bluegill | ponds, lakes, slow rivers |
| Boulti | warm lakes, tropical rivers, savanna wetlands |
| Brown Shrooma | mushroom fields, fungal caves, weird wetlands |
| Brown Trout | cold rivers, mountain streams, cold lakes |
| Capitaine | warm rivers, large tropical lakes |
| Carp | lakes, ponds, slow rivers, wetlands |
| Catfish | muddy rivers, swamps, warm lakes |
| Gar | swamp, bayou, slow warm rivers |
| Goldfish | ponds, village ponds, ornamental lakes |
| Jellyfish | lukewarm/warm ocean, reefs, open coast |
| Minnow | rivers, ponds, lakes, common freshwater |
| Muskellunge | cold/temperate lakes, large rivers |
| Pacific Halibut | cold/deep ocean, northern Pacific-style coast |
| Perch | lakes, rivers, temperate freshwater |
| Pink Salmon | cold rivers, cold ocean, river mouths |
| Piranha | jungle rivers, tropical wetlands |
| Pollock | cold ocean, open northern waters |
| Rainbow Trout | cold rivers, mountain streams, cold lakes |
| Red Grouper | warm ocean, reefs, tropical coast |
| Red Shrooma | mushroom fields, fungal caves, weird wetlands |
| Smallmouth Bass | temperate rivers, clear lakes |
| Synodontis | warm rivers, tropical freshwater |
| Tambaqui | jungle rivers, flooded forests, tropical wetlands |
| Tuna | deep ocean, open ocean, warm/lukewarm ocean |
| Raw Lionfish | warm ocean, reefs, tropical coast |
| Raw Perch | lakes, rivers, temperate freshwater |
| Raw Pike | cold lakes, rivers, marshy freshwater |

Best current shape: **freshwater is very full**, **warm/tropical rivers are strong**, **cold ocean is covered**, and **reef/warm ocean has lionfish/grouper/jellyfish but could use one or two more iconic fish later if we add another mod.**

---

## User

Can we make it require a "real lake" or "river" to actually get fish?

---

## Assistant

_Thinking:_



Yes, but with a split:

| Requirement | Launch-safe? | How |
|---|---:|---|
| **River biome required for river fish** | Yes | Loot tables / biome predicates |
| **Ocean biome required for ocean fish** | Yes | Loot tables / biome predicates |
| **Swamp/wetland fish only in wetland biomes** | Yes | Loot tables / biome predicates |
| **“Real lake” by water size/depth, not just biome** | Maybe, but needs code | Custom predicate/mod logic to check connected water volume/depth |
| **Prevent puddle fishing** | Yes-ish | Require vanilla `in_open_water`, plus biome gating |

Recommended launch version:

- Fish only roll in valid **water-class biomes**: `river`, `ocean/coast`, `swamp/wetland`, `lake-like biomes`, `cave water`.
- Small puddles in plains/forest/etc. should give mostly **junk, algae, minnows, or nothing useful**, not real fish.
- Use vanilla-style **open water** requirement where available so a 1x1 hole is not optimal.
- Treat “lake” as **biome/tag based** for now, not physically measured water body size.

For true “real lake” detection, we’d need custom logic like:

- Bobber is in water.
- Connected water volume exceeds a threshold.
- Water is at least N blocks deep nearby.
- Maybe has sky access unless cave-class.
- Maybe not player-placed/too artificial.

That’s doable, but I’d defer it unless puddle-fishing actually becomes a problem. For launch, biome-gated fish pools plus open-water checks gets us 80% of the feel with much less risk.

---

## User

Sounds good enough keep it straight forward I guess. Nothing to spill milk over.

---

## Assistant

Agreed. Straightforward rule:

- **Biome decides the fish pool.**
- **Open-water check discourages puddles.**
- Bad/irrelevant water gives **junk, algae, minnow-tier catches, or very low value**.
- No custom “real lake detector” unless testing proves puddle fishing is exploitable.

This keeps the pack feeling sane without building a fragile water-volume system.

---

## User

Now out of the fish we have, do they all feel like they fill a void? I want it curated to provide a good inventory experience but also variety for the chefs and maybe some specials to really look out for that are rare enough to amtch their super cool benefits.

---

## Assistant

_Thinking:_

**Planning an analysis response**

The user is asking for an analysis, so I need to prepare a current list based on prior information. Curated recommendations might be useful, and it seems like I should infer lane 02/03. They didn’t request edits, and it looks like no tools are necessary. However, the project advises checking the documentation first unless it’s a casual request. I’ll aim to be direct and concise while including options to keep, cut, or defer items.

Not all 33 need equal weight. The roster is good, but the inventory experience will be better if we treat them as **roles**, not 33 separate “important” items.

**Short Read**
Keep the full roster as variety, but curate it into:

| Tier | Purpose | Inventory Feel |
|---|---|---|
| Common staples | everyday food and basic recipes | predictable, stackable, useful |
| Regional fish | makes biomes feel different | variety without clutter |
| Chef fish | specific cooking gates | worth saving |
| Trophy/special fish | rare, memorable, marketable | “oh nice” moment |
| Weird fish | flavor, quests, collection | limited, not spammy |

**Definitely Filling A Void**
| Fish | Role |
|---|---|
| Cod, Pollock, Herring | everyday ocean staples |
| Bluegill, Perch, Carp, Minnow | common freshwater staples |
| Trout, Salmon | cold river / mountain identity |
| Catfish, Gar | swamp / muddy-water identity |
| Grouper, Lionfish, Tuna | warm ocean / reef / deep ocean identity |
| Halibut | cold deep-ocean prize |
| Arapaima, Tambaqui, Piranha | jungle/tropical river identity |
| Shrooma variants | weird biome special |
| Jellyfish | odd ocean ingredient / utility candidate |

**Potential Clutter If All Common**
These are fine, but should not all be equally common:

| Fish | Recommendation |
|---|---|
| Bayad | regional warm-river uncommon |
| Boulti | warm lake/savanna uncommon |
| Capitaine | tropical river uncommon |
| Blackfish | rocky/cold coast uncommon |
| Synodontis | warm river uncommon |
| Muskellunge | lake predator uncommon/rare |
| Goldfish | ornamental/pond oddity, not food-staple |

**Chef Specials To Look Out For**
These should be rare enough to match strong dishes or market value:

| Fish | Special Role |
|---|---|
| Tuna | open-ocean prize; crew speed / sailing dish |
| Atlantic Halibut | cold deep-ocean prize; hearty winter dish |
| Pacific Halibut | alternate cold-ocean prize; feast-grade |
| Arapaima | giant tropical river trophy; high-value stew/roast |
| Tambaqui | jungle river delicacy; rare seasonal dish |
| Piranha | dangerous/exotic ingredient; sharp combat/speed buff dish |
| Red Grouper | reef prize; warm-ocean chef dish |
| Lionfish | rare reef venom/exotic dish; strong but risky theme |
| Jellyfish | weird utility ingredient; night vision/glow/water-breathing style |
| Brown/Red Shrooma | mushroom biome specials; strange potion-adjacent food |

**Inventory Rule I’d Use**
Do not make every fish a separate daily cooking requirement.

Better shape:

- Common fish can substitute into `freshwater_fish`, `ocean_fish`, `river_fish`, `small_fish`, `white_fish`.
- Recipes ask for broad tags most of the time.
- Signature dishes ask for named rare fish.
- Quests/shops occasionally request named regional fish.
- Rare fish get higher value, dish buffs, or chef-board demand.

**Keep / Cut / Defer**
| Fish Group | Decision |
|---|---|
| Core staples | Keep common |
| Regional warm/cold/fresh/ocean fish | Keep, but weight by biome |
| Trophy fish | Keep rare and valuable |
| Goldfish/Jellyfish/Shrooma | Keep as oddities, not staple food spam |
| Duplicate-feeling whitefish | Keep under broad recipe tags |
| Adding more fish mods | Defer until this roster feels thin in play |

The current roster is enough. The curation work is mostly **weighting and recipe tagging**, not adding more species.

---

## User

Ok, but lets codify this last few messages into the lane.

---

## Assistant

_Thinking:_

**Inspecting workstreams**

I’m thinking about the need to edit workstreams, particularly lane 02, perhaps SEA_SPEC. The user mentioned codifying this into the lane, which makes sense. I already have some context, but I realize I really need to read the documentation to ensure I'm on the right track. It's all about making sure I understand how to inspect the workstreams in detail, so I can make the appropriate adjustments.

I’ll codify this in Lane 02 rather than adding a new system: biome/open-water gating, fish role tiers, and rare chef-special handling in the existing lane/spec docs.

**Tool: todowrite**

---

## Assistant

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_

**Editing workstreams and documentation**

I need to go through the workstreams and the SEA_SPEC to make necessary edits. I think adding a table in the SEA_SPEC could help organize information better. Also, I need to apply a patch to the documentation. It’s important to keep things simple, so I should ensure there are no nested bullets and everything remains flat. Clear and organized documentation can make a big difference!

I found the right home: `SEA_SPEC.md` gets the durable design rules, and `workstreams.md` gets the lane operating summary. I’m keeping this as curation/weighting guidance, not a new technical subsystem.

**Tool: apply_patch**

---

## Assistant

**Tool: apply_patch**

---

## Assistant

_Thinking:_

**Updating logs and reviewing changes**

I need to update the AGENTS log first to keep everything organized. After that, I think it will be beneficial to read through any differences or changes. It’s important to ensure that I'm on top of things, and checking for updates will help me stay informed. I'm curious about what new information might be revealed in the changes, so I'll approach this with an open mind!

The lane now captures the straightforward gating and role-based fish roster. I’m adding the required edit-log note and checking the resulting diff.

**Tool: apply_patch**

---

## Assistant

_Thinking:_



`AGENTS.md` changed since the earlier read, so I’m checking the current top of the file and will insert the note without disturbing any new entries.

**Tool: read**

---

## Assistant

There were new Lane 11/LANES entries, so I’m appending my note after the current 2026-07-06 block.

**Tool: apply_patch**

---

## Assistant

**Tool: bash**

**Tool: bash**

---

## Assistant

_Thinking:_

**Figuring out git diff**

I realize there’s no output because the files are untracked. Maybe I should use `git diff --no-index` since untracked files aren't in the index. I need to read the relevant sections for more clarity on how to handle these untracked files. It's a bit tricky, but I think I can figure this out! I'll explore the options further to get the results I’m looking for.

Those docs are currently untracked in git, so `git diff` has no tracked baseline to show. I’m verifying by reading the edited sections instead.

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

The codified text is in place. I noticed the docs are untracked, so there’s no tracked diff to verify against, but the edited sections read back correctly.

_Thinking:_



**Tool: todowrite**

---

## Assistant

Codified in Lane 02.

Updated:
- `SEA_SPEC.md`
- `workstreams.md`
- `AGENTS.md`

Captured decisions:
- Fish pools use **biome/water-class + open-water checks**.
- No custom “real lake” detector unless puddle fishing becomes a real exploit.
- Irrelevant puddles mostly produce **junk/algae/tiny or low-value catches**.
- Current **33 fish species stay**, but are curated by role.
- Common fish use broad recipe tags.
- Named rare fish become chef specials, quest asks, or market-board demand.

Chef-special candidates recorded:
`tuna`, `Atlantic/Pacific halibut`, `arapaima`, `tambaqui`, `piranha`, `red grouper`, `lionfish`, `jellyfish`, and `shrooma` variants.

---

## User

---

## Assistant

_Thinking:_

**Summarizing conversation progress**

I need to output a summary of our conversation, making sure to include the current status of the incomplete patch. We ended after the SEA_SPEC patch, and I need to note that before moving on to workstreams/AGENTS/todo, there’s still some work to do. I'll also need to mention the earlier completed classifier. Finally, I’ll ensure the structure is exact. Alright, I have a clear path forward!

## Goal
- Codify Lane 02 fish gating/curation rules: straightforward biome/open-water fish pools, inventory-friendly species roles, and rare chef-special candidates.

## Constraints & Preferences
- Keep implementation straightforward; avoid custom “real lake” water-volume detection unless playtesting proves puddle fishing is exploitable.
- Biome/water-class should decide fish pools; vanilla-style open-water checks should discourage puddles.
- Curate fish for good inventory experience: broad recipe tags for staples, named gates only for rare/special chef fish.
- Preserve cozy ocean-to-plate pack shape; no overbuilt/fragile systems.

## Progress
### Done
- Cleaned fish/edible classifiers and regenerated catalogs.
- Verified:
  - `sea/scripts/sync_mods.sh --check` → `FRESH: catalog matches the current mod set (built 2026-07-06 02:35:14).`
  - `table/scripts/sync_mods.sh --check` → `FRESH: catalog matches the current mod set (built 2026-07-06 02:22:39).`
- Updated `AGENTS.md` edit log for classifier/catalog work.
- Answered current roster count: 33 fish species.
- Patched `SEA_SPEC.md` §4 catch matrix with:
  - fish-pool gate rule
  - no custom “real lake” detector by default
  - 33-species roster doctrine
  - fish roles: common staples, regional fish, chef fish, trophy/special fish, weird fish
  - chef-special candidates

### In Progress
- Need finish codifying same decisions into Lane 02 operating summary in `workstreams.md`.
- Need update `AGENTS.md` edit log for the new `SEA_SPEC.md` / lane-doc change.
- Need verify diff after doc edits.

### Blocked
- (none)

## Key Decisions
- Use biome/water-class + open-water gating instead of physical connected-water lake detection: simpler, lower-risk, good enough for launch.
- Irrelevant/small water should roll mostly junk, algae, tiny/common catches, or low-value food rather than full regional fish.
- Keep all 33 fish species, but curate by role and weighting so they add variety without inventory clutter.
- Common fish should feed broad recipe tags; rare/special fish can be named recipe/quest/shop gates.
- Chef-special candidates: tuna, Atlantic/Pacific halibut, arapaima, tambaqui, piranha, red grouper, lionfish, jellyfish, shrooma variants.

## Next Steps
- 1. Add concise Lane 02 note to `workstreams.md` under `## 02 Fishing & Oceans`.
- 2. Add `AGENTS.md` edit-log entry for codifying fish gating/curation.
- 3. Run `git diff -- SEA_SPEC.md workstreams.md AGENTS.md` or equivalent to verify only intended doc changes.
- 4. Mark todos complete if using the todo tool.

## Critical Context
- Current catch catalog after classifier cleanup:
  - `Fish species`: 33
  - `Edible — cooked / prepared`: 35
  - `Loot — junk / treasure / crate`: 12
- Fish species listed in `sea/catalog/CATCHES.md` include Aquaculture species plus Upgrade Aquatic raw lionfish/perch/pike.
- `SEA_SPEC.md` patch already applied after line ~100 in §4:
  - added `**Fish-pool gate.**`
  - added `**Roster doctrine.**`
  - added `**Chef-special candidates.**`
- Worktree had many pre-existing untracked/modified files; avoid treating unrelated state as part of this task.

## Relevant Files
- `/home/michael/projects/new-haven/SEA_SPEC.md`: primary Lane 02 spec; already patched with fish gating and curation doctrine.
- `/home/michael/projects/new-haven/workstreams.md`: Lane 02 operating summary; still needs concise codification.
- `/home/michael/projects/new-haven/AGENTS.md`: edit changelog; needs new note for current doc change.
- `/home/michael/projects/new-haven/sea/catalog/CATCHES.md`: generated fish roster/counts.
- `/home/michael/projects/new-haven/sea/scripts/classify_catch.py`: fish/catch classifier previously tightened.
- `/home/michael/projects/new-haven/table/scripts/classify_ingredients.py`: ingredient classifier previously tightened.

---

## User

How are simple boat crafting and such looking, and then their travel and cannons and all that jazz related to the rest of the Sea and worldgen we have going on.

---

## Assistant

_Thinking:_

**Inspecting documentation**

I need to check the relevant documents since the user is looking for an answer related to their question. It seems non-trivial since the information may require a deeper understanding. I shouldn't make edits unless the user specifically requests them. I might start by reading the introductory part of the documents, possibly lane 02, especially focused on world generation. I'll make sure to provide a commentary update after my review.

I’ll ground this in the current lane docs rather than guessing: Lane 02 for boats/sea, Lane 01 for worldgen/seed, and the core vision/config notes where travel/combat expectations are usually captured.

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

The current docs treat boats as day-one travel and “place” content, but cannons are not actually specified yet. I’m checking whether Small Ships itself or any naval-combat note appears elsewhere before I give you a firm read.

**Tool: grep**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_



Current state: Small Ships is clearly in-scope, but naval combat/cannons are only implied by “Naval Cargo” wording, not designed. I’ll separate what is settled from what needs a lane decision.

**Current Read**
Simple boats are in a good place conceptually: **Small Ships is planned as day-one sailing with a cheap early recipe**, and that fits the whole Sea/worldgen direction well.

Cannons/naval combat are **not yet actually specced**. Nothing in the current Sea spec says “ships have cannons,” “naval combat is a loop,” or “pirate/raider combat belongs at launch.”

**What’s Settled**
| Topic | Current Direction | Fit |
|---|---|---|
| Simple ship crafting | Day one, cheap early recipe | Strong fit |
| Sailing role | Opens the ocean immediately | Core loop |
| Worldgen relationship | Big oceans, islands, fjords, home-port spawn | Strong fit |
| Travel hierarchy | Ships + rail preferred; no early teleport | Strong fit |
| Ocean danger | Opt-in: depth, monuments, caves, storms, night | Strong fit |
| Early water safety | Ordinary dock fishing and early sailing stay safe | Locked by vision/spec |

**How Boats Fit The Pack**
Ships are the glue between Lane 01 and Lane 02.

The worldgen is aiming for:
- deep, wide, navigable oceans
- sparse islands
- fjord/coastal terrain
- home-port spawn chosen after seed review
- settlements spaced far enough that a sail matters

That makes Small Ships more than a convenience mod. They are the first “the world is big” mechanic. You craft a boat early, leave the home coast, fish different water classes, find islands, shipwrecks, monuments, coastal towns, cave entrances, and bring food/loot home.

The best version is:
- vanilla boat = tiny local movement
- Small Ships = early expedition/cargo identity
- rail = later settlement-to-settlement infrastructure
- elytra = late gliding, not sustained transport
- teleport = absent at launch

**Crafting**
I’d keep ship crafting simple and early.

Recommended shape:
- first Small Ship craftable from ordinary wood, wool/canvas/sail material, chest/barrel, maybe rope/string
- no iron-heavy gate
- no monument/deep-ocean gate
- no Create gate
- bigger/fancier ships can cost more, but the first real sailing vessel should be first-session reachable

Reason: if the ocean is the map, the ship cannot be a midgame unlock.

**Travel**
Travel should feel like “voyage,” not “commute tax.”

So boats should support:
- carrying fish, crates, trade goods, food, maps
- safe daytime coastal travel
- meaningful island hopping
- trips far enough that Distant Horizons and big terrain matter
- return-home pressure from full inventory, weather, night, or hunger, not constant mob harassment

This connects directly to the catch matrix:
- coast = safe everyday fishing
- open ocean = bigger species/map leads
- deep/structure_near = higher crate/relic odds
- storm/night = optional higher-risk, higher-reward trips

**Cannons**
Cannons are the risky part.

They can fit only if they are treated as **expedition tools / atmosphere / event defense**, not as a naval-combat meta.

I would not make cannons a launch pillar unless a specific mod already ships them cleanly with Small Ships and they behave well on a dedicated server.

Launch-safe cannon policy:
- **Allowed:** decorative harbor cannon, signal/flares, rare shipwreck defense moment, optional monument approach tool.
- **Risky:** ship PvP, griefable block damage, explosive terrain damage, mandatory pirate raids, best-in-slot ranged combat.
- **Probably cut/defer:** broad naval warfare loop.

If cannons exist, I’d configure them like:
- no terrain griefing
- no claim damage
- ammo expensive enough that it is not spam
- useful against specific opt-in sea threats only
- not needed for fishing, sailing, monuments, or progression

**Best Design Call**
For launch:

| Feature | Recommendation |
|---|---|
| Small Ships | Keep |
| Cheap first ship | Keep |
| Cargo/travel identity | Keep |
| Ship weapons | Defer unless already stable and configurable |
| Cannons as combat progression | Cut |
| Cannons as harbor decor / rare event flavor | Maybe later |
| Pirate/naval combat loop | Defer |

The pack’s sea should say: **“let’s sail out and see what’s over there,”** not **“gear up for naval combat.”**

The only current doc gap is that `SEA_SPEC.md` says “ship recipe check” but does not yet define the exact recipe philosophy or cannon policy. That would be worth codifying before pack assembly.

---

## User

I like the way you describe it. I want boats to be more of a livable and for cargo hauling across sea

---

## Assistant

_Thinking:_



I’ll capture that as the Lane 02 ship doctrine: boats are not combat platforms, they are small livable sea vehicles and cargo haulers that make ocean distance meaningful.

**Tool: apply_patch**

---

## Assistant

The Sea spec now makes ships livable cargo vessels and explicitly keeps cannons out of the launch core. I’m mirroring that in the operating board and quest notes so it doesn’t get lost during assembly.

**Tool: apply_patch**

---

## Assistant

I’m also tightening the Ocean quest wording so “Naval Cargo” means hauling and provisioning, not combat.

**Tool: apply_patch**

---

## Assistant

I’ll add the required project edit-log note and verify the touched sections.

**Tool: apply_patch**

---

## Assistant

_Thinking:_



`AGENTS.md` changed again, so I’m reading the current changelog before inserting the note.

**Tool: read**

---

## Assistant

There’s a new rare-ingredients entry now; I’m inserting the ship note next to the Lane 02 notes.

**Tool: apply_patch**

---

## Assistant

The doc changes are in place. I’m reading the edited sections back to check they line up.

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

Captured that direction.

Updated:
- `SEA_SPEC.md`
- `workstreams.md`
- `quests.md`
- `AGENTS.md`

Ship doctrine now says:
- Boats are **small livable cargo vessels**, not war machines.
- First ship should be **day-one / first-session reachable**.
- Emphasis is on **sleep, storage, hauling fish, crates, trade goods, supplies, maps, lanterns, barrels, bedrolls**.
- Long trips should end with a **full hold and a reason to return to port**.
- Cannons/naval combat are **not launch core**.
- If cannons ever appear, they must be optional, non-griefy, server-safe, and not part of progression.

Also clarified `Naval Cargo` in `quests.md` as a hauling/provisioning quest, not a combat quest.

---

## User

How does this change things.

---

## Assistant

It shifts ships from “a way to move faster” into one of the pack’s main loops.

**Before**
- Boats were mostly: craft early, sail to ocean content.
- Sea gameplay centered more on fishing tables, monuments, caves, and treasure.
- “Naval Cargo” was ambiguous and could drift toward cannons/combat.

**After**
- Boats become the **mobile base / working vessel** for the sea.
- Ocean distance matters because you can haul enough home to justify the trip.
- The ship becomes the bridge between fishing, cooking, trade, worldgen, and settlement life.
- Cannons stop pulling the lane toward combat.

**Practical Design Changes**
| Area | What Changes |
|---|---|
| Crafting | First ship should be easy and early, not gated by iron, Create, monuments, or deep diving. |
| Progression | Better ships should mean more cargo/comfort/range, not more damage. |
| Loot | Crates, fish, trade goods, maps, relics, and supplies should be worth hauling home. |
| Worldgen | Big oceans and sparse islands become useful because ships can support longer trips. |
| Quests | `Set Sail` teaches travel; `Naval Cargo` teaches loading up and returning with goods. |
| Economy | Fish/crates/trade goods can feed player shops, Hearthfolk stands, and settlement markets. |
| Threat | Danger stays destination-based: monuments, caves, storms, night trips. Not normal sailing. |
| Cannons | Deferred/flavor-only unless they are safe and optional. No naval-combat progression. |

**What It Implies For Mods/Config**
Small Ships becomes more important. We should test:
- how early the first usable ship can be crafted
- whether it supports enough storage
- whether sleeping or “livable” behavior is native or needs nearby Comforts/sleeping bags
- whether ships handle broad oceans, ice, rivers, and chunk loading cleanly
- whether any ship weapon features exist and can be disabled/ignored

**What It Implies For Worldgen**
The seed hunt should care even more about:
- connected seas
- island chains
- good coastal spawn
- fjords and sheltered bays
- reachable but meaningful distances
- coastal structures/towns not too dense

A boat should make the world feel large but manageable.

**Core Loop Becomes**
`build a small ship → stock it → sail out → fish/explore/trade → fill cargo → return to port → cook/sell/store → plan the next voyage`

That is stronger and more distinctive than “boat to dungeon.”

---

## User

Take a look at some of the seeds that were generated by the seed cycler. Are they fitting the vibe checks for where we are beginning to vneture here?

---

## Assistant

_Thinking:_



I’ll inspect the seed review outputs and maps already produced by the cycler, then judge them against the updated “home-port plus livable cargo sailing” vibe: connected seas, island chains, protected coast, meaningful voyage distance, and sparse coastal landmarks.

**Tool: todowrite**

---

## Assistant

**Tool: glob**

**Tool: glob**

**Tool: glob**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_

**Inspecting directories**

I think I need to inspect some directories and maybe check the file names. To do that, I should use a command to read the directory. There’s a straightforward way to go about this, and it’s important to make sure I get the right information. I want to ensure that I'm thorough and precise in this process, so I'll approach it carefully and double-check as I go!

The active Phase 1 gallery exists under `preview-shots/worldgen-phase-1/live/`; `seed-test/` is absent in this workspace view, so I’m using the rendered live candidates and feedback file.

**Tool: read**

**Tool: read**

**Tool: glob**

**Tool: glob**

**Tool: glob**

---

## Assistant

_Thinking:_

**Inspecting images**

I need to inspect the images and read the attachments. I’m thinking about how to identify maybe the top four candidates from those images. I'll focus on using the tools available to read and analyze them effectively. If I can extract useful details from the images, that should help me figure out which ones stand out as the top choices. Let's see how this goes!

The feedback file has 2 keeps and 2 maybes. I’m opening those map images first, plus a couple top-scoring unrated controls, so the read is visual rather than just score-based.

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_

**Exploring image semantics**

I’m thinking I need to get into image semantics, but I wonder if there are json metrics that might be missing? It seems like the search results don't include a seed-test and only show live images, not json data. Maybe I can utilize images visually, but I need to inspect more of the top outputs, like the one numbered 8173. There's clearly a lot to unpack here!

The two kept seeds are both viable but lean differently: `-334218630934036477` is the stronger archipelago/cargo-voyage fantasy, while `618816946189` is more protected inland-sea/pass geography. I’m checking the remaining maybe/top candidates for whether any beats those under the new ship doctrine.

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_

**Considering file inspection tools**

I’m thinking about how to mention that I might not be able to inspect structures or biomes due to low detail. Maybe I should use bash to list the count of files instead of using the cat command. I wonder if I should parse items with something like rg, but that might not be the best approach. Using bash with a Python script to count images sounds possible, but tools suggest avoiding 'ls' for file searches. I definitely need to update my to-do list.

The top unrated seeds mostly score well by ocean metrics, but several put spawn in awkward open-water/deep-water positions or wrap the first 5k in too much land choke. For the new cargo-boat fantasy, the human-kept seeds still look like the best shortlist, with `8173` worth a maybe if you want a more island-hop dense start.

**Tool: todowrite**

---

## Assistant

_Thinking:_



I’m done with the visual pass; no file edits needed. The recommendation is to BlueMap the two keeps first, with one optional backup candidate if we want a denser island-hop start.

**Tool: todowrite**

---

## Assistant

---

## User

Lets  take some pressure off of "cargo boat" that was just one isntance of what baots woulds likely be in what we've discuseed so far of the server. Take a slightly fresher look, and think of all the pillars and lanes of new haven.

---

## Assistant

_Thinking:_

**Considering user requests**

The user seems to be looking for a conceptual answer without needing any edits. I’m thinking maybe the previous context provides enough information already. I should consider formulating a broader role for boats, mentioning how they serve as homes, social spaces, and tools for exploration. The user’s comment about taking pressure off suggests they want to revise the documents. I should implement small edits to soften the focus on cargo and update relevant specifications accordingly.

I’ll soften the docs so “cargo hauling” becomes one expression of boats, not the whole identity, and reframe ships around the full New Haven pillars: lived-in travel, fishing, social trips, exploration, trade, and home-port settlement rhythm.

**Tool: apply_patch**

---

## Assistant

The Sea spec now treats cargo as one boat use, not the boat thesis. I’m updating the operating board and quest wording to match.

**Tool: apply_patch**

---

## Assistant

I’m also changing the quest copy so “Naval Cargo” is a provisioning/return-to-port beat, not the whole ship fantasy.

**Tool: apply_patch**

---

## Assistant

I’ll update the edit log and then give the fresher cross-lane read.

**Tool: apply_patch**

---

## Assistant

Reframed it.

The better read is: boats are not “cargo boats.” They are **livable sea vessels**.

Cargo is one use case, but the broader role is tying the whole server together:

| Pillar / Lane | Boat Role |
|---|---|
| Sea / Fishing | Deck fishing, different waters, longer trips, rare catches |
| Worldgen | Makes big oceans, islands, fjords, and coastlines playable |
| Cooking | Brings back fish, rare ingredients, beach foods, feast supplies |
| Seasons | Year-round food access when farming slows, especially winter |
| Multiplayer | Social voyages, shared fishing nights, group exploration |
| Economy | Modest hauling of fish, crates, trade goods, shop stock |
| Structures | Reaching monuments, shipwrecks, coastal towns, cave entrances |
| Quests | `Set Sail`, `Naval Cargo`, `The Deep Catalog`, server exploration goals |
| Atmosphere | Lanterns, bedrolls, barrels, maps, docks, harbor life |
| Travel Hierarchy | Early sea travel before rail; not replaced by teleport or elytra |

So the design target is:

`small livable boat → sail out with friends or supplies → fish/explore/island-hop → bring back stories, food, finds, maybe cargo → return to port`

Not:

`cargo ship simulator`

And not:

`naval combat progression`

I updated:
- `SEA_SPEC.md`
- `workstreams.md`
- `quests.md`
- `AGENTS.md`

The docs now say boats support **travel, fishing, social trips, modest cargo, exploration, and home-port rhythm**, with cannons still outside launch core.

---

## User

so boats seem to be lining up. Take a look further at the seeds and what you can determine distance wise and speeds for the boats to target. Also what boats and items are available from the mod. What recipes exist? Etc.

---

## Assistant

_Thinking:_

**Investigating workspace issues**

I need to start investigating what's going on. First, I should probably check the todos and see what I need to do. I'm wondering if I need to read the mod jars? That might give me some insights. It could be helpful to examine the project workspace as well. I definitely need to inspect the files to figure out the problem. There’s a lot of digging to do!

I’ll look at three things together: the Phase 1 maps for practical voyage distances, Small Ships’ available items/recipes from the local mod data, and any speed/config surfaces we can target for first-session sailing.

**Tool: todowrite**

---

## Assistant

**Tool: glob**

**Tool: grep**

**Tool: grep**

**Tool: grep**

**Tool: glob**

---

## Assistant

_Thinking:_

**Inspecting recipes and archives**

I need to inspect the full catalog and the recipes. I’m wondering if I can use bash with the command `jar tf` to list the contents of a jar file. I think using bash is fine, as long as I avoid using `grep` or `cat` for this task. Maybe I should consider using Python, but first, I really need to read the files to understand their structure.

Small Ships is present locally as `smallships-neoforge-1.21.1-2.0.0-b2.1.jar`, and the catalog already shows more ship variants than recipes expose. I’m reading the catalog and recipe scrape, then I’ll inspect the jar for config/default data.

**Tool: read**

**Tool: read**

**Tool: read**

**Tool: read**

---

## Assistant

_Thinking:_

**Inspecting the jar file**

I need to inspect a jar file, so I’m thinking of using the bash command `jar tf` to list its contents. That might be a bit of a hefty output, but that’s okay. I could also try using `unzip -p` to view specific configs inside it. The idea is to get a clear look at what’s inside the jar without loading everything at once. Let's see how that works out!

The scraped recipes only include cog, galley, brigg, drakkar plus sail/cannon/ammo; the item registry also includes rowboat, dhow, and war_galley with no scraped recipes. I’m checking the jar contents to see if those are hidden/no-recipe entities, configs, or unfinished items.

**Tool: bash**

---

## Assistant

_Thinking:_

**Sorting out tools for extraction**

I'm considering whether I need to use javap for constants configuration. It seems like I should run javap with -classpath. Then, for extracting JSON recipes, I think using `unzip -p` is the right approach, as I want to use bash instead of cat. I'm wondering if I really need grep here; maybe I can use strings instead. Ah, I see we have a grep tool without binary, so I'll definitely stick with javap for this task.

The jar confirms only four implemented ship entity families in this build: cog, galley, brigg, drakkar. Rowboat/dhow/war_galley are item/model assets only here, with no recipes and no entity classes visible, so they are not safe to plan around for launch.

**Tool: bash**

**Tool: bash**

**Tool: bash**

**Tool: bash**

**Tool: bash**

**Tool: bash**

---

## Assistant

_Thinking:_



**Tool: bash**

**Tool: bash**

**Tool: bash**

**Tool: bash**

**Tool: bash**

---

## Assistant

_Thinking:_



The config surface is rich: per-ship speed, acceleration, storage size, biome modifiers, cannon destruction/damage, general cargo/cannon/paddle modifiers. I’m checking for an existing generated config file; if none exists, defaults will need to be generated by a boot smoke or extracted from docs/code.

**Tool: glob**

**Tool: glob**

**Tool: glob**

**Tool: grep**

---

## Assistant

_Thinking:_

**Estimating travel distances**

I need to calculate the distances in blocks from spawn to the nearest islands or channels in a Minecraft environment. My focus is determining the ideal speeds for boats to reach their targets and specifying speeds in blocks per second. The baseline for a Minecraft day is around 20 minutes, which may vary with different mods, like Better Days. Vanilla boat speed is roughly 8 blocks per second, while elytras are significantly faster. I’m thinking about target voyage distances: micro (500-1000 blocks), outing (1500-3000), expedition (5000-8000), up to the world border (10k-15k).

_Thinking:_

**Recommending travel targets**

I think it's important to set empirical targets based on travel time rather than just raw values. This way, I can ensure that the recommendations will be practical and usable for whatever scenario the user is considering. It’s about tuning the experience to match the actual time it takes to travel, allowing for a more effective and efficient approach. This emphasizes usability over theoretical calculations, which could be more useful in the real world.

No generated Small Ships config is present yet, so exact default numeric speeds/storage are not in the workspace. I can still identify the tunable fields and set practical voyage-time targets from the maps; a boot smoke later should generate the TOML so we can set exact values.

**Tool: bash**

**Tool: bash**

**Tool: bash**

**Tool: bash**

**Tool: bash**

**Tool: bash**

---

## Assistant

_Thinking:_

**Exploring configuration options**

I'm thinking I might need to check the default configurations for passenger and storage settings. It could be helpful to search strings for any default values. It seems like using Java and enclosing `SmallShipsConfig` might be a good way to structure that. Maybe I could set up a static builder with constants to simplify the process. There’s a lot to consider, but this direction feels promising!

Recipes are cheap enough for day-one sailing in material terms, but they depend heavily on leads: sail costs 2 leads, and every ship recipe costs more leads on top. That may accidentally gate sailing behind slime/trader luck unless we add a New Haven rope/lead recipe or quest reward.

**Tool: bash**

---

## Assistant

_Thinking:_



The bytecode includes the default config comments/values. I’m reading the saved `javap` output around the common-config sections to pull the exact defaults without booting the server.

**Tool: read**

---

## Assistant

Defaults say speeds are configured in `km/h`. Current default max speed appears to be 30 km/h for the ships I checked, which is about 8.3 blocks/sec if the mod’s unit display is literal. That lines up closely with vanilla boat travel speed.

**Tool: read**

---

## Assistant

**Tool: read**

---

## Assistant

**Tool: read**

---

## Assistant

_Thinking:_

**Summarizing implementation needs**

I need to summarize all the defaults I'm working on. It looks like I might be missing the brigg rest and potentially haven't implemented the Dhow or rowboat entity classes. I also think I need to have exact recipes for all the variants using the same wood, plus a table. Maybe I should include distances from seeds and use image scales for approximation. There’s a suggestion about the red, orange, yellow, and white distance lines. Should I modify the docs? The user asked me to take a look, so I might just confirm that I didn't edit them. I might also update my to-do list to complete tasks.

The useful default values are now clear: cog is the big hauler by storage, brigg is the fastest, galley/drakkar are social/crew ships. Cannons are craftable by default and destructive by default, so they need an explicit launch config/recipe decision if we keep Small Ships as-is.

**Tool: todowrite**

---

## Assistant

**Short Read**
Boats still line up well. The current seeds are mostly asking for **5k-10k block voyages**, not tiny pond hopping and not absurd 30k ocean crossings. Small Ships defaults look close on speed, but recipes need a lead fix and cannons need to be disabled or defanged for launch.

**Seed Distance Read**
The Phase 1 maps use guide boxes:
- white = 5k from spawn
- yellow = 10k
- orange = 15k
- red edge = 20k

For the best current seeds:

| Seed | Distance Feel | Boat Fit |
|---|---|---|
| `-334218630934036477` | Strong archipelago within 5k-10k, major ocean beyond | Best for voyages, island hopping, return-to-port loop |
| `618816946189` | Protected inland-sea/pass shape, good 10k-15k expansion | Best for home-port bay plus routes around land |
| `8173` | Dense island-hop feel inside 5k-10k | Good backup if we want more frequent shore stops |
| `-818759826166579052` | Lots of nearby coast but more broken/land-choked | Maybe; less clean as a sea-voyage world |
| `-5551847980873` | Good ocean mass, but spawn area is more open/less sheltered | Maybe; needs BlueMap/spawn check |

Practical voyage bands:
| Trip Type | Blocks | Desired Feel |
|---|---:|---|
| Harbor/local fishing | 250-800 | quick outing |
| Nearby island/coast | 800-2,000 | one casual trip |
| Good sea run | 2,000-5,000 | meaningful voyage |
| Expedition | 5,000-10,000 | pack supplies, maybe group trip |
| World-border scale | 10,000-15,000 | major route, not routine commute |

**Speed Targets**
Small Ships config says speed is in `km/h`.

Useful conversion:
- `30 km/h` = about `8.3 blocks/sec`
- `35 km/h` = about `9.7 blocks/sec`

At those speeds:
| Distance | 30 km/h | 35 km/h |
|---:|---:|---:|
| 1,000 blocks | ~2 min | ~1.7 min |
| 3,000 blocks | ~6 min | ~5 min |
| 5,000 blocks | ~10 min | ~8.5 min |
| 10,000 blocks | ~20 min | ~17 min |

That is about right. I would not make ships much faster. The world should feel large, but not tedious.

Target:
- everyday boats: `28-32 km/h`
- faster expedition boat: `34-36 km/h`
- loaded/cargo penalty: keep modest, around default `10%`
- avoid anything above `40 km/h` unless playtesting says oceans feel too slow

**Available Small Ships Items**
The item catalog has 66 entries:

Implemented/planned-looking ship item families:
- `cog`
- `brigg`
- `galley`
- `drakkar`
- `rowboat`
- `dhow`
- `war_galley`

But the jar only exposes recipes/entities for:
- `cog`
- `brigg`
- `galley`
- `drakkar`

So for launch, plan around those four only. `rowboat`, `dhow`, and `war_galley` appear to have item/model assets but no recipes and no obvious entity classes in this build.

**Default Roles**
From the jar/config defaults:

| Ship | Passengers | Storage | Speed | Notes |
|---|---:|---:|---:|---|
| Cog | 5 | 108 slots | 30 km/h | Best working/hauling vessel |
| Brigg | 11 | 162 slots | 35 km/h | Fastest and biggest storage |
| Galley | 9 | 54 slots | 30 km/h | Social/crew vessel, has paddling |
| Drakkar | 11 | 54 slots | 30 km/h | Crew/exploration, ice-breakable, shields |

Default modifiers:
- full container speed penalty: `10%`
- paddling bonus: `35%`
- biome modifier: `20%`
- cannon penalty: `2.5%` per cannon

**Recipes**
All wood variants exist for the four ship families.

Sail:
```text
wool wool wool
wool log  wool
lead log  lead
```

Cog:
```text
lead sail lead
boat boat boat
```

Galley:
```text
lead lead lead
chest sail chest
boat boat boat
```

Brigg:
```text
sail lead sail
chest_boat chest_boat chest_boat
```

Drakkar:
```text
string sail string
chest  lead chest
boat   boat boat
```

Cannons:
```text
logs + string + iron_block -> ship cannon
iron_nugget + gunpowder -> cannon balls x2
```

**Recipe Problem**
The ship recipes are cheap in wood, but too dependent on **leads**.

A first cog needs:
- 3 boats
- 1 sail
- 2 extra leads
- sail itself needs 2 leads
- total: **4 leads**

That is not first-session reliable unless players find slime, wandering traders, or loot. For New Haven, that is accidental gating.

Recommendation:
- Add a simple lead/rope recipe through Farmer’s Delight rope or string.
- Or make `smallships:sail` use rope/string instead of leads.
- Or give one sail/lead bundle through `Set Sail`.

Best launch-safe fix:
```text
Farmer's Delight rope + string + wool + logs -> sail
```
Then keep the ship recipes mostly intact.

**Cannons**
Cannons are craftable and functional by default:
- cannon damage default: `25`
- cannon destruction default: `1`
- cog/galley/brigg support cannons
- brigg supports up to 3 per side
- cog supports 2 per side
- galley supports 1 per side

For our current design, launch config should set:
- `shipGeneralCannonDestruction = 0`
- consider `shipGeneralCannonDamage = 0` or hide/remove cannon recipes
- remove or gate `smallships:cannon` and `smallships:cannon_ball` recipes unless we intentionally test them

**Recommendation**
Keep Small Ships. Tune around:
- **Cog** as first real working vessel.
- **Galley/Drakkar** as group/social/exploration flavor.
- **Brigg** as bigger/faster later craft, not day-one if it trivializes routes.
- Speeds mostly near default.
- Add rope/sail recipe support.
- Disable cannon destruction and probably remove cannon recipes for launch.

---

## User

I think people enjoy going on long adventures, and I want that reflected in boat speeds too. but still preferred to nether portals for long shots.

---

## Assistant

_Thinking:_



I’ll codify this as a travel hierarchy: boats should be fast enough that long sea adventures feel intentional and preferred for ocean routes, while Nether travel remains a later logistics shortcut rather than the default way to experience the world.

**Tool: apply_patch**

---

## Assistant

The global transport config now says boats can be fast enough for 5k-10k adventures and should beat Nether travel for first-discovery ocean play. I’m adding the same intent to the Sea lane where Small Ships tuning will be handled.

**Tool: apply_patch**

---

## Assistant

I’ll mirror this into `workstreams.md` as a concrete config target so it’s visible during assembly.

**Tool: apply_patch**

---

## Assistant

I’ll add the project edit-log note and then summarize the practical speed implication.

**Tool: apply_patch**

---

## Assistant

Captured.

What this changes:

| Area | Direction |
|---|---|
| Boat speeds | Slightly faster / more comfortable than “realistic slow” |
| Long trips | 5k-10k sea voyages should feel viable and fun |
| Nether portals | Not banned, but not the default for discovering ocean/coast content |
| Worldgen | Big oceans are a feature, not a commute tax |
| Boat role | Still lived-in travel, not just cargo or combat |

Practical target:
- Ordinary ships: low/mid `30s km/h`
- Best long-voyage ship: mid/high `30s km/h`
- Avoid `40+ km/h` unless testing says oceans still feel too slow

At `35-38 km/h`, a `10k` trip is roughly `16-17 minutes` of straight sailing before stops. With islands, fishing, shipwrecks, and detours, that becomes a real expedition without being painful.

Updated:
- `config.md`
- `SEA_SPEC.md`
- `workstreams.md`
- `AGENTS.md`

---

## User

Lock it in if it sounds fair. With an open question toa sk the server after soem time.

---

## Assistant

---

