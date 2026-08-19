package com.newhaven.backpack.mixin;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the elytra out of the chestplate armour slot. In New Haven the elytra is worn in the Curios back
 * slot (the {@code elytraslot} mod grants flight from there; it shares the "back" slot with the
 * backpack), which frees the chest for real armour — so the inventory's chest {@code ArmorSlot} must
 * refuse it (blocks both drag-place and shift-click quick-move, since {@code moveItemStackTo} honours
 * {@code mayPlace}). {@code ArmorSlot} is package-private, so it is targeted by name rather than class
 * literal.
 */
@Mixin(targets = "net.minecraft.world.inventory.ArmorSlot")
public class ArmorSlotElytraMixin {

    @Shadow
    @Final
    private EquipmentSlot slot;

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void newhaven_backpack$rejectElytraInChest(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (this.slot == EquipmentSlot.CHEST && stack.getItem() instanceof ElytraItem) {
            cir.setReturnValue(false);
        }
    }
}
