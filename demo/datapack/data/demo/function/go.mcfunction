# One-shot setup: build the scene, stage the dogs to you, print the walkthrough.
function demo:build
tp @p 0 64 6
spawnpoint @p 0 64 6
function demo:dogs
tellraw @p {"text":"=== New Haven demo ready ===","color":"gold","bold":true}
tellraw @p [{"text":"Hearthfolk ring is around spawn. Right-click any villager to trade. ","color":"yellow"},{"text":"Fire every work beat at once: ","color":"yellow"},{"text":"/function demo:work","color":"white"}]
tellraw @p [{"text":"Good Dog: ","color":"yellow"},{"text":"Rex(Working) Duke(Patrol) Skip(Trail)","color":"white"},{"text":" bonded & maxed.","color":"yellow"}]
tellraw @p [{"text":"Dog triggers: ","color":"yellow"},{"text":"demo:dog/fetch herd muster alert alert-ranged alert-group intercept hold scout courier leadhome howl","color":"white"}]
tellraw @p [{"text":"Clock: ","color":"aqua"},{"text":"demo:morning|midday|dusk|night","color":"white"},{"text":"   Seasons: ","color":"aqua"},{"text":"demo:season/spring|summer|autumn|winter","color":"white"}]
tellraw @p [{"text":"Composure ladder: ","color":"aqua"},{"text":"demo:composure","color":"white"},{"text":"   Cleanup: ","color":"aqua"},{"text":"demo:reset","color":"white"}]
