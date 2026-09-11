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
        assertTrue(visible.stream().anyMatch(entry -> entry.usage().equals("/newhaven")));
        assertTrue(visible.stream().anyMatch(entry -> entry.usage().equals("/feedback <message>")));
        assertTrue(visible.stream().anyMatch(entry -> entry.usage().equals("/scout")));
        assertTrue(visible.stream().anyMatch(entry -> entry.usage().equals("/scout recall")));
    }

    @Test
    void operatorsSeeEveryCommand() {
        List<HelpEntries.Entry> forOp = HelpEntries.visibleTo(2);
        List<HelpEntries.Entry> forPlayer = HelpEntries.visibleTo(0);
        assertTrue(forOp.size() > forPlayer.size(), "operators must see more than plain players");
        assertTrue(forOp.stream().anyMatch(entry -> entry.usage().equals("/repopcal ...")));
        assertTrue(forOp.stream().noneMatch(entry -> entry.usage().startsWith("/hearthfolk")));
    }

    @Test
    void everydayPlayerCommandsLeadTheList() {
        List<HelpEntries.Entry> visible = HelpEntries.visibleTo(0);
        assertEquals("/newhaven", visible.get(0).usage());
        assertEquals("/feedback <message>", visible.get(1).usage());
    }

    @Test
    void everyRowHasUsageAndSummary() {
        for (HelpEntries.Entry entry : HelpEntries.visibleTo(OWNER_PERMISSION_LEVEL)) {
            assertTrue(!entry.usage().isBlank(), "usage must be present");
            assertTrue(!entry.summary().isBlank(), "summary must be present for " + entry.usage());
        }
    }
}
