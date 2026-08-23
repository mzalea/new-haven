package com.newhaven.core;

/**
 * Pure catch-up math — no Minecraft types, so it unit-tests fast.
 *
 * <p>Crops catch up by replaying their own {@code randomTick} an expected number of times: vanilla
 * random-ticks each block with probability {@code randomTickSpeed / 4096} per game tick, so over a
 * gap of {@code delta} ticks a block expects {@code delta * randomTickSpeed / 4096} random ticks.
 * Replaying that many real {@code randomTick} calls re-fires {@code CropGrowEvent}, so Tempo's rate
 * and Serene Seasons' season-pause apply for free. The count is capped because a crop reaches full
 * growth in a few dozen ticks anyway.
 *
 * <p>Animals catch up by moving their {@code age} toward 0. Negative age (baby → adult) mirrors
 * Tempo's baby-growth rate; positive age (breed cooldown → ready) mirrors Tempo's cooldown rate.
 */
public final class Catchup {

    /** Blocks per section considered for random ticking each game tick. */
    public static final int SECTION_BLOCKS = 4096;

    /** Expected number of random-tick replays for one block over a {@code delta}-tick gap, capped. */
    public static int expectedRandomTicks(long delta, int randomTickSpeed, int cap) {
        if (delta <= 0 || randomTickSpeed <= 0) {
            return 0;
        }
        long n = Math.round((double) delta * randomTickSpeed / SECTION_BLOCKS);
        if (n < 0) {
            return 0;
        }
        return (int) Math.min(n, cap);
    }

    /** Ticks of aging to apply over a {@code delta}-tick gap at the given rate multiplier. */
    public static int ageStep(long delta, double multiplier) {
        if (delta <= 0 || multiplier <= 0) {
            return 0;
        }
        long step = Math.round((double) delta * multiplier);
        return (int) Math.min(step, Integer.MAX_VALUE);
    }

    /**
     * Elapsed server ticks for a serialized {@code gameTime} stamp. Missing, malformed, or future
     * stamps produce no catch-up; the caller can then replace them with the current clock.
     */
    public static long elapsedGameTicks(long now, long stored) {
        if (now < 0 || stored < 0 || stored >= now) {
            return 0;
        }
        return now - stored;
    }

    /**
     * Move an {@code AgeableMob}-style age toward 0 by {@code step}, never crossing it. Negative age
     * is a baby growing up; positive age is a breeding cooldown draining; 0 is adult / breed-ready.
     */
    public static int ageTowardZero(int age, int step) {
        if (step <= 0 || age == 0) {
            return age;
        }
        if (age < 0) {
            return Math.min(0, age + step);
        }
        return Math.max(0, age - step);
    }

    private Catchup() {}
}
