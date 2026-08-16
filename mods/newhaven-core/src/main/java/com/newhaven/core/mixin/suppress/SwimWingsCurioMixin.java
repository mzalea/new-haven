package com.newhaven.core.mixin.suppress;

import com.newhaven.core.NewHavenCoreConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses Beachparty's Swim Wings curio buff (fall-damage reduction + in-air double-jump). Its
 * {@code curioTick(SlotContext, ItemStack)} does only that buff work, so no-oping it at HEAD removes
 * the buff while the Swim Wings item stays intact. Method matched by name (the class has one
 * {@code curioTick}) so no curios types are referenced at compile time.
 */
@Pseudo
@Mixin(
        targets = "net.satisfy.beachparty.neoforge.client.integration.CuriosWearableTrinket$SwimWingsCurio",
        remap = false)
public class SwimWingsCurioMixin {

    @Inject(method = "curioTick", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
    private void newhaven_core$suppressSwimWings(CallbackInfo ci) {
        if (NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                && NewHavenCoreConfig.SUPPRESS_BEACHPARTY.get()) {
            ci.cancel();
        }
    }
}
