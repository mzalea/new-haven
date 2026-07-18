package com.newhaven.tempo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The config-override parser and resolver: pure, so the whole config surface unit-tests. */
class TempoOverridesTest {

    @Test
    void emptyOverridesResolveToDefault() {
        TempoOverrides o = TempoOverrides.parse(0.5, List.of());
        assertEquals(0.5, o.resolve("minecraft:wheat", tag -> false));
    }

    @Test
    void concreteIdOverrideWins() {
        TempoOverrides o = TempoOverrides.parse(1.0, List.of("minecraft:wheat=0.25"));
        assertEquals(0.25, o.resolve("minecraft:wheat", tag -> false));
        assertEquals(1.0, o.resolve("minecraft:carrots", tag -> false));
    }

    @Test
    void tagOverrideAppliesWhenMemberAndIdBeatsTag() {
        TempoOverrides o = TempoOverrides.parse(1.0, List.of("#minecraft:crops=0.5", "minecraft:wheat=0.1"));
        // Each block answers which tags *it* belongs to.
        Set<String> inCrops = Set.of("minecraft:crops");
        Set<String> inNothing = Set.of();
        // wheat is in the crops tag AND has a concrete override; concrete id wins.
        assertEquals(0.1, o.resolve("minecraft:wheat", inCrops::contains));
        // carrots only matches the tag.
        assertEquals(0.5, o.resolve("minecraft:carrots", inCrops::contains));
        // beetroot in no tag → default.
        assertEquals(1.0, o.resolve("minecraft:beetroot", inNothing::contains));
    }

    @Test
    void malformedEntriesAreSkippedNotFatal() {
        TempoOverrides o = TempoOverrides.parse(1.0, List.of(
                "",
                "   ",
                "// a comment",
                "no_equals_sign",
                "minecraft:wheat=notanumber",
                "minecraft:cow=-2",          // negative rejected
                "minecraft:pig=",            // empty value
                "=0.5",                       // empty key
                "minecraft:beetroot=0.75"    // the one good entry
        ));
        assertTrue(o.byId().containsKey("minecraft:beetroot"));
        assertEquals(0.75, o.byId().get("minecraft:beetroot"));
        assertFalse(o.byId().containsKey("minecraft:cow"));
        assertFalse(o.byId().containsKey("minecraft:pig"));
        assertEquals(1, o.byId().size());
    }

    @Test
    void gestationTicksParseAsWholeNumbers() {
        TempoOverrides o = TempoOverrides.parse(0.0, List.of("minecraft:cow=1200"));
        assertEquals(1200.0, o.resolve("minecraft:cow", tag -> false));
        assertEquals(0.0, o.resolve("minecraft:sheep", tag -> false));
    }

    @Test
    void lastDuplicateWins() {
        TempoOverrides o = TempoOverrides.parse(1.0, List.of("minecraft:wheat=0.5", "minecraft:wheat=0.2"));
        assertEquals(0.2, o.resolve("minecraft:wheat", tag -> false));
    }
}
