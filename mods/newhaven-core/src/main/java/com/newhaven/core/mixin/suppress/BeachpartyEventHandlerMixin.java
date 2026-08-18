package com.newhaven.core.mixin.suppress;

import com.newhaven.core.NewHavenCoreConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses Beachparty's Beach Hat + Sunglasses fire-damage reduction -- the strongest of the pack's
 * suppressed buffs. Beachparty's {@code NeoForgeEventHandler.onLivingDamage(LivingDamageEvent.Pre)}
 * cuts incoming fire damage to ~90% (Beach Hat, -0.1) and ~88% (Sunglasses, -0.12), stacking to ~78%.
 * The method does nothing else, so no-oping it at HEAD removes both branches at once. The hat and
 * sunglasses items stay fully intact (craftable, wearable, rendered).
 *
 * <p>Descriptor pinned so it only matches the fire-reduction handler. {@code @Pseudo} + string target +
 * {@code require = 0} mean the mod's absence or a signature drift degrades to a no-op, not a crash.
 */
@Pseudo
@Mixin(targets = "net.satisfy.beachparty.neoforge.core.event.NeoForgeEventHandler", remap = false)
public class BeachpartyEventHandlerMixin {

    @Inject(
            method = "onLivingDamage(Lnet/neoforged/neoforge/event/entity/living/LivingDamageEvent$Pre;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0,
            expect = 0)
    private static void newhaven_core$suppressFireReduction(CallbackInfo ci) {
        if (NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                && NewHavenCoreConfig.SUPPRESS_BEACHPARTY.get()) {
            ci.cancel();
        }
    }
}
