package com.newhaven.core.quests;

import com.newhaven.core.CalendarMath;
import java.util.Optional;

/**
 * The one line the quest UI shows for a quest's server first. Pure text (no Minecraft) so the exact
 * wording is unit-tested; the client mixin only wraps the returned string in a coloured Component.
 *
 * <p>Three states, matching {@link QuestFirst.Actor}:
 * <ul>
 *   <li>no record → {@link #NOT_CLAIMED} ("Server first not yet claimed"),</li>
 *   <li>a witnessed first → "First completed by NAME - Sub Season, Year N, Day D",</li>
 *   <li>a migrated pre-records quest → {@link #BEFORE_RECORDS} ("Completed before records began").</li>
 * </ul>
 * An honest UNKNOWN actor keeps the dated "First completed by …" shape but names no player.
 */
public final class QuestFirstText {

    public static final String NOT_CLAIMED = "Server first not yet claimed";
    public static final String BEFORE_RECORDS = "Completed before records began";
    /** Stand-in name for a witnessed-but-unattributable first (admin/console/offline auto-complete). */
    public static final String UNKNOWN_ACTOR = "an unknown hand";

    private QuestFirstText() {}

    /** The display line for a quest, given its record (empty = no record yet). */
    public static String line(Optional<QuestFirst> record) {
        if (record.isEmpty()) {
            return NOT_CLAIMED;
        }
        QuestFirst f = record.get();
        return switch (f.actor()) {
            case PRE_RECORDS -> BEFORE_RECORDS;
            case UNKNOWN -> completedBy(UNKNOWN_ACTOR, f.stamp());
            case PLAYER -> completedBy(f.playerName().orElse(UNKNOWN_ACTOR), f.stamp());
        };
    }

    private static String completedBy(String who, Optional<QuestFirst.Stamp> stamp) {
        if (stamp.isEmpty()) {
            // A witnessed first should always carry a date; degrade honestly rather than fabricate one.
            return "First completed by " + who;
        }
        QuestFirst.Stamp s = stamp.get();
        return "First completed by " + who + " - " + CalendarMath.displaySubSeason(s.subSeasonKey())
                + ", Year " + s.year() + ", Day " + s.day();
    }
}
