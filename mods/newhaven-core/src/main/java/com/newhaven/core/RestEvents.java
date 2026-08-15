package com.newhaven.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Rest, not sleep-skip. Beds work at any time of day (time never skips — No Night Skip + Better Days
 * own that), and lying down grants a gentle Well Rested buff once per in-game day. Only the vanilla
 * time-of-day restriction ({@code NOT_POSSIBLE_NOW}) is lifted; the bed's other safety checks
 * (obstructed, too far, occupied, monsters) are left intact.
 */
public final class RestEvents {

    private static final int TICKS_PER_DAY = 24000;

    private RestEvents() {}

    /** Let a player start sleeping during the day by clearing only the time-of-day problem. */
    @SubscribeEvent
    public static void onCanSleep(CanPlayerSleepEvent event) {
        if (NewHavenCoreConfig.REST_ENABLED.get() && event.getProblem() == Player.BedSleepingProblem.NOT_POSSIBLE_NOW) {
            event.setProblem(null);
        }
    }

    /** Don't auto-wake the sleeper at dawn just because it's now daytime. */
    @SubscribeEvent
    public static void onCanContinueSleeping(CanContinueSleepingEvent event) {
        if (NewHavenCoreConfig.REST_ENABLED.get() && event.getProblem() == Player.BedSleepingProblem.NOT_POSSIBLE_NOW) {
            event.setContinueSleeping(true);
        }
    }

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
