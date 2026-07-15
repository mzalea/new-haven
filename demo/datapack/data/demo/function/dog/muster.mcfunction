# Bind the pen point, then Muster: gather livestock and drive them autonomously.
gooddog courier bind @e[tag=dW,limit=1] 8 64 -37
gooddog muster @e[tag=dW,limit=1]
tellraw @p {"text":"[demo] Rex mustering -> gathers livestock and drives them to the bound pen, no babysitting","color":"aqua"}
