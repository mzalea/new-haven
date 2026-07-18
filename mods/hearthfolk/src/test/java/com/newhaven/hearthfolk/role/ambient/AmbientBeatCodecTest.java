package com.newhaven.hearthfolk.role.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Row parsing: a valid row round-trips; every malformed row is skipped, never thrown. */
class AmbientBeatCodecTest {

    private static Optional<AmbientBeatRow> parse(String json) {
        return AmbientBeatCodec.parse(JsonParser.parseString(json), "test");
    }

    @Test
    void parsesAFullValidRow() {
        AmbientBeatRow row = parse("""
                {
                  "profession": "minecraft:librarian",
                  "particle": "minecraft:enchant",
                  "sound": "minecraft:item.book.page_turn",
                  "sound_interval_ticks": 160,
                  "held_item": "minecraft:book",
                  "extra": null
                }
                """).orElseThrow();
        assertEquals("minecraft:librarian", row.profession());
        assertEquals("minecraft:enchant", row.particle());
        assertEquals("minecraft:item.book.page_turn", row.sound());
        assertEquals(160, row.soundIntervalTicks());
        assertEquals(Optional.of("minecraft:book"), row.heldItem());
        assertTrue(row.extra().isEmpty());
    }

    @Test
    void heldItemIsOptional() {
        AmbientBeatRow row = parse("""
                {
                  "profession": "minecraft:mason",
                  "particle": "minecraft:crit",
                  "sound": "minecraft:block.grindstone.use",
                  "sound_interval_ticks": 150
                }
                """).orElseThrow();
        assertTrue(row.heldItem().isEmpty());
    }

    @Test
    void blankHeldItemCollapsesToEmpty() {
        AmbientBeatRow row = parse("""
                {"profession":"a:b","particle":"a:b","sound":"a:b","sound_interval_ticks":100,"held_item":"   "}
                """).orElseThrow();
        assertTrue(row.heldItem().isEmpty());
    }

    @Test
    void missingRequiredFieldIsSkippedNotThrown() {
        assertTrue(parse("""
                {"profession":"a:b","particle":"a:b","sound_interval_ticks":100}
                """).isEmpty());
    }

    @Test
    void nonPositiveIntervalIsSkipped() {
        assertTrue(parse("""
                {"profession":"a:b","particle":"a:b","sound":"a:b","sound_interval_ticks":0}
                """).isEmpty());
    }

    @Test
    void badResourceIdIsSkipped() {
        assertTrue(parse("""
                {"profession":"Not An Id","particle":"a:b","sound":"a:b","sound_interval_ticks":100}
                """).isEmpty());
    }

    @Test
    void nonObjectJsonIsSkipped() {
        assertTrue(parse("[]").isEmpty());
        assertFalse(parse("42").isPresent());
    }

    @Test
    void fallbackRowIsValid() {
        // The code-guaranteed floor must satisfy the same invariants as a datapack row.
        assertEquals("hearthfolk:fallback", AmbientBeatRow.FALLBACK.profession());
        assertTrue(AmbientBeatRow.FALLBACK.heldItem().isEmpty());
        assertTrue(AmbientBeatRow.FALLBACK.soundIntervalTicks() > 0);
    }
}
