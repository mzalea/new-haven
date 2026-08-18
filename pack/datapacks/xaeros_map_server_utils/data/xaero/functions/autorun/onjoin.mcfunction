tag @s add xa_autorun
scoreboard players set @s xa_autorun 0
execute if score #mode xa_autorun matches 1 run tellraw @s "[fairxaero] causes the minimap to disable cave mode (including world map) and entity radar (fair-play mode) §f§a§i§r§x§a§e§r§o"
execute if score #mode xa_autorun matches 2 run tellraw @s "[nominimap] disables the minimap completely §n§o§m§i§n§i§m§a§p"
execute if score #mode xa_autorun matches 3 run tellraw @s "[xaerowmnetherisfair] causes world map cave mode to work in the nether despite the minimap being fair-play §x§a§e§r§o§w§m§n§e§t§h§e§r§i§s§f§a§i§r"
execute if score #mode xa_autorun matches 4 run tellraw @s "§f§a§i§r§x§a§e§r§o"
execute if score #mode xa_autorun matches 5 run tellraw @s "§n§o§m§i§n§i§m§a§p"
execute if score #mode xa_autorun matches 6 run tellraw @s "§x§a§e§r§o§w§m§n§e§t§h§e§r§i§s§f§a§i§r"