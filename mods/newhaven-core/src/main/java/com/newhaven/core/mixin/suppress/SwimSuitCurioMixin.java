package com.newhaven.core.mixin.suppress;

import com.newhaven.core.BuffSuppressionEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses Beachparty's Trunks / Bikini (SwimSuit) curio swim-speed buff. Its
 * {@code curioTick(SlotContext, ItemStack)} scales {@code getDeltaMovement} while swimming; no-oping it
 * at HEAD removes the speed boost while the swimsuit items stay intact and rendered.
 */
@Pseudo
@Mixin(
        targets = "net.satisfy.beachparty.neoforge.client.integration.CuriosWearableTrinket$SwimSuitCurio",
        remap = false)
public class SwimSuitCurioMixin {

    @Inject(method = "curioTick", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
    private void newhaven_core$suppressSwimSuit(CallbackInfo ci) {
        BuffSuppressionEvents.cancelIf(ci, BuffSuppressionEvents.beachpartyActive());
    }
}
