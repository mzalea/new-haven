package com.newhaven.gooddog.mixin;

import com.newhaven.gooddog.CompanionBreeding;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feed-no-breed: cancels love mode for a registered companion so feeding it heals
 * (that happens earlier, in the mob's interact) without ever starting breeding.
 * Untracked animals are untouched and breed normally. See {@link CompanionBreeding}.
 */
@Mixin(Animal.class)
public abstract class AnimalLoveMixin {
    @Inject(method = "setInLove", at = @At("HEAD"), cancellable = true)
    private void gooddog$suppressCompanionBreeding(
            net.minecraft.world.entity.player.Player player, CallbackInfo ci) {
        if (CompanionBreeding.suppressLove((Animal) (Object) this)) {
            ci.cancel();
        }
    }
}
