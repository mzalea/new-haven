# Drop a bone by you; Rex retrieves it to your feet.
execute at @p run summon minecraft:item ^ ^1 ^2 {Tags:["demomob","demoitem"],Item:{id:"minecraft:bone",count:1}}
gooddog fetch @e[tag=dW,limit=1]
tellraw @p {"text":"[demo] Rex fetching the dropped bone -> brings it to your feet","color":"aqua"}
