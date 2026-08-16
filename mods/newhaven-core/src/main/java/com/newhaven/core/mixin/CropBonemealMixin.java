package com.newhaven.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.world.level.block.CropBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Partial bonemeal on crops. Vanilla {@link CropBlock#getBonemealAgeIncrease(Level)} returns a random
 * 2-5 stage jump, so a stack of bonemeal skips the pack's slow-growth time-gate entirely. This caps the
 * jump to a configurable number of stages (default 1) so bonemeal is a nudge, not a skip.
 *
 * <p>The cap is applied at the {@code growCrops} call site — where {@code age + getBonemealAgeIncrease()}
 * is computed — rather than on {@code getBonemealAgeIncrease} itself. That matters because some crops
 * <em>override</em> {@code getBonemealAgeIncrease} to scale the base value: {@code BeetrootBlock} returns
 * {@code super.getBonemealAgeIncrease() / 3}. Capping the inner {@code super} call to 1 made beetroot
 * compute {@code 1 / 3 == 0}, so bonemeal never advanced it. Modifying the value as {@code growCrops}
 * actually uses it caps the crop's <em>final</em> per-block increase, so every {@code CropBlock} — vanilla
 * wheat/carrots/potatoes/beetroots and Farmer's Delight cabbage/onion/tomato/rice-panicles — is handled
 * correctly regardless of how it derives its own increase. Fruit/berry bushes use their own growth path
 * and are untouched; they do not compound, so they need no cap.
 *
 * <p>The result is clamped to at least one stage (when the cap is positive) so bonemeal is a reliable
 * nudge on any growable crop — including beetroot, whose base increase floors to 0 a quarter of the time.
 * Gated on {@link NewHavenCoreConfig#BONEMEAL_PARTIAL_ENABLED}; when off it returns the vanilla value
 * unchanged. Bonemeal is still consumed either way -- only the size of the growth jump changes.
 */
@Mixin(CropBlock.class)
public abstract class CropBonemealMixin {

    @ModifyExpressionValue(
            method = "growCrops",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/CropBlock;getBonemealAgeIncrease(Lnet/minecraft/world/level/Level;)I"),
            require = 1)
    private int newhaven_core$capBonemealGrowth(int increase) {
        if (!NewHavenCoreConfig.BONEMEAL_PARTIAL_ENABLED.get()) {
            return increase;
        }
        int cap = NewHavenCoreConfig.BONEMEAL_CROP_STAGES_PER_USE.get();
        int capped = Math.min(increase, cap);
        // Guarantee a nudge: a positive cap should always advance the crop at least one stage, so a
        // beetroot-style base increase that floored to 0 still grows. A deliberate cap of 0 (bonemeal
        // disabled) is left alone.
        return cap > 0 ? Math.max(1, capped) : capped;
    }
}
