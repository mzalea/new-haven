# Zombie approaches you; Duke bodyblocks it (knockback, 0 damage).
execute at @p run summon minecraft:zombie ^ ^ ^6 {Tags:["demomob","itarget"],PersistenceRequired:1b}
gooddog intercept @e[tag=dG,limit=1] @e[tag=itarget,limit=1]
tellraw @p {"text":"[demo] Duke intercepting the zombie -> bodyblock with knockback, no damage","color":"aqua"}
