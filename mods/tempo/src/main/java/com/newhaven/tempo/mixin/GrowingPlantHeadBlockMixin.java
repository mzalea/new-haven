package com.newhaven.tempo.mixin;

import com.newhaven.tempo.StalkThrottle;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Throttle the {@code GrowingPlantHeadBlock} family — kelp and twisting/weeping vines — to the
 * {@code stalk} multiplier. These grow one block from the head on a random tick and fire no event.
 */
@Mixin(GrowingPlantHeadBlock.class)
public class GrowingPlantHeadBlockMixin {

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void newhaven$slowStalkGrowth(
            BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (StalkThrottle.suppress(state, random)) {
            ci.cancel();
        }
    }
}
