package com.newhaven.hearthfolk.role.herbalist;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * Everything {@link HerbalistPlan#next} needs to decide, snapshotted from the
 * world by the driver (spec §9.1 pattern, mirror of {@code ButcherSnapshot}).
 *
 * @param season          current season (winter cancels the berry round, §5.3.3)
 * @param band            current schedule band
 * @param hasBerryTargets the dawn round has at least one stop (bush or flower);
 *                        false → skip the round cleanly (behaviors note §3.6)
 * @param roundDone       today's berry round already completed
 */
public record HerbalistSnapshot(Season season,
                                DayClock.Band band,
                                boolean hasBerryTargets,
                                boolean roundDone) {
}
