package com.newhaven.backpack.mixin;

import com.mrcrayfish.backpacked.BackpackHelper;
import com.newhaven.backpack.BackSlotStacks;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * The entire repoint. {@code BackpackHelper.getBackpacks(Player)} is the single choke point every
 * Backpacked path runs through — getBackpackStack, setBackpackStack, equipBackpack, the open menu,
 * {@code saveItemsToStack()} persistence, and the render cosmetic feed (getFirstBackpackStack).
 * Returning a Curios-back-slot-backed list makes all of them read and write the Curios slot instead
 * of Backpacked's private per-player array.
 *
 * <p>{@code remap = false} because the target is mod code (already Mojang-mapped), not Minecraft.
 */
@Mixin(value = BackpackHelper.class, remap = false)
public class BackpackHelperMixin {

    @Inject(method = "getBackpacks", at = @At("HEAD"), cancellable = true)
    private static void newhaven_backpack$repointToCurios(
            Player player, CallbackInfoReturnable<NonNullList<ItemStack>> cir) {
        IDynamicStackHandler handler = BackSlotStacks.handler(player);
        if (handler != null) {
            // Curios inventory resolved — serve the back slot. If it isn't (very early ticks),
            // fall through to Backpacked's original storage so nothing NPEs.
            cir.setReturnValue(BackSlotStacks.view(player, handler));
        }
    }
}
