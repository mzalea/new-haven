# Three career dogs owned by YOU, one per line, level 15, full career unlocked.
kill @e[type=minecraft:wolf,tag=demo_dog]
summon minecraft:wolf 0 65 -30 {Tags:["demo_dog","dW"],CustomName:'{"text":"Rex (Working)"}',CustomNameVisible:1b,Tame:1b,CollarColor:5b,PersistenceRequired:1b}
summon minecraft:wolf 2 65 -30 {Tags:["demo_dog","dG"],CustomName:'{"text":"Duke (Patrol)"}',CustomNameVisible:1b,Tame:1b,CollarColor:14b,PersistenceRequired:1b}
summon minecraft:wolf 4 65 -30 {Tags:["demo_dog","dC"],CustomName:'{"text":"Skip (Trail)"}',CustomNameVisible:1b,Tame:1b,CollarColor:11b,PersistenceRequired:1b}
data modify entity @e[tag=dW,limit=1] Owner set from entity @p UUID
data modify entity @e[tag=dG,limit=1] Owner set from entity @p UUID
data modify entity @e[tag=dC,limit=1] Owner set from entity @p UUID
gooddog bond @e[tag=dW,limit=1]
gooddog setlevel @e[tag=dW,limit=1] 15
gooddog unlock @e[tag=dW,limit=1] gooddog:fetch
gooddog unlock @e[tag=dW,limit=1] gooddog:herd
gooddog unlock @e[tag=dW,limit=1] gooddog:muster
gooddog call @e[tag=dW,limit=1]
gooddog bond @e[tag=dG,limit=1]
gooddog setlevel @e[tag=dG,limit=1] 15
gooddog unlock @e[tag=dG,limit=1] gooddog:alert
gooddog unlock @e[tag=dG,limit=1] gooddog:intercept
gooddog unlock @e[tag=dG,limit=1] gooddog:take_hold
gooddog call @e[tag=dG,limit=1]
gooddog bond @e[tag=dC,limit=1]
gooddog setlevel @e[tag=dC,limit=1] 15
gooddog unlock @e[tag=dC,limit=1] gooddog:scout
gooddog unlock @e[tag=dC,limit=1] gooddog:courier
gooddog unlock @e[tag=dC,limit=1] gooddog:lead_home
gooddog call @e[tag=dC,limit=1]
tellraw @p {"text":"[demo] 3 career dogs bonded & maxed: Rex(W) Duke(G) Skip(C)","color":"green"}
