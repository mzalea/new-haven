package com.newhaven.core.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Atomic first-writer-wins claiming, migration markers, and the shared JSON persistence/wire format. */
class QuestFirstsLedgerTest {

    private static final UUID ADA = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BEN = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final QuestFirst.Stamp STAMP = new QuestFirst.Stamp("LATE_SPRING", 1, 36);

    private static QuestFirst player(String quest, UUID id, String name) {
        return QuestFirst.player(quest, id, name, Optional.empty(), Optional.empty(), STAMP);
    }

    @Test
    void firstClaimWins_laterClaimsAreNoOps() {
        QuestFirstsLedger ledger = new QuestFirstsLedger();

        assertTrue(ledger.claim(player("q1", ADA, "Ada")), "the first claim records");
        assertFalse(ledger.claim(player("q1", BEN, "Ben")), "a later claim on the same quest is a no-op");

        QuestFirst kept = ledger.get("q1").orElseThrow();
        assertEquals(Optional.of("Ada"), kept.playerName(), "the original first is preserved, not overwritten");
    }

    @Test
    void reclaimAfterFtbReset_neverOverwritesOriginal() {
        // Simulates: quest completed (recorded), FTB reset clears team progress, quest completed again.
        // Our ledger is independent, so the re-completion finds the quest already claimed.
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        ledger.claim(player("q1", ADA, "Ada"));

        assertFalse(ledger.claim(player("q1", BEN, "Ben")), "post-reset re-completion must not re-claim");
        assertEquals(Optional.of("Ada"), ledger.get("q1").orElseThrow().playerName());
    }

    @Test
    void markPreRecords_isIdempotentAndYieldsToRealFirst() {
        QuestFirstsLedger ledger = new QuestFirstsLedger();

        assertTrue(ledger.markPreRecords("q1"), "first migration mark records");
        assertFalse(ledger.markPreRecords("q1"), "re-migration is a no-op");
        assertFalse(ledger.claim(player("q1", ADA, "Ada")),
                "a quest already marked pre-records is not re-claimed as a live first");
        assertEquals(QuestFirst.Actor.PRE_RECORDS, ledger.get("q1").orElseThrow().actor());
    }

    @Test
    void jsonRoundTrip_preservesAllThreeShapes() {
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        ledger.claim(QuestFirst.player("q1", ADA, "Ada",
                Optional.of(BEN), Optional.of("Homestead"), STAMP));
        ledger.claim(QuestFirst.unknown("q2", Optional.empty(), Optional.empty(), STAMP));
        ledger.markPreRecords("q3");

        QuestFirstsLedger back = QuestFirstsLedger.fromJson(ledger.toJsonString());

        assertEquals(3, back.size());
        QuestFirst p = back.get("q1").orElseThrow();
        assertEquals(QuestFirst.Actor.PLAYER, p.actor());
        assertEquals(Optional.of(ADA), p.playerId());
        assertEquals(Optional.of("Ada"), p.playerName());
        assertEquals(Optional.of(BEN), p.teamId());
        assertEquals(Optional.of("Homestead"), p.teamName());
        assertEquals(Optional.of(STAMP), p.stamp());

        QuestFirst u = back.get("q2").orElseThrow();
        assertEquals(QuestFirst.Actor.UNKNOWN, u.actor());
        assertEquals(Optional.empty(), u.playerId());
        assertEquals(Optional.of(STAMP), u.stamp());

        assertEquals(QuestFirst.Actor.PRE_RECORDS, back.get("q3").orElseThrow().actor());
        assertTrue(back.get("q3").orElseThrow().stamp().isEmpty(), "pre-records carries no date");
    }

    @Test
    void jsonRoundTrip_isStableByteForByte() {
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        ledger.claim(player("q1", ADA, "Ada"));
        ledger.markPreRecords("q2");

        String once = ledger.toJsonString();
        String twice = QuestFirstsLedger.fromJson(once).toJsonString();
        assertEquals(once, twice, "serialization is deterministic across a round trip");
    }

    @Test
    void fromJson_toleratesBlankAndEmpty() {
        assertEquals(0, QuestFirstsLedger.fromJson("").size());
        assertEquals(0, QuestFirstsLedger.fromJson("   ").size());
        assertEquals(0, QuestFirstsLedger.fromJson("{\"v\":1}").size(), "no firsts array is empty, not an error");
    }

    @Test
    void mergeFrom_foldsNewFirstsUnderFirstWriterWins() {
        // The client incremental-sync path: an existing mirror plus a one-record increment.
        QuestFirstsLedger mirror = new QuestFirstsLedger();
        mirror.claim(player("q1", ADA, "Ada"));

        QuestFirstsLedger increment = QuestFirstsLedger.of(player("q2", BEN, "Ben"));
        mirror.mergeFrom(increment);

        assertEquals(2, mirror.size());
        assertEquals(Optional.of("Ben"), mirror.get("q2").orElseThrow().playerName());

        // A stale increment for an already-known quest must not overwrite the mirror's record.
        mirror.mergeFrom(QuestFirstsLedger.of(player("q1", BEN, "Ben")));
        assertEquals(Optional.of("Ada"), mirror.get("q1").orElseThrow().playerName());
    }
}
