execute as @a[tag=!xa_autorun] run function xaero:autorun/onjoin
execute as @a[scores={xa_autorun=1..}] run function xaero:autorun/onjoin
# New Haven: periodic safety re-broadcast. Every 60 ticks (~3s) re-send the silent fair-play token to
# everyone, so a server restart / missed join can't leave a client on radar. Idempotent client-side.
scoreboard players add #t xa_timer 1
execute if score #t xa_timer matches 60.. run function xaero:autorun/rebroadcast
