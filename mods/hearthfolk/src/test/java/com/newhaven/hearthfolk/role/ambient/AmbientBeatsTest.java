package com.newhaven.hearthfolk.role.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.newhaven.hearthfolk.role.ambient.AmbientBeats.Kind;
import org.junit.jupiter.api.Test;

/** The installer wiring: which villager runs which ambient behavior (spec §5.7). */
class AmbientBeatsTest {

    @Test
    void unemployedIsUntouched() {
        // NONE: vanilla job-hunting IS the behavior — never overridden.
        assertEquals(Kind.UNTOUCHED, AmbientBeats.classify(true, false, false));
        // NONE always wins, even if some other flag is set.
        assertEquals(Kind.UNTOUCHED, AmbientBeats.classify(true, true, true));
    }

    @Test
    void workingRoleIsLeftToTheEconomy() {
        assertEquals(Kind.WORKING_ROLE, AmbientBeats.classify(false, false, true));
    }

    @Test
    void nitwitRunsLeisure() {
        assertEquals(Kind.NITWIT_LEISURE, AmbientBeats.classify(false, true, false));
    }

    @Test
    void everyOtherProfessionRunsTheJobSiteBeat() {
        assertEquals(Kind.JOB_SITE_BEAT, AmbientBeats.classify(false, false, false));
    }
}
