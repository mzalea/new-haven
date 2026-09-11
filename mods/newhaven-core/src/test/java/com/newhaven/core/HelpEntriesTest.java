package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class HelpEntriesTest {

    private static final int OWNER_PERMISSION_LEVEL = 4;

    @Test
    void playersSeeOnlyPermissionZeroCommands() {
        List<HelpEntries.Entry> visible = HelpEntries.visibleTo(0);
        assertTrue(visible.stream().allMatch(entry -> entry.requiredPermissionLevel() == 0),
                "a level-0 source must not see operator commands");
        assertTrue(visible.stream().anyMatch(entry -> entry.usage().equals("/help")));
        assertTrue(visible.stream().anyMatch(entry -> entry.usage().equals("/color [name|default]")));
        assertTrue(visible.stream().anyMatch(entry -> entry.usage().equals("/feedback <message>")));
        // Everyday pet controls use items rather than entries in the root help list.
        assertTrue(visible.stream().noneMatch(entry -> entry.usage().startsWith("/scout")));
        assertTrue(visible.stream().noneMatch(entry -> entry.usage().startsWith("/gooddog")));
    }

    @Test
    void operatorsAndOwnersSeeTheSameFourEverydayEntriesAsPlayers() {
        List<String> expected = List.of("/help", "/help <command>",
                "/color [name|default]", "/feedback <message>");
        for (int level = 0; level <= OWNER_PERMISSION_LEVEL; level++) {
            assertEquals(expected, HelpEntries.visibleTo(level).stream()
                    .map(HelpEntries.Entry::usage).toList(),
                    "root help must stay compact at permission level " + level);
        }
    }

    @Test
    void everydayPlayerCommandsLeadTheList() {
        List<HelpEntries.Entry> visible = HelpEntries.visibleTo(0);
        assertEquals("/help", visible.get(0).usage());
        assertTrue(visible.stream().takeWhile(entry -> entry.requiredPermissionLevel() == 0)
                .anyMatch(entry -> entry.usage().equals("/feedback <message>")));
    }

    @Test
    void everyRowHasUsageAndSummary() {
        for (HelpEntries.Entry entry : HelpEntries.visibleTo(OWNER_PERMISSION_LEVEL)) {
            assertTrue(!entry.usage().isBlank(), "usage must be present");
            assertTrue(!entry.summary().isBlank(), "summary must be present for " + entry.usage());
        }
    }
}
