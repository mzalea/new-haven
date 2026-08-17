package com.newhaven.backpack.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Blocks the elytra's right-click auto-equip. Elytra is {@link net.minecraft.world.item.Equipable}, so
 * vanilla {@code use} swaps it straight into the chest slot — the slot New Haven reserves for real
 * armour. We cancel that (returning PASS) so the only home for an elytra is the Curios back slot; the
 * chestplate {@link ArmorSlotElytraMixin} closes the other door.
 */
@Mixin(ElytraItem.class)
public class ElytraItemUseMixin {

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void newhaven_backpack$noChestEquip(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        cir.setReturnValue(InteractionResultHolder.pass(player.getItemInHand(hand)));
    }
}
