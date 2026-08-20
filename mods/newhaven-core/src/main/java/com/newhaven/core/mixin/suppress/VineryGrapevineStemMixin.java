package com.newhaven.core.mixin.suppress;

import com.newhaven.core.NewHavenCoreConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rebalances Vinery's Grapevine Stem ({@code PaleStemBlock}) -- the trellis post, a far stronger grape
 * source than the bush. Three surgical, config-gated tweaks; the bush is untouched (its growth is the
 * {@code grapeGrowthChance} config in vinery.toml).
 *
 * <ol>
 *   <li><b>Place one, not two.</b> Stock {@code setPlacedBy} auto-places a second stem above and eats a
 *       second item, so one click drops a 2-tall post. Cancelling the whole method (its only job is that
 *       auto-stack) makes one click place one block for one item; a taller trellis is still hand-stacked.</li>
 *   <li><b>Slow the growth.</b> Stock {@code randomTick} guards on {@code rand.nextInt(100) >= 98}, i.e.
 *       it advances a stage on ~98% of random ticks and ignores Vinery's own grape-growth config. We
 *       rewrite that {@code 98} to a configurable grow-percent (default 5).</li>
 *   <li><b>Stop the leaf carpet.</b> A planted red/white stem's scheduled {@code tick} scatters persistent
 *       {@code grapevine_leaves} on the ground, one roll per surrounding tile at {@code nextFloat() > 0.4f}.
 *       We rewrite that {@code 0.4f} to a configurable spread chance (default 0.0 = no litter), so a broken
 *       stem leaves nothing orphaned. The pending-&gt;done state transition still runs, so no tick leaks.</li>
 * </ol>
 *
 * <p>{@code @Pseudo} + string target + mixinextras-free {@code require = 0}/{@code expect = 0} injectors keep
 * every hook a clean no-op if Vinery is absent or its bytecode shifts. Server-side effects only (placement,
 * random growth, scheduled leaf spread) -- no client desync. Gated on
 * {@link NewHavenCoreConfig#VINERY_STEM_TWEAKS_ENABLED}.
 */
@Pseudo
@Mixin(targets = "net.satisfy.vinery.core.block.PaleStemBlock", remap = false)
public class VineryGrapevineStemMixin {

    @Inject(method = "setPlacedBy", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
    private void newhaven_core$placeSingleStem(CallbackInfo ci) {
        if (NewHavenCoreConfig.VINERY_STEM_TWEAKS_ENABLED.get()
                && NewHavenCoreConfig.VINERY_STEM_SINGLE_PLACE.get()) {
            ci.cancel();
        }
    }

    @ModifyConstant(method = "randomTick", constant = @Constant(intValue = 98), require = 0, expect = 0)
    private int newhaven_core$slowStemGrowth(int stockSkipThreshold) {
        if (!NewHavenCoreConfig.VINERY_STEM_TWEAKS_ENABLED.get()) {
            return stockSkipThreshold;
        }
        // The guard is `if (nextInt(100) >= X) return;` -> the block grows when the roll is below X,
        // so X is literally the grow-percent. Clamp to the roll's [0,100] domain.
        return Math.max(0, Math.min(100, NewHavenCoreConfig.VINERY_STEM_GROW_PERCENT_PER_TICK.get()));
    }

    @ModifyConstant(method = "tick", constant = @Constant(floatValue = 0.4f), require = 0, expect = 0)
    private float newhaven_core$thinLeafCarpet(float stockSpreadChance) {
        if (!NewHavenCoreConfig.VINERY_STEM_TWEAKS_ENABLED.get()) {
            return stockSpreadChance;
        }
        // Guard is `if (nextFloat() > chance) continue;` -> a leaf is placed when the roll is <= chance,
        // so this value is the per-tile spread chance. 0.0 => effectively never (no carpet).
        return (float) (double) NewHavenCoreConfig.VINERY_STEM_LEAF_SPREAD_CHANCE.get();
    }
}
