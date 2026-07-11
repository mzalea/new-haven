package com.newhaven.hearthfolk.role.lumberjack;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * The pure inputs the {@link LumberjackPlan} decides from (spec §4.3.2, §9.1):
 * the season and schedule band, how much sellable wood the Lumberjack is
 * carrying, and — the environment-contract gates (behaviors note §1b) — whether
 * there is anywhere to plant a sapling and any mature tree to fell today. The
 * driver fills these from the world survey; the plan branches on them with no
 * Minecraft types in sight, so the whole schedule/season/environment matrix
 * unit-tests without a server.
 *
 * @param season         current Serene Seasons season (drives §4.3.3 overrides)
 * @param band           schedule band of the current tick
 * @param carriedWood    sellable wood in personal inventory (deposit-ready)
 * @param depositThreshold carry this many before an early deposit fires
 * @param canPlant       a plantable perimeter spot exists, seeds on hand, and the
 *                       daily sapling cap is not yet reached
 * @param canFell        a mature fellable DT tree exists in the leash and today's
 *                       one-tree fell trip has not been spent
 */
public record LumberjackSnapshot(Season season,
                                 DayClock.Band band,
                                 int carriedWood,
                                 int depositThreshold,
                                 boolean canPlant,
                                 boolean canFell) {
}
