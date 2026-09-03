package com.newhaven.backpack.client;

import java.util.ArrayList;
import java.util.List;

import com.mrcrayfish.backpacked.common.augment.Augment;
import com.mrcrayfish.backpacked.common.augment.Augments;
import com.mrcrayfish.backpacked.common.backpack.UnlockableSlots;
import com.mrcrayfish.backpacked.item.BackpackItem;
import com.newhaven.backpack.NewHavenBackpack;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Client-side surfacing of the backpack. {@link #onTooltip} appends the backpack's storage size and
 * installed augments to its tooltip, so its "upgrades" are visible on hover anywhere (back slot, Curios
 * panel, hand, JEI). The backpack is opened by its hotkey (Backpacked's own keybind); New Haven adds no
 * inventory button — an inventory-side button collided with the vanilla active-effect panel.
 *
 * Registered only on the client via {@code @EventBusSubscriber(Dist.CLIENT)}.
 */
@EventBusSubscriber(modid = NewHavenBackpack.MOD_ID, value = Dist.CLIENT)
public final class NewHavenBackpackClient {

    private NewHavenBackpackClient() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof BackpackItem item)) {
            return;
        }
        List<Component> lines = event.getToolTip();

        UnlockableSlots slots = item.getUnlockableSlots(stack);
        lines.add(Component.translatable("tooltip.newhaven_backpack.storage",
                slots.getUnlockCount(), slots.getMaxSlots()).withStyle(ChatFormatting.GRAY));

        List<Component> augmentNames = new ArrayList<>();
        Augments augments = Augments.get(stack);
        for (Augments.Position position : Augments.Position.values()) {
            Augment<?> augment = augments.getAugment(position);
            if (!augment.type().isEmpty()) {
                augmentNames.add(augment.type().name());
            }
        }
        if (augmentNames.isEmpty()) {
            lines.add(Component.translatable("tooltip.newhaven_backpack.no_augments")
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            lines.add(Component.translatable("tooltip.newhaven_backpack.augments").withStyle(ChatFormatting.GRAY));
            for (Component name : augmentNames) {
                lines.add(Component.literal(" • ").append(name).withStyle(ChatFormatting.BLUE));
            }
        }
    }
}
