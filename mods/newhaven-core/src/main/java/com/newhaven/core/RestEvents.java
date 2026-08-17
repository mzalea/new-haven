package com.newhaven.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Rest buff + strict night-only beds. Lying down in a bed grants a gentle Well Rested buff once per
 * in-game day, and sleeping is only allowed during the actual night.
 *
 * <p>Why we clamp sleep to night ourselves: vanilla also lets you sleep any time during a
 * thunderstorm. Sleeping while the sun is up puts the world clock in a tug-of-war — vanilla tries to
 * advance to morning, No Night Skip blocks it — that nudges {@code dayTime} backward a hair each
 * tick and trips SereneSeasons' {@code delta < 0 -> +24000} correction, racing the season forward a
 * full day per tick. Night sleep never does this, so we simply forbid daytime bed use (including the
 * thunderstorm exception).
 */
public final class RestEvents {

    private static final int TICKS_PER_DAY = 24000;
    // Vanilla's clear-weather sleepable window (time-of-day, ticks). Outside this = daytime.
    private static final long NIGHT_START = 12542L;
    private static final long NIGHT_END = 23458L;

    private RestEvents() {}

    /**
     * Forbid sleeping while the sun is up, even during a thunderstorm. Only acts when vanilla would
     * otherwise allow the sleep (problem already null) and the time-of-day is daytime; leaves every
     * other bed check (obstructed, too far, occupied, monsters, genuine night) untouched.
     */
    @SubscribeEvent
    public static void onCanSleep(CanPlayerSleepEvent event) {
        if (!NewHavenCoreConfig.REST_ENABLED.get() || event.getProblem() != null) {
            return;
        }
        long timeOfDay = event.getEntity().level().getDayTime() % TICKS_PER_DAY;
        boolean night = timeOfDay >= NIGHT_START && timeOfDay <= NIGHT_END;
        if (!night) {
            event.setProblem(Player.BedSleepingProblem.NOT_POSSIBLE_NOW);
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
