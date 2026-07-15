# Saddlebag + off-screen courier run: Skip travels out, spawns ~70 blocks away, runs back in.
gooddog courier bind @e[tag=dC,limit=1] 150 64 0
gooddog saddlebag add @e[tag=dC,limit=1] minecraft:bone 1
gooddog courier send @e[tag=dC,limit=1]
tellraw @p {"text":"[demo] Skip on a courier run (bag packed). Off-screen travel -> spawns in from a distance and runs in with barks","color":"aqua"}
