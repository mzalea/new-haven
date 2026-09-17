package com.newhaven.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The twelve name colors a player can wear in chat — a fixed, ordered, earthy palette (truecolor
 * RGB). Deliberately excludes pure black/white and any formatting codes so every choice reads
 * cleanly against the chat backdrop and stays distinct from the structure/event accents in
 * {@link Palette}.
 *
 * <p>The order is load-bearing: {@link #defaultFor(UUID)} maps a player's UUID onto this list, so
 * reordering or removing entries would silently reshuffle every un-migrated player's default color.
 * Append new colors at the end.
 */
public enum NameColor {
    ASH(0xACA18F),      WHEAT(0xE0C890),
    HONEY(0xF4B35A),    EMBER(0xEB9956),
    BRICK(0xB84D38),    ROSEHIP(0xD07772),
    PLUM(0xAC779C),     DUSK(0x968DBE),
    HARBOR(0x749CBF),   SEAGLASS(0x74B0A5),
    SAGE(0xADBC94),     MOSS(0x80AB60);

    public final int rgb;

    NameColor(int rgb) {
        this.rgb = rgb;
    }

    /** Lower-case selector used by the {@code /color} command and persistence (e.g. "seaglass"). */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Ordered, lower-case keys — the command palette and suggestion list. */
    public static final List<String> KEYS = Arrays.stream(values())
            .map(NameColor::key)
            .collect(Collectors.toUnmodifiableList());

    /** Parse a case-insensitive key; empty for anything not in the palette. */
    public static Optional<NameColor> of(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String key = input.toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(c -> c.key().equals(key)).findFirst();
    }

    /**
     * The stable color a player wears until they choose otherwise. Derived from the UUID so it is
     * deterministic across sessions and servers, spread across the palette, never randomized.
     * {@code floorMod} keeps negative hashes in range.
     */
    public static NameColor defaultFor(UUID player) {
        return values()[Math.floorMod(player.hashCode(), values().length)];
    }
}
