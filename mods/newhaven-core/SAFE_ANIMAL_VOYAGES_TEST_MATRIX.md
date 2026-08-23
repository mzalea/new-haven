# Safe Animal Voyages Beta Matrix

Run this matrix with two real clients against beta after the automated GameTests pass. Use the pinned
Small Ships 2.0.0-b2.1 and Carry On 2.2.6 builds. Repeat the passenger persistence rows once across a
server restart.

| Scenario | Vanilla boat | Small Ship | Expected result |
| --- | --- | --- | --- |
| Carry On places a passive animal into an empty vessel | Required | Required | Animal takes one seat; placing player stays outside |
| Carry On placement at full capacity | Required | Required | No passenger moves; animal remains carried; player stays outside |
| Leashed passive animal touches vessel | Required | Required | Animal may board only while its leash holder is a player |
| Unleashed passive animal collides or wanders into vessel | Required | Required | Mount is rejected |
| Hostile entity collides, is led by command/setup, or otherwise calls mount | Required | Required | Mount is rejected |
| Player 1 ordinary-right-clicks Player 2's seated animal | Required | Required | Interaction is harmless; animal remains seated |
| Player 1 crouch-right-clicks Player 2's seated animal | Required | Required | Animal dismounts beside the vessel; neither player changes seats |
| Oversized carried or led animal | Required | Required | Vessel's own fit check rejects it atomically |
| Animal passenger crosses a chunk unload/reload | Required | Required | Passenger remains attached and synchronized for both clients |
| Animal passenger survives server restart | Required | Required | Passenger remains attached and synchronized for both clients |
| Vessel is destroyed with animal aboard | Required | Required | Vanilla/Small Ships dismount behavior runs; animal is not lost or duplicated |
| Thrasher reaches a player-occupied vessel at night/storm | Player is ejected | Player is not ejected | Vanilla pressure remains; Small Ships protection holds |
| Second client observes placement/removal | Required | Required | Seat and Carry On state update once, with no ghost rider or duplicate animal |

Hull tuning, collision damage tuning, and walkable decks are intentionally outside this matrix.
