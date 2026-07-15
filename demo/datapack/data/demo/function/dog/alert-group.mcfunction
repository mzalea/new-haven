# Multiple mobs -> forward-stance (THREAT_GROUP).
execute at @p run summon minecraft:zombie ^2 ^ ^6 {Tags:["demomob"],PersistenceRequired:1b,NoAI:1b}
execute at @p run summon minecraft:zombie ^0 ^ ^6 {Tags:["demomob"],PersistenceRequired:1b,NoAI:1b}
execute at @p run summon minecraft:zombie ^-2 ^ ^6 {Tags:["demomob"],PersistenceRequired:1b,NoAI:1b}
tellraw @p {"text":"[demo] three mobs -> Duke should take a forward stance (THREAT_GROUP). Check: /gooddog signal Duke","color":"aqua"}
