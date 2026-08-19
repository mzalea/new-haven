package com.newhaven.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Partial bonemeal on crops. Vanilla {@link CropBlock#getBonemealAgeIncrease(Level)} returns a random
 * 2-5 stage jump, so a stack of bonemeal skips the pack's slow-growth time-gate entirely. This caps the
 * returned increase to a configurable number of stages (default 1) so bonemeal is a nudge, not a skip.
 *
 * <p>Every tilled crop in the pack extends {@code CropBlock} -- vanilla wheat/carrots/potatoes/beetroots
 * and Farmer's Delight cabbage/onion/tomato/rice-panicles -- so this single hook covers all of them.
 * Fruit/berry bushes and other non-CropBlock growables use their own growth path and are untouched;
 * they do not compound, so they need no cap.
 *
 * <p>Gated on {@link NewHavenCoreConfig#BONEMEAL_PARTIAL_ENABLED}; when off it returns the vanilla value
 * unchanged. Bonemeal is still consumed either way -- only the size of the growth jump changes.
 */
@Mixin(CropBlock.class)
public abstract class CropBonemealMixin {

    @ModifyReturnValue(method = "getBonemealAgeIncrease", at = @At("RETURN"), require = 1)
    private int newhaven_core$capBonemealGrowth(int original) {
        if (!NewHavenCoreConfig.BONEMEAL_PARTIAL_ENABLED.get()) {
            return original;
        }
        return Math.min(original, NewHavenCoreConfig.BONEMEAL_CROP_STAGES_PER_USE.get());
    }
}
