package com.newhaven.hearthfolk.role.fisher;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * A Minecraft-free snapshot of everything {@link FishPlan} needs to decide the
 * Fisher's next action. The behavior layer fills this from the live world once
 * per decision tick; keeping it primitive is what makes the decision
 * unit-testable without Minecraft.
 *
 * @param season           current season (winter shortens hours, skews cooked stock)
 * @param band             schedule band from {@link DayClock}
 * @param carriedCatch     fish items in the villager's personal inventory (§3.3)
 * @param depositThreshold carry count that triggers an early deposit run
 * @param hasSpot          a valid fishing spot is known (FISHING_SPOT memory set)
 * @param thunderstorm     true if it is currently thundering (sends fisher home, §4.2.2)
 */
public record FishSnapshot(
        Season season,
        DayClock.Band band,
        int carriedCatch,
        int depositThreshold,
        boolean hasSpot,
        boolean thunderstorm
) {}
