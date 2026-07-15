# Force every hearthfolk's work beat at once so the whole village animates now.
hearthfolk work @e[tag=demo_farmer,limit=1]
hearthfolk fish @e[tag=demo_fisher,limit=1]
hearthfolk work @e[tag=demo_butcher,limit=1]
hearthfolk shepherd @e[tag=demo_shepherd,limit=1]
hearthfolk work @e[tag=demo_lumberjack,limit=1]
hearthfolk work @e[tag=demo_herbalist,limit=1]
hearthfolk work @e[tag=demo_tinker,limit=1]
hearthfolk work @e[tag=demo_carto,limit=1]
tellraw @p {"text":"[demo] all hearthfolk performing their work beat now (watch the stalls)","color":"green"}
