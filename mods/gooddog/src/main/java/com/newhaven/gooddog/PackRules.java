package com.newhaven.gooddog;

/**
 * Pure pack decisions, split out for Minecraft-free unit testing (see
 * {@code PackRulesTest}), alongside {@link ReviveRules}.
 */
public final class PackRules {

    /** A new dog can register only while the pack is below the cap (AWAY dogs count). */
    public static boolean canRegister(int count, int cap) {
        return count < cap;
    }

    public static boolean isFull(int count, int cap) {
        return count >= cap;
    }

    /**
     * The world day-index a dog that ran away at {@code awayDayTime} is due home:
     * the next morning, i.e. the start of the following day. dayTime is the
     * world's time-of-day tick; a day is 24000 ticks and rolls at dawn.
     */
    public static long returnDayFor(long awayDayTime) {
        return (awayDayTime / 24000L) + 1L;
    }

    /**
     * An AWAY dog is due home once the world has reached the dawn of its
     * {@code returnDay}. {@code dayNow = level.getDayTime() / 24000}.
     */
    public static boolean returnDue(long dayNow, long returnDay) {
        return returnDay >= 0 && dayNow >= returnDay;
    }

    private PackRules() {}
}
