# New Haven: silently re-send the active fair-play token to every player, then reset the timer. Always
# uses the SILENT variant (format-code-only message Xaero suppresses client-side) so there is no chat
# spam, regardless of whether the mode was set with or without the join announcement (modes 1/4, 2/5,
# 3/6 pair a visible + silent form of the same rule). Mode 0 = disabled, so nothing is sent.
scoreboard players set #t xa_timer 0
execute if score #mode xa_autorun matches 1 run tellraw @a "§f§a§i§r§x§a§e§r§o"
execute if score #mode xa_autorun matches 4 run tellraw @a "§f§a§i§r§x§a§e§r§o"
execute if score #mode xa_autorun matches 2 run tellraw @a "§n§o§m§i§n§i§m§a§p"
execute if score #mode xa_autorun matches 5 run tellraw @a "§n§o§m§i§n§i§m§a§p"
execute if score #mode xa_autorun matches 3 run tellraw @a "§x§a§e§r§o§w§m§n§e§t§h§e§r§i§s§f§a§i§r"
execute if score #mode xa_autorun matches 6 run tellraw @a "§x§a§e§r§o§w§m§n§e§t§h§e§r§i§s§f§a§i§r"
