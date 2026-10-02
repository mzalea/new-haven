package com.newhaven.followers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FollowerModeTest {

    @Test
    void ids_roundTrip() {
        for (FollowerMode mode : FollowerMode.values()) {
            assertEquals(mode, FollowerMode.byIdOrStay(mode.getSerializedName()));
        }
    }

    @Test
    void unknownId_decodesAsStay() {
        // A roster written by a newer build with a mode this one lacks must still load.
        assertEquals(FollowerMode.STAY, FollowerMode.byIdOrStay("roam"));
        assertEquals(FollowerMode.STAY, FollowerMode.byIdOrStay(""));
    }
}
