package com.newhaven.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Command-facing palette for the {@code /color} name color. Backed by {@link NameColor} (twelve
 * earthy truecolors); {@code "default"} is the reset selector, not a color. The default for an
 * unmigrated player is stable per UUID and never randomized. Dark colors and formatting codes are
 * excluded by construction — the palette is exactly the {@link NameColor} entries plus "default".
 */
public final class ChatColors {
    public static final String DEFAULT = "default";

    /** "default" followed by the twelve name-color keys — the suggestion + validation list. */
    public static final List<String> CHOICES = choices();

    private ChatColors() {}

    private static List<String> choices() {
        List<String> choices = new ArrayList<>();
        choices.add(DEFAULT);
        choices.addAll(NameColor.KEYS);
        return List.copyOf(choices);
    }

    /** The stable UUID-derived color key a player wears until they choose otherwise. */
    public static String defaultColor(UUID player) {
        return NameColor.defaultFor(player).key();
    }

    /** Case-insensitive parse against the palette (including "default"); empty if not a choice. */
    public static Optional<String> parse(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String name = input.toLowerCase(Locale.ROOT);
        return CHOICES.contains(name) ? Optional.of(name) : Optional.empty();
    }

    /** Truecolor RGB for a concrete color key. "default"/unknown is a programming error here. */
    public static int rgb(String key) {
        return NameColor.of(key)
                .orElseThrow(() -> new IllegalArgumentException("Not a chat color: " + key))
                .rgb;
    }
}
