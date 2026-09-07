package com.newhaven.core.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The three UI states plus honest handling of an unknown actor and a witnessed first's calendar text. */
class QuestFirstTextTest {

    private static final UUID ADA = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final QuestFirst.Stamp STAMP = new QuestFirst.Stamp("LATE_SPRING", 1, 36);

    @Test
    void noRecord_readsNotClaimed() {
        assertEquals("Server first not yet claimed", QuestFirstText.line(Optional.empty()));
    }

    @Test
    void playerFirst_namesPlayerAndConvertsCalendar() {
        QuestFirst first = QuestFirst.player("q1", ADA, "Ada", Optional.empty(), Optional.empty(), STAMP);
        assertEquals("First completed by Ada - Late Spring, Year 1, Day 36",
                QuestFirstText.line(Optional.of(first)));
    }

    @Test
    void preRecords_readsBeforeRecordsBegan() {
        assertEquals("Completed before records began",
                QuestFirstText.line(Optional.of(QuestFirst.preRecords("q1"))));
    }

    @Test
    void unknownActor_keptDatedButNamesNoPlayer() {
        QuestFirst first = QuestFirst.unknown("q1", Optional.empty(), Optional.empty(), STAMP);
        assertEquals("First completed by an unknown hand - Late Spring, Year 1, Day 36",
                QuestFirstText.line(Optional.of(first)));
    }

    @Test
    void datelessPlayerFirst_degradesHonestlyWithoutFabricatingADate() {
        // Defensive: a witnessed first should always carry a stamp, but if one is missing we never invent one.
        QuestFirst first = new QuestFirst("q1", QuestFirst.Actor.PLAYER,
                Optional.of(ADA), Optional.of("Ada"), Optional.empty(), Optional.empty(), Optional.empty());
        assertEquals("First completed by Ada", QuestFirstText.line(Optional.of(first)));
    }
}
