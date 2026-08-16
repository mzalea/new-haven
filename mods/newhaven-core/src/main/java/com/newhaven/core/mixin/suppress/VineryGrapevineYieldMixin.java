package com.newhaven.core.mixin.suppress;

import com.newhaven.core.NewHavenCoreConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Cuts the per-harvest grape yield of Vinery's Grapevine Stems. {@code StemBlock.dropGrapes} builds the
 * dropped {@code new ItemStack(grape, count)} where a mature stem's {@code count} is ~3-4 (vs a bush's
 * 0-1). We divide that count by the configured divisor (rounded, floored at 1), so stems stay ahead of
 * bushes but stop flooding the wine chain. Targets the shared abstract {@code StemBlock}, so every
 * stem/trellis harvest is covered; bushes ({@code GrapeBush}) have their own drop path and are untouched.
 *
 * <p>{@code @Pseudo} + string target + {@code require = 0}/{@code expect = 0} keep it a clean no-op if
 * Vinery is absent. Gated on {@link NewHavenCoreConfig#VINERY_STEM_TWEAKS_ENABLED}.
 */
@Pseudo
@Mixin(targets = "net.satisfy.vinery.core.block.StemBlock", remap = false)
public class VineryGrapevineYieldMixin {

    @ModifyArg(
            method = "dropGrapes",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;<init>(Lnet/minecraft/world/level/ItemLike;I)V"),
            index = 1,
            require = 0,
            expect = 0)
    private int newhaven_core$halveStemYield(int count) {
        if (!NewHavenCoreConfig.VINERY_STEM_TWEAKS_ENABLED.get()) {
            return count;
        }
        int divisor = Math.max(1, NewHavenCoreConfig.VINERY_STEM_YIELD_DIVISOR.get());
        return Math.max(1, Math.round(count / (float) divisor));
    }
}
