# Commanded pin: Duke latches a zombie (frozen, 0 dmg) until it hits him twice.
execute at @p run summon minecraft:zombie ^ ^ ^4 {Tags:["demomob","htarget"],PersistenceRequired:1b,NoAI:1b}
gooddog hold @e[tag=dG,limit=1] @e[tag=htarget,limit=1]
tellraw @p {"text":"[demo] Duke holding the zombie (Take Hold). Release: /gooddog release Duke","color":"aqua"}
