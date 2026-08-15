package com.newhaven.core.mixin;

import com.newhaven.core.Hibernation;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Empty-server hibernation. Skips the whole {@link ServerLevel#tick} when no players are online, so
 * time, entities and random ticks all freeze together while the box idles. See {@link Hibernation}.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelHibernationMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void newhaven_core$skipTickWhenEmpty(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (Hibernation.shouldSkip((ServerLevel) (Object) this)) {
            ci.cancel();
        }
    }
}
