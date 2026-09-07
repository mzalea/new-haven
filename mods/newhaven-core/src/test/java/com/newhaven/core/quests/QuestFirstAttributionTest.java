package com.newhaven.core.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.core.quests.QuestFirstAttribution.Candidate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Honest attribution: name the sole candidate, never invent a winner among teammates. */
class QuestFirstAttributionTest {

    private static final UUID LOW = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID HIGH = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");

    @Test
    void soloTeam_choosesTheOnlyPlayer() {
        var chosen = QuestFirstAttribution.choose(List.of(new Candidate(MID, "Mid")));
        assertEquals(MID, chosen.orElseThrow().id());
    }

    @Test
    void multipleCandidates_areAmbiguous() {
        var chosen = QuestFirstAttribution.choose(List.of(
                new Candidate(HIGH, "High"), new Candidate(LOW, "Low"), new Candidate(MID, "Mid")));
        assertTrue(chosen.isEmpty(), "FTB does not identify which teammate triggered completion");
    }

    @Test
    void duplicateEntriesForOnePlayer_stillAttributeThatPlayer() {
        var chosen = QuestFirstAttribution.choose(List.of(
                new Candidate(LOW, "Low"), new Candidate(LOW, "Low")));
        assertEquals(LOW, chosen.orElseThrow().id());
    }

    @Test
    void empty_yieldsNoCandidate() {
        assertTrue(QuestFirstAttribution.choose(List.of()).isEmpty(),
                "no candidates -> caller records an honest UNKNOWN, not a fabricated player");
    }
}
