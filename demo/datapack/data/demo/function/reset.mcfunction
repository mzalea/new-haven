# Clear spawned demo mobs/items (keeps villagers, dogs, herd cows).
kill @e[tag=demomob]
kill @e[tag=itarget]
kill @e[tag=htarget]
kill @e[tag=demoitem]
tellraw @p {"text":"[demo] cleared spawned demo mobs/items","color":"gray"}
