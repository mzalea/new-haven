# Whole village to work: set MORNING (drives the tick-based roles) and force the
# command-driven ones (farmer/fisher/shepherd/butcher) for an instant beat.
time set 3000
hearthfolk work @e[tag=demo_farmer,limit=1]
hearthfolk fish @e[tag=demo_fisher,limit=1]
hearthfolk shepherd @e[tag=demo_shepherd,limit=1]
hearthfolk cook
tellraw @p {"text":"[demo] MORNING set + farmer/fisher/shepherd/butcher forced. Lumberjack, Herbalist, Tinker & Cartographer run on the tick over the next ~20s — watch the ring.","color":"green"}
