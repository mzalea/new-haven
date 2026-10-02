package com.newhaven.followers;

/**
 * Pure party decisions, split out for Minecraft-free unit testing (see
 * {@code PartyRulesTest}), alongside {@link ReviveRules}.
 */
public final class PartyRules {

    /** One more follower can join the party while the party is below the cap. */
    public static boolean canJoin(int partyCount, int cap) {
        return partyCount < cap;
    }

    public static boolean isFull(int partyCount, int cap) {
        return partyCount >= cap;
    }

    /**
     * The world day-index a follower that ran away at {@code awayDayTime} is due
     * home: the next morning, i.e. the start of the following day. dayTime is the
     * world's time-of-day tick; a day is 24000 ticks and rolls at dawn.
     */
    public static long returnDayFor(long awayDayTime) {
        return (awayDayTime / 24000L) + 1L;
    }

    /**
     * An AWAY follower is due home once the world has reached the dawn of its
     * {@code returnDay}. {@code dayNow = level.getDayTime() / 24000}.
     */
    public static boolean returnDue(long dayNow, long returnDay) {
        return returnDay >= 0 && dayNow >= returnDay;
    }

    private PartyRules() {}
}
