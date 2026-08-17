package com.newhaven.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Rest buff only. Sleeping stays vanilla (night-only, and No Night Skip + Better Days keep it from
 * skipping time); lying down in a bed grants a gentle Well Rested buff once per in-game day.
 *
 * <p>Daytime bed use is intentionally NOT enabled here: holding a player asleep during the day put
 * the world clock into a state that raced SereneSeasons' day-time-delta season counter. Beds are
 * therefore left fully vanilla — this handler only adds the buff on top.
 */
public final class RestEvents {

    private static final int TICKS_PER_DAY = 24000;

    private RestEvents() {}

    /** Grant the Well Rested buff the tick a player begins sleeping, once per in-game day. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!NewHavenCoreConfig.REST_ENABLED.get()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // getSleepTimer() == 1 is the first tick of a fresh sleep — fires the grant exactly once.
        if (!player.isSleeping() || player.getSleepTimer() != 1) {
            return;
        }
        int today = (int) (player.level().getDayTime() / TICKS_PER_DAY);
        if (player.getData(NewHavenCoreAttachments.PLAYER_LAST_RESTED) == today) {
            return; // already rested this in-game day
        }
        player.setData(NewHavenCoreAttachments.PLAYER_LAST_RESTED, today);
        grantWellRested(player);
    }

    private static void grantWellRested(Player player) {
        int duration = NewHavenCoreConfig.REST_BUFF_SECONDS.get() * 20;
        // Minor regen + a saturation top-off = "slower hunger drain" while resting. Non-combat, cozy.
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, duration, 0, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.SATURATION, duration, 0, true, false));
    }
}
