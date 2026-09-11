package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** In-memory deploy registry: window semantics, self-pruning, owner-only deploy, and logout reset. */
class BirdScoutRegistryTest {

    private final UUID bird = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();

    @BeforeEach
    @AfterEach
    void reset() {
        BirdScoutRegistry.clearAll();
    }

    @Test
    void activeOwner_isTheOwnerInsideTheWindowThenNull() {
        BirdScoutRegistry.deploy(bird, owner, 100L);
        assertEquals(owner, BirdScoutRegistry.activeOwner(bird, 50L), "owner while deployed");
        assertNull(BirdScoutRegistry.activeOwner(bird, 100L), "null once the window lapses");
    }

    @Test
    void activeOwner_selfPrunesALapsedEntry() {
        BirdScoutRegistry.deploy(bird, owner, 100L);
        BirdScoutRegistry.activeOwner(bird, 100L); // read past the window drops it
        assertEquals(0, BirdScoutRegistry.size(), "a lapsed deployment is removed as it is read");
    }

    @Test
    void unknownBird_hasNoOwner() {
        assertNull(BirdScoutRegistry.activeOwner(bird, 0L));
    }

    @Test
    void clear_forgetsAGenuinelyRemovedBird() {
        // Called only on a destructive removal (death/discard) — NOT on chunk unload or dimension change,
        // which keep the deployment valid (see BirdScoutEvents.onEntityLeave).
        UUID other = UUID.randomUUID();
        BirdScoutRegistry.deploy(bird, owner, 1000L);
        BirdScoutRegistry.deploy(other, owner, 1000L);

        BirdScoutRegistry.clear(bird); // bird was killed / discarded

        assertNull(BirdScoutRegistry.activeOwner(bird, 0L), "the removed bird's entry is gone");
        assertEquals(owner, BirdScoutRegistry.activeOwner(other, 0L), "other birds are untouched");
        assertEquals(1, BirdScoutRegistry.size(), "no stale entry left behind");
    }

    @Test
    void clearOwner_dropsOnlyThatPlayersBirds() {
        UUID otherBird = UUID.randomUUID();
        UUID otherOwner = UUID.randomUUID();
        BirdScoutRegistry.deploy(bird, owner, 1000L);
        BirdScoutRegistry.deploy(otherBird, otherOwner, 1000L);

        BirdScoutRegistry.clearOwner(owner); // logout of 'owner'

        assertNull(BirdScoutRegistry.activeOwner(bird, 0L), "owner's deployment reset on logout");
        assertEquals(otherOwner, BirdScoutRegistry.activeOwner(otherBird, 0L),
                "another player's deployment is untouched");
    }
}
