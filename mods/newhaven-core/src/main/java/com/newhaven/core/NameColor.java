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
    ASH(0xA8A093),      WHEAT(0xD6C49A),
    HONEY(0xD9A45B),    EMBER(0xCF8B53),
    BRICK(0xB5695A),    ROSEHIP(0xC4827E),
    PLUM(0xA57E99),     DUSK(0x9A93B8),
    HARBOR(0x7E9BB5),   SEAGLASS(0x7CA8A0),
    SAGE(0xA3B18A),     MOSS(0x8FA97C);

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
