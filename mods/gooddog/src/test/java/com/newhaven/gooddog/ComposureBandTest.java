package com.newhaven.gooddog;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.newhaven.gooddog.skills.ComposureBand;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Pure level→band mapping for the Composure ladder (DOG_MOD_SPEC §4). The bands
 * are cumulative and gated on the level boundaries 1/4/7/10/13.
 */
class ComposureBandTest {

    @Test
    void levelZeroDogHasNoComposure() {
        assertEquals(ComposureBand.NONE, ComposureBand.forLevel(0));
        assertEquals(List.of(), ComposureBand.bandsFor(0));
    }

    @Test
    void bandBoundariesMatchSpec() {
        assertEquals(ComposureBand.MANNERS, ComposureBand.forLevel(1));
        assertEquals(ComposureBand.MANNERS, ComposureBand.forLevel(3));
        assertEquals(ComposureBand.HEEL, ComposureBand.forLevel(4));
        assertEquals(ComposureBand.HEEL, ComposureBand.forLevel(6));
        assertEquals(ComposureBand.SENSE, ComposureBand.forLevel(7));
        assertEquals(ComposureBand.POISE, ComposureBand.forLevel(10));
        assertEquals(ComposureBand.BONDED, ComposureBand.forLevel(13));
        assertEquals(ComposureBand.BONDED, ComposureBand.forLevel(15));
    }

    @Test
    void bandsAreCumulative() {
        assertEquals(List.of(ComposureBand.MANNERS), ComposureBand.bandsFor(3));
        assertEquals(List.of(ComposureBand.MANNERS, ComposureBand.HEEL),
                ComposureBand.bandsFor(4));
        assertEquals(
                List.of(ComposureBand.MANNERS, ComposureBand.HEEL, ComposureBand.SENSE),
                ComposureBand.bandsFor(9));
        assertEquals(
                List.of(ComposureBand.MANNERS, ComposureBand.HEEL, ComposureBand.SENSE,
                        ComposureBand.POISE, ComposureBand.BONDED),
                ComposureBand.bandsFor(15));
    }
}
