package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Which shipped resource packs an existing profile turns on, once. */
class ClientPackDefaultsTest {

    private static final List<String> MINE = List.of("vanilla", "file/newhaven-client-fixes", "mod_resources", "file/my-own.zip");
    private static final Set<String> AVAILABLE = Set.of("vanilla", "file/newhaven-client-fixes", "mod_resources", "file/my-own.zip", "file/Better-Leaves-9.6.zip");

    @Test
    void existingProfile_getsBetterLeavesUnderTheMods() {
        ClientPackDefaults.Change c = ClientPackDefaults.next(MINE, AVAILABLE, Set.of()).orElseThrow();
        assertEquals(List.of("vanilla", "file/newhaven-client-fixes", "file/Better-Leaves-9.6.zip", "mod_resources", "file/my-own.zip"), c.selected());
        assertEquals("better-leaves", c.key());
    }

    @Test
    void withoutAModResourcesEntry_itGoesAfterVanillaAndTheFixes() {
        List<String> plain = List.of("vanilla", "file/newhaven-client-fixes", "file/my-own.zip");
        assertEquals(List.of("vanilla", "file/newhaven-client-fixes", "file/Better-Leaves-9.6.zip", "file/my-own.zip"),
                ClientPackDefaults.next(plain, AVAILABLE, Set.of()).orElseThrow().selected());
    }

    @Test
    void onceApplied_aPlayerWhoTurnedItOff_keepsItOff() {
        assertEquals(Optional.empty(), ClientPackDefaults.next(MINE, AVAILABLE, Set.of("better-leaves")));
    }

    @Test
    void alreadyOn_isOnlyRemembered() {
        List<String> on = List.of("vanilla", "file/Better-Leaves-9.6.zip");
        ClientPackDefaults.Change c = ClientPackDefaults.next(on, AVAILABLE, Set.of()).orElseThrow();
        assertEquals(on, c.selected());
    }

    @Test
    void notDownloadedYet_waitsForANextStart() {
        assertTrue(ClientPackDefaults.next(MINE, Set.of("vanilla", "file/newhaven-client-fixes"), Set.of()).isEmpty());
    }

    @Test
    void aNewerVersionOfThePack_isTheOneTurnedOn() {
        Set<String> two = Set.of("vanilla", "file/Better-Leaves-9.6.zip", "file/Better-Leaves-9.7.zip");
        assertTrue(ClientPackDefaults.next(List.of("vanilla"), two, Set.of()).orElseThrow().selected().contains("file/Better-Leaves-9.7.zip"));
    }
}
