# Hearthfolk — the day-one goal (captain-ratified 2026-07-11)

This is the target experience, written as a first-visit walkthrough from the
perspective of a player who knows villages are "different" but is mostly
passing through. Ratified by the captain as **the** goal — measure launch
readiness against this, not against the spec's completeness.

## The walkthrough

**You crest the hill into a village around mid-morning.**

First impression: it looks like a village. Nothing screams "modded." Then you
notice the mason. He's standing at his stonecutter actually *doing something*
— swinging his arm every few seconds, crit sparks popping off the block, the
grindstone scraping every so often. The librarian's at her lectern holding a
book, enchant glyphs drifting up. Any villager with a job block is visibly
working at it through the work bands of the day. Even the nitwit is doing
something — loitering at the pond edge, looking at the water.

**You go trade, because that's why you're here.**

Right-click the farmer — normal vanilla trading screen, no weird UI. But he's
selling wheat and carrots, and there's a row where *he pays you* emeralds for
crops. His stock isn't infinite: remaining-uses is the village's actual
stock, his emerald purse is a shared daily budget. Sell him a stack and the
buy offers dry up until tomorrow. Small-town economy: everything conserves,
nobody prints items.

The butcher buys raw cod, salmon, beef — and sells cooked Farmer's Delight
dishes that literally come from the raw stock people sold him. Hang around
and the hearth is going: smoke and sizzle at the smoker, raw meat in his hand
early, a finished dish later. Ocean-to-plate, visible.

**You wander to the water and — oh.**

The fisherman walks to the water's edge (a dock if there is one, any shore if
not — nothing breaks either way), stands there, casts with rod in hand,
splash and bubbles at the bob point, real fishing ambience. Wait long enough
and he pulls up — and for a second he's *holding the fish* before it goes in
his basket. Rain shortens the catch interval. Thunder sends him home. You
will watch this two minutes longer than you meant to.

**Meanwhile** the shepherd is actually shearing sheep (the sheep goes bald,
wool banked by color) and breeding them for real when the pen has room and
he's got wheat. The lumberjack walks out with an iron axe, fells one Dynamic
Trees tree properly, replants at the stump, and walks home carrying a log.

**Then dusk hits and the whole town converges on the bell.** Meeting point,
everyone at once, then beds. That's when the choreography reads as *a day
ending*.

**And then you go punch trees, brb.**

The moment you leave, the theater stops — nobody performs for an empty
audience. But the economy keeps running abstractly: come back in four days
and the farmer's stock has grown at a rate honestly derived from his actual
planted fields, the butcher's cooked through his raw stores, the wool has
piled up. The village you return to is consistent with the one you left.

**What day one deliberately does NOT include:** nobody sits (all standing
beats — deliberate cut), no bobber entity in the water (particle stagecraft
v1), and nobody hands you a quest or narration. It's ambient. The village
doesn't need you — which is exactly why selling it your fish feels like
participating instead of using a vending machine.

## The load-bearing verification

Whether a stock vanilla client renders villagers' held items (the fish
reveal, the log carried home) is the single biggest "does the magic land"
check outstanding — NEEDS-EYES, top of the real-client pass.

Captain priority ruling (2026-07-11): if held items don't render, **scratch
the log-home narration** (the fell/replant trip still reads without it) but
**the fish reveal is worth saving** — an acceptable fix is a small
first-class client-side held-item render layer on the villager renderer
(Hearthfolk ships to all clients; rulings §3 prefers an owned renderer over
any workaround). Fish first, log only if it comes free.
