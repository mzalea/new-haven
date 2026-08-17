package com.newhaven.backpack.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mrcrayfish.backpacked.common.augment.Augment;
import com.mrcrayfish.backpacked.common.augment.Augments;
import com.mrcrayfish.backpacked.common.backpack.UnlockableSlots;
import com.mrcrayfish.backpacked.item.BackpackItem;
import com.mrcrayfish.backpacked.network.Network;
import com.mrcrayfish.backpacked.network.message.MessageOpenBackpack;
import com.newhaven.backpack.BackSlotStacks;
import com.newhaven.backpack.NewHavenBackpack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Client-side surfacing of the backpack from the vanilla inventory, so players don't need the hotkey:
 *
 * <ul>
 *   <li>{@link #onInventoryInit} adds a {@link BackpackButton} to the survival inventory when a
 *       backpack is equipped; clicking it opens the backpack (contents + its cosmetic/augment tabs).</li>
 *   <li>{@link #onTooltip} appends the backpack's storage size and installed augments to its tooltip,
 *       so its "upgrades" are visible on hover anywhere (back slot, Curios panel, hand, JEI).</li>
 * </ul>
 *
 * Registered only on the client via {@code @EventBusSubscriber(Dist.CLIENT)}.
 */
@EventBusSubscriber(modid = NewHavenBackpack.MOD_ID, value = Dist.CLIENT)
public final class NewHavenBackpackClient {

    /** The vanilla inventory panel is always 176 wide; park the button just past its right edge. */
    private static final int PANEL_WIDTH = 176;
    private static final int GUTTER_X = 2;
    private static final int OFFSET_Y = 4;

    private NewHavenBackpackClient() {}

    @SubscribeEvent
    public static void onInventoryInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || equippedBackpack(mc).isEmpty()) {
            return;
        }
        int x = screen.getGuiLeft() + PANEL_WIDTH + GUTTER_X;
        int y = screen.getGuiTop() + OFFSET_Y;
        Supplier<ItemStack> icon = () -> equippedBackpack(Minecraft.getInstance());
        event.addListener(new BackpackButton(x, y, icon,
                button -> Network.getPlay().sendToServer(new MessageOpenBackpack())));
    }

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

    /** The stack in the player's Curios back slot (where the repoint puts the equipped backpack), or EMPTY. */
    private static ItemStack equippedBackpack(Minecraft mc) {
        if (mc.player == null) {
            return ItemStack.EMPTY;
        }
        IDynamicStackHandler handler = BackSlotStacks.handler(mc.player);
        return handler != null && handler.getSlots() > 0 ? handler.getStackInSlot(0) : ItemStack.EMPTY;
    }
}
