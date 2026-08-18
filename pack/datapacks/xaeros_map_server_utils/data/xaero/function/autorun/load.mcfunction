scoreboard objectives add xa_autorun custom:leave_game
# New Haven: a plain counter that drives the periodic fair-play re-broadcast (see tick + rebroadcast).
# The stock join-time re-arm is unreliable across a SERVER RESTART — a reconnecting player keeps their
# xa_autorun tag and their leave_game score may not have ticked yet, so neither re-arm branch fires and
# the client falls back to radar ON. The timer re-sends the (silent) fair-play token every few seconds
# so any client, however it reached its current state, is re-armed within seconds.
scoreboard objectives add xa_timer dummy
scoreboard players set #t xa_timer 0
