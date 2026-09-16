package com.newhaven.core;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;

/**
 * Recolors a display-name component to a New Haven {@link NameColor} without mutating the original.
 * Public chat is composed directly in {@link Msg}; this helper is used on the private-message path,
 * where the vanilla name component (with its team/hover/click styling) must keep every action while
 * only its color changes.
 */
public final class ChatPresentation {
    private ChatPresentation() {}

    /** Apply a truecolor to a display name and all of its (possibly team-styled) siblings. */
    public static MutableComponent recolor(Component original, int rgb) {
        // NeoForge wraps the team-formatted name in a sibling component. Copy each sibling so its
        // explicit team color cannot hide the preference; never mutate the cached display name.
        MutableComponent copy = original.plainCopy()
                .setStyle(original.getStyle().withColor(TextColor.fromRgb(rgb)));
        original.getSiblings().forEach(sibling -> copy.append(recolor(sibling, rgb)));
        return copy;
    }
}
