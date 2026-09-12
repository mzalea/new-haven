package com.newhaven.core.mixin;

import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Scales the per-tick force applied when riding any horse-family entity.
 *
 * <p>Injects at RETURN of {@link AbstractHorse#getRiddenSpeed(Player)}, which returns the
 * entity's {@code MOVEMENT_SPEED} attribute value directly. That attribute is the base genetic
 * value (range 0.1125–0.3375; default 0.225); multiplying only the return value of this call
 * leaves the attribute itself unchanged, so breeding inputs and the min/max speed variation
 * are fully preserved. The modifier is applied every tick and never stored — no stacking on
 * reload or rejoin is possible.
 *
 * <p>Covers the full {@link AbstractHorse} hierarchy: vanilla horse, donkey, mule, skeleton
 * horse, zombie horse. Llamas inherit a separate path and are not affected.
 *
 * <p>Stock avg horse: ~32 km/h; default 0.90×: ~29 km/h. Ordering is preserved:
 * min (~16 km/h) → avg (~29 km/h) → max (~46 km/h) at 0.90×.
 */
@Mixin(AbstractHorse.class)
public abstract class HorseRideSpeedMixin {

    @Inject(method = "getRiddenSpeed", at = @At("RETURN"), cancellable = true)
    private void newhaven_core$scaleHorseRideSpeed(Player player, CallbackInfoReturnable<Float> cir) {
        if (!NewHavenCoreConfig.TRAVEL_BALANCE_ENABLED.get()) return;
        double mult = NewHavenCoreConfig.HORSE_SPEED_MULTIPLIER.get();
        if (mult == 1.0) return;
        cir.setReturnValue((float) (cir.getReturnValue() * mult));
    }
}
