# Creeper -> crouch-growl (THREAT_SNEAK).
execute at @p run summon minecraft:creeper ^ ^ ^5 {Tags:["demomob"],PersistenceRequired:1b,NoAI:1b}
tellraw @p {"text":"[demo] creeper -> Duke should crouch-growl. Check pose: /gooddog signal Duke (expect THREAT_SNEAK)","color":"aqua"}
