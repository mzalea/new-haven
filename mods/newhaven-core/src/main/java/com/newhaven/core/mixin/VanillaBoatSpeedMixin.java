package com.newhaven.core.mixin;

import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Scales vanilla rowboat thrust so rowboats sit clearly below Small Ships in the transport tier.
 *
 * <p>Targets {@link Boat#controlBoat()} — the private method called via {@code invokevirtual}
 * from {@link Boat#tick()} only when {@code level().isClientSide} is true. Small Ships declares
 * its own {@code protected controlBoat()} override; Java virtual dispatch routes Ship instances
 * there instead, so this injection never fires for Small Ships. No explicit type check needed.
 *
 * <p>Approach: a HEAD injection captures {@code deltaMovement} before any force is applied; a
 * RETURN injection isolates the force delta, scales X/Z by the multiplier, and writes the
 * corrected velocity back. Scaling only the impulse — not carry-over — keeps terminal speed
 * proportional: {@code v_terminal = (f * mult) / (1 − friction)}.
 *
 * <p>Stock: force 0.04 b/tick, water friction 0.9 → terminal 0.4 b/tick = 8 b/s ≈ 28.8 km/h.
 * Default 0.75×: 21.6 km/h (clear gap below Small Ships Cog at 32 km/h).
 */
@Mixin(Boat.class)
public abstract class VanillaBoatSpeedMixin {

    /** deltaMovement snapshotted at controlBoat HEAD; null when the feature is off or multiplier = 1. */
    private transient Vec3 newhaven_core$priorDelta;

    @Inject(method = "controlBoat", at = @At("HEAD"))
    private void newhaven_core$capturePreControl(CallbackInfo ci) {
        double mult = NewHavenCoreConfig.TRAVEL_BALANCE_ENABLED.get()
                ? NewHavenCoreConfig.BOAT_SPEED_MULTIPLIER.get() : 1.0;
        newhaven_core$priorDelta = (mult != 1.0) ? ((Boat) (Object) this).getDeltaMovement() : null;
    }

    @Inject(method = "controlBoat", at = @At("RETURN"))
    private void newhaven_core$scaleBoatImpulse(CallbackInfo ci) {
        Vec3 before = newhaven_core$priorDelta;
        if (before == null) return;
        Vec3 after = ((Boat) (Object) this).getDeltaMovement();
        double dx = after.x - before.x;
        double dz = after.z - before.z;
        if (dx == 0.0 && dz == 0.0) return; // no thrust this tick
        double mult = NewHavenCoreConfig.BOAT_SPEED_MULTIPLIER.get();
        ((Boat) (Object) this).setDeltaMovement(before.x + dx * mult, after.y, before.z + dz * mult);
    }
}
