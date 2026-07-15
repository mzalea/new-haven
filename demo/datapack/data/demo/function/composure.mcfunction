# Five bonded dogs at levels 3/6/9/12/15 so you can read each composure band.
kill @e[type=minecraft:wolf,tag=comp]
summon minecraft:wolf -8 65 -30 {Tags:["comp","c3"],CustomName:'{"text":"Manners L3"}',CustomNameVisible:1b,Tame:1b,PersistenceRequired:1b}
summon minecraft:wolf -6 65 -30 {Tags:["comp","c6"],CustomName:'{"text":"Heel L6"}',CustomNameVisible:1b,Tame:1b,PersistenceRequired:1b}
summon minecraft:wolf -4 65 -30 {Tags:["comp","c9"],CustomName:'{"text":"Sense L9"}',CustomNameVisible:1b,Tame:1b,PersistenceRequired:1b}
summon minecraft:wolf -6 65 -32 {Tags:["comp","c12"],CustomName:'{"text":"Poise L12"}',CustomNameVisible:1b,Tame:1b,PersistenceRequired:1b}
summon minecraft:wolf -4 65 -32 {Tags:["comp","c15"],CustomName:'{"text":"Bonded L15"}',CustomNameVisible:1b,Tame:1b,PersistenceRequired:1b}
data modify entity @e[tag=c3,limit=1] Owner set from entity @p UUID
data modify entity @e[tag=c6,limit=1] Owner set from entity @p UUID
data modify entity @e[tag=c9,limit=1] Owner set from entity @p UUID
data modify entity @e[tag=c12,limit=1] Owner set from entity @p UUID
data modify entity @e[tag=c15,limit=1] Owner set from entity @p UUID
gooddog bond @e[tag=c3,limit=1]
gooddog setlevel @e[tag=c3,limit=1] 3
gooddog bond @e[tag=c6,limit=1]
gooddog setlevel @e[tag=c6,limit=1] 6
gooddog bond @e[tag=c9,limit=1]
gooddog setlevel @e[tag=c9,limit=1] 9
gooddog bond @e[tag=c12,limit=1]
gooddog setlevel @e[tag=c12,limit=1] 12
gooddog bond @e[tag=c15,limit=1]
gooddog setlevel @e[tag=c15,limit=1] 15
tellraw @p {"text":"[demo] composure ladder: L3 Manners / L6 Heel / L9 Sense / L12 Poise / L15 Bonded. /gooddog composure <dog> to read each","color":"green"}
