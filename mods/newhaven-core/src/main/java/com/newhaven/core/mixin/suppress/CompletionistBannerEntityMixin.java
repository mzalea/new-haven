package com.newhaven.core.mixin.suppress;

import com.newhaven.core.NewHavenCoreConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses Beachparty's Completionist Banner Water-Breathing aura. The banner's block-entity ticker
 * (a static {@code tick(Level, BlockPos)}) applies WATER_BREATHING to every player within ~6 blocks
 * every tick. Because that is indistinguishable from a legitimate potion via events, this no-ops the
 * ticker itself -- gated to this one class, so nothing else is affected. The banner block/item stay
 * fully intact (still placeable and rendered); only the aura is gone.
 *
 * <p>{@code @Pseudo} + string target + {@code required = false} (via the suppress mixin config) mean a
 * signature/name mismatch or the mod's absence degrades to a harmless no-op rather than a crash.
 */
@Pseudo
@Mixin(targets = "net.satisfy.beachparty.core.block.entity.CompletionistBannerEntity", remap = false)
public class CompletionistBannerEntityMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
    private static void newhaven_core$suppressBannerAura(CallbackInfo ci) {
        if (NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                && NewHavenCoreConfig.SUPPRESS_BEACHPARTY.get()) {
            ci.cancel();
        }
    }
}
