package com.newhaven.core.quests;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Guards the onboarding exclusion list that blocks firsts recording for guide chapters. */
class QuestFirstsIntegrationTest {

    @Test
    void gettingSettledIsExcludedFromServerFirsts() {
        assertTrue(QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains("getting_settled"),
                "Getting Settled chapter must never produce server-first records or announcements");
    }

    @Test
    void regularQuestChaptersAreNotExcluded() {
        assertFalse(QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains("engineering"),
                "gameplay chapters must still be tracked as server firsts");
    }

    @Test
    void exclusionSetIsImmutable() {
        assertThrows(UnsupportedOperationException.class,
                () -> QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.add("any"),
                "EXCLUDED_CHAPTER_FILENAMES must be immutable (Set.of)");
    }
}
