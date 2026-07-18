package com.newhaven.hearthfolk.role.ambient;

/**
 * The Nitwit at-leisure decision (behaviors note §2, spec §5.7), split out
 * Minecraft-free so the predicate chain unit-tests without a server — the same
 * split {@code SeasonBridge.fromKey} and {@link BeatSchedule} use. {@link
 * NitwitLeisure} does the bounded world scan that supplies the booleans and then
 * applies the chosen plan.
 */
public final class NitwitPlan {

    public enum Plan {
        /** Stand near surface water and look at it. */
        WATERSIDE,
        /** Walk toward a working neighbour and watch them. */
        WORK_WATCH,
        /** Hang near the meeting point, looking at the nearest villager. */
        LOITER_CENTER,
        /** Nothing qualifies — vanilla wander. */
        WANDER
    }

    private NitwitPlan() {}

    /**
     * Pick a leisure plan from what the village affords. When a waterside spot
     * qualifies, waterside and work-watch split 60/40 so a nitwit sometimes
     * drifts from the shore to watch a neighbour (behaviors note §2); with no
     * water a worker wins over an idle loiter, and the meeting-point loiter is
     * the last standing spot before a plain wander. Every branch resolves — a
     * bare village never errors (§1b).
     */
    public static Plan choose(boolean waterside, boolean meetingPoint, boolean worker, long seed) {
        if (waterside) {
            if (worker && percent(seed) >= 60) {
                return Plan.WORK_WATCH; // the 40% drift-off-the-shore case
            }
            return Plan.WATERSIDE;
        }
        if (worker) {
            return Plan.WORK_WATCH;
        }
        if (meetingPoint) {
            return Plan.LOITER_CENTER;
        }
        return Plan.WANDER;
    }

    /** Deterministic [0,100) from a seed, for the 60/40 waterside/work-watch split. */
    private static int percent(long seed) {
        long h = seed * 0x9E3779B97F4A7C15L;
        h ^= (h >>> 32);
        return (int) Math.floorMod(h, 100);
    }
}
