package com.newhaven.hearthfolk.role.butcher;

import com.newhaven.hearthfolk.village.DayClock;

/**
 * Everything {@link ButcherPlan#next} needs to decide, snapshotted from the
 * world by the driver (spec §9.1 pattern, mirror of {@code FishSnapshot}).
 *
 * @param band             current schedule band
 * @param hasMarketTarget  a market-walk destination exists (Fisher, Farmer, or
 *                         meeting point — behaviors note §3.3 fallback chain)
 * @param marketWalkDone   today's market walk already completed
 * @param hasDishToDisplay a dish was produced (today's cook or stored stock)
 * @param displayDone      today's meal display already completed
 */
public record ButcherSnapshot(DayClock.Band band,
                              boolean hasMarketTarget,
                              boolean marketWalkDone,
                              boolean hasDishToDisplay,
                              boolean displayDone) {
}
