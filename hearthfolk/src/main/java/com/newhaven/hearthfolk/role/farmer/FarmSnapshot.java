package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * A Minecraft-free snapshot of everything {@link FarmPlan} needs to decide the
 * Farmer's next action. The behavior layer fills this from the live world
 * (season bridge, day time, brain memories, inventory, claim state) once per
 * decision; keeping it primitive is what makes the decision unit-testable.
 *
 * @param season               current season (winter swaps the whole plan)
 * @param band                 schedule band from {@link DayClock}
 * @param hasClaim             the villager owns a shop stand
 * @param standAvailableToClaim an unclaimed designated stand exists to take
 * @param carriedSellables     sellable items in the villager's inventory beyond
 *                             the kept reserve
 * @param depositThreshold     carry count that triggers a deposit run
 * @param hasHarvestTarget     a harvestable/plantable crop is known nearby
 */
public record FarmSnapshot(
        Season season,
        DayClock.Band band,
        boolean hasClaim,
        boolean standAvailableToClaim,
        int carriedSellables,
        int depositThreshold,
        boolean hasHarvestTarget
) {}
