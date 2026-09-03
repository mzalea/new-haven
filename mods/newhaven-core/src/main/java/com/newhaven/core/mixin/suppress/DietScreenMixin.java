package com.newhaven.core.mixin.suppress;

import java.util.ArrayList;
import java.util.List;
import net.appleseed.appleseed.client.screen.DietScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Diet: AppleSeed's "Current Effects:" tooltip lists only status effects (MobEffects). The New Haven
 * pack grants every well-fed reward as a silent ATTRIBUTE bonus (max health, armor, attack, speed — see
 * {@code appleseed-common.toml}), never a status effect, so that tooltip always read "There's no effect
 * active." This appends the player's actually-applied AppleSeed attribute bonuses (modifiers in the
 * {@code appleseed} namespace) to the tooltip, so the reward finally shows in the mod's own panel. It
 * reads the live applied modifiers rather than re-deriving from config, so it always matches what the
 * player really has. Replaces the marker status effects the pack used to bolt on.
 *
 * <p>Client-only and optional: listed under {@code client} in {@code newhaven_core.suppress.mixins.json}
 * (required:false), so a dedicated server and the AppleSeed-free GameTest — where {@link DietScreen}
 * never loads — simply skip it.
 */
@Mixin(DietScreen.class)
public class DietScreenMixin {

    @Inject(method = "getActiveEffectsTooltip", at = @At("RETURN"))
    private void newhaven_core$appendDietAttributes(CallbackInfoReturnable<List<Component>> cir) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        List<Component> bonuses = new ArrayList<>();
        for (Holder.Reference<Attribute> holder : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
            AttributeInstance instance = player.getAttribute(holder);
            if (instance == null) {
                continue;
            }
            for (AttributeModifier modifier : instance.getModifiers()) {
                if (!"appleseed".equals(modifier.id().getNamespace()) || modifier.amount() == 0.0) {
                    continue;
                }
                bonuses.add(Component.literal(" " + format(modifier) + " ")
                        .append(Component.translatable(holder.value().getDescriptionId()))
                        .withStyle(ChatFormatting.BLUE));
            }
        }
        if (bonuses.isEmpty()) {
            return;
        }
        List<Component> tooltip = cir.getReturnValue();
        // Drop AppleSeed's "There's no effect active." placeholder now that we have real lines to show.
        tooltip.removeIf(line -> line.getContents() instanceof TranslatableContents tc
                && "tooltip.appleseed.noeffect".equals(tc.getKey()));
        tooltip.addAll(bonuses);
    }

    /** Format one modifier like {@code +2} (add) or {@code +5%} (multiply), trimming trailing zeros. */
    private static String format(AttributeModifier modifier) {
        double amount = modifier.amount();
        boolean percent = modifier.operation() != AttributeModifier.Operation.ADD_VALUE;
        double shown = percent ? amount * 100.0 : amount;
        String number = shown == Math.rint(shown)
                ? Long.toString((long) shown)
                : Double.toString(Math.round(shown * 100.0) / 100.0);
        return (amount >= 0 ? "+" : "") + number + (percent ? "%" : "");
    }
}
