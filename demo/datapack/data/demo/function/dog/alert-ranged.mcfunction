# Skeleton -> stiff-ears (THREAT_RANGED).
execute at @p run summon minecraft:skeleton ^ ^ ^7 {Tags:["demomob"],PersistenceRequired:1b,NoAI:1b}
tellraw @p {"text":"[demo] skeleton -> Duke should stiff-ear (THREAT_RANGED). Check: /gooddog signal Duke","color":"aqua"}
