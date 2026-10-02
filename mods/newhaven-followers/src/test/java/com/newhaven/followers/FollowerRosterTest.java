package com.newhaven.followers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FollowerRosterTest {

    private static FollowerSlot slot(FollowerMode mode, FollowerStatus status) {
        return new FollowerSlot(UUID.randomUUID(), "minecraft:wolf", "", mode, Optional.empty(),
                status, Optional.empty(), -1L, Optional.empty());
    }

    @Test
    void partyCount_countsOnlyHomePartyMembers() {
        FollowerRoster roster = FollowerRoster.EMPTY
                .withSlot(slot(FollowerMode.PARTY, FollowerStatus.HOME))
                .withSlot(slot(FollowerMode.PARTY, FollowerStatus.AWAY))   // ran off: not walking with you
                .withSlot(slot(FollowerMode.STAY, FollowerStatus.HOME));   // staying: not in the party
        assertEquals(3, roster.count());
        assertEquals(1, roster.partyCount());
        assertEquals(1L, roster.awayCount());
    }

    @Test
    void withSlot_upsertsById() {
        FollowerSlot first = slot(FollowerMode.PARTY, FollowerStatus.HOME);
        FollowerRoster roster = FollowerRoster.EMPTY.withSlot(first);
        roster = roster.withSlot(first.withMode(FollowerMode.STAY, Optional.empty()));
        assertEquals(1, roster.count());
        assertEquals(FollowerMode.STAY, roster.byId(first.id()).orElseThrow().mode());
        assertTrue(roster.without(first.id()).slots().isEmpty());
    }
}
