# Build the whole showcase scene IN-GAME (run by an online player so villagers
# summon into entity-ticking chunks and persist). Called by demo:go.
# --- world prep ---
gamerule doDaylightCycle false
gamerule doWeatherCycle false
gamerule doMobSpawning false
gamerule mobGriefing false
gamerule keepInventory true
gamerule doInsomnia false
gamerule randomTickSpeed 3
weather clear 1000000
time set day
forceload add -64 -64 64 64
setworldspawn 0 64 6 180
# --- clear prior demo entities (re-runnable) ---
kill @e[type=minecraft:villager,tag=demo]
kill @e[type=minecraft:sheep,tag=demo]
kill @e[type=minecraft:cow,tag=demo]
kill @e[type=minecraft:item,tag=demo]
# --- plaza + central bell ---
fill -22 63 -22 22 63 22 minecraft:smooth_stone
fill -22 64 -22 22 64 22 minecraft:air
setblock 0 64 0 minecraft:bell[attachment=floor]
setblock 0 65 0 minecraft:sea_lantern
# --- Farmer (E) ---
setblock 17 64 0 minecraft:composter
fill 18 63 -2 22 63 2 minecraft:farmland[moisture=7]
setblock 20 63 0 minecraft:water
fill 18 64 -2 22 64 2 minecraft:wheat[age=7]
setblock 20 64 0 minecraft:air
summon minecraft:villager 16 64 0 {Tags:["demo","demo_farmer"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:farmer",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_farmer"}',CustomNameVisible:1b}
setblock 16 64 -3 minecraft:red_bed[facing=north,part=foot]
setblock 16 64 -4 minecraft:red_bed[facing=north,part=head]
setblock 16 65 2 minecraft:oak_sign{front_text:{messages:['{"text":"FARMER"}','{"text":"demo:work/farmer"}','{"text":""}','{"text":""}']}}
# --- Fisher (SE) ---
setblock 13 64 12 minecraft:barrel
fill 15 61 9 21 63 15 minecraft:water
fill 14 64 11 14 64 13 minecraft:oak_planks
summon minecraft:villager 12 64 11 {Tags:["demo","demo_fisher"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:fisherman",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_fisher"}',CustomNameVisible:1b}
setblock 10 64 12 minecraft:red_bed[facing=north,part=foot]
setblock 10 64 11 minecraft:red_bed[facing=north,part=head]
setblock 12 65 9 minecraft:oak_sign{front_text:{messages:['{"text":"FISHER"}','{"text":"demo:work/fisher"}','{"text":""}','{"text":""}']}}
# --- Butcher (S) ---
setblock 0 64 17 minecraft:smoker
setblock 1 64 17 minecraft:campfire
summon minecraft:villager 0 64 15 {Tags:["demo","demo_butcher"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:butcher",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_butcher"}',CustomNameVisible:1b}
setblock 2 64 15 minecraft:red_bed[facing=north,part=foot]
setblock 2 64 14 minecraft:red_bed[facing=north,part=head]
setblock 0 65 13 minecraft:oak_sign{front_text:{messages:['{"text":"BUTCHER"}','{"text":"demo:work/butcher"}','{"text":""}','{"text":""}']}}
# --- Shepherd (SW) ---
setblock -13 64 12 minecraft:loom
fill -22 64 8 -15 64 8 minecraft:oak_fence
fill -22 64 16 -15 64 16 minecraft:oak_fence
fill -22 64 8 -22 64 16 minecraft:oak_fence
fill -15 64 8 -15 64 16 minecraft:oak_fence
summon minecraft:sheep -20 65 12 {Tags:["demo"],PersistenceRequired:1b}
summon minecraft:sheep -18 65 12 {Tags:["demo"],PersistenceRequired:1b}
summon minecraft:sheep -16 65 12 {Tags:["demo"],PersistenceRequired:1b}
summon minecraft:villager -12 64 11 {Tags:["demo","demo_shepherd"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:shepherd",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_shepherd"}',CustomNameVisible:1b}
setblock -12 64 14 minecraft:red_bed[facing=south,part=foot]
setblock -12 64 15 minecraft:red_bed[facing=south,part=head]
setblock -12 65 9 minecraft:oak_sign{front_text:{messages:['{"text":"SHEPHERD"}','{"text":"demo:work/shepherd"}','{"text":""}','{"text":""}']}}
# --- Lumberjack (W) ---
setblock -17 64 0 minecraft:fletching_table
# Real Dynamic Trees grove: settree makes a rooted tree (root + canopy persist,
# no orphan-cull), then the trunk base is thickened to radius 5 so the Lumberjack
# detects it as a mature, fellable trunk (DynamicTrees.MATURE_RADIUS). fertility 0
# stops DT from re-normalising the thickened trunk. Re-runnable.
dt settree -24 64 -1 dynamictrees:oak
dt fertility -24 64 -1 15
dt growpulse -24 64 -1 50
dt growpulse -24 64 -1 50
dt growpulse -24 64 -1 50
dt growpulse -24 64 -1 50
dt growpulse -24 64 -1 50
dt growpulse -24 64 -1 50
setblock -24 65 -1 dynamictrees:oak_branch[radius=5]
setblock -24 66 -1 dynamictrees:oak_branch[radius=4]
dt fertility -24 64 -1 0
dt settree -28 64 -2 dynamictrees:oak
dt fertility -28 64 -2 15
dt growpulse -28 64 -2 50
dt growpulse -28 64 -2 50
dt growpulse -28 64 -2 50
dt growpulse -28 64 -2 50
dt growpulse -28 64 -2 50
dt growpulse -28 64 -2 50
setblock -28 65 -2 dynamictrees:oak_branch[radius=5]
setblock -28 66 -2 dynamictrees:oak_branch[radius=4]
dt fertility -28 64 -2 0
dt settree -25 64 -6 dynamictrees:oak
dt fertility -25 64 -6 15
dt growpulse -25 64 -6 50
dt growpulse -25 64 -6 50
dt growpulse -25 64 -6 50
dt growpulse -25 64 -6 50
dt growpulse -25 64 -6 50
dt growpulse -25 64 -6 50
setblock -25 65 -6 dynamictrees:oak_branch[radius=5]
setblock -25 66 -6 dynamictrees:oak_branch[radius=4]
dt fertility -25 64 -6 0
summon minecraft:villager -16 64 0 {Tags:["demo","demo_lumberjack"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:fletcher",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_lumberjack"}',CustomNameVisible:1b}
setblock -16 64 -3 minecraft:red_bed[facing=north,part=foot]
setblock -16 64 -4 minecraft:red_bed[facing=north,part=head]
setblock -16 65 2 minecraft:oak_sign{front_text:{messages:['{"text":"LUMBERJACK"}','{"text":"demo:work/lumberjack"}','{"text":""}','{"text":""}']}}
# --- Herbalist (NW) ---
setblock -13 64 -12 minecraft:brewing_stand
setblock -20 64 -12 minecraft:sweet_berry_bush[age=3]
setblock -18 64 -12 minecraft:sweet_berry_bush[age=3]
setblock -16 64 -12 minecraft:sweet_berry_bush[age=3]
setblock -18 64 -10 minecraft:poppy
setblock -17 64 -10 minecraft:dandelion
summon minecraft:villager -12 64 -12 {Tags:["demo","demo_herbalist"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:cleric",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_herbalist"}',CustomNameVisible:1b}
setblock -12 64 -14 minecraft:red_bed[facing=north,part=foot]
setblock -12 64 -15 minecraft:red_bed[facing=north,part=head]
setblock -12 65 -9 minecraft:oak_sign{front_text:{messages:['{"text":"HERBALIST"}','{"text":"demo:work/herbalist"}','{"text":""}','{"text":""}']}}
# --- Tinker (N) ---
setblock 0 64 -17 minecraft:smithing_table
setblock 1 64 -17 minecraft:anvil
setblock -1 64 -17 minecraft:grindstone[face=floor]
summon minecraft:villager 0 64 -15 {Tags:["demo","demo_tinker"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:toolsmith",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_tinker"}',CustomNameVisible:1b}
setblock 2 64 -15 minecraft:red_bed[facing=north,part=foot]
setblock 2 64 -16 minecraft:red_bed[facing=north,part=head]
setblock 0 65 -13 minecraft:oak_sign{front_text:{messages:['{"text":"TINKER"}','{"text":"demo:work/tinker"}','{"text":""}','{"text":""}']}}
# --- Cartographer (NE) ---
setblock 13 64 -12 minecraft:cartography_table
fill 16 61 -16 20 63 -8 minecraft:water
summon minecraft:villager 12 64 -12 {Tags:["demo","demo_carto"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:cartographer",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_carto"}',CustomNameVisible:1b}
setblock 10 64 -12 minecraft:red_bed[facing=north,part=foot]
setblock 10 64 -13 minecraft:red_bed[facing=north,part=head]
setblock 12 65 -9 minecraft:oak_sign{front_text:{messages:['{"text":"CARTOGRAPHER"}','{"text":"demo:work/cartographer"}','{"text":""}','{"text":""}']}}
# --- Librarian (ambient) ---
setblock 6 64 19 minecraft:lectern
summon minecraft:villager 6 64 18 {Tags:["demo","demo_librarian"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:librarian",level:5,type:"minecraft:plains"},CustomName:'{"text":"demo_librarian"}',CustomNameVisible:1b}
setblock 8 64 18 minecraft:red_bed[facing=north,part=foot]
setblock 8 64 17 minecraft:red_bed[facing=north,part=head]
setblock 6 65 16 minecraft:oak_sign{front_text:{messages:['{"text":"LIBRARIAN"}','{"text":"ambient beat"}','{"text":""}','{"text":""}']}}
# --- Nitwit (waterside idle) ---
summon minecraft:villager 18 64 13 {Tags:["demo","demo_nitwit"],PersistenceRequired:1b,VillagerData:{profession:"minecraft:nitwit",level:1,type:"minecraft:plains"},CustomName:'{"text":"nitwit"}',CustomNameVisible:1b}
# --- Good Dog yard ---
fill -12 64 -44 12 64 -44 minecraft:spruce_fence
fill -12 64 -20 12 64 -20 minecraft:spruce_fence
fill -12 64 -44 -12 64 -20 minecraft:spruce_fence
fill 12 64 -44 12 64 -20 minecraft:spruce_fence
fill -1 64 -20 1 64 -20 minecraft:air
fill 4 64 -40 10 64 -40 minecraft:oak_fence
fill 4 64 -34 10 64 -34 minecraft:oak_fence
fill 4 64 -40 4 64 -34 minecraft:oak_fence
fill 10 64 -40 10 64 -34 minecraft:oak_fence
setblock 10 64 -37 minecraft:air
setblock 8 64 -37 minecraft:lantern
summon minecraft:cow 5 65 -37 {Tags:["demo","herdtarget"],PersistenceRequired:1b}
summon minecraft:cow 7 65 -37 {Tags:["demo","herdtarget"],PersistenceRequired:1b}
summon minecraft:cow 9 65 -37 {Tags:["demo","herdtarget"],PersistenceRequired:1b}
setblock 0 65 -38 minecraft:polished_andesite
setblock 0 65 -21 minecraft:oak_sign{front_text:{messages:['{"text":"GOOD DOG YARD"}','{"text":"Rex Duke Skip"}','{"text":""}','{"text":""}']}}
# --- stock village stores (buy/sell faucets on first interact) ---
execute positioned 0 64 0 run hearthfolk stores add minecraft:cod 48 
execute positioned 0 64 0 run hearthfolk stores add minecraft:salmon 48 
execute positioned 0 64 0 run hearthfolk stores add minecraft:beef 32 
execute positioned 0 64 0 run hearthfolk stores add minecraft:porkchop 32 
execute positioned 0 64 0 run hearthfolk stores add minecraft:mutton 24 
execute positioned 0 64 0 run hearthfolk stores add minecraft:chicken 24 
execute positioned 0 64 0 run hearthfolk stores add minecraft:wheat 64 
execute positioned 0 64 0 run hearthfolk stores add minecraft:carrot 48 
execute positioned 0 64 0 run hearthfolk stores add minecraft:potato 48 
execute positioned 0 64 0 run hearthfolk stores add minecraft:white_wool 32 
execute positioned 0 64 0 run hearthfolk stores add minecraft:leather 16 
execute positioned 0 64 0 run hearthfolk stores add minecraft:oak_log 48 
execute positioned 0 64 0 run hearthfolk stores add minecraft:sweet_berries 32 
execute positioned 0 64 0 run hearthfolk stores add minecraft:iron_ingot 16 
execute positioned 0 64 0 run hearthfolk stores add minecraft:coal 32 
execute positioned 0 64 0 run hearthfolk stores add minecraft:emerald 64 
