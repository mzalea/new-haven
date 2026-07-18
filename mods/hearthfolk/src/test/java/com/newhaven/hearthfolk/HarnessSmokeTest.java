package com.newhaven.hearthfolk;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Proves the JUnit layer runs. Real pure-logic tests (ledger conservation,
 * capacity curves, DayClock — spec §9.1) live alongside their classes; this one
 * just guards that `./gradlew test` is wired and green.
 */
class HarnessSmokeTest {

    @Test
    void junitLayerRuns() {
        assertEquals(2, 1 + 1);
    }
}
