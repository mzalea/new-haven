package com.newhaven.core;

/**
 * Pure time-of-day calculations for rest mechanics. No Minecraft dependencies so these can be
 * unit-tested without a live server.
 */
final class RestMath {

    static final int TICKS_PER_DAY = 24000;
    // Vanilla's clear-weather sleepable window (ticks within the day cycle).
    static final long NIGHT_START = 12542L;
    static final long NIGHT_END = 23458L;

    private RestMath() {}

    /** Returns true when the given time-of-day tick falls within the vanilla sleepable night window. */
    static boolean isNight(long timeOfDay) {
        return timeOfDay >= NIGHT_START && timeOfDay <= NIGHT_END;
    }
}
