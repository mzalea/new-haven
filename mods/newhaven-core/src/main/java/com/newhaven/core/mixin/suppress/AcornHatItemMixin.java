package com.newhaven.core.mixin.suppress;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * Strips the +4 max-health modifier that Critters &amp; Companions' Acorn Hat injects on top of its base
 * helmet armor. C&amp;C's {@code AcornHatItem.getDefaultAttributeModifiers()} takes the base ArmorItem
 * modifiers (1 armor point) and adds a MAX_HEALTH modifier with id
 * {@code crittersandcompanions:acorn_hat_health}. This rewrites the returned {@link ItemAttributeModifiers}
 * to drop only that one entry (matched by modifier id), keeping the base armor point -- so the hat is
 * still craftable, wearable, and rendered, just no longer a +2-heart buff.
 *
 * <p>A datapack {@code items/} override is unreliable on 1.21.1 for a hardcoded {@code
 * getDefaultAttributeModifiers}, so this is done in code. {@code @Pseudo} + string target + a mixinextras
 * {@code @ModifyReturnValue} (skipped cleanly if the method is absent) keep it a no-op on any mismatch.
 */
@Pseudo
@Mixin(targets = "com.github.eterdelta.crittersandcompanions.item.AcornHatItem", remap = false)
public class AcornHatItemMixin {

    private static final ResourceLocation ACORN_HAT_HEALTH =
            ResourceLocation.fromNamespaceAndPath("crittersandcompanions", "acorn_hat_health");

    @ModifyReturnValue(method = "getDefaultAttributeModifiers", at = @At("RETURN"), require = 0, expect = 0)
    private ItemAttributeModifiers newhaven_core$stripHealthBuff(ItemAttributeModifiers original) {
        if (original == null
                || !NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                || !NewHavenCoreConfig.SUPPRESS_CRITTERSANDCOMPANIONS.get()) {
            return original;
        }
        List<ItemAttributeModifiers.Entry> kept = original.modifiers().stream()
                .filter(entry -> !ACORN_HAT_HEALTH.equals(entry.modifier().id()))
                .toList();
        if (kept.size() == original.modifiers().size()) {
            return original; // health modifier not present -- nothing to strip
        }
        return new ItemAttributeModifiers(kept, original.showInTooltip());
    }
}
