package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.economy.Season;

/**
 * The cap-gated breeding rule (lane directive, spec §5.2, behaviors §3.4) — the
 * one load-bearing invariant of the Shepherd: <b>the flock never breeds above
 * its population cap</b>. This is the no-death-spiral rule in reverse; a pen can
 * never overflow into a lag farm because {@link #canBreed} refuses the moment
 * the flock reaches the cap.
 *
 * <p>Pure and Minecraft-free so the invariant is property-testable (spec §9.1):
 * the executor ({@link ShepherdWork}) surveys the live flock count and village
 * feed, asks this gate, and only performs real vanilla breeding when it returns
 * true. Three independent conditions, all required:
 *
 * <ol>
 *   <li><b>Cap</b> — {@code flockCount < cap}. Breeding adds exactly one animal,
 *       so a true result guarantees the post-breed count is {@code <= cap}.</li>
 *   <li><b>Feed surplus</b> — the village stores hold at least {@link
 *       #FEED_PER_BREED} wheat to feed the two adults; the feed is decremented
 *       from stores on a real breed (never conjured).</li>
 *   <li><b>Season</b> — no breeding in winter (the flock shelters at the barn
 *       and the shepherd sells stored wool, §5.2.3). Spring is the priority
 *       breeding season but every non-winter band may breed under the cap.</li>
 * </ol>
 */
public final class ShepherdBreeding {

    /** Wheat consumed from stores to breed one pair (two adults fed). */
    public static final int FEED_PER_BREED = 2;

    /** Default pen population cap (config value, §8.2 placeholder). */
    public static final int DEFAULT_CAP = 16;

    private ShepherdBreeding() {}

    /**
     * True if the flock may breed one pair right now. All three gates must pass;
     * a true result structurally guarantees {@code flockCount + 1 <= cap}.
     *
     * @param flockCount   live flock animals counted in the pen / leash radius
     * @param cap          the pen population cap (never breed at or above it)
     * @param feedSurplus  wheat units available in the village stores as feed
     * @param season       current season (winter forbids breeding)
     */
    public static boolean canBreed(int flockCount, int cap, int feedSurplus, Season season) {
        if (season == Season.WINTER) {
            return false;
        }
        if (flockCount >= cap) {
            return false; // the cap invariant — the whole point of the gate
        }
        return feedSurplus >= FEED_PER_BREED;
    }
}
