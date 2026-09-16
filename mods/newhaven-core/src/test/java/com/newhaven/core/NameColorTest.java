package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Minecraft-free coverage for the name-color palette and the {@code /color} selector logic. */
class NameColorTest {

    @Test
    void paletteKeysAreLowercaseDistinctAndComplete() {
        assertEquals(12, NameColor.values().length, "palette is the twelve documented colors");
        Set<String> keys = new HashSet<>(NameColor.KEYS);
        assertEquals(NameColor.values().length, keys.size(), "keys must be distinct");
        for (NameColor color : NameColor.values()) {
            assertEquals(color.key(), color.key().toLowerCase(Locale.ROOT), "keys must be lowercase");
            assertEquals(color, NameColor.of(color.key()).orElseThrow(), "of() must round-trip every key");
            // truecolor, never pure black or white (kept readable and distinct from structure tones)
            assertTrue(color.rgb > 0x000000 && color.rgb < 0xFFFFFF, "color must be a non-extreme truecolor");
        }
    }

    @Test
    void defaultsAreDeterministicInRangeAndDistributed() {
        Set<String> seen = new HashSet<>();
        // A well-distributed population of UUIDs must all land in-palette, stably, and cover it.
        for (int i = 0; i < 400; i++) {
            UUID uuid = UUID.nameUUIDFromBytes(("player-" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            NameColor def = NameColor.defaultFor(uuid);
            assertTrue(NameColor.KEYS.contains(def.key()), "default must be a palette color");
            assertEquals(def, NameColor.defaultFor(UUID.fromString(uuid.toString())),
                    "default must be stable for a given UUID");
            seen.add(def.key());
        }
        assertEquals(NameColor.values().length, seen.size(),
                "defaults must reach every palette entry, not collapse to a few");
    }

    @Test
    void chatColorsChoicesParseAndRgb() {
        assertEquals(NameColor.values().length + 1, ChatColors.CHOICES.size(), "choices = default + palette");
        assertEquals(ChatColors.DEFAULT, ChatColors.CHOICES.get(0), "default is the first selector");

        assertEquals("seaglass", ChatColors.parse("SeAgLaSs").orElseThrow(), "parse is case-insensitive");
        assertEquals(ChatColors.DEFAULT, ChatColors.parse("default").orElseThrow(), "default is a valid selector");
        for (String off : new String[] {"white", "gray", "aqua", "gold", "black", "#ffffff", "§k", "", null}) {
            assertTrue(ChatColors.parse(off).isEmpty(), "off-palette/unsafe input must not parse: " + off);
        }

        assertEquals(NameColor.MOSS.rgb, ChatColors.rgb("moss"), "rgb resolves a concrete color");
        assertThrows(IllegalArgumentException.class, () -> ChatColors.rgb(ChatColors.DEFAULT),
                "'default' has no concrete rgb");
        assertThrows(IllegalArgumentException.class, () -> ChatColors.rgb("white"), "unknown key has no rgb");
    }

    @Test
    void defaultColorKeyMatchesDefaultForEnum() {
        UUID uuid = UUID.fromString("00000000-0000-0000-0000-000000000005");
        assertEquals(NameColor.defaultFor(uuid).key(), ChatColors.defaultColor(uuid),
                "the command's default-color key must match the enum default");
        assertFalse(ChatColors.defaultColor(uuid).equals(ChatColors.DEFAULT),
                "a UUID default resolves to a concrete color, never the reset selector");
    }
}
