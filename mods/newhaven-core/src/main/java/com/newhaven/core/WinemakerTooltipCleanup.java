package com.newhaven.core;

import java.util.Set;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Strips Vinery's Winemaker-armour "full set bonus" tooltip. The set's bonemeal refund is removed
 * server-side (the vendored patched Vinery jar — see mods-vendored/PATCHES.md), but the stock client
 * jar still advertises "Bone Meal won't get consumed anymore" — a buff that no longer works. This
 * removes those lines by their translation keys ({@code tooltip.vinery.armor.winemaker_armor0..2},
 * which only the Winemaker armour uses, so the match is precise) — no resource pack or client jar
 * change needed.
 *
 * <p>{@link ItemTooltipEvent} is only ever fired while building a tooltip for display, which is
 * client-side; on a dedicated server it never fires, so registering this handler there is a harmless
 * no-op (the event class itself is common, so no client-only class is loaded).
 */
public final class WinemakerTooltipCleanup {

    private static final Set<String> STRIP = Set.of(
            "tooltip.vinery.armor.winemaker_armor0",
            "tooltip.vinery.armor.winemaker_armor1",
            "tooltip.vinery.armor.winemaker_armor2");

    private WinemakerTooltipCleanup() {}

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        event.getToolTip().removeIf(line ->
                line.getContents() instanceof TranslatableContents tc && STRIP.contains(tc.getKey()));
    }
}
