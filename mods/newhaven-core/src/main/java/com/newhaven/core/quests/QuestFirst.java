package com.newhaven.core.quests;

import java.util.Optional;
import java.util.UUID;

/**
 * One immutable "server first" record: the first time a single FTB quest was completed on this server.
 * Pure data — no Minecraft, no FTB — so the ledger, its persistence/wire format, and the UI text all
 * unit-test without a live server.
 *
 * <p>A quest with no record at all means "not yet claimed" (there is simply no {@code QuestFirst} for
 * its id). When a record exists it carries one of three honest shapes, distinguished by {@link Actor}:
 *
 * <ul>
 *   <li>{@link Actor#PLAYER} — a genuine first we witnessed: the completion-time player id + name, the
 *       team identity if the completion carried one, and the New Haven calendar {@link Stamp}.</li>
 *   <li>{@link Actor#UNKNOWN} — completed while we were watching but with no attributable player (an
 *       admin/console force, or an offline dependency auto-complete): the calendar {@link Stamp} is
 *       still known, but no identity is invented.</li>
 *   <li>{@link Actor#PRE_RECORDS} — the quest was already complete when tracking began (migration): no
 *       identity and no date are invented; the UI reads "Completed before records began".</li>
 * </ul>
 *
 * <p>The compact constructor normalizes nulls to {@link Optional#empty()} and treats blank strings as
 * absent, so callers can hand raw FTB values straight in.
 */
public record QuestFirst(String questId,
                         Actor actor,
                         Optional<UUID> playerId,
                         Optional<String> playerName,
                         Optional<UUID> teamId,
                         Optional<String> teamName,
                         Optional<Stamp> stamp) {

    /** How much the record can honestly claim about who and when. */
    public enum Actor { PLAYER, UNKNOWN, PRE_RECORDS }

    /** New Haven calendar position of a completion: sub-season key (e.g. {@code LATE_SPRING}), year, day. */
    public record Stamp(String subSeasonKey, int year, int day) {}

    public QuestFirst {
        if (questId == null || questId.isBlank()) {
            throw new IllegalArgumentException("questId is required");
        }
        if (actor == null) {
            throw new IllegalArgumentException("actor is required");
        }
        playerId = orEmpty(playerId);
        playerName = blankToEmpty(playerName);
        teamId = orEmpty(teamId);
        teamName = blankToEmpty(teamName);
        stamp = orEmpty(stamp);
    }

    /** A witnessed first attributable to a real player. */
    public static QuestFirst player(String questId, UUID playerId, String playerName,
                                    Optional<UUID> teamId, Optional<String> teamName, Stamp stamp) {
        return new QuestFirst(questId, Actor.PLAYER,
                Optional.ofNullable(playerId), Optional.ofNullable(playerName),
                teamId, teamName, Optional.ofNullable(stamp));
    }

    /** A witnessed first with no attributable player (admin/console/offline auto-complete). */
    public static QuestFirst unknown(String questId, Optional<UUID> teamId, Optional<String> teamName,
                                     Stamp stamp) {
        return new QuestFirst(questId, Actor.UNKNOWN,
                Optional.empty(), Optional.empty(), teamId, teamName, Optional.ofNullable(stamp));
    }

    /** A quest that was already complete when tracking began — no identity or date invented. */
    public static QuestFirst preRecords(String questId) {
        return new QuestFirst(questId, Actor.PRE_RECORDS,
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    private static <T> Optional<T> orEmpty(Optional<T> value) {
        return value == null ? Optional.empty() : value;
    }

    private static Optional<String> blankToEmpty(Optional<String> value) {
        return value == null ? Optional.empty() : value.filter(s -> !s.isBlank());
    }
}
