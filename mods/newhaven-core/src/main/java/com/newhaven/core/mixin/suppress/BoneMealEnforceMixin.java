package com.newhaven.core.mixin.suppress;

import com.newhaven.core.BonemealRefundState;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Second half of the Vinery bonemeal-refund fix. Higher {@code priority} than Vinery's default-1000
 * mixin, so its RETURN callback runs AFTER Vinery has already refunded the stack -- letting this undo the
 * refund. It shrinks the hand stack by 1 only when:
 * <ul>
 *   <li>the pre-Vinery return was a real {@code CONSUME} (recorded by {@link BoneMealCaptureMixin}),</li>
 *   <li>the full Winemaker set is still worn, and</li>
 *   <li>the hand count was grown back to its pre-use value (i.e. Vinery actually refunded it).</li>
 * </ul>
 * The last check is the safety net: if Vinery is absent or changed and never refunded, a real success
 * already left the count at pre-use-minus-one, so this does nothing and bonemeal is not double-consumed.
 * A failed use never set {@code wasConsume}, so it is never wrongly consumed.
 */
@Mixin(value = BoneMealItem.class, priority = 1100)
public abstract class BoneMealEnforceMixin {

    @Inject(method = "useOn", at = @At("RETURN"), require = 0, expect = 0)
    private void newhaven_core$enforceConsumption(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        try {
            if (!NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                    || !NewHavenCoreConfig.SUPPRESS_VINERY_BONEMEAL.get()) {
                return;
            }
            if (!BonemealRefundState.wasConsume()) {
                return; // not a real consuming success -- never touch a failed use
            }
            int preUseCount = BonemealRefundState.preUseCount();
            if (preUseCount < 0) {
                return;
            }
            ItemStack inHand = context.getItemInHand();
            // Only undo an actual Vinery refund: the stack was grown back to its pre-use count.
            if (!inHand.isEmpty() && inHand.getCount() == preUseCount) {
                inHand.shrink(1);
            }
        } finally {
            // Always clear so the signal never leaks into the next interaction on this thread.
            BonemealRefundState.clear();
        }
    }
}
