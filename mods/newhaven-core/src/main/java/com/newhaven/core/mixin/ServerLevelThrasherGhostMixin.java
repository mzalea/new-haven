package com.newhaven.core.mixin;

import com.newhaven.core.ThrasherGhostGuard;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Silences the Upgrade Aquatic thrasher "marked as removed already" log spam at its only symptom point.
 * {@code Thrasher.finalizeSpawn} discards the placeholder thrasher when it upgrades to a Great Thrasher
 * but returns normally, so the spawner still calls {@code addFreshEntity} on the removed thrasher and
 * {@code addEntity} logs a warning before returning false. We short-circuit that one redundant add.
 *
 * <p>No behavior change: {@code addEntity} already returns false for a removed entity, so the thrasher
 * is never added either way — we just return the same false at HEAD, before the warn. Scoped to removed
 * thrashers via {@link ThrasherGhostGuard}; the common case (a live entity) exits on the cheap
 * {@code isRemoved()} check before any registry lookup. See {@link ThrasherGhostGuard}.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelThrasherGhostMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void newhaven_core$skipGhostThrasherAdd(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!entity.isRemoved()) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (ThrasherGhostGuard.shouldSuppressAdd(true, id.getNamespace(), id.getPath())) {
            cir.setReturnValue(false);
        }
    }
}
