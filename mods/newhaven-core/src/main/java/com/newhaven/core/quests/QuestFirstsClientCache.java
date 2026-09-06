package com.newhaven.core.quests;

import java.util.Optional;

/**
 * Client-side mirror of the server's quest-firsts ledger, filled by {@link QuestFirstsSyncPayload}
 * (full snapshot on login, one-record increments as firsts are claimed) and read by the quest-screen
 * mixin. Plain server-safe Java (no client-only types) so it loads on a dedicated server too, where it
 * is simply never touched.
 *
 * <p>All access is on the client main thread (payload handling is enqueued there; the screen renders
 * there), but the ledger reference is swapped rather than mutated in place — copy-on-write for the
 * incremental merge — and held {@code volatile} so a stale array of records is never observed.
 */
public final class QuestFirstsClientCache {

    private static volatile QuestFirstsLedger ledger = new QuestFirstsLedger();

    private QuestFirstsClientCache() {}

    /** Apply an inbound payload: replace on a full snapshot, first-writer-wins merge on an increment. */
    public static void apply(String json, boolean incremental) {
        QuestFirstsLedger inbound = QuestFirstsLedger.fromJson(json);
        if (incremental) {
            QuestFirstsLedger merged = new QuestFirstsLedger();
            merged.mergeFrom(ledger);
            merged.mergeFrom(inbound);
            ledger = merged;
        } else {
            ledger = inbound;
        }
    }

    public static Optional<QuestFirst> get(String questId) {
        return ledger.get(questId);
    }

    /** Drop the mirror (e.g. on disconnect) so a stale ledger never bleeds into the next server. */
    public static void clear() {
        ledger = new QuestFirstsLedger();
    }
}
