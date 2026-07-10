package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * A Minecraft-free snapshot of everything {@link ShepherdPlan} needs to decide
 * the Shepherd's next action. The behavior layer ({@link ShepherdWork}) fills
 * this from the live world once per decision tick; keeping it primitive is what
 * makes the decision unit-testable without Minecraft (spec §9.1).
 *
 * @param season           current season (winter → shelter, no breeding; §5.2.3)
 * @param band             schedule band from {@link DayClock}
 * @param hasFlock         at least one flock animal is in the pen / leash radius
 * @param shearReady       at least one sheep is ready to shear right now
 * @param carriedWool      wool units in the villager's personal inventory
 * @param depositThreshold carry count that triggers an early deposit run
 */
public record ShepherdSnapshot(
        Season season,
        DayClock.Band band,
        boolean hasFlock,
        boolean shearReady,
        int carriedWool,
        int depositThreshold
) {}
