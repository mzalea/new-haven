package com.newhaven.core.mixin.suppress;

import com.newhaven.core.NewHavenCoreConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses Beachparty's Rubber Ring curios buff (swim-speed boost + float-on-surface, applied via
 * {@code setDeltaMovement} writes). Its {@code curioTick(SlotContext, ItemStack)} does the movement
 * writes (plus splash particles); no-oping it at HEAD removes the buff and its cosmetic splashes while
 * the Rubber Ring items stay intact and still render on the player.
 */
@Pseudo
@Mixin(
        targets = "net.satisfy.beachparty.neoforge.client.integration.CuriosWearableTrinket$RubberRingCurio",
        remap = false)
public class RubberRingCurioMixin {

    @Inject(method = "curioTick", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
    private void newhaven_core$suppressRubberRing(CallbackInfo ci) {
        if (NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                && NewHavenCoreConfig.SUPPRESS_BEACHPARTY.get()) {
            ci.cancel();
        }
    }
}
