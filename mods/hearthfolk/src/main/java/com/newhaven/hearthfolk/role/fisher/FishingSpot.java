package com.newhaven.hearthfolk.role.fisher;

import net.minecraft.core.BlockPos;

/**
 * A located fishing spot (spec §4.2.2 {@code FISHING_SPOT} memory): the solid
 * block the Fisher stands on and the water column he casts over.
 *
 * @param stand block the Fisher stands on — solid, adjacent to water ≥2 deep
 * @param bob   the adjacent water surface the line/particles play over
 * @param dock  true when {@link #stand} is a plank/fence (an emergent dock),
 *              false for a plain shoreline block — the preference, never a
 *              requirement (environment contract, behaviors note §1b)
 */
public record FishingSpot(BlockPos stand, BlockPos bob, boolean dock) {}
