package com.newhaven.core;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;

/** Deliberately excludes dark colors and formatting codes. Default restores the existing name style. */
public final class ChatColors {
    public static final List<String> CHOICES = List.of(
            "default", "white", "gray", "aqua", "green", "yellow", "gold", "light_purple");

    private ChatColors() {}

    public static Optional<String> parse(String input) {
        String name = input.toLowerCase(Locale.ROOT);
        return CHOICES.contains(name) ? Optional.of(name) : Optional.empty();
    }

    public static ChatFormatting formatting(String name) {
        if (!CHOICES.contains(name) || name.equals("default")) {
            throw new IllegalArgumentException("Not a chat color: " + name);
        }
        return ChatFormatting.getByName(name);
    }
}
