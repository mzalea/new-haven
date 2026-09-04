package com.newhaven.tempo.mixin;

import com.newhaven.tempo.TempoRates;
import com.newhaven.tempo.TempoTuning;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shared decision for the stalk-growth mixins. Bamboo ({@code BambooStalkBlock}) and the
 * {@code GrowingPlantHeadBlock} family (kelp, twisting/weeping vines) grow one block taller on a
 * random tick and fire no NeoForge growth event, so — unlike crops and saplings — they cannot be
 * scaled from an event handler. Each mixin injects at the head of {@code randomTick} and calls this
 * to decide whether to drop the tick, scaling the effective growth rate to {@code M} × vanilla for
 * a {@code stalk} multiplier {@code M < 1}. This is slowdown only: we throttle the block's own
 * growth ticks, we never add extra ones.
 */
final class StalkThrottle {

    private StalkThrottle() {}

    /** True if this growth tick should be dropped for the given stalk block. */
    static boolean suppress(BlockState state, RandomSource random) {
        double multiplier = TempoTuning.stalkMultiplier(state);
        if (multiplier >= 1.0) {
            return false;
        }
        return TempoRates.decideCrop(multiplier, random.nextDouble()) == TempoRates.Grow.SUPPRESS;
    }
}
