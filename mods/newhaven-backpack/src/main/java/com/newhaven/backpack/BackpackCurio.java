package com.newhaven.backpack;

import com.mrcrayfish.backpacked.Config;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio;

/**
 * The {@link ICurio} behaviour bound to a Backpacked backpack stack (see
 * {@link NewHavenBackpack#registerCapabilities}). Deliberately minimal:
 *
 * <ul>
 *   <li>No {@code render} override — Backpacked's own {@code BackpackLayer} already draws the
 *       backpack from its synced cosmetic properties, so a Curios renderer would double-draw.</li>
 *   <li>Drop-on-death mirrors Backpacked's existing {@code keepOnDeath} config so behaviour is
 *       unchanged from before the move.</li>
 * </ul>
 *
 * <p>One instance is created per stack (Curios requires {@link #getStack()}); it holds no other state.
 */
public final class BackpackCurio implements ICurio {

    private final ItemStack stack;

    public BackpackCurio(ItemStack stack) {
        this.stack = stack;
    }

    @Override
    public ItemStack getStack() {
        return this.stack;
    }

    @Override
    public boolean canEquip(SlotContext context) {
        return BackSlotStacks.SLOT.equals(context.identifier());
    }

    @Override
    public boolean canUnequip(SlotContext context) {
        return true;
    }

    @Override
    public DropRule getDropRule(SlotContext context, DamageSource source, boolean recentlyHit) {
        return Config.BACKPACK.equipable.keepOnDeath.get() ? DropRule.ALWAYS_KEEP : DropRule.DEFAULT;
    }
}
