package com.newhaven.core.mixin;

import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * GitHub issue #175: vanilla charges an axe 2 durability per entity hit (the shared
 * {@link DiggerItem#postHurtEnemy} used by axes, pickaxes, shovels, and hoes) while a sword only costs 1
 * — an invisible tax on picking an axe as a combat weapon. This normalizes the axe's per-hit cost to
 * sword parity (1) without touching pickaxe/shovel/hoe, or block-breaking wear (a separate call path,
 * {@link AxeItem#useOn}, entirely untouched here).
 *
 * <p>Targets the {@code stack.hurtAndBreak(2, ...)} call inside {@code DiggerItem.postHurtEnemy} — the
 * one call site shared by every non-sword tool — and lowers the amount to 1 only when {@code this} is an
 * {@link AxeItem}. Config-gated; off = vanilla (axes stay at 2).
 */
@Mixin(DiggerItem.class)
public abstract class AxeAttackDurabilityMixin {

    @ModifyArg(
            method = "postHurtEnemy",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"),
            index = 0)
    private int newhaven_core$axeHitCostsSwordDurability(int amount) {
        if (!NewHavenCoreConfig.AXE_ATTACK_DURABILITY_ENABLED.get()) {
            return amount;
        }
        return (Object) this instanceof AxeItem ? 1 : amount;
    }
}
