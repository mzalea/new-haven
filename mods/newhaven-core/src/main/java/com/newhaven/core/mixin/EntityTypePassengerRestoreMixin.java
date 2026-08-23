package com.newhaven.core.mixin;

import com.newhaven.core.SafeAnimalVoyageEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Limits saved-passenger authorization to vanilla's recursive NBT restoration call. */
@Mixin(EntityType.class)
public abstract class EntityTypePassengerRestoreMixin {

    @Redirect(
            method = "lambda$loadEntityRecursive$7",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;startRiding(Lnet/minecraft/world/entity/Entity;Z)Z"),
            require = 1)
    private static boolean newhaven_core$restorePersistedPassenger(
            Entity passenger, Entity vehicle, boolean force) {
        return SafeAnimalVoyageEvents.restorePersistedPassenger(passenger, vehicle, force);
    }
}
