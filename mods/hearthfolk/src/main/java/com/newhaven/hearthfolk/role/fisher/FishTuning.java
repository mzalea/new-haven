package com.newhaven.hearthfolk.role.fisher;

/**
 * Pure timing constants for the Fisher's stagecraft (spec §4.2.2). Split out so
 * the catch-interval logic unit-tests without Minecraft — the same layer split
 * as {@link FishPlan}. All values are §8.2-style placeholders, tuned on a live
 * village.
 */
public final class FishTuning {

    /** Clear-weather ticks between catch moments (~10s: unhurried, cozy read). */
    public static final int BASE_CATCH_INTERVAL = 200;
    /** Rain shortens the wait (§4.2.2 rain bonus — the vanilla fishing nod). */
    public static final int RAIN_CATCH_INTERVAL = 120;
    /** Hold the rolled fish in-hand before it banks — the "rare catch" reveal (§3.2). */
    public static final int CATCH_REVEAL_TICKS = 30;

    private FishTuning() {}

    /**
     * Ticks to wait before the next catch moment. Rain shortens it (§4.2.2);
     * thunder is handled upstream by {@link FishPlan} sending the Fisher home,
     * so it never reaches this function.
     */
    public static int catchIntervalTicks(boolean raining) {
        return raining ? RAIN_CATCH_INTERVAL : BASE_CATCH_INTERVAL;
    }
}
