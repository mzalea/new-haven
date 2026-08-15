package com.newhaven.core.mixin;

import com.newhaven.core.SnowControl;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Snow-no-stick. Cancels vanilla weather snow/ice accumulation in biomes not tagged
 * {@code #newhaven_core:accumulates_snow}. See {@link SnowControl}.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelSnowMixin {

    @Inject(method = "tickPrecipitation", at = @At("HEAD"), cancellable = true)
    private void newhaven_core$restrictSnowAccumulation(BlockPos pos, CallbackInfo ci) {
        if (SnowControl.shouldSkipPrecipitation((ServerLevel) (Object) this, pos)) {
            ci.cancel();
        }
    }
}
