package com.newhaven.gooddog.mixin;

import com.newhaven.gooddog.SitSyncEvents;
import net.minecraft.world.entity.TamableAnimal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TamableAnimal.class)
public abstract class TamableAnimalSitMixin {
    @Inject(method = "setOrderedToSit", at = @At("HEAD"), cancellable = true)
    private void gooddog$guardSitOrder(boolean sitting, CallbackInfo ci) {
        if (!SitSyncEvents.allowOrder((TamableAnimal) (Object) this, sitting)) ci.cancel();
    }
}
