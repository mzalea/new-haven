package com.newhaven.core.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Sheep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records the in-game day a sheep last grazed. {@code ate()} is the exact moment
 * the sheep eats a grass block (regrowing its wool), so stamping the day here lets
 * {@link EatBlockGoalSheepMixin} hold each sheep to a single graze per day.
 */
@Mixin(Sheep.class)
public class SheepGrazeMixin {

    @Inject(method = "ate", at = @At("HEAD"))
    private void newhaven_core$recordGraze(CallbackInfo ci) {
        Sheep self = (Sheep) (Object) this;
        if (self.level() instanceof ServerLevel level) {
            self.getPersistentData().putLong(GrazeKeys.GRAZE_DAY_KEY, level.getDayTime() / 24000L);
        }
    }
}
