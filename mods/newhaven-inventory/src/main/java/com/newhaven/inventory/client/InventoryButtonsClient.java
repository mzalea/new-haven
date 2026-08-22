package com.newhaven.inventory.client;

import com.newhaven.inventory.NewHavenInventory;
import com.newhaven.inventory.net.InventoryActionPayload;
import com.newhaven.inventory.ops.InventoryAction;
import com.newhaven.inventory.ops.SlotGroup;
import com.newhaven.inventory.spoke.SlotClassification;
import com.newhaven.inventory.spoke.SlotClassifier;
import java.util.ArrayList;
import java.util.IntSummaryStatistics;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.Rect2i;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = NewHavenInventory.MOD_ID, value = Dist.CLIENT)
public final class InventoryButtonsClient {
    private static final int BUTTON_SIZE = 22;
    private static final int GAP = 2;

    private static final List<InventoryAction> ORDER = List.of(
            InventoryAction.SORT_CONTAINER,
            InventoryAction.SORT_PLAYER,
            InventoryAction.MATCH_IN,
            InventoryAction.PUT_AWAY,
            InventoryAction.TAKE_OUT);

    private InventoryButtonsClient() {}

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        if (!serverSupportsActions()) {
            return;
        }
        SlotClassification classification = SlotClassifier.classify(screen.getMenu(), null);
        if (classification.actions().isEmpty()) {
            return;
        }

        for (ButtonBounds bounds : buttonBounds(screen, classification)) {
            InventoryAction action = bounds.action();
            event.addListener(Button.builder(icon(action), button -> PacketDistributor.sendToServer(
                            new InventoryActionPayload(screen.getMenu().containerId, action)))
                    .bounds(bounds.x(), bounds.y(), BUTTON_SIZE, BUTTON_SIZE)
                    .tooltip(Tooltip.create(tooltip(action)))
                    .build());
        }
    }

    public static List<Rect2i> jeiExtraAreas(AbstractContainerScreen<?> screen) {
        if (!serverSupportsActions()) {
            return List.of();
        }
        SlotClassification classification = SlotClassifier.classify(screen.getMenu(), null);
        if (classification.actions().isEmpty()) {
            return List.of();
        }
        return buttonBounds(screen, classification).stream()
                .map(bounds -> new Rect2i(bounds.x() - GAP, bounds.y() - GAP,
                        BUTTON_SIZE + GAP * 2, BUTTON_SIZE + GAP * 2))
                .toList();
    }

    private static List<ButtonBounds> buttonBounds(AbstractContainerScreen<?> screen, SlotClassification classification) {
        List<InventoryAction> actions = ORDER.stream()
                .filter(classification.actions()::contains)
                .toList();
        int totalWidth = actions.size() * BUTTON_SIZE + Math.max(0, actions.size() - 1) * GAP;
        int centeredX = contentCenterX(screen, classification, totalWidth);
        int xCursor = Math.max(GAP, Math.min(centeredX, screen.width - totalWidth - GAP));
        int y = Math.min(screen.height - BUTTON_SIZE - GAP, screen.getGuiTop() + screen.getYSize() + GAP);
        List<ButtonBounds> bounds = new ArrayList<>();
        for (InventoryAction action : actions) {
            bounds.add(new ButtonBounds(action, xCursor, y));
            xCursor += BUTTON_SIZE + GAP;
        }
        return bounds;
    }

    private static int contentCenterX(AbstractContainerScreen<?> screen, SlotClassification classification, int totalWidth) {
        IntSummaryStatistics slotXs = classification.roles().stream()
                .filter(role -> role.group() == SlotGroup.CONTAINER || role.group() == SlotGroup.PLAYER_MAIN
                        || role.group() == SlotGroup.HOTBAR)
                .mapToInt(role -> role.slot().x)
                .summaryStatistics();
        if (slotXs.getCount() == 0) {
            return screen.getGuiLeft() + (screen.getXSize() - totalWidth) / 2;
        }
        return screen.getGuiLeft() + (slotXs.getMin() + slotXs.getMax() + 16 - totalWidth) / 2;
    }

    private static Component icon(InventoryAction action) {
        return Component.translatable("button.newhaven_inventory.icon." + key(action));
    }

    private static Component tooltip(InventoryAction action) {
        return Component.translatable("tooltip.newhaven_inventory." + key(action));
    }

    private static String key(InventoryAction action) {
        return switch (action) {
            case SORT_CONTAINER -> "sort_box";
            case SORT_PLAYER -> "sort_bag";
            case PUT_AWAY -> "put_away";
            case MATCH_IN -> "match_in";
            case TAKE_OUT -> "take_out";
        };
    }

    private static boolean serverSupportsActions() {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(InventoryActionPayload.TYPE);
    }

    private record ButtonBounds(InventoryAction action, int x, int y) {}
}
