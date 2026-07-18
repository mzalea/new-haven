package com.newhaven.sleepatdusk;

/**
 * The pure dusk/dawn window math — no Minecraft on the classpath, so it unit-tests exhaustively.
 *
 * <p>Minecraft's day-of-cycle time runs {@code 0..24000}: {@code 0} is dawn, {@code 6000} noon,
 * {@code 12000} sunset begins, {@code 13000} just after sunset (default dusk), {@code 18000}
 * midnight, {@code 23000} just before dawn. The pack runs a 25-min day / 5-min night, so the
 * night portion of the cycle is short in wall-clock but occupies the same tick band.
 *
 * <p>The settle window is {@code [dusk, dawn)} over the normalized time-of-day. It supports a
 * window that wraps past midnight ({@code dawn <= dusk}) so a pack can, e.g., settle the whole
 * night with {@code dusk=13000, dawn=1000}. Equal bounds mean an empty window (never settle).
 */
public final class SleepWindow {

    /** Length of a full Minecraft day-night cycle in ticks. */
    public static final long DAY_LENGTH = 24000L;

    private SleepWindow() {}

    /** Normalize a raw {@code level.getDayTime()} to a time-of-day in {@code [0, 24000)}. */
    public static long timeOfDay(long dayTime) {
        return Math.floorMod(dayTime, DAY_LENGTH);
    }

    /** The whole-cycle day index a raw {@code dayTime} falls in ({@code dayTime / 24000}). */
    public static long dayIndex(long dayTime) {
        return Math.floorDiv(dayTime, DAY_LENGTH);
    }

    /**
     * Is the given time-of-day inside the settle window {@code [dusk, dawn)}?
     *
     * @param tod  a time-of-day, normalized to {@code [0, 24000)} (see {@link #timeOfDay})
     * @param dusk window start tick (inclusive)
     * @param dawn window end tick (exclusive)
     */
    public static boolean isSettleTime(long tod, int dusk, int dawn) {
        if (dusk == dawn) {
            return false; // empty window
        }
        if (dusk < dawn) {
            return tod >= dusk && tod < dawn;
        }
        // Window wraps past midnight (e.g. dusk 13000 .. dawn 1000).
        return tod >= dusk || tod < dawn;
    }
}
