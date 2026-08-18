package com.newhaven.core.mixin.suppress;

import com.newhaven.core.BonemealRefundState;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * First half of the Vinery bonemeal-refund fix (see {@link com.newhaven.core.BonemealRefundState}).
 * Lower {@code priority} than Vinery's default-1000 mixin, so its RETURN callback runs BEFORE Vinery's:
 * that is the only moment the real return value is still visible. It records into a thread-local whether
 * the pre-Vinery return was a real, consuming success ({@code CONSUME}) -- the signal that a failed use
 * (no valid target, same unchanged hand count) can never be confused with a Vinery refund.
 *
 * <p>Targets vanilla {@code BoneMealItem} directly (always present). All effect is gated on the config
 * toggles and the full-Winemaker-set check, so it is a complete no-op when Vinery is absent or off.
 */
@Mixin(value = BoneMealItem.class, priority = 900)
public abstract class BoneMealCaptureMixin {

    @Inject(method = "useOn", at = @At("HEAD"), require = 0, expect = 0)
    private void newhaven_core$captureBonemeal(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        BonemealRefundState.clear();
        if (!enabled()) {
            return;
        }
        Player player = context.getPlayer();
        if (player == null || !(context.getLevel() instanceof ServerLevel)) {
            return;
        }
        if (BonemealRefundState.wearingFullWinemakerSet(player)) {
            BonemealRefundState.setPreUseCount(context.getItemInHand().getCount());
        }
    }

    @Inject(method = "useOn", at = @At("RETURN"), require = 0, expect = 0)
    private void newhaven_core$recordPreVineryResult(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (!enabled()) {
            return;
        }
        // Only meaningful if HEAD armed a pre-use count (full set + server). A real, consuming bonemeal
        // application returns CONSUME here; a failed use returns PASS/FAIL. Recorded BEFORE Vinery flips
        // the value to PASS.
        if (BonemealRefundState.preUseCount() >= 0 && cir.getReturnValue() == InteractionResult.CONSUME) {
            BonemealRefundState.setWasConsume(true);
        }
    }

    private static boolean enabled() {
        return NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                && NewHavenCoreConfig.SUPPRESS_VINERY_BONEMEAL.get();
    }
}
