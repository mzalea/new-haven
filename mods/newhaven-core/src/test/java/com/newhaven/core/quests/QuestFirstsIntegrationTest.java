package com.newhaven.core.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Behavior tests for the onboarding-chapter exclusion that prevents Getting Settled and Field Guide
 * quests from producing server-first ledger entries or appearing in the first-completion UI.
 *
 * <p>These tests are FTB-free: {@link QuestFirstsPolicy} has no Minecraft or FTB dependencies, and
 * {@link QuestFirstsLedger} is also dependency-free so the full claim/skip behavior is unit-testable.
 */
class QuestFirstsIntegrationTest {

    // --- exclusion gate ---

    @Test
    void onboardingChaptersAreExcluded() {
        assertTrue(QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains("getting_settled"),
                "Getting Settled is an orientation chapter — must never produce server-first records");
        assertTrue(QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains("field_guide"),
                "Field Guide is an orientation chapter — must never produce server-first records");
    }

    @Test
    void gameplayChaptersAreNotExcluded() {
        assertFalse(QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains("engineering"),
                "gameplay chapters must still be tracked as server firsts");
    }

    // --- live record path: excluded chapter → no ledger entry ---

    @Test
    void excludedChapterQuestProducesNoLedgerEntry() {
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        String questId = "20000101"; // Getting Settled quest

        // Simulate the guard in onQuestCompleted: skip claim() when chapter is excluded.
        if (!QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains("getting_settled")) {
            ledger.claim(QuestFirst.preRecords(questId));
        }

        assertFalse(ledger.contains(questId),
                "a quest in an excluded chapter must produce no ledger entry");
    }

    // --- migration path: excluded chapter → no pre-records entry ---

    @Test
    void migrationSkipsExcludedChapters() {
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        String questId = "20000103"; // Getting Settled rest quest

        // Simulate the guard in ensureMigrated: skip markPreRecords() when chapter is excluded.
        if (!QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains("getting_settled")) {
            ledger.markPreRecords(questId);
        }

        assertFalse(ledger.contains(questId),
                "migration must not add pre-records entries for excluded onboarding chapters");
    }

    // --- historical record preservation ---

    @Test
    void existingLedgerEntriesArePreservedWhenOtherQuestsComplete() {
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        ledger.claim(QuestFirst.preRecords("abc001"));

        // A new gameplay-chapter first arrives; must not disturb existing records.
        ledger.claim(QuestFirst.preRecords("def002"));

        assertTrue(ledger.contains("abc001"), "historical ledger entry must survive new completions");
        assertTrue(ledger.contains("def002"), "new entry must be recorded");
        assertEquals(2, ledger.size(), "ledger must hold both entries");
    }

    @Test
    void firstWriterWinsPreservesOriginalRecord() {
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        String questId = "abc001";
        ledger.claim(QuestFirst.preRecords(questId));

        boolean changed = ledger.claim(QuestFirst.preRecords(questId));

        assertFalse(changed, "second claim on an already-recorded quest must be a no-op");
        assertEquals(1, ledger.size(), "ledger must still hold exactly one entry");
    }

    // --- policy immutability ---

    @Test
    void exclusionSetIsImmutable() {
        assertThrows(UnsupportedOperationException.class,
                () -> QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.add("any"),
                "EXCLUDED_CHAPTER_FILENAMES must be immutable (Set.of)");
    }
}
