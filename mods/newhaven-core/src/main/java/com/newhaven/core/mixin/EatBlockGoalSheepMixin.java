package com.newhaven.core.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.EatBlockGoal;
import net.minecraft.world.entity.animal.Sheep;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A sheep may graze (eat a grass block, regrowing its wool) only once per in-game
 * day. Vanilla lets a sheared sheep re-eat grass as soon as it finds another block,
 * so wool returns almost at once; this refuses the grazing goal to start again for a
 * sheep that has already eaten today. The graze itself is stamped by
 * {@link SheepGrazeMixin#GRAZE_DAY_KEY}. Only sheep are gated; other {@code
 * EatBlockGoal} users are untouched.
 */
@Mixin(EatBlockGoal.class)
public class EatBlockGoalSheepMixin {

    @Shadow
    @Final
    private Mob mob;

    @Inject(method = "canUse", at = @At("RETURN"), cancellable = true)
    private void newhaven_core$oneGrazePerDay(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()
                && this.mob instanceof Sheep sheep
                && sheep.level() instanceof ServerLevel level) {
            var data = sheep.getPersistentData();
            if (data.contains(GrazeKeys.GRAZE_DAY_KEY)
                    && data.getLong(GrazeKeys.GRAZE_DAY_KEY) == level.getDayTime() / 24000L) {
                cir.setReturnValue(false);
            }
        }
    }
}
