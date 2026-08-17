package com.newhaven.backpack.client;

import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A small button added to the survival inventory that opens the equipped backpack — the same action
 * as the hotkey, one click from the inventory. It renders the live backpack stack as its icon (so it
 * looks like the backpack you're wearing) rather than shipping a bespoke texture.
 */
public class BackpackButton extends Button {

    static final int SIZE = 18;

    private final Supplier<ItemStack> icon;

    public BackpackButton(int x, int y, Supplier<ItemStack> icon, OnPress onPress) {
        super(x, y, SIZE, SIZE, Component.translatable("tooltip.newhaven_backpack.open"), onPress, DEFAULT_NARRATION);
        this.icon = icon;
        setTooltip(Tooltip.create(Component.translatable("tooltip.newhaven_backpack.open")));
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Slot-style hover highlight (matches vanilla inventory slot hover) instead of the button chrome.
        if (isHoveredOrFocused()) {
            graphics.fill(getX(), getY(), getX() + this.width, getY() + this.height, 0x80FFFFFF);
        }
        ItemStack stack = this.icon.get();
        if (!stack.isEmpty()) {
            graphics.renderItem(stack, getX() + 1, getY() + 1);
        }
    }
}
